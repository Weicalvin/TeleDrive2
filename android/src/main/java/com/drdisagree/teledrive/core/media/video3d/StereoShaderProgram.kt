package com.drdisagree.teledrive.core.media.video3d

import android.opengl.GLES20
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram

/**
 * GLSL source for the vertex stage: a full-screen quad with a 4x4 texture
 * transform, matching Media3's own `vertex_shader_transformation_es2`.
 */
private const val VERTEX_SHADER: String = """
#version 100
attribute vec4 aFramePosition;
uniform mat4 uTransformationMatrix;
uniform mat4 uTexTransformationMatrix;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = uTransformationMatrix * aFramePosition;
  vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5,
                              aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
  vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
}
"""

/**
 * Fragment stage. There is no depth map available on device, so a cheap depth
 * proxy is built from luminance (brighter reads as closer) plus a mild vertical
 * horizon ramp. The left and right eye views are the source sampled at opposite
 * horizontal offsets, which produces real parallax.
 *
 * `uMode`: 1 = half-width side-by-side, 2 = red/cyan anaglyph.
 * `uDepth`: 0..1 user strength.
 * `uTexelWidth`: 1 / frame width, so the shift stays resolution independent.
 */
private const val FRAGMENT_SHADER: String = """
#version 100
precision mediump float;
uniform sampler2D uTexSampler;
uniform int uMode;
uniform float uDepth;
uniform float uTexelWidth;
varying vec2 vTexSamplingCoord;

float depthAt(vec2 uv) {
  vec3 c = texture2D(uTexSampler, uv).rgb;
  float lum = dot(c, vec3(0.299, 0.587, 0.114));
  float horizon = 0.5 - 0.20 * uv.y;
  return clamp(lum * 0.8 + horizon * 0.2, 0.0, 1.0);
}

vec3 eyeColor(vec2 eyeUv, float direction) {
  float d = depthAt(eyeUv);
  float shift = (d - 0.5) * uDepth * 24.0 * uTexelWidth;
  vec2 uv = vec2(clamp(eyeUv.x + direction * shift, 0.0, 1.0), eyeUv.y);
  return texture2D(uTexSampler, uv).rgb;
}

void main() {
  if (uMode == 1) {
    float side = step(0.5, vTexSamplingCoord.x);
    vec2 eyeUv = vec2((vTexSamplingCoord.x - side * 0.5) * 2.0, vTexSamplingCoord.y);
    vec3 left = eyeColor(eyeUv, -1.0);
    vec3 right = eyeColor(eyeUv, 1.0);
    gl_FragColor = mix(vec4(left, 1.0), vec4(right, 1.0), side);
  } else {
    vec3 left = eyeColor(vTexSamplingCoord, -1.0);
    vec3 right = eyeColor(vTexSamplingCoord, 1.0);
    gl_FragColor = vec4(left.r, right.g, right.b, 1.0);
  }
}
"""

/**
 * Draws one frame through [FRAGMENT_SHADER]. Extends [BaseGlShaderProgram] so
 * Media3 owns the output texture pool and the input/output listener plumbing.
 *
 * All methods run on Media3's OpenGL thread.
 */
@OptIn(UnstableApi::class)
internal class StereoShaderProgram(
    private val mode: Video3DMode,
    private val depth: Float,
) : BaseGlShaderProgram(
    /* useHighPrecisionColorComponents= */ false,
    /* texturePoolCapacity= */ 1,
) {
    private val glProgram: GlProgram
    private var frameWidth: Int = 1

    init {
        glProgram = try {
            GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException(error)
        }
        // Full-screen quad in normalised device coordinates.
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
        val identity = GlUtil.create4x4IdentityMatrix()
        glProgram.setFloatsUniform("uTransformationMatrix", identity)
        glProgram.setFloatsUniform("uTexTransformationMatrix", identity)
        glProgram.setIntUniform("uMode", if (mode == Video3DMode.SBS) 1 else 2)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        frameWidth = inputWidth.coerceAtLeast(1)
        // Both modes keep the input frame size: SBS squeezes each eye into half
        // the width, anaglyph keeps full resolution.
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
            glProgram.setFloatUniform("uDepth", depth.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uTexelWidth", 1f / frameWidth)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4)
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException(error, presentationTimeUs)
        }
    }
}
