package com.drdisagree.teledrive.presentation.network

import android.content.Context
import android.net.wifi.WifiManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.media.FtpClient
import com.drdisagree.teledrive.presentation.playlist.mimeFromName
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URLEncoder
import java.util.Properties
import jcifs.context.SingletonContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class NetworkServer(
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val user: String,
    val password: String,
    val path: String
)

data class NetworkEntry(
    val name: String,
    val isDirectory: Boolean,
    val path: String,
    val playUrl: String = ""
)

class NetworkServerStore(context: Context) {
    private val prefs = context.getSharedPreferences("network_servers", Context.MODE_PRIVATE)

    fun servers(): List<NetworkServer> {
        val raw = prefs.getString("servers", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                NetworkServer(
                    o.optString("name"), o.optString("protocol"), o.optString("host"),
                    o.optInt("port"), o.optString("user"), o.optString("password"),
                    o.optString("path", "/")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun add(server: NetworkServer) = write(servers() + server)

    fun remove(server: NetworkServer) = write(servers() - server)

    private fun write(servers: List<NetworkServer>) {
        val array = JSONArray()
        servers.forEach { s ->
            array.put(
                JSONObject()
                    .put("name", s.name).put("protocol", s.protocol)
                    .put("host", s.host).put("port", s.port)
                    .put("user", s.user).put("password", s.password)
                    .put("path", s.path)
            )
        }
        prefs.edit().putString("servers", array.toString()).apply()
    }
}

private val serverTypes = listOf(
    "WebDAV", "FTP", "SFTP", "SMB/CIFS", "NFS", "UPnP/DLNA", "掃描網路"
)
private val cloudTypes = listOf(
    "Box", "DropBox", "Google Drive", "OneDrive", "pCloud", "Yandex.Disk"
)

private fun defaultPort(protocol: String): Int = when (protocol) {
    "FTP" -> 21
    "SFTP" -> 22
    "SMB/CIFS" -> 445
    "WebDAV" -> 80
    else -> 0
}

private sealed interface NetworkPage {
    data object Root : NetworkPage
    data class Browse(val server: NetworkServer, val path: String) : NetworkPage
    data class Dlna(val name: String, val controlUrl: String, val objectId: String) :
        NetworkPage
}

@Composable
fun NetworkScreen(onOpenMedia: (String, String, String) -> Unit) {
    val context = LocalContext.current
    val store = remember { NetworkServerStore(context) }
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf<NetworkPage>(NetworkPage.Root) }
    var refresh by remember { mutableStateOf(0) }
    var showTypeMenu by remember { mutableStateOf(false) }
    var formProtocol by remember { mutableStateOf<String?>(null) }
    var infoDialog by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<NetworkEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var dlnaDevices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var foundServers by remember { mutableStateOf<List<NetworkServer>>(emptyList()) }
    var scanStatus by remember { mutableStateOf<String?>(null) }

    fun loadBrowse(server: NetworkServer, path: String) {
        page = NetworkPage.Browse(server, path)
        loading = true
        error = null
        scope.launch {
            runCatching { browseServer(server, path) }
                .onSuccess { entries = it }
                .onFailure { error = "讀取失敗：${it.message ?: it.javaClass.simpleName}" }
            loading = false
        }
    }

    fun loadDlna(name: String, controlUrl: String, objectId: String) {
        page = NetworkPage.Dlna(name, controlUrl, objectId)
        loading = true
        error = null
        scope.launch {
            runCatching { browseDlna(controlUrl, objectId) }
                .onSuccess { entries = it }
                .onFailure { error = "DLNA 讀取失敗：${it.message ?: it.javaClass.simpleName}" }
            loading = false
        }
    }

    fun scanDlna() {
        loading = true
        error = null
        scanStatus = "掃描中：正在探索 DLNA 裝置…"
        scope.launch {
            val notes = mutableListOf<String>()
            runCatching { discoverDlna(context) { scanStatus = it } }
                .onSuccess {
                    dlnaDevices = it
                    if (it.isEmpty()) notes.add("DLNA：沒有回應的裝置")
                }
                .onFailure { notes.add("DLNA 掃描失敗：${it.message ?: it.javaClass.simpleName}") }
            scanStatus = "掃描中：正在掃描區域網路 SMB/FTP/WebDAV/SFTP…"
            runCatching { scanLanPorts { scanStatus = it } }
                .onSuccess {
                    foundServers = it
                    if (it.isEmpty()) notes.add("區域網路埠掃描：沒有找到開放的伺服器")
                }
                .onFailure { notes.add("區域網路掃描失敗：${it.message ?: it.javaClass.simpleName}") }
            scanStatus = null
            if (dlnaDevices.isEmpty() && foundServers.isEmpty()) {
                error = "掃描不到任何裝置（" + notes.joinToString("；") +
                    "）。請確認手機與伺服器在同一 Wi-Fi、路由器未開啟 AP 隔離，" +
                    "或用「新建伺服器」手動輸入主機位址。"
            } else if (notes.isNotEmpty()) {
                error = notes.joinToString("；")
            }
            loading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = when (val p = page) {
                    NetworkPage.Root -> "網路"
                    is NetworkPage.Browse -> p.server.name
                    is NetworkPage.Dlna -> p.name
                },
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            if (page is NetworkPage.Root) {
                IconButton(onClick = { showTypeMenu = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "新建伺服器")
                }
            }
        }
        if (page !is NetworkPage.Root) {
            TextButton(onClick = { page = NetworkPage.Root; error = null }) {
                Text("返回網路")
            }
        }
        if (loading) {
            Row(modifier = Modifier.padding(16.dp)) {
                CircularProgressIndicator()
                scanStatus?.let {
                    Text(it, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
        error?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp)) }

        when (val p = page) {
            NetworkPage.Root -> {
                if (!loading && store.servers().isEmpty() &&
                    dlnaDevices.isEmpty() && foundServers.isEmpty() && error == null
                ) {
                    Text(
                        "尚無伺服器。點右上角 + 新建，或選「掃描網路」" +
                            "自動尋找區域網路的 DLNA/SMB/FTP/WebDAV 伺服器。",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                androidx.compose.runtime.key(refresh) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(store.servers()) { server ->
                            ListItem(
                                headlineContent = { Text(server.name) },
                                supportingContent = {
                                    Text("${server.protocol} · ${server.host}")
                                },
                                leadingContent = {
                                    Icon(Icons.Filled.Storage, contentDescription = null)
                                },
                                trailingContent = {
                                    IconButton(onClick = {
                                        store.remove(server); refresh++
                                    }) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "刪除伺服器"
                                        )
                                    }
                                },
                                modifier = Modifier.clickable {
                                    loadBrowse(server, server.path.ifBlank { "/" })
                                }
                            )
                        }
                        items(foundServers) { server ->
                            ListItem(
                                headlineContent = { Text(server.name) },
                                supportingContent = {
                                    Text("掃描找到 · ${server.protocol} · ${server.host}:${server.port}")
                                },
                                leadingContent = {
                                    Icon(Icons.Filled.Storage, contentDescription = null)
                                },
                                modifier = Modifier.clickable {
                                    if (store.servers().none {
                                            it.protocol == server.protocol &&
                                                it.host == server.host &&
                                                it.port == server.port
                                        }
                                    ) {
                                        store.add(server); refresh++
                                    }
                                    loadBrowse(server, "/")
                                }
                            )
                        }
                        items(dlnaDevices) { (name, controlUrl) ->
                            ListItem(
                                headlineContent = { Text(name) },
                                supportingContent = { Text("UPnP/DLNA") },
                                leadingContent = {
                                    Icon(Icons.Filled.Storage, contentDescription = null)
                                },
                                modifier = Modifier.clickable {
                                    loadDlna(name, controlUrl, "0")
                                }
                            )
                        }
                    }
                }
            }
            is NetworkPage.Browse -> {
                EntryList(entries) { entry ->
                    if (entry.isDirectory) {
                        loadBrowse(p.server, entry.path)
                    } else {
                        onOpenMedia(entry.playUrl, entry.name, mimeFromName(entry.name))
                    }
                }
            }
            is NetworkPage.Dlna -> {
                EntryList(entries) { entry ->
                    if (entry.isDirectory) {
                        loadDlna(p.name, p.controlUrl, entry.path)
                    } else {
                        onOpenMedia(entry.playUrl, entry.name, mimeFromName(entry.name))
                    }
                }
            }
        }
    }

    if (showTypeMenu) {
        AlertDialog(
            onDismissRequest = { showTypeMenu = false },
            title = { Text("新建伺服器") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    (serverTypes + cloudTypes).forEach { type ->
                        ListItem(
                            headlineContent = { Text(type) },
                            leadingContent = {
                                Icon(
                                    if (type in cloudTypes) Icons.Filled.Cloud
                                    else Icons.Filled.Storage,
                                    contentDescription = null
                                )
                            },
                            modifier = Modifier.clickable {
                                showTypeMenu = false
                                when (type) {
                                    "UPnP/DLNA", "掃描網路" -> scanDlna()
                                    "NFS" -> infoDialog =
                                        "NFS 尚未支援，建議改用 SMB/CIFS 或 WebDAV 連線同一台主機。"
                                    in cloudTypes -> infoDialog =
                                        "$type 需要 OAuth 帳號授權，尚未整合，無法直接連線。"
                                    else -> formProtocol = type
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTypeMenu = false }) { Text("取消") }
            }
        )
    }

    formProtocol?.let { protocol ->
        ServerFormDialog(
            protocol = protocol,
            onDismiss = { formProtocol = null },
            onConfirm = { server ->
                store.add(server)
                formProtocol = null
                refresh++
            }
        )
    }

    infoDialog?.let { message ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            title = { Text("說明") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) { Text("知道了") }
            }
        )
    }
}

@Composable
private fun EntryList(entries: List<NetworkEntry>, onClick: (NetworkEntry) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(entries) { entry ->
            ListItem(
                headlineContent = { Text(entry.name) },
                leadingContent = {
                    Icon(
                        if (entry.isDirectory) Icons.Filled.Folder
                        else Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                },
                modifier = Modifier.clickable { onClick(entry) }
            )
        }
    }
}

@Composable
private fun ServerFormDialog(
    protocol: String,
    onDismiss: () -> Unit,
    onConfirm: (NetworkServer) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(defaultPort(protocol).toString()) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("/") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建 $protocol 伺服器") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("名稱") })
                OutlinedTextField(host, { host = it }, label = { Text("主機") })
                OutlinedTextField(port, { port = it }, label = { Text("埠") })
                OutlinedTextField(user, { user = it }, label = { Text("帳號") })
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("密碼") },
                    visualTransformation = PasswordVisualTransformation()
                )
                OutlinedTextField(path, { path = it }, label = { Text("路徑") })
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        NetworkServer(
                            name = name.ifBlank { host },
                            protocol = protocol,
                            host = host.trim(),
                            port = port.toIntOrNull() ?: defaultPort(protocol),
                            user = user,
                            password = password,
                            path = path.ifBlank { "/" }
                        )
                    )
                },
                enabled = host.isNotBlank()
            ) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun encode(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private fun userInfo(server: NetworkServer): String =
    if (server.user.isBlank()) "" else
        "${encode(server.user)}:${encode(server.password)}@"

private fun joinPath(base: String, name: String): String =
    base.trimEnd('/') + "/" + name

private suspend fun browseServer(
    server: NetworkServer,
    path: String
): List<NetworkEntry> = withContext(Dispatchers.IO) {
    when (server.protocol) {
        "FTP" -> browseFtp(server, path)
        "SFTP" -> browseSftp(server, path)
        "SMB/CIFS" -> browseSmb(server, path)
        "WebDAV" -> browseWebDav(server, path)
        else -> throw IllegalStateException("不支援的協定：${server.protocol}")
    }
}

private fun browseFtp(server: NetworkServer, path: String): List<NetworkEntry> {
    val client = FtpClient(server.host, if (server.port > 0) server.port else 21)
    try {
        client.login(server.user.ifBlank { "anonymous" }, server.password)
        client.binary()
        return client.list(path).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 9)
            if (parts.size < 9) return@mapNotNull null
            val name = parts[8]
            if (name == "." || name == "..") return@mapNotNull null
            val isDir = line.startsWith("d")
            val child = joinPath(path, name)
            NetworkEntry(
                name, isDir, child,
                "ftp://${userInfo(server)}${server.host}:${server.port}$child"
            )
        }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    } finally {
        client.close()
    }
}

