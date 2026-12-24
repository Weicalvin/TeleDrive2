package com.drdisagree.teledrive.core.files

import android.content.Context
import java.io.File

/**
 * 以 Shizuku 的 shell 身分執行，與 MT管理器相同方式：shell 可直接列舉
 * /sdcard/Android/data，一般 App 即使有「所有檔案存取」也被系統擋下。
 * 差別只在備份需要檔案內容上傳，必須先複製到 App 讀得到的位置。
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
     * 遞迴複製到 staging；大小與修改時間相同者跳過（增量保留），
     * 避免每次掃描重複複製大檔案。
     * 回傳：staging 路徑／空字串（來源真的不存在）／"ERROR:..."（具體失敗階段）。
     * 例外不可直接拋出：Binder 服務程序異常結束時呼叫端只收到 null，無法定位。
     * dest 必須是 shell 寫得進去、App 讀得到的位置：共享 Download 目錄。
     * App 私有 filesDir 與 Android/data/<本 App>/cache 都可能被 FUSE 擋下 shell 寫入。
     */
    override fun stageCopy(sourcePath: String, destPath: String): String =
        runCatching { stageCopyInternal(sourcePath, destPath) }
            .getOrElse { "ERROR:複製階段例外 ${it.javaClass.simpleName}: ${it.message}" }

    private fun stageCopyInternal(sourcePath: String, destPath: String): String {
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
        var copied = 0
        var skipped = 0
        var failed = 0
        var firstFailure: String? = null
        source.walkTopDown().forEach { file ->
            val relative = file.relativeTo(source).path
            if (relative.isEmpty()) return@forEach
            val target = File(dest, relative)
            if (file.isDirectory) {
                target.mkdirs()
            } else if (file.isFile) {
                val unchanged = target.isFile &&
                    target.length() == file.length() &&
                    target.lastModified() == file.lastModified()
                if (unchanged) {
                    skipped++
                } else {
                    val result = runCatching {
                        target.parentFile?.mkdirs()
                        file.inputStream().use { input ->
                            target.outputStream().use { output ->
                                input.copyTo(output, bufferSize = 256 * 1024)
                            }
                        }
                        target.setLastModified(file.lastModified())
                    }
                    if (result.isSuccess) {
                        copied++
                    } else {
                        failed++
                        if (firstFailure == null) {
                            val e = result.exceptionOrNull()
                            firstFailure = "${file.name}: ${e?.javaClass?.simpleName}: ${e?.message}"
                        }
                        runCatching { target.delete() }
                    }
                }
            }
        }
        if (failed > 0 && copied == 0 && skipped == 0) {
            return "ERROR:複製 $failed 個檔案全部失敗，首例 $firstFailure"
        }
        if (dest.listFiles() == null) {
            return "ERROR:staging 目錄建立後 shell 無法列出：$destPath"
        }
        return dest.absolutePath
    }

}
