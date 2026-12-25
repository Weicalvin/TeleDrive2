package com.drdisagree.teledrive.core.files

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.drdisagree.teledrive.core.common.SafeLog
import java.io.File
import java.io.OutputStream

/**
 * 下載目的地：優先寫入使用者設定的備份資料夾（預設 Nekogram 的
 * Telegram Video），不可用時 fallback 到 Downloads/TeleDrive
 * （Android 10+ 經 MediaStore，舊版直接寫入）。
 */
class MediaStoreDownloadWriter(
    private val context: Context
) : DownloadWriter {

    private val backupFolder = BackupFolderStore(context)

    /** 備份資料夾可用時回傳目標目錄（含 folderPath 子目錄），否則 null。 */
    private fun backupDirectory(folderPath: String?): File? {
        val root = backupFolder.usableDirectory() ?: run {
            SafeLog.w(TAG, "備份資料夾不可用，改存 Downloads/TeleDrive：${backupFolder.path}")
            return null
        }
        val dir = folderPath?.takeIf { it.isNotBlank() }?.let { File(root, it) } ?: root
        if (!dir.exists() && !dir.mkdirs()) return null
        return dir.takeIf { it.isDirectory && it.canWrite() }
    }

    override fun write(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? {
        backupDirectory(folderPath)?.let { dir ->
            writeToDirectory(dir, fileName, body)?.let { return it }
            SafeLog.w(TAG, "備份資料夾寫入失敗，改存 Downloads/TeleDrive")
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeThroughMediaStore(fileName, mimeType, folderPath, body)
        } else {
            writeDirectly(fileName, folderPath, body)
        }
    }

    override fun openPartial(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        token: String?
    ): PartialDownload? = runCatching {
        backupDirectory(folderPath)?.let { dir ->
            FilePartialDownload.open(dir, fileName, token)?.let { return@runCatching it }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStorePartialDownload.open(
                context.contentResolver,
                fileName,
                mimeType,
                relativePath(folderPath),
                token
            )
        } else {
            FilePartialDownload.open(directoryFor(folderPath), fileName, token)
        }
    }.onFailure { SafeLog.w(TAG, "Could not open a partial download", it) }.getOrNull()

    override fun freeBytes(folderPath: String?): Long? = runCatching {
        val path = backupDirectory(folderPath)?.path
            ?: Environment.getExternalStorageDirectory().path
        StatFs(path).availableBytes
    }.getOrNull()

    override fun findCopy(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = runCatching {
        backupDirectory(folderPath)?.let { dir ->
            FileCopyFinder.find(dir, fileName, sizeBytes, contentHash)
                ?.let { return@runCatching it }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            findThroughMediaStore(fileName, folderPath, sizeBytes, contentHash)
        } else {
            FileCopyFinder.find(directoryFor(folderPath), fileName, sizeBytes, contentHash)
        }
    }.onFailure { SafeLog.w(TAG, "Could not look for an existing copy", it) }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun findThroughMediaStore(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = relativePath(folderPath)
        val names = setOf(fileName, FileNameUtils.sanitize(fileName))
        val resolver = context.contentResolver
        val candidates = resolver.query(
            collection,
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATA
            ),
            "${MediaStore.MediaColumns.RELATIVE_PATH} IN (?, ?) AND ${MediaStore.MediaColumns.SIZE} = ?",
            arrayOf(path, "$path/", sizeBytes.toString()),
            null
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    if (names.none { FileNameUtils.isCopyOf(name, it) }) continue
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
                    add(Triple(name, uri, cursor.getString(2) ?: uri.toString()))
                }
            }
        }.orEmpty()
        return candidates
            .sortedBy { it.first.length }
            .firstOrNull { (_, uri, _) ->
                resolver.openInputStream(uri)?.let(Hashing::sha256) == contentHash
            }
            ?.third
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeThroughMediaStore(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath(folderPath))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return null

        val written = runCatching {
            resolver.openOutputStream(uri)?.use(body) ?: error("No output stream")
        }.isSuccess

        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }

        runCatching {
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            )
        }

        return resolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DATA),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.toString()
    }

    private fun writeDirectly(
        fileName: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? {
        val directory = directoryFor(folderPath)
        if (!directory.exists() && !directory.mkdirs()) return null
        return writeToDirectory(directory, fileName, body)
    }

    private fun writeToDirectory(
        directory: File,
        fileName: String,
        body: (OutputStream) -> Unit
    ): String? {
        val existingNames = directory.list()?.toSet().orEmpty()
        val target = File(directory, FileNameUtils.uniqueName(fileName) { it in existingNames })
        return runCatching {
            target.outputStream().buffered().use(body)
            target.absolutePath
        }.getOrElse {
            SafeLog.w(TAG, "Download write failed", it)
            target.delete()
            null
        }
    }

    private fun directoryFor(folderPath: String?): File {
        val root = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            FOLDER_NAME
        )
        return folderPath?.takeIf { it.isNotBlank() }?.let { File(root, it) } ?: root
    }

    private fun relativePath(folderPath: String?): String {
        val suffix = folderPath?.trim('/')?.takeIf { it.isNotBlank() } ?: return RELATIVE_PATH
        return "$RELATIVE_PATH/$suffix"
    }

    private companion object {
        const val TAG = "DownloadWriter"
        const val FOLDER_NAME = "TeleDrive"
        val RELATIVE_PATH = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER_NAME"
    }
}
