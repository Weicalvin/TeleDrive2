package com.drdisagree.teledrive.core.asr

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Passthrough audio processor tapped into the Media3 audio sink.
 *
 * Ported from FluxPlayer 2 (`com.fluxplayer.two.asr.AsrAudioProcessor`, MIT).
 * The audio path is left bit-identical for playback; a copy is decoded to
 * 16 kHz mono float and forwarded to [sink] (consumed by the ASR pipeline).
 * If the input encoding is not PCM (e.g. passthrough of compressed audio),
 * [onConfigure] throws [AudioProcessor.UnhandledAudioFormatException] — Media3
 * then bypasses this processor entirely and playback is unaffected.
 *
 * PCM contract:
 *   - input: little-endian 16-bit PCM or 32-bit float, interleaved channels
 *   - output to sink: 16 kHz mono [FloatArray] chunks (~100 ms)
 */
@OptIn(UnstableApi::class)
class AsrAudioProcessor : BaseAudioProcessor() {

    /** Set by the ASR engine; receives decoded 16 kHz mono float chunks. */
    @Volatile
    var sink: ((FloatArray) -> Unit)? = null

    @Volatile
    var captureEnabled: Boolean = false

    private var channelCount = 2
    private var inputSampleRate = 44_100
    private var inputEncoding = C.ENCODING_PCM_16BIT

    // Resampling state (linear interpolation) carried across chunks.
    private var resampleRatio = 3.0     // inputRate / 16000
    private var nextOutPos = 0.0        // position (in input-sample units) of next 16 kHz output sample
    private var prevSample = 0f
    private var inputIndex = -1L        // index of the previous input sample
    private var hasPrev = false

    private val outputChunk = FloatArray(16_000 / 10) // ~100 ms
    private var outputFill = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT &&
            enc != C.ENCODING_PCM_24BIT && enc != C.ENCODING_PCM_32BIT
        ) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        channelCount = inputAudioFormat.channelCount
        inputSampleRate = inputAudioFormat.sampleRate
        inputEncoding = enc
        // Reset resampler state for a new format.
        resampleRatio = inputSampleRate.toDouble() / 16_000.0
        nextOutPos = 0.0
        hasPrev = false
        inputIndex = -1
        outputFill = 0
        // Passthrough: playback hears exactly what the decoder produced.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val input = inputBuffer.slice().order(ByteOrder.nativeOrder())

        if (captureEnabled && sink != null) {
            when (inputEncoding) {
                C.ENCODING_PCM_FLOAT -> decodeFloat(input)
                C.ENCODING_PCM_16BIT -> decodeShort(input)
                C.ENCODING_PCM_24BIT -> decode24Bit(input)
                C.ENCODING_PCM_32BIT -> decode32Bit(input)
            }
        }

        val output = replaceOutputBuffer(inputBuffer.remaining())
        output.put(inputBuffer) // advances inputBuffer to its limit
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        nextOutPos = 0.0
        hasPrev = false
        inputIndex = -1
        outputFill = 0
    }

    override fun onReset() {
        nextOutPos = 0.0
        hasPrev = false
        inputIndex = -1
        outputFill = 0
        sink = null
        captureEnabled = false
    }

    // region decoders -------------------------------------------------------

    private fun emit(sample: Float) {
        outputChunk[outputFill] = sample
        outputFill += 1
        if (outputFill >= outputChunk.size) {
            sink?.invoke(outputChunk.copyOf(outputFill))
            outputFill = 0
        }
    }

    private fun feedResampled(monoSample: Float) {
        // Linear interpolation resampler -> 16 kHz, state carried across chunks.
        inputIndex += 1
        if (!hasPrev) {
            prevSample = monoSample
            hasPrev = true
            return
        }
        while (nextOutPos <= inputIndex) {
            val t = (nextOutPos - (inputIndex - 1)).coerceIn(0.0, 1.0).toFloat()
            emit(prevSample + (monoSample - prevSample) * t)
            nextOutPos += resampleRatio
        }
        prevSample = monoSample
    }

    private fun decodeShort(input: ByteBuffer) {
        val frameBytes = channelCount * 2
        val frames = input.remaining() / frameBytes
        for (f in 0 until frames) {
            var acc = 0f
            for (ch in 0 until channelCount) {
                val s = input.short.toInt() // native little-endian
                acc += s / 32768f
            }
            feedResampled(acc / channelCount)
        }
    }

    private fun decodeFloat(input: ByteBuffer) {
        val frameBytes = channelCount * 4
        val frames = input.remaining() / frameBytes
        for (f in 0 until frames) {
            var acc = 0f
            for (ch in 0 until channelCount) {
                acc += input.float
            }
            feedResampled(acc / channelCount)
        }
    }

    private fun decode24Bit(input: ByteBuffer) {
        val frameBytes = channelCount * 3
        val frames = input.remaining() / frameBytes
        for (f in 0 until frames) {
            var acc = 0f
            for (ch in 0 until channelCount) {
                val b0 = input.get().toInt() and 0xFF
                val b1 = input.get().toInt() and 0xFF
                val b2 = input.get().toInt()
                val value = (b2 shl 16) or (b1 shl 8) or b0
                acc += value / 8_388_608f // 2^23
            }
            feedResampled(acc / channelCount)
        }
    }

    private fun decode32Bit(input: ByteBuffer) {
        val frameBytes = channelCount * 4
        val frames = input.remaining() / frameBytes
        for (f in 0 until frames) {
            var acc = 0f
            for (ch in 0 until channelCount) {
                acc += input.int / 2_147_483_648f
            }
            feedResampled(acc / channelCount)
        }
    }

    // endregion
}
