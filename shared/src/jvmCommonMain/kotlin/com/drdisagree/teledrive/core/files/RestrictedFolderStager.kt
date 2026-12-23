package com.drdisagree.teledrive.core.files

/**
 * Android 11+ 起，即使授予「所有檔案存取」（MANAGE_EXTERNAL_STORAGE），
 * 系統仍禁止讀取其他 App 的 Android/data 目錄，SAF 也不能選取。
 * 平台實作（Android + Shizuku）可把這類受限資料夾複製到 App 自己的
 * staging 目錄，回傳可直接掃描的路徑；無法處理時回傳 null。
 */
interface RestrictedFolderStager {

    suspend fun stageIfRestricted(path: String): String?
}

object NoOpRestrictedFolderStager : RestrictedFolderStager {

    override suspend fun stageIfRestricted(path: String): String? = null
}
