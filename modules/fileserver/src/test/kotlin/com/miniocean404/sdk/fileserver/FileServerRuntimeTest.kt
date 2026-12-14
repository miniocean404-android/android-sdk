package com.miniocean404.sdk.fileserver

import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class FileServerRuntimeTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `宿主资源按原路径返回并支持前端页面路由`() {
        val web = temporaryFolder.newFolder("web")
        File(web, "index.html").writeText("<title>Files</title>")
        File(web, "main.js").writeText("export {}")

        withServer(emptyList()) { server ->
            val index = get(server, "/")
            assertEquals(200, index.status)
            assertEquals("<title>Files</title>", index.body)
            val page = get(server, "/files")
            assertEquals(200, page.status)
            assertEquals(index.body, page.body)
            val script = get(server, "/main.js")
            assertEquals(200, script.status)
            assertEquals("export {}", script.body)
            assertEquals(404, get(server, "/missing.js").status)
        }
    }

    @Test
    fun `未启用密码时可以直接浏览并拒绝越界路径`() {
        val root = temporaryFolder.newFolder("primary")
        File(root, "a.txt").writeText("abc")
        File(root, "folder").mkdir()
        withServer(listOf(StorageVolume("primary", "内部存储", root))) { server ->
            val list = get(server, "/api/list?volume=primary&path=")
            assertEquals(200, list.status)
            assertTrue(list.body.contains("\"name\":\"a.txt\""))
            assertTrue(list.body.contains("\"path\":\"a.txt\""))

            val escape = get(server, "/api/list?volume=primary&path=..")
            assertEquals(403, escape.status)
            assertFalse(escape.body.contains("primary"))

            val range = get(server, "/api/raw?volume=primary&path=a.txt", mapOf("Range" to "bytes=0-1"))
            assertEquals(206, range.status)
            assertEquals("ab", range.body)
        }
    }

    @Test
    fun `上传按 Content-Length 流式写入并处理同名冲突`() {
        val root = temporaryFolder.newFolder("primary")
        withServer(listOf(StorageVolume("primary", "内部存储", root))) { server ->
            val first = put(server, "/api/upload?volume=primary&path=&name=hello.txt", "hello")
            assertEquals(201, first.status)
            assertEquals("hello", File(root, "hello.txt").readText())

            val conflict = put(server, "/api/upload?volume=primary&path=&name=hello.txt", "other")
            assertEquals(409, conflict.status)
            assertEquals("hello", File(root, "hello.txt").readText())

            val renamed =
                put(
                    server,
                    "/api/upload?volume=primary&path=&name=hello.txt&conflict=Rename",
                    "other",
                )
            assertEquals(201, renamed.status)
            assertEquals("other", File(root, "hello (1).txt").readText())
        }
    }

    @Test
    fun `密码启用后未登录不能访问文件接口`() {
        val root = temporaryFolder.newFolder("primary")
        File(root, "secret.txt").writeText("secret")
        val digest = hashPassword("test-password", ByteArray(16) { 7 })
        withServer(
            volumes = listOf(StorageVolume("primary", "内部存储", root)),
            config = RuntimeConfig(true, digest, false, 1024),
        ) { server ->
            val session = get(server, "/api/session")
            assertEquals(200, session.status)
            assertTrue(session.body.contains("\"unlocked\":false"))

            assertEquals(401, get(server, "/api/volumes").status)
            assertEquals(401, postForm(server, "/api/login", "password=wrong").status)

            val login = postForm(server, "/api/login", "password=test-password")
            assertEquals(200, login.status)
            val cookies = login.setCookies.joinToString("; ") { it.substringBefore(';') }
            assertTrue(cookies.contains("minitool_session="))

            val volumes = get(server, "/api/volumes", mapOf("Cookie" to cookies))
            assertEquals(200, volumes.status)
        }
    }

    @Test
    fun `二次确认完成前文件接口返回禁止`() {
        val root = temporaryFolder.newFolder("primary")
        withServer(
            volumes = listOf(StorageVolume("primary", "内部存储", root)),
            config = RuntimeConfig(false, null, true, 1024),
        ) { server ->
            val session = get(server, "/api/session")
            assertTrue(session.body.contains("\"approved\":\"PendingConfirmation\""))
            assertEquals(403, get(server, "/api/volumes").status)

            val cookies = session.setCookies.joinToString("; ") { it.substringBefore(';') }
            val token = cookies.substringAfter("minitool_session=").substringBefore(';')
            server.sessions.approve(token)
            assertEquals(200, get(server, "/api/volumes", mapOf("Cookie" to cookies)).status)
        }
    }

    @Test
    fun `访问日志只记录静态服务请求`() {
        val root = temporaryFolder.newFolder("primary")
        withServer(listOf(StorageVolume("primary", "内部存储", root))) { server ->
            get(server, "/api/session")
            get(server, "/api/list?volume=primary&path=")
            val logs = get(server, "/api/logs")
            assertEquals(200, logs.status)
            assertTrue(logs.body.contains("\"status\":200"))
            assertTrue(server.logStore.snapshot().any { it.path == "/api/list" })
            assertTrue(server.logStore.snapshot().none { it.path.contains("network") })
        }
    }

    private fun withServer(
        volumes: List<StorageVolume>,
        config: RuntimeConfig = RuntimeConfig(false, null, false, 1024 * 1024),
        block: (FileServerRuntime) -> Unit,
    ) {
        val server =
            FileServerRuntime(
                webAssets =
                    WebAssetServer(assetReader = { path ->
                        File(temporaryFolder.root, path).takeIf(File::isFile)?.inputStream()
                    }),
                volumesProvider = { volumes },
                port = 0,
            )
        server.applyConfig(config)
        server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        try {
            block(server)
        } finally {
            server.stop()
        }
    }

    private data class HttpResponse(
        val status: Int,
        val body: String,
        val setCookies: List<String>,
    )

    private fun get(
        server: FileServerRuntime,
        path: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse = request(server, "GET", path, null, headers)

    private fun postForm(
        server: FileServerRuntime,
        path: String,
        body: String,
    ): HttpResponse = request(server, "POST", path, body, mapOf("Content-Type" to "application/x-www-form-urlencoded"))

    private fun put(
        server: FileServerRuntime,
        path: String,
        body: String,
    ): HttpResponse = request(server, "PUT", path, body, emptyMap())

    private fun request(
        server: FileServerRuntime,
        method: String,
        path: String,
        body: String?,
        headers: Map<String, String>,
    ): HttpResponse {
        val connection = URL("http://127.0.0.1:${server.listeningPort}$path").openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        if (body != null) {
            connection.doOutput = true
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
        }
        val status = connection.responseCode
        val stream = if (status >= 400) connection.errorStream else connection.inputStream
        val responseBody = stream?.use { it.readBytes().toString(StandardCharsets.UTF_8) }.orEmpty()
        val cookies =
            connection.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value.orEmpty() }
        connection.disconnect()
        return HttpResponse(status, responseBody, cookies)
    }
}
