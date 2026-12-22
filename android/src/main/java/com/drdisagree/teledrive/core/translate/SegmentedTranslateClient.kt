package com.drdisagree.teledrive.core.translate

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * Segmented cloud translation (Wei's chosen option 2): player audio is cut
 * into ~6 second WAV segments and sent to the user's own cloud API for
 * speech recognition + translation to Traditional Chinese. A few seconds
 * of latency is accepted. The same path runs on phone and Oculus Go
 * (API 25) because audio comes from the in-player PCM tap, not from
 * Mimi's Android 10+ system-audio capture. Mimi (yuxino/Mimi, MIT)
 * contributes the subtitle pipeline/display and provider-settings concept.
 *
 * Providers: Gemini (audio in, transcript + translation out in one call)
 * first; OpenAI Whisper transcription + chat translation second.
 * The API key is read from local settings and sent only to that provider.
 */
class SegmentedTranslateClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val _status = MutableStateFlow<LiveTranslateStatus>(LiveTranslateStatus.Idle)
    val status: StateFlow<LiveTranslateStatus> = _status.asStateFlow()

    private val _subtitle = MutableStateFlow(LiveSubtitle())
    val subtitle: StateFlow<LiveSubtitle> = _subtitle.asStateFlow()

    private var scope: CoroutineScope? = null
    private var settings: LiveTranslateSettings? = null
    private var positionMsProvider: () -> Long = { 0L }
    private var isSegmentCached: (Long, Long) -> Boolean = { _, _ -> false }
    private var onCue: (CachedCue) -> Unit = {}
    private val buffer = ByteArrayOutputStream()
    private var segmentJob: Job? = null

    fun start(
        settings: LiveTranslateSettings,
        positionMsProvider: () -> Long = { 0L },
        isSegmentCached: (Long, Long) -> Boolean = { _, _ -> false },
        onCue: (CachedCue) -> Unit = {}
    ) {
        stop()
        this.positionMsProvider = positionMsProvider
        this.isSegmentCached = isSegmentCached
        this.onCue = onCue
        if (settings.apiKey.isBlank()) {
            _status.value = LiveTranslateStatus.Error("尚未設定 API Key")
            return
        }
        this.settings = settings
        _subtitle.value = LiveSubtitle()
        _status.value = LiveTranslateStatus.Listening
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope
        segmentJob = newScope.launch {
            while (isActive) {
                delay(SEGMENT_MS)
                flushSegment()
            }
        }
    }

    /** Feed mono PCM16 at 16 kHz from the player tap. */
    fun sendAudio(pcm16Mono: ByteArray) {
        if (scope == null || pcm16Mono.isEmpty()) return
        synchronized(buffer) { buffer.write(pcm16Mono) }
    }

    fun stop() {
        segmentJob?.cancel()
        segmentJob = null
        scope?.cancel()
        scope = null
        synchronized(buffer) { buffer.reset() }
        if (_status.value !is LiveTranslateStatus.Error) {
            _status.value = LiveTranslateStatus.Idle
        }
    }

    private suspend fun flushSegment() {
        val current = settings ?: return
        val pcm = synchronized(buffer) {
            val bytes = buffer.toByteArray()
            buffer.reset()
            bytes
        }
        // Skip near-silent/short segments to save API cost.
        if (pcm.size < MIN_SEGMENT_BYTES || peakAmplitude(pcm) < SILENCE_PEAK) return
        // Segment timing: the buffered audio ends at the current position.
        val segmentDurationMs = (pcm.size / BYTES_PER_MS).toLong()
        val endMs = positionMsProvider().coerceAtLeast(segmentDurationMs)
        val startMs = (endMs - segmentDurationMs).coerceAtLeast(0)
        // Already translated in a previous play: load from cache, no API call.
        if (isSegmentCached(startMs, endMs)) return
        runCatching {
            when (current.provider) {
                LiveTranslateProvider.GEMINI -> translateWithGemini(current, pcm)
                LiveTranslateProvider.OPENAI_WHISPER -> translateWithOpenAi(current, pcm)
            }
        }.onSuccess { subtitle ->
            if (subtitle.sourceText.isNotBlank() || subtitle.translatedText.isNotBlank()) {
                _subtitle.value = subtitle.copy(isFinal = true, startMs = startMs, endMs = endMs)
                onCue(
                    CachedCue(
                        startMs = startMs,
                        endMs = endMs,
                        sourceText = subtitle.sourceText,
                        translatedText = subtitle.translatedText
                    )
                )
            }
            _status.value = LiveTranslateStatus.Listening
        }.onFailure { error ->
            if (error is CancellationException) throw error
            _status.value = LiveTranslateStatus.Error(error.message ?: "翻譯失敗")
        }
    }

    private fun translateWithGemini(
        settings: LiveTranslateSettings,
        pcm: ByteArray
    ): LiveSubtitle {
        val wavBase64 = Base64.encodeToString(wavBytes(pcm, SAMPLE_RATE), Base64.NO_WRAP)
        val prompt = "Transcribe the speech in this audio, then translate it to " +
            "${settings.targetLanguage} (Traditional Chinese if zh-TW). " +
            "Reply with JSON only: {\"source\":\"...\",\"translation\":\"...\"}. " +
            "If there is no speech, reply {\"source\":\"\",\"translation\":\"\"}."
        val body = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray()
                        .put(JSONObject().put("text", prompt))
                        .put(
                            JSONObject().put(
                                "inline_data",
                                JSONObject()
                                    .put("mime_type", "audio/wav")
                                    .put("data", wavBase64)
                            )
                        )
                )
            )
        )
        val request = Request.Builder()
            .url(
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    settings.effectiveModel().substringBefore('+') + ":generateContent"
            )
            .header("x-goog-api-key", settings.apiKey)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        httpClient.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { "Gemini HTTP ${response.code}" }
            val answer = JSONObject(text)
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
                .getJSONObject(0).optString("text")
            return parseSubtitleJson(answer)
        }
    }

    private fun translateWithOpenAi(
        settings: LiveTranslateSettings,
        pcm: ByteArray
    ): LiveSubtitle {
        val wav = wavBytes(pcm, SAMPLE_RATE)
        val modelParts = settings.effectiveModel().split("+", limit = 2)
        val transcribeBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", modelParts[0].ifBlank { "whisper-1" })
            .addFormDataPart(
                "file", "segment.wav",
                wav.toRequestBody("audio/wav".toMediaType())
            )
            .build()
        val source = httpClient.newCall(
            Request.Builder()
                .url("https://api.openai.com/v1/audio/transcriptions")
                .header("Authorization", "Bearer ${settings.apiKey}")
                .post(transcribeBody)
                .build()
        ).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { "Whisper HTTP ${response.code}" }
            JSONObject(text).optString("text").trim()
        }
        if (source.isBlank()) return LiveSubtitle()
        val translateBody = JSONObject()
            .put("model", modelParts.getOrNull(1)?.ifBlank { "gpt-4o-mini" } ?: "gpt-4o-mini")
            .put(
                "messages",
                JSONArray()
                    .put(
                        JSONObject().put("role", "system").put(
                            "content",
                            "Translate the user's text to ${settings.targetLanguage} " +
                                "(Traditional Chinese if zh-TW). Reply with the translation only."
                        )
                    )
                    .put(JSONObject().put("role", "user").put("content", source))
            )
        val translation = httpClient.newCall(
            Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .header("Authorization", "Bearer ${settings.apiKey}")
                .post(translateBody.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        ).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { "OpenAI HTTP ${response.code}" }
            JSONObject(text).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content").trim()
        }
        return LiveSubtitle(sourceText = source, translatedText = translation)
    }

    private fun parseSubtitleJson(answer: String): LiveSubtitle {
        val jsonText = answer.substringAfter('{', "").substringBeforeLast('}', "")
        if (jsonText.isBlank()) return LiveSubtitle()
        val json = runCatching { JSONObject("{$jsonText}") }.getOrNull()
            ?: return LiveSubtitle(translatedText = answer.trim())
        return LiveSubtitle(
            sourceText = json.optString("source").trim(),
            translatedText = json.optString("translation").trim()
        )
    }

    private fun peakAmplitude(pcm: ByteArray): Int {
        var peak = 0
        var i = 0
        while (i + 1 < pcm.size) {
            val sample = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF))
            val abs = kotlin.math.abs(sample)
            if (abs > peak) peak = abs
            i += 2
        }
        return peak
    }

    private fun wavBytes(pcm: ByteArray, sampleRate: Int): ByteArray {
        val out = ByteArrayOutputStream(44 + pcm.size)
        fun writeIntLe(value: Int) {
            out.write(value and 0xFF); out.write((value shr 8) and 0xFF)
            out.write((value shr 16) and 0xFF); out.write((value shr 24) and 0xFF)
        }
        fun writeShortLe(value: Int) {
            out.write(value and 0xFF); out.write((value shr 8) and 0xFF)
        }
        out.write("RIFF".toByteArray()); writeIntLe(36 + pcm.size)
        out.write("WAVE".toByteArray()); out.write("fmt ".toByteArray())
        writeIntLe(16); writeShortLe(1); writeShortLe(1)
        writeIntLe(sampleRate); writeIntLe(sampleRate * 2)
        writeShortLe(2); writeShortLe(16)
        out.write("data".toByteArray()); writeIntLe(pcm.size)
        out.write(pcm)
        return out.toByteArray()
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val SEGMENT_MS = 6_000L
        const val MIN_SEGMENT_BYTES = SAMPLE_RATE * 2 // 1 second
        const val BYTES_PER_MS = SAMPLE_RATE * 2 / 1_000 // mono PCM16
        const val SILENCE_PEAK = 300
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
