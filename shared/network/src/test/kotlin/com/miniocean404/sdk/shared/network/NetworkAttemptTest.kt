package com.miniocean404.sdk.shared.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkAttemptTest {
    @Test
    fun `redirect chain only keeps redirect hops`() {
        val attempts =
            listOf(
                NetworkAttempt("https://example.com/start", 302, null),
                NetworkAttempt("https://example.com/next", 200, null, isRedirectHop = true),
                NetworkAttempt("https://example.com/final", 200, null, isRedirectHop = true),
            )

        assertEquals(
            listOf("https://example.com/next", "https://example.com/final"),
            redirectChainOf(attempts),
        )
    }

    @Test
    fun `retry count is attempts minus one`() {
        assertEquals(0, retryCountOf(listOf(NetworkAttempt("https://a", 200, null))))
        assertEquals(
            2,
            retryCountOf(
                listOf(
                    NetworkAttempt("https://a", null, NetworkFailureStage.Connect),
                    NetworkAttempt("https://a", null, NetworkFailureStage.Connect),
                    NetworkAttempt("https://a", 200, null),
                ),
            ),
        )
    }

    @Test
    fun `failure stage uses last attempt`() {
        val attempts =
            listOf(
                NetworkAttempt("https://a", null, NetworkFailureStage.Connect),
                NetworkAttempt("https://a", 200, null),
            )
        assertNull(failureStageOf(attempts))
        assertEquals(
            NetworkFailureStage.AwaitResponse,
            failureStageOf(attempts + NetworkAttempt("https://a", null, NetworkFailureStage.AwaitResponse)),
        )
    }
}
