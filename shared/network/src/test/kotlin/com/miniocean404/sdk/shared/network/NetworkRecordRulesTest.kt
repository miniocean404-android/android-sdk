package com.miniocean404.sdk.shared.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class NetworkRecordRulesTest {
    @Test
    fun `truncate keeps short body untouched`() {
        val result = truncateBody("hello", 512)
        assertEquals("hello", result.text)
        assertFalse(result.truncated)
    }

    @Test
    fun `truncate reports omitted bytes and marks truncated`() {
        val result = truncateBody("a".repeat(2000), 512)
        assertTrue(result.truncated)
        assertTrue(result.text.endsWith("字节"))
        assertTrue(result.text.startsWith("a".repeat(100)))
    }

    @Test
    fun `truncate does not split multi byte characters`() {
        val result = truncateBody("中".repeat(500), 512)
        assertTrue(result.truncated)
        assertTrue(result.text.substringBefore("\n").all { it == '中' })
    }

    @Test
    fun `retainRecentRecords keeps newest one thousand`() {
        val existing =
            (1..1000).map { index ->
                record(id = index.toLong(), startedAt = index.toLong())
            }
        val updated = retainRecentRecords(existing, record(id = 1001, startedAt = 1001))

        assertEquals(NETWORK_RECORD_LIMIT, updated.size)
        assertEquals(1001L, updated.first().id)
        assertFalse(updated.any { it.id == 1L })
    }

    @Test
    fun `retainRecentRecords rejects non positive limit`() {
        val error =
            runCatching {
                retainRecentRecords(emptyList(), record(id = 1, startedAt = 1), limit = 0)
            }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `failure stage maps known network errors`() {
        assertEquals(NetworkFailureStage.Dns, mapFailureStage(UnknownHostException("host")))
        assertEquals(NetworkFailureStage.Tls, mapFailureStage(SSLHandshakeException("tls")))
        assertEquals(NetworkFailureStage.AwaitResponse, mapFailureStage(SocketTimeoutException("timeout")))
        assertEquals(NetworkFailureStage.Connect, mapFailureStage(ConnectException("refused")))
        assertEquals(NetworkFailureStage.Unknown, mapFailureStage(IllegalStateException("x")))
    }

    @Test
    fun `redirect target resolves relative and absolute locations`() {
        assertEquals(
            "https://example.com/next",
            redirectTarget(302, "/next", "https://example.com/start"),
        )
        assertEquals(
            "https://other.test/path",
            redirectTarget(301, "https://other.test/path", "https://example.com/start"),
        )
        assertEquals(null, redirectTarget(200, "/next", "https://example.com/start"))
    }

    private fun record(
        id: Long,
        startedAt: Long,
    ): NetworkRecord =
        NetworkRecord(
            id = id,
            logicalRequestId = "logical-$id",
            method = "GET",
            url = "https://example.com/$id",
            requestHeaders = emptyList(),
            responseHeaders = emptyList(),
            requestBody = null,
            responseBody = null,
            requestBodyTruncated = false,
            responseBodyTruncated = false,
            statusCode = 200,
            durationMillis = 1,
            startedAtMillis = startedAt,
            redirectChain = emptyList(),
            retryCount = 0,
            attemptCount = 1,
            failureStage = null,
            errorMessage = null,
        )
}
