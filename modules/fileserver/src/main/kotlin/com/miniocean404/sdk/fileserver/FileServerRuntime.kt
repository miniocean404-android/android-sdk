package com.miniocean404.sdk.fileserver

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.IOException

/**
 * 服务运行期不可变协议参数。启动后修改密码需通过 [FileServerRuntime.applyConfig]。
 */
public data class RuntimeConfig(
    val passwordEnabled: Boolean,
    val passwordDigest: PasswordDigest?,
    val confirmationEnabled: Boolean,
    val maxUploadBytes: Long,
)

/**
 * HTTP 服务实现。
 *
 * 所有路径都先经 [resolveRequestPath] 校验，认证在任何文件操作之前完成。
 * 上传请求需要 Content-Length，以便流式写入并提前拒绝超限文件。
 */
public class FileServerRuntime(
    webAssets: WebAssetServer,
    private val volumesProvider: () -> List<StorageVolume>,
    port: Int = DEFAULT_PORT,
    public val logStore: AccessLogStore = AccessLogStore(),
    public val sessions: SessionManager = SessionManager(),
    private val clock: () -> Long = System::currentTimeMillis,
) : NanoHTTPD("0.0.0.0", port) {
    private val web = webAssets
    private val configRef =
        java.util.concurrent.atomic.AtomicReference(
            RuntimeConfig(false, null, false, DEFAULT_MAX_UPLOAD_BYTES),
        )

    /**
     * 当前运行配置。
     */
    public val runtimeConfig: RuntimeConfig get() = configRef.get()

    /**
     * 已建立会话且需要 App 内二次确认的待办。
     */
    public val pendingAccesses: List<PendingAccess> get() = sessions.pending()

    /**
     * 热更新运行配置。密码变更时撤销全部会话，避免旧凭据继续访问。
     *
     * @param newConfig 新配置
     */
    @Synchronized
    public fun applyConfig(newConfig: RuntimeConfig) {
        val previous = configRef.getAndSet(newConfig)
        if (previous.passwordEnabled != newConfig.passwordEnabled ||
            previous.passwordDigest != newConfig.passwordDigest
        ) {
            sessions.revokeAll()
        }
        if (previous.confirmationEnabled != newConfig.confirmationEnabled) {
            if (!newConfig.confirmationEnabled) {
                sessions.approveAll()
            }
        }
    }

    /**
     * 监听地址固定所有网卡，由 NanoHTTPD 默认绑定。
     */
    override fun serve(session: IHTTPSession): Response = route(session)

    private fun route(session: IHTTPSession): Response {
        val ip = session.remoteIpAddress ?: "未知"
        val path = session.uri ?: "/"
        val method = session.method
        val config = configRef.get()
        val passwordAccepted = !config.passwordEnabled || sessions.isPasswordVerified(readSessionCookie(session))
        val browserSession = browserSessionFor(session, ip, passwordAccepted, config.confirmationEnabled)
        var loginSession: BrowserSession? = null

        val response =
            when {
                path == "/api/login" && method == Method.POST -> {
                    loginResponseFor(session, ip, config).also { loginSession = sessions.findByIp(ip) }
                }

                path == "/api/session" -> {
                    handleSessionInfo(session, browserSession, passwordAccepted)
                }

                path == "/api/login" -> {
                    json(Response.Status.METHOD_NOT_ALLOWED, mapOf("error" to "请使用 POST 登录"))
                }

                !path.startsWith("/api/") -> {
                    web.serve(path)
                }

                browserSession == null -> {
                    unauthorizedPassword()
                }

                !isAuthorized(session, browserSession) -> {
                    unauthorized(session, browserSession)
                }

                path == "/api/logout" && method == Method.POST -> {
                    handleLogout(browserSession)
                }

                path == "/api/volumes" && method == Method.GET -> {
                    handleVolumes()
                }

                path == "/api/list" && method == Method.GET -> {
                    handleList(session)
                }

                path == "/api/search" && method == Method.GET -> {
                    handleSearch(session)
                }

                path == "/api/mkdir" && method == Method.POST -> {
                    handleMkdir(session)
                }

                path == "/api/rename" && method == Method.POST -> {
                    handleRename(session)
                }

                path == "/api/delete" && method == Method.POST -> {
                    handleDelete(session)
                }

                path == "/api/upload" && method == Method.PUT -> {
                    handleUpload(session)
                }

                path == "/api/download" && method == Method.GET -> {
                    handleDownload(session, asAttachment = true)
                }

                path == "/api/raw" && method == Method.GET -> {
                    handleDownload(session, asAttachment = false)
                }

                path == "/api/logs" && method == Method.GET -> {
                    handleLogs(session)
                }

                path == "/api/config" && method == Method.GET -> {
                    handleConfig()
                }

                method != Method.GET && method != Method.POST && method != Method.PUT -> {
                    json(Response.Status.METHOD_NOT_ALLOWED, mapOf("error" to "接口不支持该请求方法"))
                }

                else -> {
                    json(Response.Status.NOT_FOUND, mapOf("error" to "接口不存在"))
                }
            }
        val effectiveSession = loginSession ?: browserSession
        effectiveSession?.let { response.addHeader("Set-Cookie", sessionCookie(it.token)) }
        response.addHeader("Referrer-Policy", "no-referrer")
        logStore.append(
            AccessLogEntry(
                timestampMillis = clock(),
                ip = ip,
                method = method.name,
                path = path,
                statusCode = response.status.requestStatus,
            ),
        )
        return response
    }

    private fun loginResponseFor(
        session: IHTTPSession,
        ip: String,
        config: RuntimeConfig,
    ): Response {
        if (config.passwordEnabled && !verifyPassword(readFormValue(session, "password"), config.passwordDigest)) {
            return json(Response.Status.UNAUTHORIZED, mapOf("error" to "密码不正确"))
        }
        val active =
            sessions.touch(
                readSessionCookie(session),
                ip,
                config.confirmationEnabled,
                forceNew = config.passwordEnabled,
                passwordVerified = true,
            )
        val loginResponse =
            json(
                Response.Status.OK,
                mapOf(
                    "ok" to true,
                    "needsConfirmation" to (active.state == SessionState.PendingConfirmation),
                ),
            )
        return loginResponse
    }

    private fun browserSessionFor(
        session: IHTTPSession,
        ip: String,
        passwordAccepted: Boolean,
        confirmationRequired: Boolean,
    ): BrowserSession? =
        if (passwordAccepted) {
            sessions.touch(readSessionCookie(session), ip, confirmationRequired)
        } else {
            null
        }

    private fun isAuthorized(
        session: IHTTPSession,
        browserSession: BrowserSession,
    ): Boolean {
        val config = configRef.get()
        if (config.passwordEnabled && !sessions.isPasswordVerified(readSessionCookie(session))) return false
        if (browserSession.state == SessionState.PendingConfirmation && !config.confirmationEnabled) {
            sessions.approve(browserSession.token)
            return true
        }
        return browserSession.state == SessionState.Approved
    }

    private fun handleLogout(browserSession: BrowserSession): Response {
        sessions.revoke(browserSession.token)
        val response = json(Response.Status.OK, mapOf("ok" to true))
        response.addHeader("Set-Cookie", "$SESSION_COOKIE=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax")
        return response
    }

    private fun handleSessionInfo(
        session: IHTTPSession,
        browserSession: BrowserSession?,
        passwordAccepted: Boolean,
    ): Response {
        val config = configRef.get()
        return json(
            Response.Status.OK,
            mapOf(
                "passwordEnabled" to config.passwordEnabled,
                "confirmationEnabled" to config.confirmationEnabled,
                "state" to (browserSession?.state?.name ?: SessionState.PendingConfirmation.name),
                "unlocked" to passwordAccepted,
                "approved" to (browserSession?.state?.name ?: SessionState.PendingConfirmation.name),
                "maxUploadBytes" to config.maxUploadBytes,
            ),
        )
    }

    private fun handleVolumes(): Response {
        val volumes = volumesProvider().map { volume -> mapOf("id" to volume.id, "label" to volume.label) }
        return json(Response.Status.OK, mapOf("volumes" to volumes))
    }

    private fun handleList(session: IHTTPSession): Response {
        val volumeId = session.parameters["volume"]?.firstOrNull() ?: return badRequest("缺少存储卷")
        val relative = session.parameters["path"]?.firstOrNull().orEmpty()
        val resolution = resolveVolumePath(volumeId, relative)
        if (resolution is PathResolution.Rejected) return forbidden()
        val allowed = resolution as PathResolution.Allowed
        if (!allowed.file.isDirectory || isSymlink(allowed.file)) return badRequest("目标不是可浏览目录")
        return runCatching { listDirectory(allowed.file) }
            .fold(
                onSuccess = { entries ->
                    json(
                        Response.Status.OK,
                        mapOf(
                            "volume" to allowed.volume.id,
                            "path" to allowed.segments.joinToString("/"),
                            "entries" to
                                entries.map { entry ->
                                    entryJson(
                                        entry,
                                        (allowed.segments + entry.name).joinToString("/"),
                                    )
                                },
                        ),
                    )
                },
                onFailure = { error -> json(Response.Status.INTERNAL_ERROR, mapOf("error" to (error.message ?: "读取目录失败"))) },
            )
    }

    private fun handleSearch(session: IHTTPSession): Response {
        val volumeId = session.parameters["volume"]?.firstOrNull() ?: return badRequest("缺少存储卷")
        val relative = session.parameters["path"]?.firstOrNull().orEmpty()
        val query =
            session.parameters["q"]
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
        if (query.isEmpty()) return json(Response.Status.OK, mapOf("entries" to emptyList<Any>()))
        val resolution = resolveVolumePath(volumeId, relative)
        if (resolution is PathResolution.Rejected) return forbidden()
        val allowed = resolution as PathResolution.Allowed
        val results = searchEntries(allowed.file, query, allowed.segments)
        return json(
            Response.Status.OK,
            mapOf("volume" to allowed.volume.id, "path" to allowed.segments.joinToString("/"), "entries" to results),
        )
    }

    private fun handleMkdir(session: IHTTPSession): Response {
        val volumeId = readFormValue(session, "volume")
        val parent = readFormValue(session, "path")
        val name = readFormValue(session, "name")
        val resolution = resolveVolumePath(volumeId, parent)
        if (resolution is PathResolution.Rejected) return forbidden()
        val allowed = resolution as PathResolution.Allowed
        return runCatching { createDirectory(allowed.file, name) }
            .fold(
                onSuccess = { json(Response.Status.CREATED, mapOf("ok" to true, "path" to relativePath(allowed.volume, it))) },
                onFailure = { error -> json(Response.Status.CONFLICT, mapOf("error" to (error.message ?: "创建失败"))) },
            )
    }

    private fun handleRename(session: IHTTPSession): Response {
        val volumeId = readFormValue(session, "volume")
        val relative = readFormValue(session, "path")
        val newName = readFormValue(session, "name")
        val resolution = resolveVolumePath(volumeId, relative)
        if (resolution is PathResolution.Rejected) return forbidden()
        val allowed = resolution as PathResolution.Allowed
        if (isSymlink(allowed.file)) return forbidden()
        return runCatching { renameEntry(allowed.file, newName) }
            .fold(
                onSuccess = { json(Response.Status.OK, mapOf("ok" to true, "path" to relativePath(allowed.volume, it))) },
                onFailure = { error -> json(Response.Status.CONFLICT, mapOf("error" to (error.message ?: "重命名失败"))) },
            )
    }

    private fun handleDelete(session: IHTTPSession): Response {
        val volumeId = readFormValue(session, "volume")
        val paths = readFormValues(session, "paths")
        if (paths.isEmpty()) return badRequest("未选择要删除的条目")
        val results =
            paths.map { relative ->
                val resolution = resolveVolumePath(volumeId, relative)
                if (resolution is PathResolution.Rejected) {
                    OperationResult(relative, success = false, message = "路径不合法")
                } else {
                    val allowed = resolution as PathResolution.Allowed
                    deleteEntries(listOf(allowed.file)).first()
                }
            }
        return json(
            Response.Status.OK,
            mapOf(
                "results" to
                    results.map { result ->
                        mapOf("name" to result.name, "success" to result.success, "message" to result.message)
                    },
            ),
        )
    }

    private fun handleUpload(session: IHTTPSession): Response {
        val config = configRef.get()
        val volumeId = session.parameters["volume"]?.firstOrNull() ?: return badRequest("缺少存储卷")
        val relative = session.parameters["path"]?.firstOrNull().orEmpty()
        val rawName = session.parameters["name"]?.firstOrNull() ?: return badRequest("缺少文件名")
        val fileName = sanitizeEntryName(rawName) ?: return badRequest("文件名非法")
        val policyText = session.parameters["conflict"]?.firstOrNull()
        val policy = policyText?.let { runCatching { ConflictPolicy.valueOf(it) }.getOrNull() }
        if (!policyText.isNullOrBlank() && policy == null) return badRequest("未知的同名冲突策略")
        val resolution = resolveVolumePath(volumeId, relative)
        if (resolution is PathResolution.Rejected) return forbidden()
        val allowed = resolution as PathResolution.Allowed
        if (!allowed.file.isDirectory || isSymlink(allowed.file)) return badRequest("目标目录不可写")
        val contentLength =
            runCatching { session.headers["content-length"]?.toLong() }.getOrNull() ?: return badRequest("上传需要 Content-Length")
        if (contentLength < 0) return badRequest("Content-Length 非法")
        val target = resolveConflict(allowed.file, fileName, policy)
        if (target is ConflictResolution.Conflict) {
            return json(Response.Status.CONFLICT, mapOf("error" to "同名文件已存在", "conflict" to true))
                .apply { closeConnection(true) }
        }
        if (target is ConflictResolution.Skipped) {
            return json(Response.Status.OK, mapOf("skipped" to true)).apply { closeConnection(true) }
        }
        val writeTarget = (target as ConflictResolution.Write).file
        val result =
            receiveUpload(
                source = session.inputStream,
                targetDirectory = allowed.file,
                fileName = writeTarget.name,
                maxBytes = config.maxUploadBytes,
                declaredLength = contentLength,
                replaceExisting = policy == ConflictPolicy.Overwrite,
            )
        return when (result) {
            is UploadResult.TooLarge -> {
                json(
                    Response.Status.PAYLOAD_TOO_LARGE,
                    mapOf("error" to "单文件超过 ${formatBytes(config.maxUploadBytes)} 上限", "maxUploadBytes" to config.maxUploadBytes),
                ).apply { closeConnection(true) }
            }

            is UploadResult.Failed -> {
                json(Response.Status.INTERNAL_ERROR, mapOf("error" to result.message))
            }

            is UploadResult.Written -> {
                json(
                    Response.Status.CREATED,
                    mapOf(
                        "ok" to true,
                        "name" to result.file.name,
                        "size" to result.bytes,
                        "path" to relativePath(allowed.volume, result.file),
                    ),
                )
            }
        }
    }

    private fun handleDownload(
        session: IHTTPSession,
        asAttachment: Boolean,
    ): Response {
        val volumeId = session.parameters["volume"]?.firstOrNull() ?: return badRequest("缺少存储卷")
        val relative = session.parameters["path"]?.firstOrNull().orEmpty()
        val resolution = resolveVolumePath(volumeId, relative)
        if (resolution is PathResolution.Rejected) return forbidden()
        val allowed = resolution as PathResolution.Allowed
        if (!allowed.file.isFile || isSymlink(allowed.file)) return badRequest("目标不是可读取文件")
        return fileResponse(allowed.file, session.headers["range"], asAttachment)
    }

    private fun handleLogs(session: IHTTPSession): Response {
        val filter =
            AccessLogFilter(
                ip = session.parameters["ip"]?.firstOrNull().orEmpty(),
                path = session.parameters["path"]?.firstOrNull().orEmpty(),
                statusCode = session.parameters["status"]?.firstOrNull().orEmpty(),
                timeFrom = session.parameters["from"]?.firstOrNull().orEmpty(),
                timeTo = session.parameters["to"]?.firstOrNull().orEmpty(),
            )
        val entries = filterAccessLogs(logStore.snapshot(), filter)
        return json(
            Response.Status.OK,
            mapOf(
                "entries" to
                    entries.map { entry ->
                        mapOf(
                            "time" to entry.timestampMillis,
                            "ip" to entry.ip,
                            "method" to entry.method,
                            "path" to entry.path,
                            "status" to entry.statusCode,
                        )
                    },
            ),
        )
    }

    private fun handleConfig(): Response {
        val config = configRef.get()
        return json(
            Response.Status.OK,
            mapOf(
                "passwordEnabled" to config.passwordEnabled,
                "confirmationEnabled" to config.confirmationEnabled,
                "maxUploadBytes" to config.maxUploadBytes,
            ),
        )
    }

    private fun resolveVolumePath(
        volumeId: String,
        relative: String,
    ): PathResolution {
        val volumes = volumesProvider()
        val volume =
            volumes.firstOrNull { it.id == volumeId }
                ?: return PathResolution.Rejected(RejectReason.UnknownVolume)
        val normalized = relative.trim('/')
        val segments =
            if (normalized.isEmpty()) {
                emptyList()
            } else {
                splitSegments(normalized)
                    ?: return PathResolution.Rejected(RejectReason.Traversal)
            }
        val candidate = segments.fold(volume.root) { current, segment -> File(current, segment) }
        return if (isWithinRoot(volume.root, candidate)) {
            PathResolution.Allowed(volume, segments, candidate)
        } else {
            PathResolution.Rejected(RejectReason.SymlinkEscape)
        }
    }

    private fun relativePath(
        volume: StorageVolume,
        file: File,
    ): String = file.relativeTo(volume.root).invariantSeparatorsPath

    private fun entryJson(
        entry: FileEntry,
        relativePath: String,
    ): Map<String, Any> =
        mapOf(
            "name" to entry.name,
            "path" to relativePath,
            "isDirectory" to entry.isDirectory,
            "size" to entry.sizeBytes,
            "modified" to entry.modifiedMillis,
            "preview" to previewKind(entry.name).orEmpty(),
        )

    private fun searchEntries(
        root: File,
        query: String,
        baseSegments: List<String>,
    ): List<Map<String, Any>> {
        val results = mutableListOf<Map<String, Any>>()
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(root to 0)
        while (queue.isNotEmpty() && results.size < SEARCH_LIMIT) {
            val (directory, depth) = queue.removeFirst()
            if (depth > SEARCH_DEPTH) continue
            val children = runCatching { directory.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
            children.forEach { child ->
                if (isSymlink(child)) return@forEach
                if (child.name.contains(query, ignoreCase = true)) {
                    results.add(
                        mapOf(
                            "name" to child.name,
                            "path" to
                                (baseSegments + child.relativeTo(root).invariantSeparatorsPath)
                                    .joinToString("/"),
                            "isDirectory" to child.isDirectory,
                            "size" to if (child.isFile) child.length() else 0,
                            "modified" to child.lastModified(),
                            "preview" to previewKind(child.name).orEmpty(),
                        ),
                    )
                }
                if (child.isDirectory) queue.add(child to depth + 1)
            }
        }
        return results.toList()
    }

    private fun readFormValue(
        session: IHTTPSession,
        key: String,
    ): String =
        session.parameters[key]?.firstOrNull()
            ?: session.headers["x-form-$key"]
            ?: runCatching {
                session.parseBody(HashMap())
                session.parameters[key]?.firstOrNull().orEmpty()
            }.getOrDefault("")

    private fun readFormValues(
        session: IHTTPSession,
        key: String,
    ): List<String> {
        val direct = session.parameters[key]
        if (!direct.isNullOrEmpty()) return direct
        return runCatching {
            session.parseBody(HashMap())
            session.parameters[key].orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun unauthorized(
        session: IHTTPSession,
        browserSession: BrowserSession,
    ): Response {
        val config = configRef.get()
        val status =
            if (config.passwordEnabled && !sessions.isPasswordVerified(readSessionCookie(session))) {
                Response.Status.UNAUTHORIZED
            } else if (browserSession.state == SessionState.PendingConfirmation) {
                Response.Status.FORBIDDEN
            } else {
                Response.Status.UNAUTHORIZED
            }
        return json(
            status,
            mapOf(
                "error" to "需要访问授权",
                "passwordEnabled" to config.passwordEnabled,
                "confirmationEnabled" to config.confirmationEnabled,
                "state" to browserSession.state.name,
            ),
        )
    }

    private fun unauthorizedPassword(): Response =
        json(
            Response.Status.UNAUTHORIZED,
            mapOf("error" to "需要访问授权", "passwordEnabled" to true, "unlocked" to false),
        )

    private fun sessionCookie(token: String): String = "$SESSION_COOKIE=$token; Path=/; HttpOnly; SameSite=Lax"

    private fun readSessionCookie(session: IHTTPSession): String? = readCookie(session, SESSION_COOKIE)

    private fun readCookie(
        session: IHTTPSession,
        name: String,
    ): String? {
        val header = session.headers["cookie"] ?: return null
        return header
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }
    }

    private fun badRequest(message: String): Response = json(Response.Status.BAD_REQUEST, mapOf("error" to message))

    private fun forbidden(): Response = json(Response.Status.FORBIDDEN, mapOf("error" to "路径不在允许的存储卷内"))

    private fun json(
        status: Response.IStatus,
        body: Map<String, Any?>,
    ): Response =
        NanoHTTPD
            .newFixedLengthResponse(
                status,
                "application/json; charset=utf-8",
                body.entries.joinToString(prefix = "{", postfix = "}") { (key, value) ->
                    "\"${key.escapeJson()}\":${value.toJson()}"
                },
            ).apply {
                addHeader("Cache-Control", "no-store")
                addHeader("X-Content-Type-Options", "nosniff")
            }

    private fun Any?.toJson(): String =
        when (this) {
            null -> {
                "null"
            }

            is String -> {
                "\"${escapeJson()}\""
            }

            is Number, is Boolean -> {
                toString()
            }

            is Map<*, *> -> {
                entries.joinToString(prefix = "{", postfix = "}") { (key, value) ->
                    "\"${key.toString().escapeJson()}\":${value.toJson()}"
                }
            }

            is Iterable<*> -> {
                joinToString(prefix = "[", postfix = "]") { it.toJson() }
            }

            else -> {
                "\"${toString().escapeJson()}\""
            }
        }

    private fun String.escapeJson(): String =
        buildString {
            this@escapeJson.forEach { character ->
                when (character) {
                    '"' -> {
                        append("\\\"")
                    }

                    '\\' -> {
                        append("\\\\")
                    }

                    '\n' -> {
                        append("\\n")
                    }

                    '\r' -> {
                        append("\\r")
                    }

                    '\t' -> {
                        append("\\t")
                    }

                    else -> {
                        if (character.code < 0x20) {
                            append("\\u%04x".format(character.code))
                        } else {
                            append(character)
                        }
                    }
                }
            }
        }

    public companion object {
        public const val DEFAULT_PORT: Int = 8080
        public const val DEFAULT_MAX_UPLOAD_BYTES: Long = 4L * 1024 * 1024 * 1024

        private const val SESSION_COOKIE = "minitool_session"
        private const val SEARCH_LIMIT = 500
        private const val SEARCH_DEPTH = 8
    }
}
