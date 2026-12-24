package com.miniocean404.sdk.infrastructure.auth

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import okhttp3.Cookie
import okhttp3.HttpUrl
import java.util.UUID

public class RequestCredentials internal constructor(
    public val token: String?,
    public val cookies: List<Cookie>,
)

public class SessionRefresh internal constructor(
    internal val key: SessionKey,
    internal val revision: String,
    public val refreshToken: String?,
)

/** Call on a worker thread when the host store performs synchronous I/O. */
public class PartitionedSessions(
    private val snapshot: EnvironmentSnapshot,
    private val store: SessionStore,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    public fun signIn(
        accountId: String,
        serviceId: String,
        session: SessionData,
    ) {
        val key = requireNotNull(keyFor(accountId, serviceId)) { "Service has no credential scope" }
        store.save(key, record(serviceId, session))
    }

    public fun sessionFor(
        accountId: String,
        serviceId: String,
    ): SessionData? = keyFor(accountId, serviceId)?.let(store::read)?.data?.takeIf { it.expiresAtMillis > nowMillis() }

    public fun credentialsFor(
        accountId: String,
        serviceId: String,
        url: HttpUrl,
    ): RequestCredentials? {
        val target = snapshot.services[serviceId]?.target?.url ?: return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        if (url.scheme != target.scheme || url.host != target.host || url.port != target.port) return null
        val prefix = target.encodedPath
        if (url.encodedPath != prefix && !url.encodedPath.startsWith(if (prefix.endsWith('/')) prefix else "$prefix/")) return null
        val session = sessionFor(accountId, serviceId) ?: return null
        if (!url.isHttps && !session.allowCleartextForTesting) return null
        val now = nowMillis()
        val cookies = session.cookies.filter { it.expiresAt > now && it.matches(url) }
        if (session.token == null && cookies.isEmpty()) return null
        return RequestCredentials(session.token, cookies)
    }

    public fun beginRefresh(
        accountId: String,
        serviceId: String,
    ): SessionRefresh? {
        val key = keyFor(accountId, serviceId) ?: return null
        val record = store.read(key) ?: return null
        return SessionRefresh(key, record.revision, record.data.refreshToken)
    }

    public fun finishRefresh(
        refresh: SessionRefresh,
        session: SessionData,
    ): Boolean {
        if (refresh.key.partitionKey != snapshot.partitionKey) return false
        return store.replace(refresh.key, refresh.revision, record(refresh.key.serviceId, session))
    }

    public fun signOut(accountId: String) {
        require(accountId.isNotBlank()) { "Missing account ID" }
        store.removeAccount(snapshot.partitionKey, accountId)
    }

    private fun keyFor(
        accountId: String,
        serviceId: String,
    ): SessionKey? {
        require(accountId.isNotBlank()) { "Missing account ID" }
        if (snapshot.services[serviceId]?.credentialScope == null) return null
        return SessionKey(snapshot.partitionKey, accountId, serviceId)
    }

    private fun record(
        serviceId: String,
        session: SessionData,
    ): StoredSession {
        require(
            snapshot
                .service(serviceId)
                .target.url.isHttps || session.allowCleartextForTesting,
        ) {
            "HTTP services require dedicated test credentials"
        }
        return StoredSession(UUID.randomUUID().toString(), session)
    }
}
