package com.drdisagree.teledrive.presentation.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.files.BackupFolderStore
import com.drdisagree.teledrive.core.translate.LiveTranslateSettingsStore
import com.drdisagree.teledrive.core.translate.SubtitleCacheStore
import com.drdisagree.teledrive.presentation.preview.DecoderMode
import com.drdisagree.teledrive.presentation.preview.DecoderModeStore
import com.drdisagree.teledrive.presentation.preview.LiveTranslateSettingsDialog

/**
 * Settings → MIMI 即時翻譯. The full provider / API key / model / language /
 * subtitle-style form is the same dialog the player opens, so both entries
 * edit one store. No verticalScroll here: the settings section screen
 * already scrolls (nested scroll crashes with infinite height).
 * 備份資料夾設定也放在這一頁（下載影片的存放位置）。
 */
@Composable
fun MimiSettingsScreen() {
    val context = LocalContext.current
    val store = remember { LiveTranslateSettingsStore(context) }
    val settings by store.settings.collectAsStateWithLifecycle()
    val subtitleCache = remember { SubtitleCacheStore(context) }
    var showDialog by remember { mutableStateOf(false) }
    var cacheStats by remember { mutableStateOf(subtitleCache.stats()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "MIMI 即時翻譯字幕：播放時把語音切段送到你選的雲端服務" +
                    "（Gemini 優先、OpenAI 次之）辨識並翻譯成繁體中文，譯文會快取，" +
                    "再次播放直接調取、不重複收費，並可匯出 SRT/VTT。" +
                    "需要你自己的 API Key，只存在這臺裝置。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "目前狀態：" + if (settings.enabled) "已開啟" else "未開啟" +
                    " · 模式 ${settings.mode.displayName}" +
                    " · 供應商 ${settings.provider.displayName}" +
                    " · 目標語言 ${settings.targetLanguage}" +
                    " · API Key " + if (settings.effectiveApiKey().isBlank()) "未設定" else "已設定",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = "字幕快取：共 ${cacheStats.first} 支影片、${cacheStats.second / 1024} KB。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = { showDialog = true }) {
            Text("開啟 MIMI 設定（供應商／API Key／模型／字幕樣式）")
        }
        OutlinedButton(
            onClick = {
                store.update { it.copy(enabled = !it.enabled) }
            }
        ) {
            Text(if (settings.enabled) "關閉即時翻譯" else "開啟即時翻譯")
        }
        // Decoder selection shared with the player controls / remote mapping.
        val decoderModeStore = remember { DecoderModeStore(context) }
        var decoderMode by remember { mutableStateOf(decoderModeStore.mode) }
        Text(
            text = "播放解碼方式：${decoderMode.label}。自動為硬解優先、失敗軟解；" +
                    "僅軟體解碼用 NextLib FFmpeg/dav1d。切換後下次播放或播放器內切換即生效。",
            style = MaterialTheme.typography.bodyLarge
        )
        DecoderMode.entries.forEach { mode ->
            OutlinedButton(
                onClick = {
                    decoderMode = mode
                    decoderModeStore.mode = mode
                }
            ) {
                Text((if (mode == decoderMode) "● " else "○ ") + mode.label)
            }
        }
        if (cacheStats.first > 0) {
            OutlinedButton(
                onClick = {
                    subtitleCache.clearAll()
                    cacheStats = subtitleCache.stats()
                }
            ) {
                Text("清除全部字幕快取")
            }
        }

        // 備份資料夾：下載的影片存到這裡，預設 Nekogram Telegram Video。
        val backupFolderStore = remember { BackupFolderStore(context) }
        var backupPath by remember { mutableStateOf(backupFolderStore.path) }
        var backupStatus by remember { mutableStateOf(backupFolderStore.statusMessage()) }
        val treePicker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { uri ->
            val picked = uri?.let { treeUriToPath(it) }
            if (picked != null) {
                backupPath = picked
                backupFolderStore.path = picked
                backupStatus = backupFolderStore.statusMessage()
            } else if (uri != null) {
                backupStatus = "狀態：無法把所選資料夾轉成路徑，請直接輸入路徑。"
            }
        }
        Text(
            text = "備份資料夾：下載的影片會存到這個資料夾。" +
                    "預設為 Nekogram 的 Telegram Video 資料夾。" +
                    "寫入其他 App 的資料夾需要「所有檔案存取」權限；" +
                    "路徑不存在或無權限時，下載會改存 Downloads/TeleDrive。",
            style = MaterialTheme.typography.bodyLarge
        )
        OutlinedTextField(
            value = backupPath,
            onValueChange = { backupPath = it },
            label = { Text("備份資料夾路徑") },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = backupStatus,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = {
                backupFolderStore.path = backupPath
                backupPath = backupFolderStore.path
                backupStatus = backupFolderStore.statusMessage()
            }
        ) {
            Text("儲存備份資料夾")
        }
        OutlinedButton(onClick = { treePicker.launch(null) }) {
            Text("選擇資料夾")
        }
        OutlinedButton(
            onClick = {
                backupFolderStore.resetToDefault()
                backupPath = backupFolderStore.path
                backupStatus = backupFolderStore.statusMessage()
            }
        ) {
            Text("恢復預設（Nekogram Telegram Video）")
        }
        if (!BackupFolderStore.hasAllFilesAccess()) {
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }
                }
            ) {
                Text("授權所有檔案存取（寫入備份資料夾需要）")
            }
        }
    }

    if (showDialog) {
        LiveTranslateSettingsDialog(
            settings = settings,
            cacheVideoCount = cacheStats.first,
            cacheSizeBytes = cacheStats.second,
            onDismiss = { showDialog = false },
            onSave = { saved ->
                store.update {
                    saved.copy(enabled = saved.enabled || saved.effectiveApiKey().isNotBlank())
                }
                showDialog = false
            },
            onClearAllCache = {
                subtitleCache.clearAll()
                cacheStats = subtitleCache.stats()
            }
        )
    }
}

/** SAF 資料夾 Uri 轉實體路徑（primary 儲存空間），轉不出來回 null。 */
private fun treeUriToPath(uri: Uri): String? = runCatching {
    val docId = DocumentsContract.getTreeDocumentId(uri)
    val parts = docId.split(":", limit = 2)
    if (parts.size != 2) return@runCatching null
    if (parts[0].equals("primary", ignoreCase = true)) {
        "/storage/emulated/0/${parts[1]}"
    } else {
        "/storage/${parts[0]}/${parts[1]}"
    }
}.getOrNull()
