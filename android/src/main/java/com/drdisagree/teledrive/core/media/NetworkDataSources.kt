package com.drdisagree.teledrive.core.media

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.net.URLDecoder
import java.util.Properties
import jcifs.context.SingletonContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile

/** Factory for ftp://, sftp:// and smb:// media URLs (userinfo carries credentials). */
@UnstableApi
class NetworkDataSourceFactory : DataSource.Factory {
    override fun createDataSource(): DataSource = NetworkDataSource()
}

@UnstableApi
class NetworkDataSource : BaseDataSource(true) {

    private var uri: Uri? = null
    private var stream: InputStream? = null
    private var closer: (() -> Unit)? = null
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        val openedStream = when (dataSpec.uri.scheme?.lowercase()) {
            "ftp" -> openFtp(dataSpec.uri, dataSpec.position)
            "sftp" -> openSftp(dataSpec.uri, dataSpec.position)
            "smb" -> openSmb(dataSpec.uri, dataSpec.position)
            else -> throw IOException("不支援的網路協定：${dataSpec.uri.scheme}")
        }
        stream = openedStream.stream
        closer = openedStream.closer
        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            openedStream.totalSize <= 0 -> C.LENGTH_UNSET.toLong()
            else -> openedStream.totalSize - dataSpec.position
        }
        if (bytesRemaining != C.LENGTH_UNSET.toLong() && bytesRemaining < 0) {
            throw IOException("播放位置超出檔案範圍")
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        val read = stream?.read(buffer, offset, toRead) ?: -1
        if (read < 0) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (opened) {
            opened = false
            runCatching { stream?.close() }
            runCatching { closer?.invoke() }
            stream = null
            closer = null
            transferEnded()
        }
    }

    private class Opened(val stream: InputStream, val totalSize: Long, val closer: () -> Unit)

    private fun credentials(uri: Uri): Pair<String, String> {
        val info = uri.userInfo ?: return "" to ""
        val decoded = URLDecoder.decode(info, "UTF-8")
        val idx = decoded.indexOf(':')
        return if (idx < 0) decoded to "" else decoded.substring(0, idx) to decoded.substring(idx + 1)
    }

    private fun pathOf(uri: Uri): String =
        URLDecoder.decode(uri.encodedPath ?: "/", "UTF-8")

    // ---- FTP ----
    private fun openFtp(uri: Uri, position: Long): Opened {
        val (user, pass) = credentials(uri)
        val client = FtpClient(uri.host ?: throw IOException("FTP 主機空白"),
            if (uri.port > 0) uri.port else 21)
        client.login(user.ifBlank { "anonymous" }, pass)
        client.binary()
        val path = pathOf(uri)
        val size = client.size(path)
        val stream = client.retrieve(path, position)
        return Opened(stream, size) { client.close() }
    }

    // ---- SFTP ----
    private fun openSftp(uri: Uri, position: Long): Opened {
        val (user, pass) = credentials(uri)
        val jsch = JSch()
        val session: Session = jsch.getSession(
            user, uri.host ?: throw IOException("SFTP 主機空白"),
            if (uri.port > 0) uri.port else 22
        )
        session.setPassword(pass)
        session.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
        session.connect(15000)
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(15000)
        val path = pathOf(uri)
        val size = runCatching { channel.stat(path).size }.getOrDefault(-1L)
        val stream = channel.get(path, null, position)
        return Opened(stream, size) {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    // ---- SMB ----
    private fun openSmb(uri: Uri, position: Long): Opened {
        val (user, pass) = credentials(uri)
        val base = SingletonContext.getInstance()
        val context = if (user.isBlank()) base else base.withCredentials(
            NtlmPasswordAuthenticator(null, user, pass)
        )
        val cleanUrl = "smb://${uri.host}${if (uri.port > 0) ":${uri.port}" else ""}${uri.encodedPath ?: "/"}"
        val file = SmbFile(cleanUrl, context)
        val size = runCatching { file.length() }.getOrDefault(-1L)
        val stream = file.inputStream
        var skipped = 0L
        while (skipped < position) {
            val n = stream.skip(position - skipped)
            if (n <= 0) break
            skipped += n
        }
        return Opened(stream, size) { runCatching { file.close() } }
    }
}

/** Minimal FTP client: login, passive mode, LIST, SIZE, RETR with REST. */
class FtpClient(private val host: String, private val port: Int) {

    private val socket = Socket(host, port)
    private val reader = BufferedReader(InputStreamReader(socket.getInputStream(), "UTF-8"))
    private val writer = OutputStreamWriter(socket.getOutputStream(), "UTF-8")

    init {
        socket.soTimeout = 20000
        readReply()
    }

    private fun readReply(): Pair<Int, String> {
        var line = reader.readLine() ?: throw IOException("FTP 連線中斷")
        val code = line.take(3).toIntOrNull() ?: 0
        val sb = StringBuilder(line)
        while (line.length > 3 && line[3] == '-') {
            line = reader.readLine() ?: break
            sb.append('\n').append(line)
        }
        return code to sb.toString()
    }

    private fun command(cmd: String): Pair<Int, String> {
        writer.write(cmd + "\r\n")
        writer.flush()
        return readReply()
    }

    fun login(user: String, pass: String) {
        val (code, _) = command("USER $user")
        if (code == 331) {
            val (code2, msg) = command("PASS $pass")
            if (code2 != 230) throw IOException("FTP 登入失敗：$msg")
        } else if (code != 230) {
            throw IOException("FTP 登入失敗（$code）")
        }
    }

    fun binary() {
        command("TYPE I")
    }

    private fun passiveSocket(): Socket {
        val (code, msg) = command("PASV")
        if (code != 227) throw IOException("FTP 被動模式失敗：$msg")
        val nums = Regex("""\((\d+),(\d+),(\d+),(\d+),(\d+),(\d+)\)""")
            .find(msg)?.groupValues ?: throw IOException("FTP 被動模式回應無法解析")
        val ip = "${nums[1]}.${nums[2]}.${nums[3]}.${nums[4]}"
        val p = nums[5].toInt() * 256 + nums[6].toInt()
        return Socket(ip, p).apply { soTimeout = 30000 }
    }

    fun list(path: String): List<String> {
        val data = passiveSocket()
        val (code, msg) = command("LIST $path")
        if (code !in 125..150) {
            data.close()
            throw IOException("FTP 列目錄失敗：$msg")
        }
        val lines = BufferedReader(InputStreamReader(data.getInputStream(), "UTF-8"))
            .readLines()
        data.close()
        readReply()
        return lines
    }

    fun size(path: String): Long {
        val (code, msg) = command("SIZE $path")
        if (code != 213) return -1L
        return msg.trim().split(Regex("\\s+")).lastOrNull()?.toLongOrNull() ?: -1L
    }

    fun retrieve(path: String, position: Long): InputStream {
        val data = passiveSocket()
        if (position > 0) command("REST $position")
        val (code, msg) = command("RETR $path")
        if (code !in 125..150) {
            data.close()
            throw IOException("FTP 讀檔失敗：$msg")
        }
        return data.getInputStream()
    }

    fun close() {
        runCatching { command("QUIT") }
        runCatching { socket.close() }
    }
}
