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

    suspend fun stageCopy(
        sourcePath: String,
        destPath: String
    ): RestrictedFolderStager.StageResult {
        // AIDL 回傳是平臺型別，服務程式異常時 Binder 可能回 null；
        // 明確用 String? 承接，避免非空型別的 get-value 檢查閃退。
        return when (val result = withServiceResult<String?> {
            it.stageCopy(sourcePath, destPath)
        }) {
            is ServiceResult.Success -> {
                val stagedPath = result.value
                when {
                    stagedPath == null -> RestrictedFolderStager.StageResult.Unavailable(
                        "Shizuku 服務程式在移動階段結束、未回傳結果：" +
                            "請確認 Shizuku 正在執行並已授權本 App 後再掃描"
                    )
                    stagedPath.startsWith("ERROR:") ->
                        RestrictedFolderStager.StageResult.Unavailable(
                            "Shizuku 移動階段失敗：" +
                                stagedPath.removePrefix("ERROR:")
                        )
                    // shell 回空字串代表來源不是資料夾（真的不存在），
                    // 與 Shizuku 未啟動／未授權分開。
                    stagedPath.isEmpty() ->
                        RestrictedFolderStager.StageResult.SourceMissing
                    else -> RestrictedFolderStager.StageResult.Staged(stagedPath)
                }
            }
            is ServiceResult.Unavailable ->
                RestrictedFolderStager.StageResult.Unavailable(result.message)
        }
    }

    private sealed interface ServiceResult<out T> {
        data class Success<T>(val value: T) : ServiceResult<T>
        data class Unavailable(val message: String) : ServiceResult<Nothing>
    }

    private suspend fun <T> withService(block: (IShizukuFileService) -> T): T? =
        (withServiceResult(block) as? ServiceResult.Success)?.value

    private suspend fun <T> withServiceResult(
        block: (IShizukuFileService) -> T
    ): ServiceResult<T> {
        when (ensurePermission()) {
            PermissionState.NotRunning -> return ServiceResult.Unavailable(
                "Shizuku 未啟動：Android/data 資料夾需先啟動 Shizuku，" +
                    "並授權本 App 後再按「立即掃描備份」"
            )
            PermissionState.Denied -> return ServiceResult.Unavailable(
                "Shizuku 未授權本 App：請在 Shizuku 授權彈窗允許後，" +
                    "再按「立即掃描備份」"
            )
            PermissionState.Granted -> Unit
        }
        val bound = bind() ?: return ServiceResult.Unavailable(
            "Shizuku 服務連線失敗（bind 階段）：請確認 Shizuku 正在執行後再掃描"
        )
        return try {
            runCatching { ServiceResult.Success(block(bound.service)) }
                .getOrElse {
                    ServiceResult.Unavailable(
                        "Shizuku 讀取失敗：${it.message ?: it.javaClass.simpleName}"
                    )
                }
        } finally {
            runCatching {
                Shizuku.unbindUserService(bound.args, bound.connection, false)
            }
        }
    }

    private enum class PermissionState { Granted, NotRunning, Denied }

    private suspend fun ensurePermission(): PermissionState {
        val running = runCatching {
            !Shizuku.isPreV11() && Shizuku.pingBinder()
        }.getOrDefault(false)
        if (!running) return PermissionState.NotRunning
        if (runCatching { Shizuku.checkSelfPermission() }
                .getOrDefault(PackageManager.PERMISSION_DENIED) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return PermissionState.Granted
        }
        if (runCatching { Shizuku.shouldShowRequestPermissionRationale() }
                .getOrDefault(false)
        ) {
            return PermissionState.Denied
        }
        val granted = withTimeoutOrNull(PERMISSION_TIMEOUT_MS) {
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
        return if (granted) PermissionState.Granted else PermissionState.Denied
    }

    private class BoundService(
        val service: IShizukuFileService,
        val args: Shizuku.UserServiceArgs,
        val connection: ServiceConnection
    )

    private suspend fun bind(): BoundService? =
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
                    // 版本提升讓 Shizuku 重建服務程式，避免沿用舊版程式碼。
                    .version(4)
                lateinit var connection: ServiceConnection
                connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (continuation.isActive) {
                            continuation.resume(
                                binder?.let {
                                    BoundService(
                                        IShizukuFileService.Stub.asInterface(it),
                                        args,
                                        connection
                                    )
                                }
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

    override suspend fun stageIfRestricted(
        path: String
    ): RestrictedFolderStager.StageResult {
        if (!ShizukuRestrictedFolderAccess.isRestrictedPath(path)) {
            return RestrictedFolderStager.StageResult.NotRestricted
        }
        return runCatching {
            // staging 必須放在 shell 寫得進去、App 讀得到的位置：
            // 共享 Download/TeleDrive-staging（MT管理器剪下貼上到共享
            // 資料夾的相同方式）。私有 filesDir 與 Android/data/<本 App>/cache
            // 都可能被 FUSE／scoped storage 擋下 shell 寫入。
            // 用移動不用複製：來源不留副本，staging 已有相同檔案只刪來源。
            val root = storagePaths.externalStorageRoot
                ?: storagePaths.externalCacheDir
                ?: storagePaths.filesDir
            val dest = java.io.File(
                root,
                "Download/TeleDrive-staging/${path.hashCode().toUInt().toString(16)}"
            )
            when (val result =
                ShizukuRestrictedFolderAccess.stageCopy(path, dest.absolutePath)) {
                is RestrictedFolderStager.StageResult.Staged -> {
                    // shell 說移動成功，還要確認 App 本身讀得到，
                    // 否則掃描端只會看到「無法讀取」而不知原因。
                    if (java.io.File(result.path).listFiles() == null) {
                        RestrictedFolderStager.StageResult.Unavailable(
                            "Shizuku 已移動到 ${result.path}，" +
                                "但本 App 無法讀取該目錄，請確認「所有檔案存取」已授權"
                        )
                    } else {
                        result
                    }
                }
                else -> result
            }
        }.getOrElse {
            RestrictedFolderStager.StageResult.Unavailable(
                "Shizuku 備份讀取失敗：${it.message ?: it.javaClass.simpleName}"
            )
        }
    }
}
