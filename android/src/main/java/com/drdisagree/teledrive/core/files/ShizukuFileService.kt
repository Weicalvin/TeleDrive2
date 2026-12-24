package com.drdisagree.teledrive.core.files

import android.content.Context
import java.io.File

/**
 * 以 Shizuku 的 shell 身分執行，與 MT管理器相同方式：shell 可直接列舉
 * /sdcard/Android/data，一般 App 即使有「所有檔案存取」也被系統擋下。
 * 差別只在備份需要檔案內容上傳，必須先移動到 App 讀得到的位置。
 */
class ShizukuFileService() : IShizukuFileService.Stub() {

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    /** 列舉失敗回 null（與空目錄分開），呼叫端才不會把讀不到顯示成空資料夾。 */
    override fun listSubfolders(path: String): Array<String>? =
        runCatching {
            File(path).listFiles()
                ?.filter { it.isDirectory }
                ?.map { it.name }
                ?.sortedBy { it.lowercase() }
                ?.toTypedArray()
        }.getOrNull()

    /**
     * 遞迴移動（剪下貼上）到 staging，不留來源副本，避免佔兩份空間。
     * 同檔案系統直接 rename；rename 失敗（跨檔案系統／FUSE 限制）才複製，
     * 複製完成並驗證大小相同後才刪來源。單檔失敗保留來源，不刪、不中斷整批。
     * staging 已有同名、同大小、同修改時間的檔案視為已移動，刪來源。
     * 移動後清掉來源的空子目錄，來源根目錄保留（原 App 會繼續寫入）。
     * 回傳：staging 路徑／空字串（來源真的不存在）／"ERROR:..."（具體失敗階段）。
     * 例外不可直接拋出：Binder 服務程序異常結束時呼叫端只收到 null，無法定位。
     * dest 必須是 shell 寫得進去、App 讀得到的位置：共享 Download 目錄。
     * App 私有 filesDir 與 Android/data/<本 App>/cache 都可能被 FUSE 擋下 shell 寫入。
     */
    override fun stageCopy(sourcePath: String, destPath: String): String =
        runCatching { stageMoveInternal(sourcePath, destPath) }
            .getOrElse { "ERROR:移動階段例外 ${it.javaClass.simpleName}: ${it.message}" }

    private fun stageMoveInternal(sourcePath: String, destPath: String): String {
        val source = File(sourcePath)
        if (!source.exists()) return ""
        if (!source.isDirectory) {
            return "ERROR:來源不是資料夾：$sourcePath"
        }
        if (source.listFiles() == null) {
            return "ERROR:shell 無法列出來源目錄 $sourcePath" +
                "（exists=${source.exists()} canRead=${source.canRead()}）"
        }
        val dest = File(destPath)
        if (!dest.isDirectory && !dest.mkdirs() && !dest.isDirectory) {
            return "ERROR:無法建立 staging 目錄 $destPath（shell 無寫入權限）"
        }
        var moved = 0
        var alreadyStaged = 0
        var failed = 0
        var firstFailure: String? = null
        // 先收集檔案清單再移動，避免 walk 過程中來源目錄變動影響列舉。
        val files = source.walkTopDown().filter { it.isFile }.toList()
        files.forEach { file ->
            val relative = file.relativeTo(source).path
            val target = File(dest, relative)
            val result = runCatching { moveFile(file, target) }
            when {
                result.isSuccess && result.getOrThrow() -> moved++
                result.isSuccess -> alreadyStaged++
                else -> {
                    failed++
                    if (firstFailure == null) {
                        val e = result.exceptionOrNull()
                        firstFailure =
                            "${file.name}: ${e?.javaClass?.simpleName}: ${e?.message}"
                    }
                }
            }
        }
        // 清掉來源已空的子目錄（深層先刪），根目錄保留。
        source.walkBottomUp().forEach { dir ->
            if (dir != source && dir.isDirectory &&
                dir.listFiles()?.isEmpty() == true
            ) {
                runCatching { dir.delete() }
            }
        }
        if (failed > 0 && moved == 0 && alreadyStaged == 0) {
            return "ERROR:移動 $failed 個檔案全部失敗，來源已保留，首例 $firstFailure"
        }
        if (dest.listFiles() == null) {
            return "ERROR:staging 目錄建立後 shell 無法列出：$destPath"
        }
        return dest.absolutePath
    }

    /**
     * 移動單一檔案。回傳 true=本次移動完成，false=staging 已有相同檔案、
     * 只刪來源。失敗拋例外，來源保留不刪。
     */
    private fun moveFile(source: File, target: File): Boolean {
        val sourceLength = source.length()
        val sourceModified = source.lastModified()
        if (target.isFile &&
            target.length() == sourceLength &&
            target.lastModified() == sourceModified
        ) {
            // staging 已有相同檔案，刪來源即完成移動。
            if (!source.delete() && source.exists()) {
                throw IllegalStateException("staging 已有相同檔案但來源刪除失敗")
            }
            return false
        }
        target.parentFile?.mkdirs()
        // 同檔案系統 rename 最快且不佔雙倍空間；目標已存在先刪再 rename。
        if (target.exists()) runCatching { target.delete() }
        if (source.renameTo(target)) {
            if (!target.isFile || target.length() != sourceLength) {
                throw IllegalStateException(
                    "rename 後驗證失敗（staging 大小 ${target.length()}，" +
                        "來源大小 $sourceLength）"
                )
            }
            runCatching { target.setLastModified(sourceModified) }
            return true
        }
        // rename 失敗（跨檔案系統／FUSE 限制）：複製、驗證大小後才刪來源。
        try {
            source.inputStream().use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 256 * 1024)
                }
            }
        } catch (e: Exception) {
            runCatching { target.delete() }
            throw e
        }
        if (!target.isFile || target.length() != sourceLength) {
            runCatching { target.delete() }
            throw IllegalStateException(
                "複製後驗證失敗（staging 大小 ${target.length()}，" +
                    "來源大小 $sourceLength），來源已保留"
            )
        }
        target.setLastModified(sourceModified)
        if (!source.delete() && source.exists()) {
            throw IllegalStateException("已複製到 staging 但來源刪除失敗")
        }
        return true
    }

}
