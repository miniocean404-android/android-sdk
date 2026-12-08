package com.miniocean404.sdk.player

import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** 为上游净化后的 HLS 和内联 DASH 提供真正可读取的地址，投屏使用同一地址的局域网形式。 */
public class PlayerPlaylistServer : AutoCloseable {
    private data class Playlist(
        val contentType: String,
        val bytes: ByteArray,
    )

    private val playlists = ConcurrentHashMap<String, Playlist>()
    private val server = ServerSocket(0)
    private val executor = Executors.newCachedThreadPool()

    init {
        executor.execute {
            while (!server.isClosed) {
                try {
                    val socket = server.accept()
                    executor.execute { serve(socket) }
                } catch (e: SocketException) {
                    if (!server.isClosed) throw e
                }
            }
        }
    }

    public fun address(loopback: Boolean): String {
        val host =
            if (loopback) {
                "127.0.0.1"
            } else {
                Collections
                    .list(NetworkInterface.getNetworkInterfaces())
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { Collections.list(it.inetAddresses) }
                    .firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }
                    ?.hostAddress ?: throw IllegalStateException("无法投屏：设备没有可用的局域网 IPv4 地址")
            }
        return "http://$host:${server.localPort}/"
    }

    public fun putM3u8(content: String): String {
        val key = requireNotNull(CoreText.md5(content))
        playlists["/proxyM3u8?k=$key"] = Playlist("application/vnd.apple.mpegurl", content.toByteArray(Charsets.UTF_8))
        return key
    }

    public fun putDash(bytes: ByteArray) {
        playlists["/dash/proxy.mpd"] = Playlist("application/dash+xml", bytes)
    }

    override fun close() {
        server.close()
        executor.shutdownNow()
        playlists.clear()
    }

    private fun serve(socket: Socket) {
        socket.use { connection ->
            connection.soTimeout = 5_000
            val reader = connection.getInputStream().bufferedReader(Charsets.US_ASCII)
            val request = reader.readLine()?.split(' ', limit = 3) ?: return
            var headerBytes = 0
            while (true) {
                val line = reader.readLine() ?: return
                headerBytes += line.length
                require(headerBytes <= 16_384) { "播放列表请求头超过 16KB" }
                if (line.isEmpty()) break
            }
            val playlist = if (request.size == 3 && request[0] in setOf("GET", "HEAD")) playlists[request[1]] else null
            val bytes = playlist?.bytes ?: "播放列表不存在".toByteArray(Charsets.UTF_8)
            val status = if (playlist == null) "404 Not Found" else "200 OK"
            val type = playlist?.contentType ?: "text/plain; charset=utf-8"
            val output = connection.getOutputStream()
            output.write(
                "HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray(
                    Charsets.US_ASCII,
                ),
            )
            if (request[0] != "HEAD") output.write(bytes)
            output.flush()
        }
    }
}
