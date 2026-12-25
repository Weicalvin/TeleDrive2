package com.drdisagree.teledrive.core.files

/**
 * Android 11+ 起，即使授予「所有檔案存取」（MANAGE_EXTERNAL_STORAGE），
 * 系統仍禁止讀取其他 App 的 Android/data 目錄，SAF 也不能選取。
 * 平臺實作（Android + Shizuku）可把這類受限資料夾複製到 App 自己的
 * staging 目錄，回傳可直接掃描的路徑。
 *
 * 受限路徑在本機 File.exists()/isDirectory() 會被系統擋回 false，
 * 不能據此判定「不存在」；必須先經 staging，並把 Shizuku 未啟動／
 * 未授權與真的不存在分開回報。
 */
interface RestrictedFolderStager {

    suspend fun stageIfRestricted(path: String): StageResult

    sealed interface StageResult {
        /** 非受限路徑，呼叫端照本機檔案系統處理。 */
        data object NotRestricted : StageResult

        /** 已複製到 staging，回傳可直接掃描的路徑。 */
        data class Staged(val path: String) : StageResult

        /** Shizuku 未啟動／未授權／連線失敗；message 為可直接顯示的繁體原因。 */
        data class Unavailable(val message: String) : StageResult

        /** Shizuku shell 確認來源資料夾真的不存在。 */
        data object SourceMissing : StageResult
    }
}

object NoOpRestrictedFolderStager : RestrictedFolderStager {

    override suspend fun stageIfRestricted(path: String): RestrictedFolderStager.StageResult =
        RestrictedFolderStager.StageResult.NotRestricted
}

/** Android/data、Android/obb 底下的路徑（標準或自訂資料夾皆適用）。 */
fun isRestrictedBackupPath(path: String): Boolean {
    val normalized = path.replace('\\', '/')
    return normalized.contains("/Android/data/") ||
        normalized.endsWith("/Android/data") ||
        normalized.contains("/Android/obb/") ||
        normalized.endsWith("/Android/obb")
}
