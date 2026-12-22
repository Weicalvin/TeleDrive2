package com.drdisagree.teledrive.core.translate

/**
 * Live translated subtitles, modelled on the open-source Mimi project
 * (https://github.com/yuxino/Mimi, MIT License, Copyright (c) 2026 yuxino).
 *
 * Unlike Mimi's Android port, which captures system audio with
 * MediaProjection + AudioPlaybackCapture (API 29+), TeleDrive taps its own
 * ExoPlayer PCM output, so the feature also works on API 25 devices such as
 * Oculus Go. Speech recognition and translation still run on a cloud
 * provider with the user's own API key; nothing is bundled or hard-coded.
 */
data class LiveSubtitle(
    val sourceText: String = "",
    val translatedText: String = "",
    val isFinal: Boolean = false,
    /** Playback window this subtitle belongs to; 0 = untimed (status only). */
    val startMs: Long = 0L,
    val endMs: Long = 0L
)

sealed interface LiveTranslateStatus {
    data object Idle : LiveTranslateStatus
    data object Connecting : LiveTranslateStatus
    data object Listening : LiveTranslateStatus
    data class Error(val message: String) : LiveTranslateStatus
}

/** MIMI translation mode. */
enum class LiveTranslateMode(val displayName: String) {
    /** 同聲傳譯: one speech-translation model call per segment. */
    SIMULTANEOUS("同聲傳譯"),
    /** ASR + MT: transcribe first, then machine-translate the text. */
    ASR_MT("ASR + MT"),
    /** 不翻譯: transcription only, original text. */
    SOURCE_ONLY("不翻譯（僅原文）")
}

data class LiveTranslateSettings(
    val enabled: Boolean = false,
    val provider: LiveTranslateProvider = LiveTranslateProvider.GEMINI,
    val mode: LiveTranslateMode = LiveTranslateMode.ASR_MT,
    /** Speech-translation model for SIMULTANEOUS mode (editable). */
    val liveModel: String = DEFAULT_LIVE_MODEL,
    val apiKey: String = "",
    /** Base URL of the selected provider (blank = provider default). */
    val baseUrl: String = "",
    /** Per-provider API keys / base URLs / models, local only. */
    val providerKeys: Map<String, String> = emptyMap(),
    val providerBaseUrls: Map<String, String> = emptyMap(),
    val providerModels: Map<String, String> = emptyMap(),
    val targetLanguage: String = "zh-TW",
    val showSourceText: Boolean = true,
    /** Blank = provider default. OpenAI uses "whisperModel+chatModel". */
    val model: String = "",
    /** Subtitle presentation (Mimi-style display settings). */
    val subtitleFontScale: Float = 1f,
    val subtitleBottomPaddingDp: Int = 36,
    val subtitleBackgroundAlpha: Float = 0.55f
) {
    fun effectiveModel(): String =
        providerModels[provider.name]?.ifBlank { null }
            ?: model.ifBlank { provider.modelName }

    fun effectiveApiKey(): String =
        providerKeys[provider.name]?.ifBlank { null } ?: apiKey

    fun effectiveBaseUrl(): String =
        (providerBaseUrls[provider.name]?.ifBlank { null } ?: baseUrl)
            .ifBlank { provider.defaultBaseUrl }
            .trimEnd('/')

    fun keyFor(other: LiveTranslateProvider): String =
        providerKeys[other.name].orEmpty()
            .ifBlank { if (other == provider) apiKey else "" }

    companion object {
        const val DEFAULT_LIVE_MODEL = "gemini-3.5-flash-lite"
    }
}

enum class LiveTranslateProvider(
    val displayName: String,
    val modelName: String,
    val suggestedModels: List<String>,
    val defaultBaseUrl: String,
    /** True when the provider can transcribe audio itself. */
    val supportsAsr: Boolean = true
) {
    GEMINI(
        "Gemini（辨識＋翻譯）",
        "gemini-3.5-flash-lite",
        listOf("gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-2.5-flash-lite"),
        "https://generativelanguage.googleapis.com"
    ),
    OPENAI_WHISPER(
        "OpenAI Whisper＋翻譯",
        "whisper-1+gpt-4o-mini",
        listOf("whisper-1+gpt-4o-mini", "whisper-1+gpt-4o", "whisper-1+gpt-4.1-mini"),
        "https://api.openai.com/v1"
    ),
    XAI_GROK(
        "xAI Grok",
        "grok-4-fast",
        listOf("grok-4-fast", "grok-4", "grok-3"),
        "https://api.x.ai/v1"
    ),
    DEEPL(
        "DeepL",
        "",
        emptyList(),
        "https://api-free.deepl.com",
        supportsAsr = false
    ),
    DEEPLX(
        "DeepLX（自架）",
        "",
        emptyList(),
        "",
        supportsAsr = false
    ),
    OPENAI_COMPATIBLE(
        "OpenAI 相容介面",
        "",
        emptyList(),
        ""
    ),
    CHATMOCK(
        "ChatMock",
        "",
        emptyList(),
        "http://127.0.0.1:8000/v1"
    )
}
