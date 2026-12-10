package com.drdisagree.teledrive.core.asr

import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineFunAsrNanoModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * Sherpa-ONNX offline recognizer (FunASR Nano) + energy-VAD segmenter.
 *
 * Ported from FluxPlayer 2 (`com.fluxplayer.two.asr.AsrEngine`, MIT). The VAD
 * thresholds mirror the unit-tested TypeScript reference
 * (`src/features/aiSubtitle/audioSegmenter.ts` in that project); keep them in
 * sync: 30 ms frames, RMS >= 0.010 opens speech, 600 ms silence closes,
 * min 300 ms, max 15 s, 200 ms trailing pad.
 *
 * Threading: PCM frames arrive on the Media3 audio-sink thread; ASR decode
 * runs on a dedicated single-thread executor so playback is never blocked.
 */
object AsrEngine {

    private const val TAG = "TeleDriveAsrEngine"
    private const val SAMPLE_RATE = 16_000
    private const val FRAME_MS = 30
    private const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000
    private const val SPEECH_RMS_THRESHOLD = 0.010f
    private const val PAD_MS = 200
    private const val MS_PER_SAMPLE = 1000L / SAMPLE_RATE

    val REQUIRED_FILES = listOf(
        "embedding.int8.onnx",
        "encoder_adaptor.int8.onnx",
        "llm.int8.onnx",
        "Qwen3-0.6B/tokenizer.json",
        "Qwen3-0.6B/vocab.json",
        "Qwen3-0.6B/merges.txt",
    )

    private val _state = MutableStateFlow(AsrLifecycle.UNINITIALIZED)
    val state: StateFlow<AsrLifecycle> = _state.asStateFlow()

    private val _cues = MutableStateFlow<List<AsrCue>>(emptyList())
    val cues: StateFlow<List<AsrCue>> = _cues.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    @Volatile
    private var recognizer: OfflineRecognizer? = null

