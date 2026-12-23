package com.miniocean404.sdk.infrastructure.environment

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class EnvironmentStartupTest {
    @Test
    fun providerAndBusinessAwaitTheSameResultWhicheverStartsFirst() =
        runBlocking {
            for (providerFirst in listOf(true, false)) {
                val gate = CompletableDeferred<Unit>()
                val calls = AtomicInteger()
                val expected = EnvironmentSnapshot("host", emptyMap(), "device")
                val startup =
                    EnvironmentStartup {
                        calls.incrementAndGet()
                        gate.await()
                        expected
                    }
                if (providerFirst) startup.start()
                val business = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { startup.await() }
                startup.start()
                assertThrows(IllegalStateException::class.java) { startup.requireReady() }
                gate.complete(Unit)
                assertSame(expected, business.await())
                assertSame(expected, startup.requireReady())
                assertEquals(1, calls.get())
            }
        }
}
