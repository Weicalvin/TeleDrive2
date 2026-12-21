package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drdisagree.teledrive.core.translate.LiveSubtitle
import com.drdisagree.teledrive.core.translate.LiveTranslateProvider
import com.drdisagree.teledrive.core.translate.LiveTranslateSettings
import com.drdisagree.teledrive.core.translate.LiveTranslateStatus
import com.drdisagree.teledrive.core.translate.SubtitleExportFormat

/**
 * In-player live-translation subtitle card, following Mimi's presentation
 * (current sentence only, source + translation lines, text-hugging card)
 * but drawn inside the player instead of a system overlay window, so no
 * overlay permission is needed and it works on Oculus Go.
 */
@Composable
fun LiveTranslateOverlay(
    subtitle: LiveSubtitle,
    status: LiveTranslateStatus,
    showSourceText: Boolean,
    modifier: Modifier = Modifier
) {
    val statusText = when (status) {
        LiveTranslateStatus.Connecting -> "即時翻譯處理中…"
        is LiveTranslateStatus.Error -> "即時翻譯錯誤：${status.message}"
        LiveTranslateStatus.Listening -> if (
            subtitle.sourceText.isBlank() && subtitle.translatedText.isBlank()
        ) "聆聽中，等待語音…" else null
        else -> null
    }
    if (subtitle.sourceText.isBlank() && subtitle.translatedText.isBlank() && statusText == null) {
        return
    }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showSourceText && subtitle.sourceText.isNotBlank()) {
                Text(
                    text = subtitle.sourceText,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }
            if (subtitle.translatedText.isNotBlank()) {
                Text(
                    text = subtitle.translatedText,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun LiveTranslateSettingsDialog(
    settings: LiveTranslateSettings,
    onDismiss: () -> Unit,
    onSave: (LiveTranslateSettings) -> Unit,
    cachedCueCount: Int = 0,
    cacheVideoCount: Int = 0,
    cacheSizeBytes: Long = 0,
    onExportSubtitles: (SubtitleExportFormat, Boolean) -> Unit = { _, _ -> },
    onClearCurrentCache: () -> Unit = {},
    onClearAllCache: () -> Unit = {}
) {
    var apiKey by remember(settings) { mutableStateOf(settings.apiKey) }
    var targetLanguage by remember(settings) { mutableStateOf(settings.targetLanguage) }
    var provider by remember(settings) { mutableStateOf(settings.provider) }
    var showSource by remember(settings) { mutableStateOf(settings.showSourceText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("即時翻譯字幕") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "使用開源 Mimi 的即時翻譯方式，語音送到你選的雲端服務辨識翻譯，" +
                        "需要你自己的 API Key，服務商可能收費。Key 只存在這台裝置。",
                    style = MaterialTheme.typography.bodySmall
                )
                LiveTranslateProvider.entries.forEach { option ->
                    TextButton(onClick = { provider = option }) {
                        Text(
                            (if (provider == option) "● " else "○ ") + option.displayName
                        )
                    }
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it.trim() },
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetLanguage,
                    onValueChange = { targetLanguage = it.trim() },
                    label = { Text("目標語言（預設 zh-TW）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("顯示原文", modifier = Modifier.weight(1f))
                    Switch(checked = showSource, onCheckedChange = { showSource = it })
                }
                // Subtitle cache: replay loads cached cues without API calls.
                Text(
                    "字幕快取：本支已翻譯 $cachedCueCount 段；" +
                        "共 $cacheVideoCount 支影片、${cacheSizeBytes / 1024} KB。" +
                        "再次播放直接調取，不重複翻譯。",
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(
                    onClick = { onExportSubtitles(SubtitleExportFormat.SRT, false) },
                    enabled = cachedCueCount > 0
                ) { Text("匯出 SRT（譯文）") }
                TextButton(
                    onClick = { onExportSubtitles(SubtitleExportFormat.SRT, true) },
                    enabled = cachedCueCount > 0
                ) { Text("匯出 SRT（原文＋譯文）") }
                TextButton(
                    onClick = { onExportSubtitles(SubtitleExportFormat.VTT, false) },
                    enabled = cachedCueCount > 0
                ) { Text("匯出 VTT（譯文）") }
                TextButton(
                    onClick = onClearCurrentCache,
                    enabled = cachedCueCount > 0
                ) { Text("清除本支字幕快取") }
                TextButton(
                    onClick = onClearAllCache,
                    enabled = cacheVideoCount > 0
                ) { Text("清除全部字幕快取") }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        settings.copy(
                            provider = provider,
                            apiKey = apiKey,
                            targetLanguage = targetLanguage.ifBlank { "zh-TW" },
                            showSourceText = showSource
                        )
                    )
                }
            ) { Text("儲存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
