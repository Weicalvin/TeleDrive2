package com.drdisagree.teledrive.core.asr

import android.content.Context
import android.os.StatFs
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Private-storage manager for the ~950 MB FunASR Nano bundle.
 *
 * Ported from FluxPlayer 2 (`com.fluxplayer.two.model.FluxModelManagerModule`,
 * MIT). All paths live under the app's private storage; nothing escapes it.
 * Download supports HTTP Range resume when a partial `.part` file exists.
 */
class AsrModelManager(private val context: Context) {

    companion object {
        const val MODEL_DIR_NAME = "funasr-nano"
        const val MODEL_ARCHIVE_NAME = "sherpa-onnx-funasr-nano-int8-2025-12-30.tar.bz2"
        const val MODEL_ARCHIVE_ROOT = "sherpa-onnx-funasr-nano-int8-2025-12-30"
        const val MODEL_DOWNLOAD_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                MODEL_ARCHIVE_NAME
        const val MODEL_MIRROR_URL =
            "https://modelscope.cn/models/csukuangfj/asr-models/resolve/master/" +
                MODEL_ARCHIVE_NAME

        /** Download + extraction working space headroom (README: ~2.5 GB). */
        const val REQUIRED_FREE_SPACE_BYTES = 2_500_000_000L
    }

    private val cancelFlag = AtomicBoolean(false)

    fun modelDir(): File = File(context.filesDir, "models/$MODEL_DIR_NAME")
    fun stagingDir(): File = File(context.cacheDir, "models/staging")
    fun archiveFile(): File = File(context.cacheDir, "models/$MODEL_ARCHIVE_NAME")

    fun freeSpaceBytes(): Long = try {
        StatFs(context.filesDir.absolutePath).availableBytes
    } catch (_: Throwable) {
        Long.MAX_VALUE
    }

    fun validate(dir: File = modelDir()): AsrModelValidation {
        val missing = mutableListOf<String>()
        val zeroByte = mutableListOf<String>()
        var total = 0L
        for (relative in AsrEngine.REQUIRED_FILES) {
            val file = File(dir, relative)
            if (!file.isFile) {
                missing += relative
                continue
            }
            if (file.length() == 0L) zeroByte += relative
            total += file.length()
        }
        return AsrModelValidation(
            ok = missing.isEmpty() && zeroByte.isEmpty(),
            missingFiles = missing,
            zeroByteFiles = zeroByte,
            totalBytes = total,
        )
    }

    fun cancelDownload() {
        cancelFlag.set(true)
    }

    /** Download with resume. Emits progress through [onProgress]. */
    suspend fun download(
        url: String,
        dest: File = archiveFile(),
        onProgress: (AsrModelProgress) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        cancelFlag.set(false)
        dest.parentFile?.mkdirs()
        val part = File("${dest.absolutePath}.part")
        var downloaded = if (part.exists()) part.length() else 0L

        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            if (downloaded > 0) setRequestProperty("Range", "bytes=$downloaded-")
        }
        try {
            val responseCode = connection.responseCode
            if (downloaded > 0 && responseCode == 206) {
                // Resume accepted.
            } else if (responseCode in 200..299) {
                if (downloaded > 0) {
                    // Server ignored Range — start over.
                    part.delete()
                    downloaded = 0L
                }
            } else {
                throw IOException("下載失敗（HTTP $responseCode）")
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0 }
                ?.let { if (downloaded > 0) it + downloaded else it }
                ?: -1L

            connection.inputStream.use { input ->
                FileOutputStream(part, downloaded > 0).use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var lastEmit = System.currentTimeMillis()
                    val startedAt = System.currentTimeMillis()
                    val startedFrom = downloaded
                    while (true) {
                        if (cancelFlag.get()) throw IOException("DOWNLOAD_CANCELLED")
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 250) {
                            lastEmit = now
                            val elapsed = (now - startedAt).coerceAtLeast(1)
                            val speed = ((downloaded - startedFrom) * 1000L) / elapsed
                            onProgress(
                                AsrModelProgress(
                                    bytesReceived = downloaded,
                                    totalBytes = totalBytes,
                                    percent = if (totalBytes > 0) {
                                        (downloaded * 100 / totalBytes).toInt().coerceIn(0, 100)
                                    } else 0,
                                    bytesPerSecond = speed,
                                )
                            )
                        }
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            dest
        } finally {
            connection.disconnect()
        }
    }

    /** Extract .tar.bz2 into [destDir]; refuses absolute paths and `..` entries. */
    suspend fun extractTarBz2(
        archivePath: File,
        destDir: File,
        onProgress: (Int) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val totalBytes = archivePath.length().coerceAtLeast(1)
        var lastPercent = -1
        destDir.mkdirs()

        CountingInputStream(FileInputStream(archivePath)).use { fileInput ->
            BufferedInputStream(fileInput, 1 shl 16).use { buffered ->
                BZip2CompressorInputStream(buffered).use { bzIn ->
                    TarArchiveInputStream(bzIn).use { tarIn ->
                        var entry = tarIn.nextEntry
                        while (entry != null) {
                            val outFile = File(destDir, entry.name)
                            val canonicalDest = destDir.canonicalPath + File.separator
                            if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                                throw IOException("壓縮檔包含不安全的路徑：${entry.name}")
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { out -> tarIn.copyTo(out) }
                            }
                            val percent =
                                (fileInput.bytesRead * 100 / totalBytes).toInt().coerceIn(0, 99)
                            if (percent != lastPercent && percent % 2 == 0) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                            entry = tarIn.nextEntry
                        }
                    }
                }
            }
        }
        onProgress(100)
        File(destDir, MODEL_ARCHIVE_ROOT)
    }

    fun deleteRecursively(file: File) {
        if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
        if (file.exists()) file.delete()
    }

    /** Atomic-ish move: rename when possible, recursive copy otherwise. */
    fun moveDirectory(from: File, to: File) {
        if (to.exists()) deleteRecursively(to)
        to.parentFile?.mkdirs()
        if (from.renameTo(to)) return
        if (!from.isDirectory) throw IOException("不是目錄：${from.absolutePath}")
        to.mkdirs()
        from.listFiles()?.forEach { child ->
            moveDirectory(child, File(to, child.name))
        }
        deleteRecursively(from)
    }

    suspend fun sha256Of(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Counts bytes pulled from the underlying file stream (best-effort progress). */
    private class CountingInputStream(
        private val delegate: FileInputStream,
    ) : InputStream() {
        var bytesRead: Long = 0
            private set

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0) bytesRead += 1
            return b
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val n = delegate.read(buffer, offset, length)
            if (n > 0) bytesRead += n
            return n
        }

        override fun close() = delegate.close()
    }
}
