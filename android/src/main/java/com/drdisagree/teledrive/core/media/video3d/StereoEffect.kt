package com.drdisagree.teledrive.core.media.video3d

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Media3 [GlEffect] that turns a flat 2D frame into a stereoscopic one.
 *
 * This is the hook `ExoPlayer.setVideoEffects` uses during playback: Media3
 * converts the effect into a [GlShaderProgram] on its OpenGL thread and runs it
 * for every decoded frame, so the conversion is really applied to the picture
 * and can be switched on/off or changed while playing.
 */
@OptIn(UnstableApi::class)
internal class StereoEffect(
    private val mode: Video3DMode,
    private val depth: Float,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        StereoShaderProgram(mode, depth)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = !mode.enabled
}