private fun browseSftp(server: NetworkServer, path: String): List<NetworkEntry> {
    val jsch = JSch()
    val session = jsch.getSession(
        server.user, server.host, if (server.port > 0) server.port else 22
    )
    session.setPassword(server.password)
    session.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
    session.connect(15000)
    try {
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(15000)
        try {
            @Suppress("UNCHECKED_CAST")
            val list = channel.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
            return list.mapNotNull { entry ->
                val name = entry.filename
                if (name == "." || name == "..") return@mapNotNull null
                val isDir = entry.attrs.isDir
                val child = joinPath(path, name)
                NetworkEntry(
                    name, isDir, child,
                    "sftp://${userInfo(server)}${server.host}:${server.port}$child"
                )
            }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        } finally {
            channel.disconnect()
        }
    } finally {
        session.disconnect()
    }
}

private fun browseSmb(server: NetworkServer, path: String): List<NetworkEntry> {
    val base = SingletonContext.getInstance()
    val context = if (server.user.isBlank()) base else base.withCredentials(
        NtlmPasswordAuthenticator(null, server.user, server.password)
    )
    val url = "smb://${server.host}${if (path.startsWith("/")) path else "/$path"}"
    val dir = SmbFile(url, context)
    try {
        val files = dir.listFiles() ?: emptyArray()
        return files.map { file ->
            val name = file.name.trimEnd('/')
            val child = joinPath(path, name)
            NetworkEntry(
                name, file.isDirectory, child,
                "smb://${userInfo(server)}${server.host}$child"
            )
        }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    } finally {
        runCatching { dir.close() }
    }
}

