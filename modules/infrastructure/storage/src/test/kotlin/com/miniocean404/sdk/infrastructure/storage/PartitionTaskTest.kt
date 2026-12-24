package com.miniocean404.sdk.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

internal class PartitionTaskTest {
    @Test
    fun skipsBeforeUsingCredentialsOrBeforeWritingAndRecordsTheStage() =
        runBlocking {
            var current = "b"
            val events = mutableListOf<String>()

            suspend fun run() =
                runPartitionTask(
                    "a",
                    { current },
                    { events.add(it.name) },
                    { key ->
                        events.add("execute:$key")
                        current = "b"
                        7
                    },
                    { _, _ -> error("Stale write") },
                )
            run()
            current = "a"
            run()
            assertEquals(listOf("SKIPPED_BEFORE_EXECUTION", "execute:a", "SKIPPED_BEFORE_WRITE"), events)
        }
}
