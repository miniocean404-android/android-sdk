package com.miniocean404.sdk.infrastructure.auth

import okhttp3.Cookie
import java.util.Collections

public data class SessionKey(
    public val partitionKey: String,
    public val accountId: String,
    public val serviceId: String,
)

/** Host-owned credentials. Only explicitly designated test credentials may travel over HTTP. */
public class SessionData(
    public val token: String?,
    public val expiresAtMillis: Long,
    cookies: List<Cookie> = emptyList(),
    public val userInfo: String? = null,
    public val refreshToken: String? = null,
    public val allowCleartextForTesting: Boolean = false,
) {
    public val cookies: List<Cookie> = Collections.unmodifiableList(cookies.toList())
}

public class StoredSession(
    public val revision: String,
    public val data: SessionData,
)

/** Host-provided persistent store. All mutations must be atomic, including across store instances. */
public interface SessionStore {
    public fun read(key: SessionKey): StoredSession?

    public fun save(
        key: SessionKey,
        session: StoredSession,
    )

    /** Replace only an existing record with this exact revision, returning whether it was replaced. */
    public fun replace(
        key: SessionKey,
        revision: String,
        session: StoredSession,
    ): Boolean

    public fun removeAccount(
        partitionKey: String,
        accountId: String,
    )
}