private fun webDavBase(server: NetworkServer): String {
    val host = server.host.trim()
    return if (host.startsWith("http://") || host.startsWith("https://")) {
        host.trimEnd('/')
    } else {
        "http://$host:${if (server.port > 0) server.port else 80}"
    }
}

private fun browseWebDav(server: NetworkServer, path: String): List<NetworkEntry> {
    val base = webDavBase(server)
    val url = base + if (path.startsWith("/")) path else "/$path"
    val body = """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><displayname/><resourcetype/></prop></propfind>"""
    val request = Request.Builder()
        .url(url)
        .method("PROPFIND", body.toRequestBody("application/xml".toMediaType()))
        .header("Depth", "1")
        .apply {
            if (server.user.isNotBlank()) {
                val token = android.util.Base64.encodeToString(
                    "${server.user}:${server.password}".toByteArray(Charsets.UTF_8),
                    android.util.Base64.NO_WRAP
                )
                header("Authorization", "Basic $token")
            }
        }
        .build()
    val client = OkHttpClient()
    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            throw IllegalStateException("WebDAV 回應 ${response.code}")
        }
        val xml = response.body?.string() ?: ""
        val responses = Regex(
            "<(?:\\w+:)?response>(.*?)</(?:\\w+:)?response>",
            RegexOption.DOT_MATCHES_ALL
        ).findAll(xml).map { it.groupValues[1] }.toList()
        return responses.mapNotNull { block ->
            val href = Regex("<(?:\\w+:)?href>([^<]+)</(?:\\w+:)?href>")
                .find(block)?.groupValues?.get(1) ?: return@mapNotNull null
            val decoded = java.net.URLDecoder.decode(href, "UTF-8")
            val name = decoded.trimEnd('/').substringAfterLast('/')
            if (name.isBlank() || decoded.trimEnd('/') == path.trimEnd('/')) {
                return@mapNotNull null
            }
            val isDir = block.contains("collection")
            val childPath = if (decoded.startsWith("http")) {
                java.net.URI(decoded).path ?: decoded
            } else decoded
            val playUrl = if (decoded.startsWith("http")) decoded else base + decoded
            val authedUrl = if (server.user.isBlank()) playUrl else {
                playUrl.replaceFirst("://", "://${userInfo(server)}")
            }
            NetworkEntry(name, isDir, childPath, authedUrl)
        }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }
}

