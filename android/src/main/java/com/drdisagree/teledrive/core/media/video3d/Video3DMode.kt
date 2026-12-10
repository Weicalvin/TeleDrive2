package com.drdisagree.teledrive.core.media.video3d

/**
 * Real-time 2D → 3D conversion modes applied on the video output.
 *
 * Both modes are genuine per-frame GPU transforms (see [StereoShaderProgram]):
 * a stereoscopic pair is synthesised from the flat frame and the two eye views
 * are written into one output frame. Nothing is pre-baked or downloaded.
 */
enum class Video3DMode(
    /** Stable identifier persisted in SharedPreferences. */
    val key: String,
    /** Short English label, used for accessibility and the settings sheet. */
    val label: String,
) {
    OFF("off", "Off"),
    /** Left eye in the left half, right eye in the right half (half-width SBS). */
    SBS("sbs", "Side-by-side (half width)"),
    /** Red/cyan anaglyph, full frame resolution. */
    ANAGLYPH("anaglyph", "Red/cyan anaglyph");

    val enabled: Boolean get() = this != OFF

    companion object {
        fun fromKey(key: String?): Video3DMode =
            entries.firstOrNull { it.key == key } ?: OFF
    }
}
