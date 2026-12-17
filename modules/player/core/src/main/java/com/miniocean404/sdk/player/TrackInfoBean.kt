package com.miniocean404.sdk.player

import androidx.media3.common.Format

public class TrackInfoBean {
    @JvmField
    public var trackId: Int = 0

    @JvmField
    public var renderId: Int = 0

    @JvmField
    public var trackGroupId: Int = 0

    @JvmField
    public var name: String? = null

    @JvmField
    public var language: String? = null

    @JvmField
    internal var groupIndex: Int = 0

    @JvmField
    internal var index: Int = 0

    @JvmField
    public var selected: Boolean = false

    @JvmField
    internal var bitmapSubtitle: Boolean = false

    @JvmField
    internal var type: Int = 0

    @JvmField
    public var formatKey: String? = null

    public var format: Format? = null
    public var supported: Boolean = true
}
