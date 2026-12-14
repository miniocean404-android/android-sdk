package com.miniocean404.sdk.shared.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurlBuilderTest {
    @Test
    fun `get request quotes url and headers`() {
        val record =
            sample(
                method = "GET",
                url = "https://example.com/api?q=1&lang=zh",
                headers = listOf(NetworkHeader("Authorization", "Bearer token")),
            )
        val curl = buildCurl(record)

        assertTrue(curl.startsWith("curl "))
        assertTrue(curl.contains("-H 'Authorization: Bearer token'"))
        assertTrue(curl.contains("'https://example.com/api?q=1&lang=zh'"))
        assertTrue(!curl.contains("-X"))
    }

    @Test
    fun `post request includes method and body`() {
        val curl =
            buildCurl(
                sample(
                    method = "POST",
                    body = """{"name":"O'Reilly"}""",
                ),
            )

        assertTrue(curl.contains("-X 'POST'"))
        assertTrue(curl.contains("--data-raw"))
        assertTrue(curl.contains("O'\\''Reilly"))
    }

    @Test
    fun `single quotes are escaped for posix shells`() {
        assertEquals("'a'\\''b'", quoteForShell("a'b"))
        assertEquals("''", quoteForShell(""))
    }

    @Test
    fun `truncated request body is copied without marker`() {
        val curl =
            buildCurl(
                sample(
                    method = "POST",
                    body = "payload\n… 已截断 10 字节",
                    requestTruncated = true,
                ),
            )
        assertTrue(curl.contains("'payload'"))
        assertTrue(!curl.contains("已截断"))
    }

    @Test
    fun `header newline is preserved inside quoted value`() {
        val curl =
            buildCurl(
                sample(
                    headers = listOf(NetworkHeader("X-Test", "line1\nline2")),
                ),
            )
        assertTrue(curl.contains("-H 'X-Test: line1\nline2'"))
    }

    private fun sample(
        method: String = "GET",
        url: String = "https://example.com",
        headers: List<NetworkHeader> = emptyList(),
        body: String? = null,
        requestTruncated: Boolean = false,
    ): NetworkRecord =
        NetworkRecord(
            id = 1,
            logicalRequestId = "logical",
            method = method,
            url = url,
            requestHeaders = headers,
            responseHeaders = emptyList(),
            requestBody = body,
            responseBody = null,
            requestBodyTruncated = requestTruncated,
            responseBodyTruncated = false,
            statusCode = 200,
            durationMillis = 12,
            startedAtMillis = 1,
            redirectChain = emptyList(),
            retryCount = 0,
            attemptCount = 1,
            failureStage = null,
            errorMessage = null,
        )
}
