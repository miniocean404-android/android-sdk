package com.miniocean404.sdk.player.ui.subtitle

import com.miniocean404.sdk.player.ui.subtitle.model.TimedTextObject

internal class SubtitleLoadSuccessResult {
    @JvmField
    var fileName: String? = null

    @JvmField
    var content: String? = null

    @JvmField
    var timedTextObject: TimedTextObject? = null

    @JvmField
    var subtitlePath: String? = null
}
