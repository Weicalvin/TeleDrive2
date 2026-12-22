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

data class LiveTranslateSettings(
    val enabled: Boolean = false,
    val provider: LiveTranslateProvider = LiveTranslateProvider.GEMINI,
    val apiKey: String = "",
    val targetLanguage: String = "zh-TW",
    val showSourceText: Boolean = true,
    /** Blank = provider default. OpenAI uses "whisperModel+chatModel". */
    val model: String = "",
    /** Subtitle presentation (Mimi-style display settings). */
    val subtitleFontScale: Float = 1f,
    val subtitleBottomPaddingDp: Int = 36,
    val subtitleBackgroundAlpha: Float = 0.55f
) {
    fun effectiveModel(): String = model.ifBlank { provider.modelName }
}

enum class LiveTranslateProvider(
    val displayName: String,
    val modelName: String,
    val suggestedModels: List<String>
) {
    GEMINI(
        "Gemini（辨識＋翻譯）",
        "gemini-2.5-flash",
        listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
    ),
    OPENAI_WHISPER(
        "OpenAI Whisper＋翻譯",
        "whisper-1+gpt-4o-mini",
        listOf("whisper-1+gpt-4o-mini", "whisper-1+gpt-4o", "whisper-1+gpt-4.1-mini")
    )
}
