package com.drdisagree.teledrive.core.media.video3d

import android.content.Context
import androidx.media3.common.Effect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the real-time 2D → 3D settings and turns them into the Media3 effect
 * list handed to `ExoPlayer.setVideoEffects`.
 *
 * The mode and strength survive process death and are shared by every player in
 * the app, so the setting behaves like a global video mode rather than something
 * that resets when a new file is opened.
 */
class Video3DController(context: Context) {
    companion object {
        private const val PREFS = "video_3d"
        private const val KEY_MODE = "mode"
        private const val KEY_DEPTH = "depth"

        /** Default parallax strength; 0 disables the depth shift, 1 is strongest. */
        const val DEFAULT_DEPTH = 0.6f
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(Video3DMode.fromKey(prefs.getString(KEY_MODE, null)))
    val mode: StateFlow<Video3DMode> = _mode.asStateFlow()

    private val _depth = MutableStateFlow(
        prefs.getFloat(KEY_DEPTH, DEFAULT_DEPTH).coerceIn(0f, 1f)
    )
    val depth: StateFlow<Float> = _depth.asStateFlow()

    val enabled: Boolean get() = _mode.value.enabled

    fun setMode(mode: Video3DMode) {
        if (_mode.value == mode) return
        _mode.value = mode
        prefs.edit().putString(KEY_MODE, mode.key).apply()
    }

    fun setDepth(depth: Float) {
        val clamped = depth.coerceIn(0f, 1f)
        if (_depth.value == clamped) return
        _depth.value = clamped
        prefs.edit().putFloat(KEY_DEPTH, clamped).apply()
    }

    /**
     * Effects for `ExoPlayer.setVideoEffects`. An empty list is Media3's
     * passthrough, which is what "off" means: the effect pipeline stays in place
     * but no shader runs.
     */
    fun effects(): List<Effect> {
        val current = _mode.value
        if (!current.enabled) return emptyList()
        return listOf(StereoEffect(current, _depth.value))
    }
}
