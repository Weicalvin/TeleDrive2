package com.drdisagree.teledrive.core.files

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * 使用者自訂的備份資料夾：下載的影片存到這裡，預設是 Nekogram 的
 * Telegram Video 資料夾。路徑存 SharedPreferences，跨重啟保留。
 *
 * 注意：Android 11+ 寫入其他 App 的 Android/data 目錄需要「所有檔案存取」
 * (MANAGE_EXTERNAL_STORAGE) 權限；未授權或路徑不可用時呼叫端 fallback
 * 到原本的 Downloads/TeleDrive，不會讓下載失敗。
 */
class BackupFolderStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var path: String
        get() = prefs.getString(KEY_PATH, DEFAULT_PATH)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_PATH
        set(value) {
            prefs.edit().putString(KEY_PATH, value.trim()).apply()
        }

    fun resetToDefault() {
        prefs.edit().remove(KEY_PATH).apply()
    }

    /** 資料夾存在（不存在時嘗試建立）且可寫時回傳，否則 null。 */
    fun usableDirectory(): File? {
        val dir = File(path)
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            if (dir.isDirectory && dir.canWrite()) dir else null
        }.getOrNull()
    }

    /** 給設定頁顯示的繁體狀態說明。 */
    fun statusMessage(): String {
        val dir = File(path)
        return when {
            usableDirectory() != null -> "狀態：可寫入，下載的影片會存到這個資料夾。"
            !dir.exists() ->
                "狀態：資料夾不存在且無法建立（可能未授權所有檔案存取），" +
                    "下載會改存 Downloads/TeleDrive。"
            else ->
                "狀態：資料夾存在但不可寫入（可能未授權所有檔案存取），" +
                    "下載會改存 Downloads/TeleDrive。"
        }
    }

    companion object {
        const val DEFAULT_PATH =
            "/storage/emulated/0/Android/data/tw.nekomimi.nekogram/files/Telegram/Telegram Video"
        private const val PREFS_NAME = "backup_folder"
        private const val KEY_PATH = "path"

        /** Android 11+ 是否已取得所有檔案存取權限；舊版視為已取得。 */
        fun hasAllFilesAccess(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
                Environment.isExternalStorageManager()
    }
}
