package com.drdisagree.teledrive.presentation.preview

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.Surface
import androidx.media3.exoplayer.ExoPlayer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * 2D -> 3D side-by-side (SBS) renderer for VR headsets such as Oculus Go.
 *
 * ExoPlayer decodes into a [SurfaceTexture] (external OES texture); a
 * single OpenGL ES 2.0 program draws that texture twice, once per eye
 * viewport, sampling with opposite horizontal UV offsets ([parallax]) so
 * the two eyes see a horizontally shifted pair. All per-frame work is on
 * the GPU; the CPU only forwards frame-available callbacks. Rendering is
 * on-demand (RENDERMODE_WHEN_DIRTY), driven by the decoder.
 *
 * Everything here is API 25 compatible: GLSurfaceView, GLES2 and
 * SurfaceTexture predate API 25, and no MediaProjection /
 * AudioPlaybackCapture (API 29+) is involved.
 */
class SbsVideoView(context: Context) : GLSurfaceView(context), GLSurfaceView.Renderer {

    /** Horizontal UV shift per eye, e.g. 0.02 = 2% of frame width. */
    @Volatile
    var parallax: Float = 0.02f
        set(value) {
            val coerced = value.coerceIn(-MAX_PARALLAX, MAX_PARALLAX)
            if (field == coerced) return
            field = coerced
            requestRender()
        }

