package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.drdisagree.teledrive.core.translate.CachedCue
import com.drdisagree.teledrive.core.translate.LiveSubtitle
import com.drdisagree.teledrive.core.translate.LiveTranslateMode
import com.drdisagree.teledrive.core.translate.LiveTranslateProvider
import com.drdisagree.teledrive.core.translate.LiveTranslateSettings
import com.drdisagree.teledrive.core.translate.LiveTranslateStatus
import com.drdisagree.teledrive.core.translate.SubtitleExportFormat

/**
 * In-player live-translation subtitle card, following Mimi's presentation
 * (current sentence only, source + translation lines, text-hugging card,
 * adjustable size/position/background) but drawn inside the player instead
 * of a system overlay window, so no overlay permission is needed and it
 * works on Oculus Go. Mimi: https://github.com/yuxino/Mimi (MIT, see
 * assets/THIRD_PARTY_LICENSES.txt).
 */
@Composable
fun LiveTranslateOverlay(
    subtitle: LiveSubtitle,
    status: LiveTranslateStatus,
    showSourceText: Boolean,
    fontScale: Float = 1f,
    backgroundAlpha: Float = 0.55f,
    modifier: Modifier = Modifier
) {
    val statusText = when (status) {
        LiveTranslateStatus.Connecting -> "即時翻譯連線中…"
        is LiveTranslateStatus.Error -> "即時翻譯錯誤：${status.message}"
        else -> null
    }
    if (subtitle.sourceText.isBlank() && subtitle.translatedText.isBlank() && statusText == null) {
        return
    }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .background(
                    Color.Black.copy(alpha = backgroundAlpha.coerceIn(0f, 0.9f)),
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showSourceText && subtitle.sourceText.isNotBlank()) {
                Text(
                    text = subtitle.sourceText,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = (15f * fontScale).sp,
                    textAlign = TextAlign.Center
                )
            }
            if (subtitle.translatedText.isNotBlank()) {
                Text(
                    text = subtitle.translatedText,
                    color = Color.White,
                    fontSize = (19f * fontScale).sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = (14f * fontScale).sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Translated-segment history (Mimi-style): every cached cue with its time,
 * the cue covering the current position highlighted, tap/remote-select to
 * seek to that segment. Rows are clickable, so D-pad focus + center works.
 */
@Composable
fun SubtitleHistoryDialog(
    cues: List<CachedCue>,
    positionMs: Long,
    showSourceText: Boolean,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sorted = remember(cues) { cues.sortedBy { it.startMs } }
    val currentIndex = sorted.indexOfLast {
        positionMs >= it.startMs && positionMs <= it.endMs + 1_500L
    }
    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        if (currentIndex > 0) listState.scrollToItem(currentIndex)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("字幕歷史（${sorted.size} 段）") },
        text = {
            if (sorted.isEmpty()) {
                Text("尚無已翻譯段落。開啟即時翻譯播放後，譯文會逐段累積在這裡。")
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    itemsIndexed(sorted) { index, cue ->
                        val isCurrent = index == currentIndex
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isCurrent) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSeek(cue.startMs) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = formatCueTime(cue.startMs) +
                                    if (isCurrent) "（播放中）" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (showSourceText && cue.sourceText.isNotBlank()) {
                                Text(
                                    text = cue.sourceText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (cue.translatedText.isNotBlank()) {
                                Text(
                                    text = cue.translatedText,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("關閉") }
        }
    )
}

private fun formatCueTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        TextButton(onClick = onDecrease) { Text("－") }
        Text(valueText)
        TextButton(onClick = onIncrease) { Text("＋") }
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
    onShowHistory: () -> Unit = {},
    onExportSubtitles: (SubtitleExportFormat, Boolean) -> Unit = { _, _ -> },
    onClearCurrentCache: () -> Unit = {},
    onClearAllCache: () -> Unit = {}
) {
    var targetLanguage by remember(settings) { mutableStateOf(settings.targetLanguage) }
    var provider by remember(settings) { mutableStateOf(settings.provider) }
    var mode by remember(settings) { mutableStateOf(settings.mode) }
    var liveModel by remember(settings) { mutableStateOf(settings.liveModel) }
    var showSource by remember(settings) { mutableStateOf(settings.showSourceText) }
    // Per-provider fields, edited in place and saved back as maps.
    var providerKeys by remember(settings) {
        mutableStateOf(settings.providerKeys.toMutableMap())
    }
    var providerBaseUrls by remember(settings) {
        mutableStateOf(settings.providerBaseUrls.toMutableMap())
    }
    var providerModels by remember(settings) {
        mutableStateOf(settings.providerModels.toMutableMap())
    }
    val apiKey = providerKeys[provider.name].orEmpty()
        .ifBlank { if (provider == settings.provider) settings.apiKey else "" }
    val baseUrl = providerBaseUrls[provider.name].orEmpty()
    val model = providerModels[provider.name].orEmpty()
        .ifBlank { if (provider == settings.provider) settings.model else "" }
    var fontScale by remember(settings) { mutableStateOf(settings.subtitleFontScale) }
    var bottomPadding by remember(settings) {
        mutableStateOf(settings.subtitleBottomPaddingDp)
    }
    var backgroundAlpha by remember(settings) {
        mutableStateOf(settings.subtitleBackgroundAlpha)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("MIMI 即時翻譯字幕") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "使用開源 Mimi 的即時翻譯方式，語音送到你選的雲端服務辨識翻譯，" +
                        "需要你自己的 API Key，服務商可能收費。Key 只存在這臺裝置。",
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = onShowHistory) {
                    Text("字幕歷史（本支已翻譯 $cachedCueCount 段，點選跳轉）")
                }
                Text("翻譯模式", style = MaterialTheme.typography.titleSmall)
                LiveTranslateMode.entries.forEach { option ->
                    TextButton(onClick = { mode = option }) {
                        Text(
                            (if (mode == option) "● " else "○ ") + option.displayName +
                                when (option) {
                                    LiveTranslateMode.SIMULTANEOUS ->
                                        "（語音翻譯模型一次完成）"
                                    LiveTranslateMode.ASR_MT ->
                                        "（先辨識原文再翻譯）"
                                    LiveTranslateMode.SOURCE_ONLY -> ""
                                }
                        )
                    }
                }
                if (mode == LiveTranslateMode.SIMULTANEOUS) {
                    OutlinedTextField(
                        value = liveModel,
                        onValueChange = { liveModel = it.trim() },
                        label = {
                            Text(
                                "同聲傳譯語音翻譯模型（預設 " +
                                    LiveTranslateSettings.DEFAULT_LIVE_MODEL + "）"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("供應商", style = MaterialTheme.typography.titleSmall)
                LiveTranslateProvider.entries.forEach { option ->
                    TextButton(onClick = { provider = option }) {
                        Text(
                            (if (provider == option) "● " else "○ ") + option.displayName +
                                if (option.supportsAsr) "" else "（僅翻譯，辨識借用 Gemini/OpenAI）"
                        )
                    }
                }
                provider.suggestedModels.forEach { option ->
                    TextButton(
                        onClick = {
                            providerModels = providerModels.toMutableMap()
                                .apply { put(provider.name, option) }
                        }
                    ) {
                        Text(
                            (if (model == option ||
                                (model.isBlank() && option == provider.modelName)
                            ) "● " else "○ ") + option
                        )
                    }
                }
                OutlinedTextField(
                    value = model,
                    onValueChange = {
                        providerModels = providerModels.toMutableMap()
                            .apply { put(provider.name, it.trim()) }
                    },
                    label = {
                        Text(
                            if (provider.modelName.isBlank()) {
                                "模型（ASR+翻譯可用 asr模型+翻譯模型）"
                            } else {
                                "模型（空白＝預設 ${provider.modelName}）"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        providerBaseUrls = providerBaseUrls.toMutableMap()
                            .apply { put(provider.name, it.trim()) }
                    },
                    label = {
                        Text(
                            "Base URL（空白＝預設 " +
                                provider.defaultBaseUrl.ifBlank { "需自行填寫" } + "）"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        providerKeys = providerKeys.toMutableMap()
                            .apply { put(provider.name, it.trim()) }
                    },
                    label = { Text("${provider.displayName} API Key") },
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("顯示原文", modifier = Modifier.weight(1f))
                    Switch(checked = showSource, onCheckedChange = { showSource = it })
                }
                StepperRow(
                    label = "字幕大小",
                    valueText = "${(fontScale * 100).toInt()}%",
                    onDecrease = { fontScale = (fontScale - 0.1f).coerceIn(0.8f, 1.6f) },
                    onIncrease = { fontScale = (fontScale + 0.1f).coerceIn(0.8f, 1.6f) }
                )
                StepperRow(
                    label = "字幕位置（距底部）",
                    valueText = "$bottomPadding dp",
                    onDecrease = { bottomPadding = (bottomPadding - 8).coerceIn(8, 160) },
                    onIncrease = { bottomPadding = (bottomPadding + 8).coerceIn(8, 160) }
                )
                StepperRow(
                    label = "字幕背景濃度",
                    valueText = "${(backgroundAlpha * 100).toInt()}%",
                    onDecrease = {
                        backgroundAlpha = (backgroundAlpha - 0.15f).coerceIn(0f, 0.9f)
                    },
                    onIncrease = {
                        backgroundAlpha = (backgroundAlpha + 0.15f).coerceIn(0f, 0.9f)
                    }
                )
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
                            mode = mode,
                            liveModel = liveModel.ifBlank {
                                LiveTranslateSettings.DEFAULT_LIVE_MODEL
                            },
                            apiKey = apiKey,
                            baseUrl = baseUrl,
                            providerKeys = providerKeys.toMap(),
                            providerBaseUrls = providerBaseUrls.toMap(),
                            providerModels = providerModels.toMap(),
                            targetLanguage = targetLanguage.ifBlank { "zh-TW" },
                            showSourceText = showSource,
                            model = model,
                            subtitleFontScale = fontScale,
                            subtitleBottomPaddingDp = bottomPadding,
                            subtitleBackgroundAlpha = backgroundAlpha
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
