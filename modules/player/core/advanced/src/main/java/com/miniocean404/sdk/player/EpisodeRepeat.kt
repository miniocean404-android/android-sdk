package com.miniocean404.sdk.player

public enum class EpisodeRepeat {
    Single,
    List,
    Off,
    ;

    internal fun nextIndex(
        current: Int,
        count: Int,
    ): Int? {
        require(current in 0 until count)
        return when (this) {
            Single -> current
            List -> (current + 1) % count
            Off -> (current + 1).takeIf { it < count }
        }
    }
}
