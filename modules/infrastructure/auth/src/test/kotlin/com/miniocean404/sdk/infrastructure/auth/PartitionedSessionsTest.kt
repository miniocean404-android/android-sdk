package com.miniocean404.sdk.infrastructure.auth

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import okhttp3.Cookie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartitionedSessionsTest {
    private val store = MemoryStore()
    private val address = ServiceAddress.parse("https://api.example.test/users")
    private val other = ServiceAddress.parse("https://other.example.test/users")

    private fun sessions(
        target: ServiceAddress = address,
        identity: String = "device-a",
        environment: String = "prod",
    ): PartitionedSessions {
        val binding = ServiceBinding(address, target, "user", allowCleartext = !target.url.isHttps)
        val services = mapOf("api" to binding, "other" to ServiceBinding(other, other, "user"))
        return PartitionedSessions(EnvironmentSnapshot(environment, services, identity), store) { 1000L }
    }

    @Test
    fun eachHopUsesOnlyTheSignedInAccountAndMatchingTarget() {
        val sessions = sessions()
        val cookie =
            Cookie
                .Builder()
                .domain("example.test")
                .name("sid")
                .value("a")
                .path("/users")
                .build()
        val expired =
            Cookie
                .Builder()
                .domain("example.test")
                .name("old")
                .value("a")
                .expiresAt(900)
                .build()
        sessions.signIn("alice", "api", SessionData("alice-token", 2000, cookies = listOf(cookie, expired), userInfo = "Alice"))
        sessions.signIn("bob", "api", SessionData("bob-token", 2000))
        val url =
            address.url
                .newBuilder()
                .addPathSegment("profile")
                .build()
        val credentials = sessions.credentialsFor("alice", "api", url)!!
        assertEquals("alice-token", credentials.token)
        assertEquals(listOf(cookie), credentials.cookies)
        assertEquals("bob-token", sessions.credentialsFor("bob", "api", url)?.token)
        assertNull(sessions.credentialsFor("alice", "api", other.url))
        assertNull(sessions.credentialsFor("alice", "other", other.url))
        assertNull(sessions.credentialsFor("alice", "api", url.newBuilder().encodedPath("/users2").build()))
    }

    @Test
    fun switchingBackRestoresOnlyALiveSessionForThatPartition() {
        val original = sessions()
        original.signIn("alice", "api", SessionData("original", 2000, userInfo = "Alice"))
        val custom = sessions(target = other)
        val http = sessions(target = address.withScheme("http"))
        val otherDevice = sessions(identity = "device-b")
        val staging = sessions(environment = "staging")
        for (isolated in listOf(custom, http, otherDevice, staging)) {
            assertNull(isolated.sessionFor("alice", "api"))
            assertNull(isolated.beginRefresh("alice", "api"))
        }
        http.signIn("alice", "api", SessionData("test-only", 2000, allowCleartextForTesting = true))
        assertEquals("test-only", http.credentialsFor("alice", "api", address.withScheme("http").url)?.token)
        assertEquals("Alice", sessions().sessionFor("alice", "api")?.userInfo)
        original.signIn("alice", "api", SessionData("expired", 999))
        assertNull(sessions().credentialsFor("alice", "api", address.url))
    }

    @Test
    fun refreshCannotReplaceAnotherPartitionOrARecreatedSession() {
        val original = sessions()
        val staging = sessions(environment = "staging")
        original.signIn("alice", "api", SessionData("a", 900, refreshToken = "refresh-a"))
        original.signIn("bob", "api", SessionData("b", 2000))
        staging.signIn("alice", "api", SessionData("staging", 2000))
        val expired = original.beginRefresh("alice", "api")!!
        assertEquals("refresh-a", expired.refreshToken)
        val renewed = SessionData("renewed", 2000)
        assertFalse(staging.finishRefresh(expired, renewed))
        assertTrue(original.finishRefresh(expired, renewed))
        assertFalse(original.finishRefresh(expired, renewed))
        val pending = original.beginRefresh("alice", "api")!!
        original.signOut("alice")
        assertNull(original.sessionFor("alice", "api"))
        original.signIn("alice", "api", SessionData("new-login", 2000))
        assertFalse(original.finishRefresh(pending, renewed))
        assertEquals("new-login", original.sessionFor("alice", "api")?.token)
        assertEquals("b", original.sessionFor("bob", "api")?.token)
        assertEquals("staging", staging.sessionFor("alice", "api")?.token)
    }

    private class MemoryStore : SessionStore {
        private val entries = mutableMapOf<SessionKey, StoredSession>()

        override fun read(key: SessionKey): StoredSession? = entries[key]

        override fun save(
            key: SessionKey,
            session: StoredSession,
        ) {
            entries[key] = session
        }

        override fun replace(
            key: SessionKey,
            revision: String,
            session: StoredSession,
        ): Boolean {
            if (entries[key]?.revision != revision) return false
            save(key, session)
            return true
        }

        override fun removeAccount(
            partitionKey: String,
            accountId: String,
        ) {
            entries.keys.removeAll { it.partitionKey == partitionKey && it.accountId == accountId }
        }
    }
}