// ---- DLNA / UPnP ----

private suspend fun discoverDlna(
    context: Context,
    onProgress: (String) -> Unit = {}
): List<Pair<String, String>> =
    withContext(Dispatchers.IO) {
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("teledrive-dlna")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
        try {
            val targets = listOf(
                "urn:schemas-upnp-org:device:MediaServer:1",
                "urn:schemas-upnp-org:device:MediaServer:2",
                "urn:schemas-upnp-org:service:ContentDirectory:1",
                "ssdp:all"
            )
            val address = InetAddress.getByName("239.255.255.250")
            val locations = mutableSetOf<String>()
            val socket = DatagramSocket()
            try {
                socket.soTimeout = 1200
                // Three rounds: SSDP over Wi-Fi drops packets often, and a
                // single M-SEARCH with one ST misses many servers.
                repeat(3) { round ->
                    onProgress("掃描中：DLNA 探索第 ${round + 1}/3 輪…")
                    targets.forEach { st ->
                        val search = (
                            "M-SEARCH * HTTP/1.1\r\n" +
                                "HOST: 239.255.255.250:1900\r\n" +
                                "MAN: \"ssdp:discover\"\r\n" +
                                "MX: 2\r\n" +
                                "ST: $st\r\n\r\n"
                            ).toByteArray()
                        runCatching {
                            socket.send(DatagramPacket(search, search.size, address, 1900))
                        }
                    }
                    val deadline = System.currentTimeMillis() + 2500
                    val buffer = ByteArray(8192)
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val text = String(packet.data, 0, packet.length)
                            Regex("(?im)^LOCATION:\\s*(\\S+)").find(text)?.let {
                                locations.add(it.groupValues[1].trim())
                            }
                        } catch (e: Exception) {
                            // timeout slice: keep listening until deadline
                        }
                    }
                }
            } finally {
                socket.close()
            }
            if (locations.isEmpty()) return@withContext emptyList()
            onProgress("掃描中：讀取 ${locations.size} 台 DLNA 裝置資訊…")
            val client = OkHttpClient.Builder()
                .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            locations.mapNotNull { location ->
                runCatching {
                    val xml = client.newCall(Request.Builder().url(location).build())
                        .execute().use { it.body?.string() ?: "" }
                    if (!xml.contains("ContentDirectory")) return@runCatching null
                    val name = Regex("<friendlyName>([^<]+)</friendlyName>")
                        .find(xml)?.groupValues?.get(1) ?: "DLNA 裝置"
                    val control = Regex(
                        "<serviceType>urn:schemas-upnp-org:service:ContentDirectory:\\d</serviceType>" +
                            ".*?<controlURL>([^<]+)</controlURL>",
                        RegexOption.DOT_MATCHES_ALL
                    ).find(xml)?.groupValues?.get(1) ?: return@runCatching null
                    val controlUrl = if (control.startsWith("http")) control else {
                        val uri = java.net.URI(location)
                        val portPart = if (uri.port > 0) ":${uri.port}" else ""
                        "${uri.scheme}://${uri.host}$portPart" +
                            if (control.startsWith("/")) control else "/$control"
                    }
                    name to controlUrl
                }.getOrNull()
            }.distinctBy { it.second }
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
    }

