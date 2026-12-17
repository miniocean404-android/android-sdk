package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.port.DanmakuGateway
import com.miniocean404.sdk.player.port.ProgressGateway
import com.miniocean404.sdk.player.port.SourceGateway

public object PlayerGateways {
    @Volatile
    public var source: SourceGateway? = null

    @Volatile
    public var progress: ProgressGateway? = null

    @Volatile
    public var danmaku: DanmakuGateway? = null

    public fun source(): SourceGateway {
        val gateway = source
        requireNotNull(gateway) { "PlayerGateways.source not bound" }
        return gateway
    }

    public fun progress(): ProgressGateway {
        val gateway = progress
        requireNotNull(gateway) { "PlayerGateways.progress not bound" }
        return gateway
    }

    public fun danmaku(): DanmakuGateway {
        val gateway = danmaku
        requireNotNull(gateway) { "PlayerGateways.danmaku not bound" }
        return gateway
    }
}
