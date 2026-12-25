package com.drdisagree.teledrive.presentation.settings

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.preview.RemoteAction
import com.drdisagree.teledrive.presentation.preview.RemoteBinding
import com.drdisagree.teledrive.presentation.preview.RemoteGesture
import com.drdisagree.teledrive.presentation.preview.RemoteKeyMappingStore
import com.drdisagree.teledrive.presentation.preview.RemoteKeyMappings
import com.drdisagree.teledrive.presentation.preview.remoteKeyLabel

/**
 * Bluetooth remote custom mapping: learn a button by pressing it, then bind
 * single / double / long-press to any player action. Traditional Chinese
 * directly, like the SBS/translation UI (no zh-rTW string table). Every
 * control is a focusable button so a D-pad remote can drive this screen;
 * only the learn capture box swallows keys, and only while learning.
 */
@Composable
fun RemoteKeySettingsScreen() {
    val context = LocalContext.current
    val store = remember { RemoteKeyMappingStore(context) }
    var mappings by remember { mutableStateOf(store.load()) }
    var selectedKeyCode by remember { mutableStateOf<Int?>(null) }
    var learning by remember { mutableStateOf(false) }
    var pickingGesture by remember { mutableStateOf<RemoteGesture?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val learnFocus = remember { FocusRequester() }

    fun update(next: RemoteKeyMappings) {
        mappings = next.filterValues { it.isNotEmpty() }
        store.save(mappings)
    }

    fun bind(keyCode: Int, gesture: RemoteGesture, binding: RemoteBinding?) {
        val gestures = mappings[keyCode].orEmpty().toMutableMap()
        if (binding == null) gestures.remove(gesture) else gestures[gesture] = binding
        update(mappings + (keyCode to gestures.toMap()))
    }

    LaunchedEffect(learning) {
        if (learning) {
            withFrameNanos { }
            runCatching { learnFocus.requestFocus() }
        }
    }

    // No verticalScroll here: the settings section screen already scrolls,
    // and a nested scrollable Column gets infinite height constraints and
    // crashes on open.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("觸控板方向反轉", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Oculus Go 觸控板滑動方向相反時開啟（預設開）；" +
                        "藍牙遙控器方向不受影響。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            var touchpadInvert by remember {
                mutableStateOf(
                    context.getSharedPreferences("input_settings", Context.MODE_PRIVATE)
                        .getBoolean("touchpad_invert", true)
                )
            }
            Switch(
                checked = touchpadInvert,
                onCheckedChange = { checked ->
                    touchpadInvert = checked
                    context.getSharedPreferences("input_settings", Context.MODE_PRIVATE)
                        .edit().putBoolean("touchpad_invert", checked).apply()
                }
            )
        }


        Text(
            text = "自定義藍芽遙控器每個按鈕的單擊、雙擊、長按動作，只在播放器畫面生效。" +
                    "未繫結的按鈕維持預設行為；控制列顯示時方向鍵優先移動焦點，" +
                    "方向鍵與確認鍵的繫結只在控制列隱藏時生效。" +
                    "同一按鈕同時綁單擊與雙擊時，單擊會等約 0.35 秒確認不是雙擊才執行。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (learning) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(learnFocus)
                    .onPreviewKeyEvent { event ->
                        val native = event.nativeKeyEvent
                        if (event.type == KeyEventType.KeyDown && native.repeatCount == 0) {
                            if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                                learning = false
                            } else {
                                selectedKeyCode = native.keyCode
                                learning = false
                            }
                        }
                        // Swallow down/up/repeat so the press that teaches a
                        // key cannot also activate the focused button.
                        true
                    }
                    .focusable()
            ) {
                Text(
                    text = "學習中：請按遙控器按鈕…（按返回鍵取消）",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(20.dp)
                )
            }
        } else {
            Button(onClick = { learning = true }) {
                Text("學習新按鍵")
            }
        }

        val selected = selectedKeyCode
        if (selected != null) {
            Text(
                text = "目前按鍵：${remoteKeyLabel(selected)}",
                style = MaterialTheme.typography.titleMedium
            )
            for (gesture in RemoteGesture.entries) {
                val binding = mappings[selected]?.get(gesture)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${gesture.label}：${binding?.label ?: "未繫結（預設行為）"}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { pickingGesture = gesture }) {
                            Text("選擇動作")
                        }
                        if (binding != null) {
                            OutlinedButton(onClick = { bind(selected, gesture, null) }) {
                                Text("清除")
                            }
                        }
                        if (binding != null &&
                            (binding.action == RemoteAction.SEEK_BACK ||
                                    binding.action == RemoteAction.SEEK_FORWARD)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    bind(
                                        selected, gesture,
                                        binding.copy(
                                            seekSeconds = stepSeekSeconds(
                                                binding.seekSeconds, -1
                                            )
                                        )
                                    )
                                }
                            ) { Text("秒數 −") }
                            OutlinedButton(
                                onClick = {
                                    bind(
                                        selected, gesture,
                                        binding.copy(
                                            seekSeconds = stepSeekSeconds(
                                                binding.seekSeconds, 1
                                            )
                                        )
                                    )
                                }
                            ) { Text("秒數 ＋") }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    update(mappings - selected)
                }
            ) {
                Text("清除此按鍵全部繫結")
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("已繫結按鍵", style = MaterialTheme.typography.titleMedium)
        if (mappings.isEmpty()) {
            Text(
                text = "尚無自定義繫結，全部使用預設行為。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        for ((keyCode, gestures) in mappings.entries.sortedBy { it.key }) {
            val summary = RemoteGesture.entries.mapNotNull { gesture ->
                gestures[gesture]?.let { "${gesture.label}：${it.label}" }
            }.joinToString("；")
            OutlinedButton(
                onClick = { selectedKeyCode = keyCode },
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text("${remoteKeyLabel(keyCode)}\n$summary")
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { confirmRestore = true },
            enabled = mappings.isNotEmpty()
        ) {
            Text("恢復預設（清除全部繫結）")
        }
    }

    val picking = pickingGesture
    val selectedForPicking = selectedKeyCode
    if (picking != null && selectedForPicking != null) {
        val firstActionFocus = remember { FocusRequester() }
        LaunchedEffect(picking) {
            withFrameNanos { }
            runCatching { firstActionFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { pickingGesture = null },
            title = { Text("${picking.label}動作") },
            text = {
                LazyColumn(modifier = Modifier.height(420.dp)) {
                    items(RemoteAction.entries) { action ->
                        TextButton(
                            onClick = {
                                val existing =
                                    mappings[selectedForPicking]?.get(picking)
                                bind(
                                    selectedForPicking,
                                    picking,
                                    RemoteBinding(
                                        action = action,
                                        seekSeconds = existing?.seekSeconds
                                            ?: RemoteBinding.DEFAULT_SEEK_SECONDS
                                    )
                                )
                                pickingGesture = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (action == RemoteAction.entries.first()) {
                                        Modifier.focusRequester(firstActionFocus)
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Text(action.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingGesture = null }) { Text("取消") }
            }
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("恢復預設？") },
            text = { Text("將清除全部自定義繫結，遙控器回到預設行為。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.clearAll()
                        mappings = emptyMap()
                        selectedKeyCode = null
                        confirmRestore = false
                    }
                ) { Text("清除全部") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
            }
        )
    }
}

private fun stepSeekSeconds(current: Int, direction: Int): Int {
    val steps = RemoteBinding.SEEK_SECOND_STEPS
    val index = steps.indexOfFirst { it >= current }.let { if (it < 0) steps.lastIndex else it }
    return steps[(index + direction).coerceIn(0, steps.lastIndex)]
}
