package com.drdisagree.teledrive.core.files

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.drdisagree.teledrive.BuildConfig
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/**
 * 透過 Shizuku UserService（shell 身分）讀取 Android/data 等受限目錄。
 * Shizuku 未啟動或未授權時回傳 null，呼叫端顯示正確提示，不再誤導去授權所有檔案存取。
 */
object ShizukuRestrictedFolderAccess {

    private const val REQUEST_CODE = 7311
    private const val BIND_TIMEOUT_MS = 15_000L
    private const val PERMISSION_TIMEOUT_MS = 60_000L

    fun isRestrictedPath(path: String): Boolean {
        val normalized = path.replace('\\', '/')
        return normalized.contains("/Android/data/") ||
            normalized.endsWith("/Android/data") ||
            normalized.contains("/Android/obb/") ||
            normalized.endsWith("/Android/obb")
    }

    suspend fun listSubfolders(path: String): List<String>? =
        withService { it.listSubfolders(path)?.toList() }

    suspend fun stageCopy(sourcePath: String, destPath: String): String? =
        withService { it.stageCopy(sourcePath, destPath) }?.takeIf { it.isNotEmpty() }

    private suspend fun <T> withService(block: (IShizukuFileService) -> T): T? {
        if (!ensurePermission()) return null
        val service = bind() ?: return null
        return runCatching { block(service) }.getOrNull()
    }

    private suspend fun ensurePermission(): Boolean {
        val running = runCatching {
            !Shizuku.isPreV11() && Shizuku.pingBinder()
        }.getOrDefault(false)
        if (!running) return false
        if (runCatching { Shizuku.checkSelfPermission() }
                .getOrDefault(PackageManager.PERMISSION_DENIED) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return true
        }
        if (runCatching { Shizuku.shouldShowRequestPermissionRationale() }
                .getOrDefault(false)
        ) {
            return false
        }
        return withTimeoutOrNull(PERMISSION_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : Shizuku.OnRequestPermissionResultListener {
                    override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                        if (requestCode != REQUEST_CODE) return
                        Shizuku.removeRequestPermissionResultListener(this)
                        if (continuation.isActive) {
                            continuation.resume(
                                grantResult == PackageManager.PERMISSION_GRANTED
                            )
                        }
                    }
                }
                Shizuku.addRequestPermissionResultListener(listener)
                continuation.invokeOnCancellation {
                    Shizuku.removeRequestPermissionResultListener(listener)
                }
                runCatching { Shizuku.requestPermission(REQUEST_CODE) }
                    .onFailure {
                        Shizuku.removeRequestPermissionResultListener(listener)
                        if (continuation.isActive) continuation.resume(false)
                    }
            }
        } ?: false
    }

    private suspend fun bind(): IShizukuFileService? =
        withTimeoutOrNull(BIND_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val args = Shizuku.UserServiceArgs(
                    ComponentName(
                        BuildConfig.APPLICATION_ID,
                        ShizukuFileService::class.java.name
                    )
                )
                    .daemon(false)
                    .processNameSuffix("shizuku-files")
                    .debuggable(BuildConfig.DEBUG)
                    .version(1)
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (continuation.isActive) {
                            continuation.resume(
                                binder?.let { IShizukuFileService.Stub.asInterface(it) }
                            )
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                }
                runCatching { Shizuku.bindUserService(args, connection) }
                    .onFailure {
                        if (continuation.isActive) continuation.resume(null)
                    }
            }
        }
}

class AndroidRestrictedFolderStager(
    private val storagePaths: AppStoragePaths
) : RestrictedFolderStager {

    override suspend fun stageIfRestricted(path: String): String? {
        if (!ShizukuRestrictedFolderAccess.isRestrictedPath(path)) return null
        val dest = java.io.File(
            storagePaths.filesDir,
            "restricted-staging/${path.hashCode().toUInt().toString(16)}"
        )
        return ShizukuRestrictedFolderAccess.stageCopy(path, dest.absolutePath)
    }
}
