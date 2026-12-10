package com.drdisagree.teledrive.core.asr

/**
 * Types shared by the on-device AI subtitle (聽譯) pipeline.
 *
 * The behaviour mirrors FluxPlayer 2's `src/features/aiSubtitle/*` and
 * `native/android/.../asr/*` (MIT).
 */

/** A single recognised subtitle cue. FunASR Nano is offline: only finals exist. */
data class AsrCue(
    val id: String,
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val isFinal: Boolean = true,
)

/** Lifecycle of the native recognizer, surfaced in the UI. */
enum class AsrLifecycle {
    UNINITIALIZED,
    INITIALIZING,
    READY,
    LISTENING,
    DECODING,
    ERROR,
}

/** Install state of the ~950 MB FunASR Nano bundle. */
enum class AsrModelStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    DOWNLOADED,
    EXTRACTING,
    VALIDATING,
    READY,
    INVALID,
    ERROR,
    /** Device ABI has no sherpa-onnx native library (only arm64-v8a is shipped). */
    UNSUPPORTED,
}

/** Progress of a model download / extraction. */
data class AsrModelProgress(
    val bytesReceived: Long = 0,
    val totalBytes: Long = 0,
    val percent: Int = 0,
    val bytesPerSecond: Long = 0,
)

/** Result of validating the required model files. */
data class AsrModelValidation(
    val ok: Boolean,
    val missingFiles: List<String> = emptyList(),
    val zeroByteFiles: List<String> = emptyList(),
    val totalBytes: Long = 0,
)
