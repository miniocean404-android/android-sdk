package com.miniocean404.sdk.player

public enum class PlayerDecodeKind {
    HARDWARE,
    SOFTWARE,
    UNKNOWN,
    ;

    internal companion object {
        @JvmStatic
        fun decodeKindOf(
            codecName: String?,
            hardwareAccelerated: Boolean,
            softwareOnly: Boolean,
        ): PlayerDecodeKind {
            val name = codecName.orEmpty()
            if (name.isEmpty()) return UNKNOWN
            if (softwareOnly) return SOFTWARE
            if (isSoftwareCodecName(name)) return SOFTWARE
            if (hardwareAccelerated) return HARDWARE
            return UNKNOWN
        }

        private fun isSoftwareCodecName(name: String): Boolean =
            name.startsWith("c2.android.") ||
                name.startsWith("OMX.google.") ||
                name.startsWith("OMX.ffmpeg.") ||
                name.contains(".sw.") ||
                name.endsWith(".sw")

        /**
         * 视频解码器实际类型：MediaCodec 的视频解码器非软即硬，不依赖 API 29 的
         * isHardwareAccelerated 标志（低版本会拿不到）。ffmpeg 兜底渲染器不走 MediaCodec，不在此列。
         */
        @JvmStatic
        fun videoDecodeKindOf(
            codecName: String?,
            softwareOnly: Boolean,
        ): PlayerDecodeKind {
            val name = codecName.orEmpty()
            if (name.isEmpty()) return UNKNOWN
            if (softwareOnly || isSoftwareCodecName(name)) return SOFTWARE
            return HARDWARE
        }
    }
}
