package com.drdisagree.teledrive.core.asr

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Orchestrates the on-device AI subtitle (聽譯) feature: model install,
 * recognizer lifecycle and per-playback sessions.
 *
 * Ported from FluxPlayer 2's `aiSubtitleController` + `asrSession` (MIT),
 * adapted to TeleDrive2's Compose/Media3 player. All heavy work runs on
 * [Dispatchers.IO]; the player and UI are never blocked.
 */
class AsrSubtitleController(
    private val context: Context,
    private val modelManager: AsrModelManager = AsrModelManager(context.applicationContext),
) {
    companion object {
        private const val TAG = "TeleDriveAsr"
        private const val PREFS = "asr_subtitles"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LANGUAGE = "language"

        /** sherpa-onnx native libraries are only vendored for arm64-v8a. */
        fun isSupported(): Boolean = Build.SUPPORTED_ABIS.contains("arm64-v8a")

        /** Languages offered in the UI; maps to the FunASR Nano `language` field. */
        val LANGUAGES = linkedMapOf(
            "auto" to "自動",
            "zh" to "中文（簡體）",
            "zh-TW" to "中文（繁體）",
            "en" to "英文",
            "ja" to "日文",
        )
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _language = MutableStateFlow(prefs.getString(KEY_LANGUAGE, "auto") ?: "auto")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _modelStatus = MutableStateFlow(AsrModelStatus.NOT_INSTALLED)
    val modelStatus: StateFlow<AsrModelStatus> = _modelStatus.asStateFlow()

    private val _modelProgress = MutableStateFlow(AsrModelProgress())
    val modelProgress: StateFlow<AsrModelProgress> = _modelProgress.asStateFlow()

    private val _extractProgress = MutableStateFlow(0)
    val extractProgress: StateFlow<Int> = _extractProgress.asStateFlow()

    private val _installError = MutableStateFlow<String?>(null)
    val installError: StateFlow<String?> = _installError.asStateFlow()

    /** Current player whose position seeds new recognition sessions. */
    @Volatile
    private var attachedPlayer: Player? = null

    val supported: Boolean get() = isSupported()

    /** Re-check the on-disk model. Call on app start and after install/repair. */
    fun refreshModelStatus() {
        if (!isSupported()) {
            _modelStatus.value = AsrModelStatus.UNSUPPORTED
            return
        }
        val report = modelManager.validate()
        val dir = modelManager.modelDir()
        _modelStatus.value = when {
            report.ok -> AsrModelStatus.READY
            !dir.exists() || dir.listFiles()?.isEmpty() == true -> AsrModelStatus.NOT_INSTALLED
            else -> AsrModelStatus.INVALID
        }
    }

    fun attachPlayer(player: Player?) {
        attachedPlayer = player
    }

    /** Full first-use pipeline: space check -> download (mirror fallback) -> extract -> validate -> install. */
    fun installModel() {
        if (!isSupported()) {
            _modelStatus.value = AsrModelStatus.UNSUPPORTED
            _installError.value = "此裝置的 CPU 架構不支援 AI 字幕（僅提供 arm64-v8a）。"
            return
        }
        scope.launch(Dispatchers.IO) {
            _installError.value = null
            _modelProgress.value = AsrModelProgress()
            _extractProgress.value = 0
            try {
                if (modelManager.freeSpaceBytes() < AsrModelManager.REQUIRED_FREE_SPACE_BYTES) {
                    throw IOException("可用空間不足（需要約 2.5 GB）")
                }
                _modelStatus.value = AsrModelStatus.DOWNLOADING
                val archive = try {
                    modelManager.download(AsrModelManager.MODEL_DOWNLOAD_URL) { _modelProgress.value = it }
                } catch (primary: Exception) {
                    Log.w(TAG, "primary model download failed, trying mirror", primary)
                    modelManager.download(AsrModelManager.MODEL_MIRROR_URL) { _modelProgress.value = it }
                }

                _modelStatus.value = AsrModelStatus.EXTRACTING
                val staging = modelManager.stagingDir()
                modelManager.deleteRecursively(staging)
                val extractedRoot = modelManager.extractTarBz2(archive, staging) {
                    _extractProgress.value = it
                }

                _modelStatus.value = AsrModelStatus.VALIDATING
                val report = modelManager.validate(extractedRoot)
                if (!report.ok) {
                    modelManager.deleteRecursively(staging)
                    val details = (report.missingFiles + report.zeroByteFiles).joinToString("、")
                    throw IOException("模型驗證失敗，缺少或空白檔案：$details")
                }

                modelManager.moveDirectory(extractedRoot, modelManager.modelDir())
                archive.delete()
                modelManager.deleteRecursively(staging)
                _modelStatus.value = AsrModelStatus.READY
                refreshModelStatus()
            } catch (e: Exception) {
                Log.e(TAG, "model install failed", e)
                _modelStatus.value = AsrModelStatus.ERROR
                _installError.value = e.message ?: "模型安裝失敗"
            }
        }
    }

    fun cancelInstall() {
        modelManager.cancelDownload()
    }

    fun uninstallModel() {
        scope.launch(Dispatchers.IO) {
            modelManager.deleteRecursively(modelManager.modelDir())
            modelManager.deleteRecursively(modelManager.stagingDir())
            modelManager.archiveFile().delete()
            _modelStatus.value = AsrModelStatus.NOT_INSTALLED
            _installError.value = null
        }
    }

    /** Toggle from the player UI. */
    fun toggleEnabled() {
        val newValue = !_enabled.value
        _enabled.value = newValue
        prefs.edit().putBoolean(KEY_ENABLED, newValue).apply()
        if (newValue) {
            prepareAndStart()
        } else {
            stopSession()
        }
    }

    fun setEnabled(enabled: Boolean) {
        if (_enabled.value == enabled) return
        _enabled.value = enabled
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) prepareAndStart() else stopSession()
    }

    fun setLanguage(language: String) {
        if (!LANGUAGES.containsKey(language)) return
        _language.value = language
        prefs.edit().putString(KEY_LANGUAGE, language).apply()
        // Re-initialise only if the engine is already running.
        if (AsrEngine.isInitialized()) {
            scope.launch(Dispatchers.IO) {
                try {
                    AsrEngine.initialize(
                        modelDir = modelManager.modelDir().absolutePath,
                        language = language,
                        numThreads = 2,
                        maxSpeechSeconds = 15f,
                        minSpeechMs = 300,
                        silenceGapMs = 600,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "language re-init failed", e)
                }
            }
        }
    }

    private fun prepareAndStart() {
        if (!isSupported()) {
            _modelStatus.value = AsrModelStatus.UNSUPPORTED
            _installError.value = "此裝置的 CPU 架構不支援 AI 字幕（僅提供 arm64-v8a）。"
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                if (!modelManager.validate().ok) {
                    _modelStatus.value = AsrModelStatus.INVALID
                    _installError.value = "AI 字幕模型尚未安裝或不完整，請先下載模型。"
                    return@launch
                }
                AsrAudioPipeline.bind()
                AsrEngine.initialize(
                    modelDir = modelManager.modelDir().absolutePath,
                    language = _language.value,
                    numThreads = 2,
                    maxSpeechSeconds = 15f,
                    minSpeechMs = 300,
                    silenceGapMs = 600,
                )
                startSession()
            } catch (e: Exception) {
                Log.e(TAG, "ASR init failed", e)
                _installError.value = "ASR_INIT_FAILED: ${e.message ?: "語音辨識初始化失敗"}"
                AsrEngine.release()
            }
        }
    }

    /** Start a recognition session at the player's current position. */
    fun startSession() {
        val player = attachedPlayer ?: return
        AsrAudioPipeline.bind()
        AsrAudioPipeline.processor.captureEnabled = true
        AsrEngine.startSession("asr-${System.currentTimeMillis()}", player.currentPosition)
    }

    fun stopSession() {
        AsrAudioPipeline.processor.captureEnabled = false
        AsrEngine.stopSession()
    }

    /** Export the generated finals as an .srt file in the cache; returns its path or null. */
    suspend fun exportSrt(baseName: String): String? {
        val cues = AsrEngine.cues.value.filter { it.isFinal }
        if (cues.isEmpty()) return null
        val safe = baseName.replace(Regex("[^\\p{L}\\p{N}._-]"), "_").take(80).ifEmpty { "ai-subtitle" }
        val file = java.io.File(appContext.cacheDir, "$safe.ai.srt")
        file.writeText(buildSrt(cues))
        return file.absolutePath
    }

    fun release() {
        stopSession()
        AsrEngine.release()
        AsrAudioPipeline.unbind()
        attachedPlayer = null
    }
}

/** Minimal SRT serialiser (final cues, chronological). */
internal fun buildSrt(cues: List<AsrCue>): String = buildString {
    cues.sortedBy { it.startTimeMs }.forEachIndexed { index, cue ->
        appendLine(index + 1)
        appendLine("${srtTime(cue.startTimeMs)} --> ${srtTime(cue.endTimeMs)}")
        appendLine(cue.text)
        appendLine()
    }
}

private fun srtTime(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val hours = total / 3_600_000
    val minutes = (total % 3_600_000) / 60_000
    val seconds = (total % 60_000) / 1000
    val millis = total % 1000
    return "%02d:%02d:%02d,%03d".format(hours, minutes, seconds, millis)
}
