package com.miniocean404.sdk.player.engine.iso

import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys

internal object IsoSettings {
    fun lpcmEnabled(): Boolean = PlayerKv.get(PlayerKvKeys.ISO_LPCM, PlayerKvKeys.ISO_LPCM_DEFAULT)

    fun setLpcmEnabled(value: Boolean) {
        PlayerKv.put(PlayerKvKeys.ISO_LPCM, value)
    }

    fun trueHdCoreEnabled(): Boolean = PlayerKv.get(PlayerKvKeys.ISO_TRUEHD_CORE, PlayerKvKeys.ISO_TRUEHD_CORE_DEFAULT)

    fun setTrueHdCoreEnabled(value: Boolean) {
        PlayerKv.put(PlayerKvKeys.ISO_TRUEHD_CORE, value)
    }

    fun pgsEnabled(): Boolean = PlayerKv.get(PlayerKvKeys.ISO_PGS, PlayerKvKeys.ISO_PGS_DEFAULT)

    fun setPgsEnabled(value: Boolean) {
        PlayerKv.put(PlayerKvKeys.ISO_PGS, value)
    }
}