    private val decodeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "teledrive-asr-decode").apply { isDaemon = true }
    }

    // --- session state (audio-thread confined) -------------------------------
    @Volatile
    private var captureEnabled = false
    private var sessionId: String? = null
    private var baseOffsetMs: Long = 0L

    private var frameCarry = FloatArray(0)
    private var utterance = FloatArray(0)
    private var totalInputSamples = 0L
    private var utteranceStartSample = 0L
    private var lastSpeechEndSample = 0L
    private var silenceRunMs = 0
    private var speechOpen = false
    private var smoothedLevel = 0f

    private var silenceGapMs = 600
    private var minSpeechSamples = SAMPLE_RATE * 300 / 1000
    private var maxSpeechSamples = SAMPLE_RATE * 15L

    // --- lifecycle -----------------------------------------------------------

    @Synchronized
    fun initialize(
        modelDir: String,
        language: String,
        numThreads: Int,
        maxSpeechSeconds: Float,
        minSpeechMs: Int,
        silenceGapMsValue: Int,
    ) {
        if (recognizer != null) {
            setVadParams(minSpeechMs, silenceGapMsValue, maxSpeechSeconds)
            _state.value = AsrLifecycle.READY
            return
        }
        val missing = REQUIRED_FILES.filter { !File(modelDir, it).isFile }
        if (missing.isNotEmpty()) {
            throw IllegalStateException("模型檔案缺失：${missing.joinToString("、")}")
        }
        _state.value = AsrLifecycle.INITIALIZING
        setVadParams(minSpeechMs, silenceGapMsValue, maxSpeechSeconds)

        val funAsr = OfflineFunAsrNanoModelConfig().apply {
            encoderAdaptor = File(modelDir, "encoder_adaptor.int8.onnx").absolutePath
            llm = File(modelDir, "llm.int8.onnx").absolutePath
            embedding = File(modelDir, "embedding.int8.onnx").absolutePath
            tokenizer = File(modelDir, "Qwen3-0.6B").absolutePath
            this.language = language
            itn = true
            maxNewTokens = 512
        }
        val offlineModelConfig = OfflineModelConfig().apply {
            funasrNano = funAsr
            this.numThreads = numThreads.coerceIn(1, 8)
            provider = "cpu"
            debug = false
        }
        val cfg = OfflineRecognizerConfig().apply {
            featConfig = FeatureConfig(SAMPLE_RATE, 80, 0.0f)
            modelConfig = offlineModelConfig
            decodingMethod = "greedy_search"
        }
        recognizer = OfflineRecognizer(null, cfg)
        _state.value = AsrLifecycle.READY
    }

    @Synchronized
    fun release() {
        captureEnabled = false
        clearSessionState()
        try {
            recognizer?.release()
        } catch (t: Throwable) {
            Log.w(TAG, "recognizer release failed", t)
        }
        recognizer = null
        _cues.value = emptyList()
        _state.value = AsrLifecycle.UNINITIALIZED
    }

    fun isInitialized(): Boolean = recognizer != null

    fun setCaptureEnabled(enabled: Boolean) {
        captureEnabled = enabled
    }

    fun startSession(sessionIdValue: String, playbackStartMs: Long) {
        sessionId = sessionIdValue
        baseOffsetMs = playbackStartMs.coerceAtLeast(0)
        clearSessionState()
        _cues.value = emptyList()
        _state.value = if (recognizer != null) AsrLifecycle.LISTENING else AsrLifecycle.UNINITIALIZED
    }

    fun stopSession() {
        captureEnabled = false
        val tail = closeUtteranceIfOpen()
        sessionId = null
        _state.value = if (recognizer != null) AsrLifecycle.READY else AsrLifecycle.UNINITIALIZED
        if (tail != null) decodeSegment(tail)
    }

    fun inputLevel(): Float = smoothedLevel

    fun setVadParams(minSpeechMs: Int, silenceGapMsValue: Int, maxSpeechSeconds: Float) {
        minSpeechSamples = SAMPLE_RATE * minSpeechMs.coerceAtLeast(100) / 1000
        silenceGapMs = silenceGapMsValue.coerceAtLeast(100)
        maxSpeechSamples = (SAMPLE_RATE * maxSpeechSeconds.coerceAtLeast(1f).toDouble()).toLong()
    }

    private fun clearSessionState() {
        frameCarry = FloatArray(0)
        utterance = FloatArray(0)
        totalInputSamples = 0L
        speechOpen = false
        silenceRunMs = 0
    }

    private fun closeUtteranceIfOpen(): FloatArray? {
        if (!speechOpen) return null
        speechOpen = false
        silenceRunMs = 0
        val seg = trimUtterance()
        utterance = FloatArray(0)
        return seg
    }

    // --- PCM ingestion (audio-sink thread) -----------------------------------

    fun acceptPcm(samples: FloatArray) {
        if (!captureEnabled || sessionId == null) return
        if (samples.isEmpty()) return

        var sumSq = 0f
        for (s in samples) sumSq += s * s
        smoothedLevel = smoothedLevel * 0.8f + sqrt(sumSq / samples.size).coerceIn(0f, 1f) * 0.2f
        _audioLevel.value = smoothedLevel

        frameCarry = concat(frameCarry, samples)
        while (frameCarry.size >= FRAME_SAMPLES) {
            val frame = frameCarry.copyOf(FRAME_SAMPLES)
            frameCarry = frameCarry.copyOfRange(FRAME_SAMPLES, frameCarry.size)
            processFrame(frame)
        }
    }

    private fun processFrame(frame: FloatArray) {
        var sumSq = 0f
        for (s in frame) sumSq += s * s
        val isSpeech = sqrt(sumSq / frame.size) >= SPEECH_RMS_THRESHOLD
        val frameStart = totalInputSamples
        totalInputSamples += frame.size

        if (isSpeech) {
            if (!speechOpen) {
                speechOpen = true
                utteranceStartSample = frameStart
                utterance = FloatArray(0)
            }
            silenceRunMs = 0
            lastSpeechEndSample = totalInputSamples
            utterance = concat(utterance, frame)
            _state.value = AsrLifecycle.LISTENING
        } else if (speechOpen) {
            silenceRunMs += FRAME_MS
            utterance = concat(utterance, frame)
            if (silenceRunMs >= silenceGapMs) {
                val seg = closeUtteranceIfOpen()
                if (seg != null) decodeSegment(seg)
            }
        }

        if (speechOpen && (totalInputSamples - utteranceStartSample) >= maxSpeechSamples) {
            val seg = closeUtteranceIfOpen()
            if (seg != null) decodeSegment(seg)
        }
    }

    /** Drop the trailing silence tail, keep PAD_MS of padding. */
    private fun trimUtterance(): FloatArray {
        val spoken = (lastSpeechEndSample - utteranceStartSample).coerceAtLeast(0).toInt()
        val pad = SAMPLE_RATE * PAD_MS / 1000
        val keep = (spoken + pad).coerceAtMost(utterance.size)
        return if (keep <= 0) utterance.copyOf() else utterance.copyOf(keep)
    }

    private fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(a.size + b.size)
        System.arraycopy(a, 0, out, 0, a.size)
        System.arraycopy(b, 0, out, a.size, b.size)
        return out
    }

    // --- decoding (worker thread) ---------------------------------------------

    private fun decodeSegment(samples: FloatArray) {
        if (samples.size < minSpeechSamples) return
        val engine = recognizer ?: return
        val sid = sessionId ?: return
        val startMs = baseOffsetMs + utteranceStartSample * MS_PER_SAMPLE
        val endMs = baseOffsetMs + lastSpeechEndSample * MS_PER_SAMPLE
        decodeExecutor.execute {
            var stream: OfflineStream? = null
            try {
                _state.value = AsrLifecycle.DECODING
                stream = engine.createStream()
                stream.acceptWaveform(samples, SAMPLE_RATE)
                engine.decode(stream)
                val text = engine.getResult(stream).text.trim()
                _state.value = AsrLifecycle.LISTENING
                if (text.isNotEmpty()) {
                    _cues.update { current ->
                        current + AsrCue(
                            id = "$sid-${startMs}-${endMs}",
                            text = text,
                            startTimeMs = startMs,
                            endTimeMs = endMs,
                            isFinal = true,
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "decode failed", t)
                _error.value = "DECODE_FAILED: ${t.message ?: "語音辨識失敗"}"
                _state.value = AsrLifecycle.ERROR
            } finally {
                try {
                    stream?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }
}
