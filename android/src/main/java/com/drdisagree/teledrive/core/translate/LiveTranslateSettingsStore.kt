package com.drdisagree.teledrive.core.translate

import android.content.Context
import android.util.Base64
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists translation preferences locally. The API key is encrypted with the
 * app's Android Keystore-backed CredentialCipher and never written to source control.
 */
class LiveTranslateSettingsStore(
    context: Context,
    private val credentialCipher: CredentialCipher
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LiveTranslateSettings> = _settings.asStateFlow()

    private fun load(): LiveTranslateSettings = LiveTranslateSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        provider = runCatching {
            LiveTranslateProvider.valueOf(prefs.getString(KEY_PROVIDER, null) ?: "")
        }.getOrDefault(LiveTranslateProvider.GEMINI),
        apiKey = readApiKey(),
        targetLanguage = prefs.getString(KEY_TARGET_LANGUAGE, "zh-TW") ?: "zh-TW",
        showSourceText = prefs.getBoolean(KEY_SHOW_SOURCE, true)
    )

    private fun readApiKey(): String {
        val stored = prefs.getString(KEY_API_KEY, null).orEmpty()
        if (stored.isBlank()) return ""
        if (stored.startsWith(ENCRYPTED_PREFIX)) {
            return runCatching {
                val encrypted = Base64.decode(stored.removePrefix(ENCRYPTED_PREFIX), Base64.NO_WRAP)
                credentialCipher.decrypt(encrypted).toString(Charsets.UTF_8)
            }.getOrDefault("")
        }

        // One-time migration for an earlier plaintext preference value, if present.
        runCatching { persistApiKey(stored) }
        return stored
    }

    fun update(transform: (LiveTranslateSettings) -> LiveTranslateSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_ENABLED, next.enabled)
            .putString(KEY_PROVIDER, next.provider.name)
            .putString(KEY_TARGET_LANGUAGE, next.targetLanguage)
            .putBoolean(KEY_SHOW_SOURCE, next.showSourceText)
            .apply()
        persistApiKey(next.apiKey)
        _settings.value = next
    }

    private fun persistApiKey(apiKey: String) {
        val encrypted = if (apiKey.isBlank()) {
            ""
        } else {
            ENCRYPTED_PREFIX + Base64.encodeToString(
                credentialCipher.encrypt(apiKey.toByteArray(Charsets.UTF_8)),
                Base64.NO_WRAP
            )
        }
        prefs.edit().putString(KEY_API_KEY, encrypted).apply()
    }

    private companion object {
        const val PREFS_NAME = "live_translate"
        const val KEY_ENABLED = "enabled"
        const val KEY_PROVIDER = "provider"
        const val KEY_API_KEY = "api_key"
        const val KEY_TARGET_LANGUAGE = "target_language"
        const val KEY_SHOW_SOURCE = "show_source_text"
        const val ENCRYPTED_PREFIX = "enc:"
    }
}