private fun localIpv4Prefix(): String? {
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }
        .getOrNull() ?: return null
    for (iface in interfaces) {
        if (!iface.isUp || iface.isLoopback) continue
        for (addr in iface.inetAddresses) {
            val host = addr.hostAddress ?: continue
            if (addr.isLoopbackAddress || ':' in host) continue
            val parts = host.split('.')
            if (parts.size == 4) return parts.take(3).joinToString(".")
        }
    }
    return null
}

private suspend fun scanLanPorts(
    onProgress: (String) -> Unit = {}
): List<NetworkServer> = withContext(Dispatchers.IO) {
    val prefix = localIpv4Prefix()
        ?: throw IllegalStateException("取不到本機 IP，請確認已連上 Wi-Fi")
    val ports = listOf(
        445 to "SMB/CIFS", 21 to "FTP", 80 to "WebDAV",
        8080 to "WebDAV", 5005 to "WebDAV", 22 to "SFTP"
    )
    val semaphore = Semaphore(64)
    val total = 254 * ports.size
    var done = 0
    val found = coroutineScope {
        (1..254).flatMap { hostPart ->
            val host = "$prefix.$hostPart"
            ports.map { (port, protocol) ->
                async {
                    semaphore.withPermit {
                        val open = runCatching {
                            Socket().use { socket ->
                                socket.connect(InetSocketAddress(host, port), 350)
                                true
                            }
                        }.getOrDefault(false)
                        synchronized(this@withContext) {
                            done++
                            if (done % 200 == 0 || done == total) {
                                onProgress("掃描中：區域網路 $done/$total…")
                            }
                        }
                        if (open) {
                            NetworkServer(
                                name = "$host（$protocol）",
                                protocol = protocol,
                                host = host,
                                port = port,
                                user = "",
                                password = "",
                                path = "/"
                            )
                        } else null
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }
    // One entry per host+protocol; WebDAV on several ports keeps the first.
    found.distinctBy { it.host to it.protocol }
        .sortedWith(compareBy({ it.host }, { it.protocol }))
}

private suspend fun browseDlna(
    controlUrl: String,
    objectId: String
): List<NetworkEntry> = withContext(Dispatchers.IO) {
    val soap = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
<ObjectID>$objectId</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>
<Filter>*</Filter><StartingIndex>0</StartingIndex><RequestedCount>0</RequestedCount>
<SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>"""
    val request = Request.Builder()
        .url(controlUrl)
        .post(soap.toRequestBody("text/xml; charset=utf-8".toMediaType()))
        .header(
            "SOAPACTION",
            "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\""
        )
        .build()
    val client = OkHttpClient()
    val xml = client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            throw IllegalStateException("DLNA 回應 ${response.code}")
        }
        response.body?.string() ?: ""
    }
    val result = Regex("<Result>(.*?)</Result>", RegexOption.DOT_MATCHES_ALL)
        .find(xml)?.groupValues?.get(1)
        ?.replace("&lt;", "<")?.replace("&gt;", ">")
        ?.replace("&quot;", "\"")?.replace("&amp;", "&")
        ?: throw IllegalStateException("DLNA 回應無法解析")
    val entries = mutableListOf<NetworkEntry>()
    Regex("<container[^>]*id=\"([^\"]+)\"[^>]*>(.*?)</container>", RegexOption.DOT_MATCHES_ALL)
        .findAll(result).forEach { match ->
            val title = Regex("<dc:title>([^<]+)</dc:title>")
                .find(match.groupValues[2])?.groupValues?.get(1) ?: "資料夾"
            entries.add(NetworkEntry(title, true, match.groupValues[1]))
        }
    Regex("<item[^>]*>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
        .findAll(result).forEach { match ->
            val block = match.groupValues[1]
            val title = Regex("<dc:title>([^<]+)</dc:title>")
                .find(block)?.groupValues?.get(1) ?: return@forEach
            val res = Regex("<res[^>]*>([^<]+)</res>")
                .find(block)?.groupValues?.get(1) ?: return@forEach
            entries.add(NetworkEntry(title, false, res, res))
        }
    entries
}
