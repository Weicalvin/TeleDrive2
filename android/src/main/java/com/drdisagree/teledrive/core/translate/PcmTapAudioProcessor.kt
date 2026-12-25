package com.drdisagree.teledrive.core.translate

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pass-through [AudioProcessor] that copies decoded PCM from ExoPlayer and
 * forwards a mono PCM16 stream resampled to [targetSampleRate] for live
 * translation. Playback audio itself is forwarded unchanged.
 *
 * This replaces Mimi's MediaProjection/AudioPlaybackCapture capture
 * (API 29+) with an in-player tap, which keeps the feature usable on
 * API 25 (Oculus Go) and needs no recording or projection permission.
 * Only 16-bit PCM input is tapped; other encodings pass through untouched
 * and simply produce no translation audio.
 */
@OptIn(UnstableApi::class)
class PcmTapAudioProcessor(
    private val targetSampleRate: Int = 16_000,
    private val onPcm16Mono: (ByteArray) -> Unit
) : BaseAudioProcessor() {

    @Volatile
    var tapping: Boolean = false

    private var resampler: StreamResampler? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        resampler = if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            StreamResampler(
                inputSampleRate = inputAudioFormat.sampleRate,
                inputChannels = inputAudioFormat.channelCount,
                outputSampleRate = targetSampleRate
            )
        } else {
            null
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Copy input into an independent byte array first: Media3 may hand
        // back the same buffer object from replaceOutputBuffer(), and
        // ByteBuffer.put() throws IllegalArgumentException ("The source
        // buffer is this buffer") on self-copy. The copy also feeds the
        // translation tap, so playback output is forwarded unchanged.
        val copy = ByteArray(inputBuffer.remaining())
        inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).get(copy)
        inputBuffer.position(inputBuffer.limit())
        if (tapping) {
            resampler?.process(copy)?.takeIf { it.isNotEmpty() }?.let(onPcm16Mono)
        }
        val output = replaceOutputBuffer(copy.size)
        output.put(copy)
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        resampler?.reset()
    }

    override fun onReset() {
        resampler = null
    }
}

/**
 * Box-filter downmix + resample to mono PCM16, following the approach of
 * Mimi's StreamResampler (MIT, yuxino/Mimi): average each output sample's
 * input window, O(1) state, no allocation-heavy DSP.
 */
class StreamResampler(
    private val inputSampleRate: Int,
    private val inputChannels: Int,
    private val outputSampleRate: Int
) {
    private var accumulator: Long = 0
    private var accumulatorCount: Int = 0
    private var phase: Double = 0.0

    fun process(pcm16Interleaved: ByteArray): ByteArray {
        if (inputSampleRate <= 0 || inputChannels <= 0) return ByteArray(0)
        val frameBytes = 2 * inputChannels
        val frames = pcm16Interleaved.size / frameBytes
        if (frames == 0) return ByteArray(0)
        val ratio = inputSampleRate.toDouble() / outputSampleRate
        val out = ArrayList<Byte>(frames * 2)
        for (frame in 0 until frames) {
            var sum = 0
            val base = frame * frameBytes
            for (ch in 0 until inputChannels) {
                val lo = pcm16Interleaved[base + ch * 2].toInt() and 0xFF
                val hi = pcm16Interleaved[base + ch * 2 + 1].toInt()
                sum += (hi shl 8) or lo
            }
            accumulator += (sum / inputChannels).toLong()
            accumulatorCount++
            phase += 1.0
            if (phase >= ratio) {
                phase -= ratio
                val sample = (accumulator / accumulatorCount).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.add((sample and 0xFF).toByte())
                out.add(((sample shr 8) and 0xFF).toByte())
                accumulator = 0
                accumulatorCount = 0
            }
        }
        return ByteArray(out.size) { out[it] }
    }

    fun reset() {
        accumulator = 0
        accumulatorCount = 0
        phase = 0.0
    }
}
