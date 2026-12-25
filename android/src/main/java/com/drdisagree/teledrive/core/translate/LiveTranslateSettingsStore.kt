package com.drdisagree.teledrive.core.translate

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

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

    private fun loadMap(key: String): Map<String, String> {
        val raw = prefs.getString(key, null) ?: return emptyMap()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        return json.keys().asSequence().associateWith { json.optString(it) }
    }

    private fun load(): LiveTranslateSettings {
        val provider = runCatching {
            LiveTranslateProvider.valueOf(prefs.getString(KEY_PROVIDER, null) ?: "")
        }.getOrDefault(LiveTranslateProvider.GEMINI)
        val legacyKey = prefs.getString(KEY_API_KEY, "") ?: ""
        val legacyModel = prefs.getString(KEY_MODEL, "") ?: ""
        val keys = loadMap(KEY_PROVIDER_KEYS).toMutableMap()
        if (legacyKey.isNotBlank() && keys[provider.name].isNullOrBlank()) {
            keys[provider.name] = legacyKey
        }
        val models = loadMap(KEY_PROVIDER_MODELS).toMutableMap()
        // gemini-2.5-flash is no longer available to new users (HTTP 404)
        // and gemini-4-live-translate never existed: migrate stored values.
        val staleGeminiModels = setOf("gemini-2.5-flash", "gemini-4-live-translate")
        if (models[LiveTranslateProvider.GEMINI.name] in staleGeminiModels) {
            models[LiveTranslateProvider.GEMINI.name] =
                LiveTranslateSettings.DEFAULT_LIVE_MODEL
        }
        if (legacyModel.isNotBlank() && models[provider.name].isNullOrBlank()) {
            models[provider.name] = legacyModel
        }
        return LiveTranslateSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        provider = provider,
        mode = runCatching {
            LiveTranslateMode.valueOf(prefs.getString(KEY_MODE, null) ?: "")
        }.getOrDefault(LiveTranslateMode.ASR_MT),
        // Migrate the old non-existent default live model to a usable one.
        liveModel = prefs.getString(KEY_LIVE_MODEL, null)
            ?.takeUnless { it in setOf("gemini-4-live-translate", "gemini-2.5-flash") }
            ?.ifBlank { LiveTranslateSettings.DEFAULT_LIVE_MODEL }
            ?: LiveTranslateSettings.DEFAULT_LIVE_MODEL,
        apiKey = keys[provider.name] ?: legacyKey,
        baseUrl = loadMap(KEY_PROVIDER_BASE_URLS)[provider.name] ?: "",
        providerKeys = keys,
        providerBaseUrls = loadMap(KEY_PROVIDER_BASE_URLS),
        providerModels = models,
        targetLanguage = prefs.getString(KEY_TARGET_LANGUAGE, "zh-TW") ?: "zh-TW",
        showSourceText = prefs.getBoolean(KEY_SHOW_SOURCE, true),
        model = (models[provider.name] ?: legacyModel).let {
            if (provider == LiveTranslateProvider.GEMINI &&
                it in setOf("gemini-2.5-flash", "gemini-4-live-translate")
            ) LiveTranslateSettings.DEFAULT_LIVE_MODEL else it
        },
        subtitleFontScale = prefs.getFloat(KEY_FONT_SCALE, 1f).coerceIn(0.8f, 1.6f),
        subtitleBottomPaddingDp = prefs.getInt(KEY_BOTTOM_PADDING, 36).coerceIn(8, 160),
        subtitleBackgroundAlpha = prefs.getFloat(KEY_BG_ALPHA, 0.55f).coerceIn(0f, 0.9f)
        )
    }

    fun update(transform: (LiveTranslateSettings) -> LiveTranslateSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putString(KEY_PROVIDER, next.provider.name)
            .putString(KEY_MODE, next.mode.name)
            .putString(KEY_LIVE_MODEL, next.liveModel)
            .putString(KEY_PROVIDER_KEYS, JSONObject(next.providerKeys).toString())
            .putString(KEY_PROVIDER_BASE_URLS, JSONObject(next.providerBaseUrls).toString())
            .putString(KEY_PROVIDER_MODELS, JSONObject(next.providerModels).toString())
            .putString(KEY_API_KEY, next.effectiveApiKey())
            .putString(KEY_TARGET_LANGUAGE, next.targetLanguage)
            .putBoolean(KEY_SHOW_SOURCE, next.showSourceText)
            .putString(KEY_MODEL, next.model)
            .putFloat(KEY_FONT_SCALE, next.subtitleFontScale)
            .putInt(KEY_BOTTOM_PADDING, next.subtitleBottomPaddingDp)
            .putFloat(KEY_BG_ALPHA, next.subtitleBackgroundAlpha)
            .apply()
        _settings.value = next
    }

    private companion object {
        const val PREFS_NAME = "live_translate"
        const val KEY_ENABLED = "enabled"
        const val KEY_PROVIDER = "provider"
        const val KEY_MODE = "mode"
        const val KEY_LIVE_MODEL = "live_model"
        const val KEY_PROVIDER_KEYS = "provider_keys"
        const val KEY_PROVIDER_BASE_URLS = "provider_base_urls"
        const val KEY_PROVIDER_MODELS = "provider_models"
        const val KEY_API_KEY = "api_key"
        const val KEY_TARGET_LANGUAGE = "target_language"
        const val KEY_SHOW_SOURCE = "show_source_text"
        const val KEY_MODEL = "model"
        const val KEY_FONT_SCALE = "subtitle_font_scale"
        const val KEY_BOTTOM_PADDING = "subtitle_bottom_padding_dp"
        const val KEY_BG_ALPHA = "subtitle_background_alpha"
    }
}
