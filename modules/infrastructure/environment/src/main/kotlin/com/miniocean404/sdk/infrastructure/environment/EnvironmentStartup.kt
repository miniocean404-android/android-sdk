package com.miniocean404.sdk.infrastructure.environment

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async

public class EnvironmentStartup(
    start: suspend () -> EnvironmentSnapshot,
) {
    private val result = CoroutineScope(Dispatchers.IO).async(start = CoroutineStart.LAZY) { start() }

    public fun start() {
        result.start()
    }

    public suspend fun await(): EnvironmentSnapshot = result.await()

    @OptIn(ExperimentalCoroutinesApi::class)
    public fun requireReady(): EnvironmentSnapshot {
        check(result.isCompleted) { "Environment is not ready; await startup before accessing business resources" }
        return result.getCompleted()
    }
}

public interface EnvironmentOwner {
    public val environmentStartup: EnvironmentStartup
}
