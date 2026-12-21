package com.drdisagree.teledrive.core.translate

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists live-translation settings locally only. The API key is supplied
 * by the user, stored in private SharedPreferences, never hard-coded and
 * never committed to the repository. It is sent only to the provider the
 * user selected.
 */
class LiveTranslateSettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LiveTranslateSettings> = _settings.asStateFlow()

    private fun load(): LiveTranslateSettings = LiveTranslateSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        provider = runCatching {
            LiveTranslateProvider.valueOf(prefs.getString(KEY_PROVIDER, null) ?: "")
        }.getOrDefault(LiveTranslateProvider.GEMINI),
        apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
        targetLanguage = prefs.getString(KEY_TARGET_LANGUAGE, "zh-TW") ?: "zh-TW",
        showSourceText = prefs.getBoolean(KEY_SHOW_SOURCE, true)
    )

    fun update(transform: (LiveTranslateSettings) -> LiveTranslateSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putString(KEY_PROVIDER, next.provider.name)
            .putString(KEY_API_KEY, next.apiKey)
            .putString(KEY_TARGET_LANGUAGE, next.targetLanguage)
            .putBoolean(KEY_SHOW_SOURCE, next.showSourceText)
            .apply()
        _settings.value = next
    }

    private companion object {
        const val PREFS_NAME = "live_translate"
        const val KEY_ENABLED = "enabled"
        const val KEY_PROVIDER = "provider"
        const val KEY_API_KEY = "api_key"
        const val KEY_TARGET_LANGUAGE = "target_language"
        const val KEY_SHOW_SOURCE = "show_source_text"
    }
}
