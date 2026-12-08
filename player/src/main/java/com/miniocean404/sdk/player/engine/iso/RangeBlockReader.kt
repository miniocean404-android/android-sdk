package com.miniocean404.sdk.player.engine.iso

internal fun interface RangeBlockReader {
    fun read(
        start: Long,
        length: Int,
    ): ByteArray
}
