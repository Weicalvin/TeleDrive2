package com.drdisagree.teledrive.core.asr

/**
 * Process-wide audio tap shared by the player's audio sink and the ASR engine.
 *
 * MediaPlayer installs [processor] into the ExoPlayer audio sink; the ASR
 * controller binds [AsrAudioProcessor.sink] once the recognizer is initialised.
 */
object AsrAudioPipeline {

    val processor: AsrAudioProcessor = AsrAudioProcessor()

    /** Route decoded 16 kHz mono PCM into the recognizer (idempotent). */
    fun bind() {
        if (processor.sink == null) {
            processor.sink = { samples -> AsrEngine.acceptPcm(samples) }
        }
    }

    fun unbind() {
        processor.sink = null
        processor.captureEnabled = false
    }
}