    /** Swap left/right eye offsets (uOffset sign flip) for crossed-eye
     *  sources or headsets wired the other way round. */
    @Volatile
    var swapEyes: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            requestRender()
        }

    /** Video width / height; 0 = unknown, fill each eye viewport. */
    @Volatile
    var videoAspect: Float = 0f
        set(value) {
            if (field == value) return
            field = value
            requestRender()
        }

    private var boundPlayer: ExoPlayer? = null

    @Volatile
    private var videoSurface: Surface? = null

    @Volatile
    private var surfaceTexture: SurfaceTexture? = null

    private var textureId: Int = 0
    private var program: Int = 0
    private var positionHandle: Int = -1
    private var uvHandle: Int = -1
    private var texMatrixHandle: Int = -1
    private var offsetHandle: Int = -1
    private var scaleHandle: Int = -1
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private val texMatrix = FloatArray(16)

    private val positionBuffer: FloatBuffer = floatBuffer(
        floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    )
    private val uvBuffer: FloatBuffer = floatBuffer(
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
    )

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(this)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    /**
     * Attach [player] as the decode target. Safe to call on every
     * recomposition: rebinding the same player is a no-op, and if the GL
     * surface is not ready yet the surface is handed over when it is.
     * Main thread only (ExoPlayer application thread).
     */
    fun bindPlayer(player: ExoPlayer) {
        if (boundPlayer === player) return
        boundPlayer = player
        val surface = videoSurface
        if (surface != null) player.setVideoSurface(surface)
    }

    /** Detach from the player and free the decode surface. Main thread. */
    fun release() {
        val player = boundPlayer
        val surface = videoSurface
        boundPlayer = null
        videoSurface = null
        if (player != null && surface != null) {
            // Only clears if this surface is still the player's target, so
            // switching back to PlayerView cannot blank its surface.
            player.clearVideoSurface(surface)
        }
        surface?.release()
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE
        )
        program = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        uvHandle = GLES20.glGetAttribLocation(program, "aUv")
        texMatrixHandle = GLES20.glGetUniformLocation(program, "uTexMatrix")
        offsetHandle = GLES20.glGetUniformLocation(program, "uOffset")
        scaleHandle = GLES20.glGetUniformLocation(program, "uScale")

        val oldTexture = surfaceTexture
        val oldSurface = videoSurface
        val texture = SurfaceTexture(textureId)
        texture.setOnFrameAvailableListener { requestRender() }
        surfaceTexture = texture
        val surface = Surface(texture)
        videoSurface = surface
        // Hand the new decode surface to the player on the main thread.
        post {
            val player = boundPlayer
            if (player != null && videoSurface === surface) {
                player.setVideoSurface(surface)
            }
            if (oldSurface != null && oldSurface !== surface) oldSurface.release()
            if (oldTexture != null && oldTexture !== texture) {
                runCatching { oldTexture.release() }
            }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        requestRender()
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val texture = surfaceTexture ?: return
        if (program == 0 || surfaceWidth <= 0 || surfaceHeight <= 0) return
        texture.updateTexImage()
        texture.getTransformMatrix(texMatrix)

        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, positionBuffer)
        GLES20.glEnableVertexAttribArray(uvHandle)
        GLES20.glVertexAttribPointer(uvHandle, 2, GLES20.GL_FLOAT, false, 0, uvBuffer)

        val halfWidth = surfaceWidth / 2
        val scale = eyeScale(halfWidth, surfaceHeight)
        // Left eye, then right eye, with opposite sampling offsets;
        // swapEyes flips both signs, exchanging the two eyes.
        val leftOffset = if (swapEyes) -parallax else parallax
        drawEye(x = 0, width = halfWidth, offset = leftOffset, scale = scale)
        drawEye(
            x = halfWidth,
            width = surfaceWidth - halfWidth,
            offset = -leftOffset,
            scale = scale
        )

        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(uvHandle)
    }

    private fun drawEye(x: Int, width: Int, offset: Float, scale: FloatArray) {
        GLES20.glViewport(x, 0, width, surfaceHeight)
        GLES20.glUniform1f(offsetHandle, offset)
        GLES20.glUniform2f(scaleHandle, scale[0], scale[1])
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Letterbox the video inside one eye viewport, preserving aspect. */
    private fun eyeScale(eyeWidth: Int, eyeHeight: Int): FloatArray {
        val aspect = videoAspect
        if (aspect <= 0f || eyeWidth <= 0 || eyeHeight <= 0) return floatArrayOf(1f, 1f)
        val eyeAspect = eyeWidth.toFloat() / eyeHeight.toFloat()
        return if (aspect > eyeAspect) {
            floatArrayOf(1f, eyeAspect / aspect)
        } else {
            floatArrayOf(aspect / eyeAspect, 1f)
        }
    }

    private fun buildProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (vertex == 0 || fragment == 0) return 0
        val created = GLES20.glCreateProgram()
        GLES20.glAttachShader(created, vertex)
        GLES20.glAttachShader(created, fragment)
        GLES20.glLinkProgram(created)
        val status = IntArray(1)
        GLES20.glGetProgramiv(created, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.w(TAG, "SBS program link failed: ${GLES20.glGetProgramInfoLog(created)}")
            GLES20.glDeleteProgram(created)
            return 0
        }
        return created
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.w(TAG, "SBS shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(values); position(0) }

    companion object {
        const val MAX_PARALLAX = 0.16f
        private const val TAG = "SbsVideoView"

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aUv;
            uniform mat4 uTexMatrix;
            uniform vec2 uScale;
            varying vec2 vUv;
            void main() {
                gl_Position = vec4(aPosition.xy * uScale, 0.0, 1.0);
                vUv = (uTexMatrix * vec4(aUv, 0.0, 1.0)).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vUv;
            uniform samplerExternalOES uTexture;
            uniform float uOffset;
            // Depth-graded displacement: estimate per-pixel depth from
            // vertical position (lower = nearer ground plane), luminance
            // and saturation, then shift each eye in opposite directions
            // by an amount that grows with nearness. Foreground separates
            // from background instead of the whole frame sliding flat.
            float estimateDepth(vec2 uv, vec3 c) {
                float lum = dot(c, vec3(0.299, 0.587, 0.114));
                float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
                float ground = 1.0 - uv.y;
                float center = 1.0 - abs(uv.x - 0.5) * 1.2;
                float depth = ground * 0.55 + (1.0 - lum) * 0.2
                    + sat * 0.35 + center * 0.15;
                return clamp(depth, 0.0, 1.0);
            }
            void main() {
                vec2 uv = clamp(vUv, 0.001, 0.999);
                vec3 base = texture2D(uTexture, uv).rgb;
                float depth = estimateDepth(uv, base);
                float shift = uOffset * (0.15 + depth * depth * 1.7);
                vec2 shifted = clamp(vec2(uv.x + shift, uv.y), 0.001, 0.999);
                gl_FragColor = texture2D(uTexture, shifted);
            }
        """
    }
}

/** Persisted SBS toggle + depth (percent of frame width, -16..16). */
class SbsSettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var swapEyes: Boolean
        get() = prefs.getBoolean(KEY_SWAP_EYES, false)
        set(value) = prefs.edit().putBoolean(KEY_SWAP_EYES, value).apply()

    var parallaxPercent: Int
        get() = prefs.getInt(KEY_PARALLAX_PERCENT, DEFAULT_PARALLAX_PERCENT)
            .coerceIn(-16, 16)
        set(value) = prefs.edit()
            .putInt(KEY_PARALLAX_PERCENT, value.coerceIn(-16, 16))
            .apply()

    private companion object {
        const val PREFS_NAME = "sbs_3d"
        const val KEY_ENABLED = "enabled"
        const val KEY_PARALLAX_PERCENT = "parallax_percent"
        const val KEY_SWAP_EYES = "swap_eyes"
        const val DEFAULT_PARALLAX_PERCENT = 6
    }
}
