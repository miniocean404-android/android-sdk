package com.miniocean404.sdk.player

public data class VideoCodecInfo(
    val decoderName: String = "",
    val kind: PlayerDecodeKind = PlayerDecodeKind.UNKNOWN,
    val generation: Int = 0,
)

public interface VideoCodecObserver {
    public fun onCodecInitialized(
        name: String,
        kind: PlayerDecodeKind,
    )

    public fun onCodecReleased()

    public val codecInfo: VideoCodecInfo
}
