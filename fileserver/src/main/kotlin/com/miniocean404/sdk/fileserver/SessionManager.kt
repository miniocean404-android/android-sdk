package com.miniocean404.sdk.fileserver

import java.security.SecureRandom
import java.util.Base64

/**
 * 浏览器会话状态。
 */
public enum class SessionState {
    PendingConfirmation,
    Approved,
}

/**
 * 单个浏览器会话。令牌只通过 HttpOnly Cookie 传输。
 */
public data class BrowserSession(
    val token: String,
    val ip: String,
    val createdAtMillis: Long,
    val lastSeenMillis: Long,
    val state: SessionState,
    val passwordVerified: Boolean = true,
)

/**
 * App 内二次确认待办，供界面展示来源 IP。
 */
public data class PendingAccess(
    val token: String,
    val ip: String,
    val createdAtMillis: Long,
)

/**
 * 会话管理。密码关闭且二次确认关闭时，首次访问自动批准。
 */
public class SessionManager(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val sessions = LinkedHashMap<String, BrowserSession>()
    private val random = SecureRandom()

    /**
     * 取得或创建会话。
     *
     * @param existingToken Cookie 中的令牌
     * @param ip 请求来源
     * @param confirmationRequired 是否要求 App 内二次确认
     * @returns 会话；令牌无效时创建新会话
     */
    @Synchronized
    public fun touch(
        existingToken: String?,
        ip: String,
        confirmationRequired: Boolean,
        passwordVerified: Boolean = true,
    ): BrowserSession = touch(existingToken, ip, confirmationRequired, forceNew = false, passwordVerified = passwordVerified)

    /**
     * 取得或创建会话，可在登录成功后强制换发新令牌，防止会话固定攻击。
     *
     * @param existingToken Cookie 中的令牌
     * @param ip 请求来源
     * @param confirmationRequired 是否要求 App 内二次确认
     * @param forceNew 是否忽略旧令牌并创建新会话
     */
    @Synchronized
    public fun touch(
        existingToken: String?,
        ip: String,
        confirmationRequired: Boolean,
        forceNew: Boolean,
        passwordVerified: Boolean = true,
    ): BrowserSession {
        val now = clock()
        pruneExpired(now)
        val existing = if (forceNew) null else existingToken?.let { sessions[it] }
        if (existing != null) {
            val updated = existing.copy(lastSeenMillis = now, ip = ip)
            sessions[existing.token] = updated
            return updated
        }
        existingToken?.let { sessions.remove(it) }
        val token = newToken()
        val session =
            BrowserSession(
                token = token,
                ip = ip,
                createdAtMillis = now,
                lastSeenMillis = now,
                state = if (confirmationRequired) SessionState.PendingConfirmation else SessionState.Approved,
                passwordVerified = passwordVerified,
            )
        sessions[token] = session
        return session
    }

    /**
     * 批准一个待确认会话。
     */
    @Synchronized
    public fun approve(token: String): Boolean {
        val session = sessions[token] ?: return false
        sessions[token] = session.copy(state = SessionState.Approved, lastSeenMillis = clock())
        return true
    }

    /**
     * 拒绝并移除一个待确认会话。
     */
    @Synchronized
    public fun deny(token: String): Boolean {
        val removed = sessions.remove(token) ?: return false
        return removed.state == SessionState.PendingConfirmation
    }

    /**
     * 列出所有待确认请求，按创建时间从新到旧。
     */
    @Synchronized
    public fun pending(): List<PendingAccess> {
        pruneExpired(clock())
        return sessions.values
            .filter { it.state == SessionState.PendingConfirmation }
            .sortedByDescending { it.createdAtMillis }
            .map { PendingAccess(it.token, it.ip, it.createdAtMillis) }
    }

    /**
     * 判断令牌当前是否允许访问文件。
     */
    @Synchronized
    public fun isApproved(token: String?): Boolean = token != null && sessions[token]?.state == SessionState.Approved

    /**
     * 判断会话是否已通过密码验证。
     */
    @Synchronized
    public fun isPasswordVerified(token: String?): Boolean = token != null && sessions[token]?.passwordVerified == true

    /**
     * 查找某来源最近创建的会话，用于登录后下发新 Cookie。
     */
    @Synchronized
    public fun findByIp(ip: String): BrowserSession? = sessions.values.filter { it.ip == ip }.maxByOrNull { it.createdAtMillis }

    /**
     * 撤销全部会话。更改密码或关闭二次确认后调用。
     */
    @Synchronized
    public fun revokeAll(): Unit = sessions.clear()

    /**
     * 放行所有待确认会话。关闭 App 内二次确认后调用。
     */
    @Synchronized
    public fun approveAll() {
        sessions.entries.forEach { (token, session) ->
            sessions[token] = session.copy(state = SessionState.Approved)
        }
    }

    /**
     * 撤销单个会话。
     */
    @Synchronized
    public fun revoke(token: String) {
        sessions.remove(token)
    }

    private fun pruneExpired(now: Long) {
        val cutoff = now - SESSION_TTL_MILLIS
        sessions.values.removeAll { it.lastSeenMillis < cutoff }
    }

    private fun newToken(): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    public companion object {
        public const val SESSION_TTL_MILLIS: Long = 24L * 60 * 60 * 1000
    }
}
