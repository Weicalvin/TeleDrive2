package com.drdisagree.teledrive.core.files

import android.content.Context
import java.io.File

/**
 * 以 Shizuku 的 shell 身分執行：shell 可讀取 /sdcard/Android/data，
 * 一般 App 即使有「所有檔案存取」也被系統擋下。
 */
class ShizukuFileService : IShizukuFileService.Stub() {

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun listSubfolders(path: String): List<String> =
        File(path).listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.sortedBy { it.lowercase() }
            ?: emptyList()

    /** 遞迴複製到 staging；大小與修改時間相同者跳過，避免每次掃描重複複製大檔案。 */
    override fun stageCopy(sourcePath: String, destPath: String): String {
        val source = File(sourcePath)
        if (!source.isDirectory) return ""
        val dest = File(destPath)
        dest.mkdirs()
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

    override fun destroy() {
        System.exit(0)
    }
}
