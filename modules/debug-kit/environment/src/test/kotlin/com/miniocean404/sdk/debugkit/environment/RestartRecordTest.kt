package com.miniocean404.sdk.debugkit.environment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RestartRecordTest {
    @Test
    fun onlyTheMatchingOperationCanCommitAfterTheNewProcessOpensResources() {
        val prepared = RestartRecord("a", 7, 8, RestartPhase.PREPARED)
        assertThrows(IllegalStateException::class.java) { prepared.advance("old", RestartPhase.QUIESCING) }
        assertThrows(IllegalStateException::class.java) { prepared.advance("a", RestartPhase.PENDING) }
        val stopped = prepared.advance("a", RestartPhase.QUIESCING)
        assertThrows(IllegalStateException::class.java) { stopped.cancel("a") }
        val pending = stopped.advance("a", RestartPhase.PENDING)
        assertEquals(7L, pending.activeVersion)
        val applying = pending.advance("a", RestartPhase.APPLYING)
        assertEquals(7L, applying.activeVersion)
        assertEquals(8L, applying.advance("a", RestartPhase.APPLIED).activeVersion)
        assertEquals(7L, prepared.cancel("a").activeVersion)
        assertThrows(IllegalStateException::class.java) { applying.advance("a", RestartPhase.APPLYING) }
    }
}
