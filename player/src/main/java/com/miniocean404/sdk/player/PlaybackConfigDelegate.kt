package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.PlaybackAttemptState
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.PlayerKv
import com.miniocean404.sdk.player.PlayerKvKeys
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.model.PlaybackMedia
import com.miniocean404.sdk.player.model.SourceInfo
import org.json.JSONObject

internal class PlaybackConfigDelegate(
    private val host: Host,
) {
    internal interface Host {
        fun vod(): PlaybackMedia?

        fun source(): SourceInfo?

        fun playerCfg(): JSONObject?

        fun setPlayerCfg(cfg: JSONObject)

        fun commitPlayerCfg(
            mutate: (JSONObject) -> Unit,
            persist: Boolean,
        ): Boolean

        fun attemptState(): PlaybackAttemptState

        fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState)
    }

    fun initPlayerCfg() {
        val cfg =
            try {
                JSONObject(requireNotNull(host.vod()).playerCfg)
            } catch (th: Throwable) {
                JSONObject()
            }
        try {
            if (!cfg.has("pl")) {
                val source = host.source()
                val sourcePlayerType = if (source == null) -1 else source.playerType
                cfg.put("pl", if (sourcePlayerType == -1) PlayerKv.get(PlayerKvKeys.PLAY_TYPE, 2) else sourcePlayerType)
            }
            val configuredType = cfg.optInt("pl", 2)
            if (configuredType == 0 || configuredType == 1 || !PlayerHelper.getPlayerExist(configuredType)) {
                cfg.put("pl", 2)
            }
            cfg.put("pr", PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1))
            if (cfg.optInt("exoSet", 0) == 0) {
                cfg.put("exo", PlayerKv.get(PlayerKvKeys.EXO_DECODE, "硬解码")) // i18n: keep
            }
            if (!cfg.has("sc")) {
                cfg.put("sc", PlayerKv.get(PlayerKvKeys.PLAY_SCALE, 0))
            }
            if (!cfg.has("sp")) {
                cfg.put("sp", 1.0f)
            }
            if (!cfg.has("st")) {
                cfg.put("st", 0)
            }
            if (!cfg.has("et")) {
                cfg.put("et", 0)
            }
        } catch (th: Throwable) {
            PlayerLog.d("PlaybackController", "initPlayerCfg fill-up failed, keep parsed part")
        }
        host.setPlayerCfg(cfg)
    }

    fun setAllowSwitchPlayer(allow: Boolean) {
        host.updateAttemptState {
            if (allow) it.copy(allowSwitchPlayer = true) else it.copy(allowSwitchPlayer = false, autoSwitchedPlayerType = -1)
        }
    }

    fun setAllowDecodeFallback(allow: Boolean) {
        if (allow) return
        host.updateAttemptState { it.copy(hasAutoSwitchedDecode = true, autoSwitchedDecodeOld = null) }
    }

    fun playerCfgForPersist(): JSONObject? {
        val cfg = host.playerCfg() ?: return null
        return try {
            val copy = JSONObject(cfg.toString())
            val st = host.attemptState()
            if (st.autoSwitchedPlayerType >= 0) {
                copy.put("pl", st.autoSwitchedPlayerType)
            }
            if (st.autoSwitchedDecodeOld != null) {
                copy.put(st.autoSwitchedDecodeKey, st.autoSwitchedDecodeOld)
            }
            copy
        } catch (th: Throwable) {
            cfg
        }
    }

    fun syncOnTakeover() {
        val cfg = host.playerCfg() ?: return
        val render = PlayerKv.get(PlayerKvKeys.PLAY_RENDER, 1)
        val active = cfg.optString("exo", "")
        val global = if (cfg.optInt("exoSet", 0) == 0) PlayerKv.get(PlayerKvKeys.EXO_DECODE, "硬解码") else null // i18n: keep
        val state = host.attemptState()
        val decode = state.decodeForTakeover(active, global)
        if (decode.state !== state) host.updateAttemptState { decode.state }
        if (cfg.optInt("pr", 1) == render && active == decode.value) return
        host.commitPlayerCfg(
            {
                it.put("pr", render)
                if (active != decode.value) it.put("exo", decode.value)
            },
            persist = false,
        )
    }

    fun syncDecodeFromGlobal() {
        val cfg = host.playerCfg() ?: return
        val st = host.attemptState()
        val autoExo = st.autoSwitchedDecodeOld != null && "exo" == st.autoSwitchedDecodeKey
        if (cfg.optInt("exoSet", 0) != 0 || autoExo) return
        val global = PlayerKv.get(PlayerKvKeys.EXO_DECODE, "硬解码") // i18n: keep
        if (cfg.optString("exo", "") == global) return
        host.commitPlayerCfg({ it.put("exo", global) }, false)
    }
}
