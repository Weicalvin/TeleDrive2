package com.drdisagree.teledrive.core.files

import android.content.Context
import java.io.File

/**
 * 以 Shizuku 的 shell 身分執行：shell 可讀取 /sdcard/Android/data，
 * 一般 App 即使有「所有檔案存取」也被系統擋下。
 */
class ShizukuFileService() : IShizukuFileService.Stub() {

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun listSubfolders(path: String): Array<String> =
        File(path).listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.sortedBy { it.lowercase() }
            ?.toTypedArray() ?: emptyArray()

    /**
     * 遞迴複製到 staging；大小與修改時間相同者跳過，避免每次掃描重複複製大檔案。
     * 回傳：staging 路徑／空字串（來源不存在）／"ERROR:..."（複製失敗原因）。
     * 例外不可直接拋出：Binder 服務程序異常結束時呼叫端只收到 null，無法定位。
     * 注意 dest 必須是 shell 寫得進去的位置（如 App 外部 cache），
     * App 私有 filesDir（/data/user/0/...）shell 無法寫入。
     */
    override fun stageCopy(sourcePath: String, destPath: String): String =
        runCatching { stageCopyInternal(sourcePath, destPath) }
            .getOrElse { "ERROR:${it.javaClass.simpleName}: ${it.message}" }

    private fun stageCopyInternal(sourcePath: String, destPath: String): String {
        val source = File(sourcePath)
        if (!source.isDirectory) return ""
        val dest = File(destPath)
        if (!dest.isDirectory && !dest.mkdirs() && !dest.isDirectory) {
            return "ERROR:無法建立 staging 目錄 $destPath（shell 無寫入權限）"
        }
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
                if (!unchanged) {
                    target.parentFile?.mkdirs()
                    file.inputStream().use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    target.setLastModified(file.lastModified())
                }
            }
        }
        return dest.absolutePath
    }

}
