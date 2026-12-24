package com.miniocean404.sdk.debugkit.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugNetworkRecordStoreTest {
    @Test
    fun `append enforces one thousand records`() {
        val persistence = InMemoryNetworkRecordPersistence()
        val store = DebugNetworkRecordStore(persistence)
        repeat(1005) { index ->
            store.append(sample(index.toLong()))
        }

        assertEquals(NETWORK_RECORD_LIMIT, store.records.value.size)
        assertEquals(
            1004L,
            store.records.value
                .first()
                .id,
        )
        assertFalse(store.records.value.any { it.id == 0L })
        assertEquals(NETWORK_RECORD_LIMIT, persistence.load().size)
    }

    @Test
    fun `disabling persistence clears records and stops collecting`() {
        val persistence = InMemoryNetworkRecordPersistence()
        val store = DebugNetworkRecordStore(persistence)
        store.append(sample(1))
        store.setPersistenceEnabled(false)
        store.append(sample(2))

        assertTrue(store.records.value.isEmpty())
        assertFalse(store.enabled.value)
        assertFalse(persistence.loadEnabled())
    }

    @Test
    fun `re-enabling persistence keeps empty state with newest records`() {
        val store = DebugNetworkRecordStore(InMemoryNetworkRecordPersistence())
        store.setPersistenceEnabled(false)
        store.setPersistenceEnabled(true)
        store.append(sample(3))

        assertEquals(1, store.records.value.size)
        assertEquals(
            3L,
            store.records.value
                .first()
                .id,
        )
    }

    @Test
    fun `body limit is clamped to supported range`() {
        val store = DebugNetworkRecordStore(InMemoryNetworkRecordPersistence())
        store.setBodyLimit(1)
        assertEquals(MIN_BODY_LIMIT_BYTES, store.bodyLimitBytes.value)
        store.setBodyLimit(MAX_BODY_LIMIT_BYTES * 2)
        assertEquals(MAX_BODY_LIMIT_BYTES, store.bodyLimitBytes.value)
    }

    @Test
    fun `clear removes records from memory and disk`() {
        val persistence = InMemoryNetworkRecordPersistence()
        val store = DebugNetworkRecordStore(persistence)
        store.append(sample(1))
        store.clear()

        assertTrue(store.records.value.isEmpty())
        assertTrue(persistence.load().isEmpty())
    }

    private fun sample(id: Long): NetworkRecord =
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
            startedAtMillis = id,
            redirectChain = emptyList(),
            retryCount = 0,
            attemptCount = 1,
            failureStage = null,
            errorMessage = null,
        )
}
