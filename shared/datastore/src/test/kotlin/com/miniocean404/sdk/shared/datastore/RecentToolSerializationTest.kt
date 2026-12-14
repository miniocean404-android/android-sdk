package com.miniocean404.sdk.shared.datastore

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentToolSerializationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `recent tool round trips`() {
        val entries = listOf(RecentTool("QrCode", 42L), RecentTool("Player", 7L))

        val decoded = json.decodeFromString<List<RecentTool>>(json.encodeToString(entries))

        assertEquals(entries, decoded)
    }

    @Test
    fun `unknown keys are ignored`() {
        val decoded =
            json.decodeFromString<List<RecentTool>>(
                """[{"toolId":"QrCode","usedAtMillis":1,"futureField":true}]""",
            )

        assertEquals(listOf(RecentTool("QrCode", 1L)), decoded)
    }
}
