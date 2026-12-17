package com.miniocean404.sdk.player.engine

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import com.miniocean404.sdk.player.PlayerDecodeKind

public object AudioDecoderLookup {
    private const val FFMPEG_PREFIX = "ffmpeg."
    private const val FFMPEG_SUFFIX = ".decoder"

    private val codecList: MediaCodecList? by lazy {
        runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS) }.getOrNull()
    }

    internal fun choiceFor(format: Format?): AudioCodecChoice? {
        val mime = format?.sampleMimeType?.takeIf { it.isNotEmpty() } ?: return null
        if (!MimeTypes.isAudio(mime)) return null
        val mediaFormat = MediaFormat.createAudioFormat(mime, format.sampleRate, format.channelCount)
        val candidates = codecList?.codecInfos?.filter { it.isAudioDecoderFor(mediaFormat) }.orEmpty()
        if (candidates.isEmpty()) return null
        val info =
            candidates.firstOrNull { codec ->
                val hardwareAccelerated =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        codec.isHardwareAcceleratedCompat()
                    } else {
                        false
                    }
                val softwareOnly =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        codec.isSoftwareOnlyCompat()
                    } else {
                        false
                    }
                PlayerDecodeKind.decodeKindOf(codec.name, hardwareAccelerated, softwareOnly) == PlayerDecodeKind.HARDWARE
            } ?: candidates.first()
        val hardwareAccelerated =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAcceleratedCompat()
            } else {
                false
            }
        val softwareOnly =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isSoftwareOnlyCompat()
            } else {
                false
            }
        return AudioCodecChoice(
            name = info.name,
            hardwareAccelerated = hardwareAccelerated,
            softwareOnly = softwareOnly,
        )
    }

    internal fun decodeKind(format: Format?): Pair<String, PlayerDecodeKind>? {
        val choice = choiceFor(format) ?: return null
        return choice.name to
            PlayerDecodeKind.decodeKindOf(
                choice.name,
                choice.hardwareAccelerated,
                choice.softwareOnly,
            )
    }

    public fun guessChoice(format: Format?): Pair<AudioCodecChoice, Boolean>? {
        extensionChoice(format)?.let { return it to true }
        val predicted = choiceFor(format) ?: return null
        return predicted to false
    }

    private fun extensionChoice(format: Format?): AudioCodecChoice? {
        val mime = format?.sampleMimeType?.takeIf { it.isNotEmpty() } ?: return null
        if (!MimeTypes.isAudio(mime)) return null
        val available = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
        if (!available) return null
        val supported = runCatching { FfmpegLibrary.supportsFormat(mime) }.getOrDefault(false)
        if (!supported) return null
        return AudioCodecChoice(
            name = FFMPEG_PREFIX + mime.substringAfter('/') + FFMPEG_SUFFIX,
            hardwareAccelerated = false,
            softwareOnly = true,
        )
    }

    private fun MediaCodecInfo.isAudioDecoderFor(format: MediaFormat): Boolean {
        if (isEncoder) return false
        val caps =
            runCatching { getCapabilitiesForType(format.getString(MediaFormat.KEY_MIME)) }.getOrNull()
                ?: return false
        if (caps.colorFormats.isNotEmpty()) return false
        return runCatching { caps.isFormatSupported(format) }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun MediaCodecInfo.isHardwareAcceleratedCompat(): Boolean = isHardwareAccelerated

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun MediaCodecInfo.isSoftwareOnlyCompat(): Boolean = isSoftwareOnly
}
