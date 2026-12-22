package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.core.telegram.TelegramFileInfo
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

class TelegramMediaByteSource(
    private val telegramClient: TelegramClient,
    remoteFileId: String,
    private val chatId: Long = 0L,
    private val messageId: Long = 0L
) : MediaByteSource {

    private var currentRemoteFileId: String = remoteFileId
    private var fileId: Int = 0
    private var totalSize: Long = -1
    private var refreshedReference = false

    override suspend fun size(): Long = withNotFoundRetry {
        resolve()
        totalSize
    }

    override suspend fun read(position: Long, count: Int): ByteArray =
        withNotFoundRetry { readInternal(position, count) }

    /**
     * A channel file's remote id is a file reference that expires: TDLib
     * then answers download/read calls with "Not Found" even though the
     * message and file still exist. Re-fetch the message once to get a
     * fresh reference and retry, instead of failing playback outright.
     */
    private suspend fun <T> withNotFoundRetry(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: TelegramException) {
            if (!e.isNotFound || refreshedReference || chatId == 0L || messageId == 0L) {
                throw e
            }
            refreshedReference = true
            val fresh = telegramClient.getDocument(chatId, messageId)
                ?: throw e
            SafeLog.w(
                TAG,
                "Stream file reference expired for message $messageId, " +
                        "re-resolved from message and retrying"
            )
            reset(fresh.remoteFileId)
            return block()
        }
    }

    private fun reset(newRemoteFileId: String) {
        if (fileId != 0) {
            telegramClient.releaseFile(fileId)
            if (!telegramClient.isFileClaimed(fileId)) {
                runCatching {
                    runBlocking { telegramClient.cancelFileDownload(fileId) }
                }
            }
        }
        currentRemoteFileId = newRemoteFileId
        fileId = 0
        totalSize = -1
    }

    private suspend fun readInternal(position: Long, count: Int): ByteArray {
        resolve()
        if (totalSize <= 0) {
            // Size still unknown after resolve(): do not report EOF, which
            // the player surfaces as an unsupported container. Wait for the
            // first downloaded bytes and serve what is there.
            val info = awaitAvailable(position, 1)
            if (info.sizeBytes > 0) totalSize = info.sizeBytes
            val coveredEnd = if (info.isDownloadingCompleted) {
                info.sizeBytes
            } else {
                info.downloadOffset + info.downloadedPrefixSize
            }
            val available = minOf(
                count.toLong(),
                if (totalSize > 0) totalSize - position else coveredEnd - position
            )
            if (available <= 0) return ByteArray(0)
            val covered = awaitAvailable(position, available)
            return readDownloadedBytes(telegramClient, covered, position, available)
        }
        val toRead = minOf(count.toLong(), totalSize - position)
        if (toRead <= 0) return ByteArray(0)
        // Only read ranges TDLib reports as downloaded. The old code tried
        // readFilePart first and trusted any non-empty answer, so a range
        // that was not downloaded yet could be served as garbage/empty and
        // every extractor sniff failed (PARSING_CONTAINER_UNSUPPORTED).
        // Wait only for a first slice, then serve whatever is already
        // covered: requiring the whole (up to 512 KB) chunk before
        // returning any byte stalls playback until the buffer timeout
        // whenever the download is slower than the player, and the player
        // then reports a generic playback failure even though the
        // container and codecs parsed fine.
        val info = awaitAvailable(position, minOf(toRead, MIN_BUFFER_BYTES))
        val covered = minOf(toRead, info.coveredBytes(position, totalSize))
        if (covered <= 0) {
            val retry = awaitAvailable(position, minOf(toRead, MIN_BUFFER_BYTES))
            val retryCovered = minOf(toRead, retry.coveredBytes(position, totalSize))
            if (retryCovered <= 0) return ByteArray(0)
            return readDownloadedBytes(telegramClient, retry, position, retryCovered)
        }
        return readDownloadedBytes(telegramClient, info, position, covered)
    }

    private suspend fun resolve() {
        if (totalSize > 0) return
        if (fileId == 0) {
            val info = try {
                telegramClient.resolveFile(currentRemoteFileId)
            } catch (e: Exception) {
                if (e !is CancellationException || e is TimeoutCancellationException) {
                    SafeLog.w(TAG, "Stream could not resolve its file", e)
                }
                throw e
            }
            fileId = info.fileId
            totalSize = info.sizeBytes
            telegramClient.claimFile(fileId)
            if (!info.hasLocalCopy) {
                telegramClient.requestFileRange(fileId, 0, 0)
            }
        }
        if (totalSize <= 0) {
            // A freshly registered remote file can report size 0 until the
            // download starts. Poll briefly instead of handing the player a
            // zero-length stream.
            val deadline = System.currentTimeMillis() + SIZE_TIMEOUT_MS
            while (totalSize <= 0 && System.currentTimeMillis() < deadline) {
                delay(RECHECK_INTERVAL_MS.milliseconds)
                val info = runCatching { telegramClient.getFileInfo(fileId) }.getOrNull()
                    ?: break
                if (info.sizeBytes > 0) totalSize = info.sizeBytes
            }
            if (totalSize <= 0) {
                SafeLog.w(TAG, "Stream file $fileId still reports unknown size")
            }
        }
    }

    private suspend fun awaitAvailable(
        readPosition: Long,
        count: Long
    ): TelegramFileInfo {
        var info = telegramClient.getFileInfo(fileId)
        if (info.coversRange(readPosition, count)) return info
        requestIfNeeded(info, readPosition)
        try {
            withTimeout(BUFFER_TIMEOUT_MS.milliseconds) {
                while (true) {
                    info = telegramClient.getFileInfo(fileId)
                    if (info.coversRange(readPosition, count)) break
                    // A sibling DataSource closing cancels the shared
                    // download; re-request instead of stalling to timeout.
                    requestIfNeeded(info, readPosition)
                    withTimeoutOrNull(RECHECK_INTERVAL_MS.milliseconds) {
                        telegramClient.fileUpdates(fileId)
                            .first { it.coversRange(readPosition, count) }
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            val state = runCatching { telegramClient.getFileInfo(fileId) }.getOrNull()
            SafeLog.w(
                TAG,
                "Stream stalled on file $fileId at $readPosition+$count of $totalSize, " +
                        "offset=${state?.downloadOffset} prefix=${state?.downloadedPrefixSize} " +
                        "active=${state?.isDownloadingActive} done=${state?.isDownloadingCompleted}"
            )
            throw e
        }
        return telegramClient.getFileInfo(fileId)
    }

    private suspend fun requestIfNeeded(info: TelegramFileInfo, readPosition: Long) {
        val downloading = info.hasLocalCopy || info.isDownloadingActive
        if (!downloading ||
            readPosition < info.downloadOffset ||
            readPosition > info.downloadOffset + info.downloadedPrefixSize
        ) {
            telegramClient.requestFileRange(fileId, readPosition, 0)
        }
    }

    override fun close() {
        if (fileId != 0) {
            telegramClient.releaseFile(fileId)
            // ExoPlayer opens sibling DataSources for the same file
            // (sniffing, then loading); closing one must not cancel the
            // download the others are still streaming from.
            if (!telegramClient.isFileClaimed(fileId)) {
                runCatching { runBlocking { telegramClient.cancelFileDownload(fileId) } }
            }
            fileId = 0
        }
    }

    private companion object {
        const val TAG = "TelegramStream"
        const val BUFFER_TIMEOUT_MS = 30_000L
        const val SIZE_TIMEOUT_MS = 10_000L
        const val RECHECK_INTERVAL_MS = 500L
        const val MIN_BUFFER_BYTES = 128L * 1024
    }
}
