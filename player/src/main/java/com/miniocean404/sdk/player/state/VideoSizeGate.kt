package com.miniocean404.sdk.player.state

public class VideoSizeGate {
    public companion object {
        public const val UNKNOWN: String = "0 X 0"

        internal fun format(
            width: Int,
            height: Int,
        ): String = "$width X $height"

        internal fun qualityTag(
            width: Int,
            height: Int,
        ): String {
            val short = minOf(width, height)
            return when {
                short >= 2160 -> "2160P"
                short >= 1440 -> "1440P"
                short >= 1080 -> "1080P"
                short >= 720 -> "720P"
                short >= 480 -> "480P"
                short >= 360 -> "360P"
                short >= 240 -> "240P"
                else -> "144P"
            }
        }
    }

    private var awaitingNewSession = false
    private var kernelContentReplaced = false
    private var priorWidth = 0
    private var priorHeight = 0

    public fun onNewSession(
        kernelWidth: Int,
        kernelHeight: Int,
    ): String {
        awaitingNewSession = true
        kernelContentReplaced = false
        priorWidth = kernelWidth
        priorHeight = kernelHeight
        return UNKNOWN
    }

    public fun onKernelContentReplaced() {
        kernelContentReplaced = true
    }

    public fun textFor(
        kernelWidth: Int,
        kernelHeight: Int,
    ): String {
        if (isPreviousSessionValue(kernelWidth, kernelHeight)) return UNKNOWN
        awaitingNewSession = false
        return if (kernelWidth > 0 && kernelHeight > 0) format(kernelWidth, kernelHeight) else UNKNOWN
    }

    public fun qualityFor(
        kernelWidth: Int,
        kernelHeight: Int,
    ): String {
        if (isPreviousSessionValue(kernelWidth, kernelHeight)) return ""
        return if (kernelWidth > 0 && kernelHeight > 0) {
            qualityTag(kernelWidth, kernelHeight)
        } else {
            ""
        }
    }

    private fun isPreviousSessionValue(
        width: Int,
        height: Int,
    ): Boolean = awaitingNewSession && !kernelContentReplaced && width == priorWidth && height == priorHeight
}
