package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramFileInfo
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A seek fetches only the part holding the position, and the next part starts buffering before the
 * current one ends.
 */
class PartedMediaByteSource(
    private val telegramClient: TelegramClient,
    private val streamCrypto: StreamCrypto,
    private val parts: List<MediaPart>,
    private val encrypted: Boolean,
    private val contentKey: ByteArray?
) : MediaByteSource {

    private var open: OpenPart? = null
    private var preloaded: Int = -1
    private var frameIndex: Int = -1
    private var frame: ByteArray? = null

    private val totalSize: Long = parts.sumOf { it.plainSize }

    override suspend fun size(): Long = totalSize

    override suspend fun read(position: Long, count: Int): ByteArray {
        val part = parts.firstOrNull {
            position < it.plainOffset + it.plainSize && position >= it.plainOffset
        } ?: return ByteArray(0)
        val within = position - part.plainOffset
        val available = part.plainSize - within
        val toRead = minOf(count.toLong(), available).toInt()
        if (toRead <= 0) return ByteArray(0)

        val active = openPart(part)
        preloadNext(part, within)
        return if (encrypted) {
            readEncrypted(active, within, toRead)
        } else {
            readPlain(active, within, toRead)
        }
    }

    private suspend fun readPlain(active: OpenPart, within: Long, count: Int): ByteArray {
        // Only serve ranges TDLib reports as downloaded; trusting any
        // non-empty readFilePart answer for a not-yet-downloaded range
        // fed garbage to the extractor sniff (container unsupported).
        // Serve the covered slice instead of waiting for the whole chunk;
        // see TelegramMediaByteSource for why all-or-nothing stalls.
        val wanted = count.toLong()
        val info = awaitAvailable(active.fileId, within, minOf(wanted, MIN_BUFFER_BYTES))
        val covered = minOf(wanted, info.coveredBytes(within, active.storedSize))
        if (covered <= 0) return ByteArray(0)
        return readDownloadedBytes(telegramClient, info, within, covered)
    }

    private suspend fun readEncrypted(active: OpenPart, within: Long, count: Int): ByteArray {
        val key = contentKey ?: throw IOException("Encryption key missing")
        val salt = active.salt ?: throw IOException("Encrypted part has no header")
        val wanted = streamCrypto.frameIndexOf(within)

        if (wanted != frameIndex) {
            val start = streamCrypto.frameStart(wanted)
            if (start >= active.storedSize) return ByteArray(0)
            val span = minOf(
                streamCrypto.frameStoredSize(StreamCrypto.CHUNK_SIZE).toLong(),
                active.storedSize - start
            )
            val info = awaitAvailable(active.fileId, start, span)
            val sealed = readDownloadedBytes(telegramClient, info, start, span)
            frame = streamCrypto.decryptFrame(key, salt, wanted, sealed)
            frameIndex = wanted
        }

        val plain = frame ?: return ByteArray(0)
        val insideFrame = (within % StreamCrypto.CHUNK_SIZE).toInt()
        if (insideFrame >= plain.size) return ByteArray(0)
        val take = minOf(count, plain.size - insideFrame)
        return plain.copyOfRange(insideFrame, insideFrame + take)
    }

    private suspend fun openPart(part: MediaPart): OpenPart {
        val index = parts.indexOf(part)
        open?.takeIf { it.index == index }?.let { return it }

        val remoteFileId = part.remoteFileId
        val info = telegramClient.resolveFile(remoteFileId)
        if (!info.hasLocalCopy) {
            telegramClient.requestFileRange(info.fileId, 0, 0)
        }
        val salt = if (encrypted) {
            val headerSize = streamCrypto.headerSize().toLong()
            val headerInfo = awaitAvailable(info.fileId, 0, headerSize)
            streamCrypto.saltOf(
                readDownloadedBytes(telegramClient, headerInfo, 0, headerSize)
            )
        } else {
            null
        }

        open?.let { previous ->
            runCatching { telegramClient.cancelFileDownload(previous.fileId) }
        }
        frameIndex = -1
        frame = null
        return OpenPart(part, index, info.fileId, info.sizeBytes, salt).also { open = it }
    }

    private suspend fun preloadNext(part: MediaPart, within: Long) {
        val nextIndex = parts.indexOf(part) + 1
        val next = parts.getOrNull(nextIndex) ?: return
        if (preloaded == nextIndex) return
        if (part.plainSize - within > PRELOAD_MARGIN) return

        val remoteFileId = next.remoteFileId
        runCatching {
            val info = telegramClient.resolveFile(remoteFileId)
            telegramClient.requestFileRange(info.fileId, 0, 0)
            preloaded = nextIndex
        }
    }

    private suspend fun awaitAvailable(
        fileId: Int,
        readPosition: Long,
        count: Long
    ): TelegramFileInfo {
        var info = telegramClient.getFileInfo(fileId)
        if (info.coversRange(readPosition, count)) return info
        requestIfNeeded(fileId, info, readPosition)
        withTimeout(BUFFER_TIMEOUT_MS.milliseconds) {
            while (true) {
                info = telegramClient.getFileInfo(fileId)
                if (info.coversRange(readPosition, count)) break
                // A sibling DataSource closing cancels the shared download;
                // re-request instead of stalling to the timeout.
                requestIfNeeded(fileId, info, readPosition)
                withTimeoutOrNull(RECHECK_INTERVAL_MS.milliseconds) {
                    telegramClient.fileUpdates(fileId)
                        .first { it.coversRange(readPosition, count) }
                }
            }
        }
        return telegramClient.getFileInfo(fileId)
    }

    private suspend fun requestIfNeeded(
        fileId: Int,
        info: TelegramFileInfo,
        readPosition: Long
    ) {
        val downloading = info.hasLocalCopy || info.isDownloadingActive
        if (!downloading ||
            readPosition < info.downloadOffset ||
            readPosition > info.downloadOffset + info.downloadedPrefixSize
        ) {
            telegramClient.requestFileRange(fileId, readPosition, 0)
        }
    }

    override fun close() {
        open?.let { active ->
            runCatching { runBlocking { telegramClient.cancelFileDownload(active.fileId) } }
        }
        open = null
        frame = null
        frameIndex = -1
        preloaded = -1
    }

    private companion object {
        const val BUFFER_TIMEOUT_MS = 30_000L
        const val RECHECK_INTERVAL_MS = 500L
        const val PRELOAD_MARGIN = 8L * 1024 * 1024
        const val MIN_BUFFER_BYTES = 128L * 1024
    }
}
