package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramFileInfo
import java.io.File
import java.io.RandomAccessFile

/**
 * Reads a range that [TelegramFileInfo] already reports as downloaded.
 *
 * The bytes are taken straight from TDLib's local (possibly partial) file
 * when it is on disk: `readFilePart` rejects ranges beyond the contiguous
 * downloaded prefix from byte 0, which breaks exactly the far reads a
 * player makes first (MP4 `moov` at EOF, MKV Cues), while the range
 * download has already written those bytes into the local file.
 * `readFilePart` stays as the fallback for when there is no local file.
 */
internal suspend fun readDownloadedBytes(
    telegramClient: TelegramClient,
    info: TelegramFileInfo,
    position: Long,
    count: Long
): ByteArray {
    readLocalBytes(info.localPath, position, count)?.let { return it }
    return telegramClient.readFilePart(info.fileId, position, count)
}

internal fun readLocalBytes(path: String?, position: Long, count: Long): ByteArray? {
    if (path.isNullOrEmpty() || count <= 0) return null
    val file = File(path)
    if (!file.isFile || file.length() <= position) return null
    // Serve a short read when the local file currently ends inside the
    // requested range instead of failing the whole read: callers only ask
    // for ranges TDLib reports as downloaded, and a short read lets the
    // player keep buffering while the download catches up.
    val available = minOf(count, file.length() - position)
    return runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val bytes = ByteArray(available.toInt())
            raf.seek(position)
            raf.readFully(bytes)
            bytes
        }
    }.getOrNull()
}

/** Bytes already downloaded contiguously starting at [position] (0 if none). */
internal fun TelegramFileInfo.coveredBytes(position: Long, totalSize: Long): Long {
    if (isDownloadingCompleted) {
        return if (hasLocalCopy) (totalSize - position).coerceAtLeast(0) else 0
    }
    if (position < downloadOffset) return 0
    return (downloadOffset + downloadedPrefixSize - position).coerceAtLeast(0)
}

/** True when [position, position+count) is inside the downloaded range. */
internal fun TelegramFileInfo.coversRange(position: Long, count: Long): Boolean {
    if (isDownloadingCompleted) return hasLocalCopy
    val end = downloadOffset + downloadedPrefixSize
    return position >= downloadOffset && position + count <= end
}
