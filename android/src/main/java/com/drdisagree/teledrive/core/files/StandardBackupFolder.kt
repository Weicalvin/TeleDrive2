package com.drdisagree.teledrive.core.files

import android.os.Environment
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.backup_folder_camera
import com.drdisagree.teledrive.resources.backup_folder_documents
import com.drdisagree.teledrive.resources.backup_folder_downloads
import com.drdisagree.teledrive.resources.backup_folder_movies
import com.drdisagree.teledrive.resources.backup_folder_pictures
import org.jetbrains.compose.resources.StringResource

/** Resolved at runtime because the external storage root differs per device. */
enum class StandardBackupFolder(
    val labelRes: StringResource,
    private val directory: String,
    private val overridePath: String? = null
) {
    CAMERA(Res.string.backup_folder_camera, Environment.DIRECTORY_DCIM),
    PICTURES(Res.string.backup_folder_pictures, Environment.DIRECTORY_PICTURES),
    // 影視改指向 Nekogram 的 Telegram Video 資料夾（小瑋指定），不再是公開 Movies。
    MOVIES(
        Res.string.backup_folder_movies,
        Environment.DIRECTORY_MOVIES,
        overridePath = "/storage/emulated/0/Android/data/tw.nekomimi.nekogram/files/Telegram/Telegram Video"
    ),
    DOWNLOADS(Res.string.backup_folder_downloads, Environment.DIRECTORY_DOWNLOADS),
    DOCUMENTS(Res.string.backup_folder_documents, Environment.DIRECTORY_DOCUMENTS);

    val path: String
        get() = overridePath
            ?: Environment.getExternalStoragePublicDirectory(directory).absolutePath

    companion object {
        const val NEKOGRAM_TELEGRAM_VIDEO_PATH = "/storage/emulated/0/Android/data/tw.nekomimi.nekogram/files/Telegram/Telegram Video"
        const val LEGACY_MOVIES_PATH = "/storage/emulated/0/Movies"

        fun pathsOf(vararg folders: StandardBackupFolder): Set<String> =
            folders.map { it.path }.toSet()

        fun isStandard(path: String): Boolean = entries.any { it.path == path }
    }
}
