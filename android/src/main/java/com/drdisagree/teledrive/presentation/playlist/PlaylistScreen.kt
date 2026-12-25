package com.drdisagree.teledrive.presentation.playlist

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

data class PlaylistItem(val title: String, val url: String)

fun mimeFromName(name: String): String = when (
    name.substringBefore('?').substringAfterLast('.', "").lowercase()
) {
    "mp4", "m4v" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    "webm" -> "video/webm"
    "avi" -> "video/x-msvideo"
    "mov" -> "video/quicktime"
    "ts", "mts", "m2ts" -> "video/mp2t"
    "flv" -> "video/x-flv"
    "mp3" -> "audio/mpeg"
    "flac" -> "audio/flac"
    "aac", "m4a" -> "audio/mp4"
    "ogg", "opus" -> "audio/ogg"
    "wav" -> "audio/wav"
    else -> "video/mp4"
}

/** Local playlist storage: favorites, recent visited/played, custom lists. */
class PlaylistStore(context: Context) {

    private val prefs = context.getSharedPreferences("playlists", Context.MODE_PRIVATE)

    private fun readItems(key: String): List<PlaylistItem> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                PlaylistItem(obj.optString("title"), obj.optString("url"))
            }
        }.getOrDefault(emptyList())
    }

    private fun writeItems(key: String, items: List<PlaylistItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("title", item.title).put("url", item.url))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }

    fun favorites(): List<PlaylistItem> = readItems(KEY_FAVORITES)

    fun addFavorite(item: PlaylistItem) {
        writeItems(KEY_FAVORITES, (listOf(item) + favorites()).distinctBy { it.url })
    }

    fun removeFavorite(url: String) {
        writeItems(KEY_FAVORITES, favorites().filterNot { it.url == url })
    }

    fun recentVisited(): List<PlaylistItem> = readItems(KEY_RECENT_VISITED)

    fun recentPlayed(): List<PlaylistItem> = readItems(KEY_RECENT_PLAYED)

    fun recordVisited(item: PlaylistItem) {
        writeItems(
            KEY_RECENT_VISITED,
            (listOf(item) + recentVisited()).distinctBy { it.url }.take(50)
        )
    }

    fun recordPlayed(item: PlaylistItem) {
        writeItems(
            KEY_RECENT_PLAYED,
            (listOf(item) + recentPlayed()).distinctBy { it.url }.take(50)
        )
        recordVisited(item)
    }

    fun customLists(): Map<String, List<PlaylistItem>> {
        val raw = prefs.getString(KEY_CUSTOM, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { name ->
                val array = obj.getJSONArray(name)
                List(array.length()) { i ->
                    val item = array.getJSONObject(i)
                    PlaylistItem(item.optString("title"), item.optString("url"))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun writeCustom(lists: Map<String, List<PlaylistItem>>) {
        val obj = JSONObject()
        lists.forEach { (name, items) ->
            val array = JSONArray()
            items.forEach { item ->
                array.put(JSONObject().put("title", item.title).put("url", item.url))
            }
            obj.put(name, array)
        }
        prefs.edit().putString(KEY_CUSTOM, obj.toString()).apply()
    }

    fun createList(name: String) {
        val lists = customLists().toMutableMap()
        if (!lists.containsKey(name)) lists[name] = emptyList()
        writeCustom(lists)
    }

    fun deleteList(name: String) {
        writeCustom(customLists() - name)
    }

    fun addToList(name: String, item: PlaylistItem) {
        val lists = customLists().toMutableMap()
        lists[name] = ((lists[name] ?: emptyList()) + item).distinctBy { it.url }
        writeCustom(lists)
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_RECENT_VISITED = "recent_visited"
        const val KEY_RECENT_PLAYED = "recent_played"
        const val KEY_CUSTOM = "custom_lists"
    }
}

private sealed interface PlaylistPage {
    data object Root : PlaylistPage
    data class Items(val title: String, val items: List<PlaylistItem>) : PlaylistPage
    data class Custom(val name: String) : PlaylistPage
}

@Composable
fun PlaylistScreen(onOpenMedia: (String, String, String) -> Unit) {
    val context = LocalContext.current
    val store = remember { PlaylistStore(context) }
    var page by remember { mutableStateOf<PlaylistPage>(PlaylistPage.Root) }
    var refresh by remember { mutableStateOf(0) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showNewListDialog by remember { mutableStateOf(false) }
    var showAddItemDialog by remember { mutableStateOf<String?>(null) }

    fun play(item: PlaylistItem) {
        store.recordPlayed(item)
        onOpenMedia(item.url, item.title, mimeFromName(item.url))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = when (val p = page) {
                    PlaylistPage.Root -> "播放清單"
                    is PlaylistPage.Items -> p.title
                    is PlaylistPage.Custom -> p.name
                },
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            if (page is PlaylistPage.Root) {
                IconButton(onClick = { showNewListDialog = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "新增清單")
                }
            }
            if (page is PlaylistPage.Custom) {
                IconButton(onClick = { showAddItemDialog = (page as PlaylistPage.Custom).name }) {
                    Icon(Icons.Filled.Add, contentDescription = "加入項目")
                }
            }
        }
        if (page !is PlaylistPage.Root) {
            TextButton(onClick = { page = PlaylistPage.Root; refresh++ }) {
                Text("返回播放清單")
            }
        }
        key(refresh) {
            when (val p = page) {
                PlaylistPage.Root -> {
                    val custom = store.customLists()
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            PlaylistRow(Icons.Filled.Star, "喜好項目") {
                                page = PlaylistPage.Items("喜好項目", store.favorites())
                            }
                        }
                        item {
                            PlaylistRow(Icons.Filled.Link, "導向 URL") { showUrlDialog = true }
                        }
                        item {
                            PlaylistRow(Icons.Filled.History, "最近訪問") {
                                page = PlaylistPage.Items("最近訪問", store.recentVisited())
                            }
                        }
                        item {
                            PlaylistRow(Icons.Filled.PlayArrow, "最近播放") {
                                page = PlaylistPage.Items("最近播放", store.recentPlayed())
                            }
                        }
                        items(custom.keys.sorted()) { name ->
                            ListItem(
                                headlineContent = { Text(name) },
                                leadingContent = {
                                    Icon(Icons.Filled.Folder, contentDescription = null)
                                },
                                trailingContent = {
                                    IconButton(onClick = {
                                        store.deleteList(name); refresh++
                                    }) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "刪除清單"
                                        )
                                    }
                                },
                                modifier = Modifier.clickable {
                                    page = PlaylistPage.Custom(name)
                                }
                            )
                        }
                    }
                }
                is PlaylistPage.Items -> ItemList(p.items, onPlay = ::play)
                is PlaylistPage.Custom -> ItemList(
                    store.customLists()[p.name] ?: emptyList(),
                    onPlay = ::play
                )
            }
        }
    }

    if (showUrlDialog) {
        UrlDialog(
            title = "導向 URL",
            onDismiss = { showUrlDialog = false },
            onConfirm = { url ->
                showUrlDialog = false
                val title = url.substringAfterLast('/').substringBefore('?')
                    .ifBlank { url }
                play(PlaylistItem(title, url))
            }
        )
    }
    if (showNewListDialog) {
        NameDialog(
            title = "新增播放清單",
            onDismiss = { showNewListDialog = false },
            onConfirm = { name ->
                store.createList(name)
                showNewListDialog = false
                refresh++
            }
        )
    }
    showAddItemDialog?.let { listName ->
        UrlDialog(
            title = "加入「$listName」",
            onDismiss = { showAddItemDialog = null },
            onConfirm = { url ->
                val title = url.substringAfterLast('/').substringBefore('?')
                    .ifBlank { url }
                store.addToList(listName, PlaylistItem(title, url))
                showAddItemDialog = null
                refresh++
            }
        )
    }
}

@Composable
private fun key(refresh: Int, content: @Composable () -> Unit) {
    androidx.compose.runtime.key(refresh) { content() }
}

@Composable
private fun PlaylistRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun ItemList(items: List<PlaylistItem>, onPlay: (PlaylistItem) -> Unit) {
    if (items.isEmpty()) {
        Text("尚無項目", modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(items) { item ->
            ListItem(
                headlineContent = { Text(item.title) },
                supportingContent = { Text(item.url, maxLines = 1) },
                leadingContent = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                modifier = Modifier.clickable { onPlay(item) }
            )
        }
    }
}

@Composable
private fun UrlDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("影片 URL") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (url.isNotBlank()) onConfirm(url.trim()) },
                enabled = url.isNotBlank()
            ) { Text("播放") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("清單名稱") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text("新增") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
