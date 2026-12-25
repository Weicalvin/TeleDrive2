package com.drdisagree.teledrive.presentation.preview

import android.content.Context

/** Hardware / software decoder selection for the player. */
enum class DecoderMode(val label: String) {
    AUTO("自動（硬解優先）"),
    HARDWARE("僅硬體解碼"),
    SOFTWARE("僅軟體解碼");

    fun next(): DecoderMode = entries[(ordinal + 1) % entries.size]
}

/** SharedPreferences-backed store, same pattern as SbsSettingsStore. */
class DecoderModeStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var mode: DecoderMode
        get() = DecoderMode.entries.firstOrNull {
            it.name == prefs.getString(KEY_MODE, null)
        } ?: DecoderMode.AUTO
        set(value) {
            prefs.edit().putString(KEY_MODE, value.name).apply()
        }

    private companion object {
        const val PREFS_NAME = "decoder_mode"
        const val KEY_MODE = "mode_v1"
    }
}
