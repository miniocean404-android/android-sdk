package com.miniocean404.sdk.gallery

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

internal data class MotionClip(
    val offset: Long,
    val length: Long,
)

internal data class PhotoMetadata(
    val clip: MotionClip?,
    val hdr: Boolean,
    val header: String,
    val tail: String,
)

private const val BLOCK = 128 * 1024
private val videoLength = Regex("""(?:MicroVideoOffset|MediaDataOffset|Item:Length)\s*=\s*["'](\d{1,18})["']""")
private val appleId = Regex("""(?i)[a-f\d]{8}-(?:[a-f\d]{4}-){3}[a-f\d]{12}""")
private val vivoId = Regex(""""com.android.camera.livephoto"\s*:\s*"([a-zA-Z0-9_-]{8,64})"""")

private fun FileChannel.readAt(
    offset: Long,
    length: Int,
): ByteBuffer {
    val buffer = ByteBuffer.allocate(length)
    while (buffer.hasRemaining()) {
        if (read(buffer, offset + buffer.position()) <= 0) throw EOFException("读取媒体时文件已变化，请刷新相册")
    }
    buffer.rewind()
    return buffer
}

private fun FileChannel.text(
    offset: Long,
    length: Int,
): String = String(readAt(offset, length).array(), Charsets.ISO_8859_1)

internal suspend fun FileChannel.inspectPhoto(): PhotoMetadata {
    val size = size()
    val header = text(0, minOf(size, BLOCK.toLong()).toInt())
    val tail = if (size <= BLOCK) header else text(size - 2048, 2048)
    val hdr = "GainMap" in header || "hdrgm:Version" in header || "hdrgainmap" in header || "urn:iso:std:iso:ts:21496" in header
    val clip =
        when {
            header.startsWith("\u00ff\u00d8") || header.startsWith("ftyp", 4) -> findMotionClip(header, tail, size)
            else -> null
        }
    return PhotoMetadata(clip, hdr, header, tail)
}

internal fun FileChannel.isCompanion(photo: PhotoMetadata): Boolean {
    val n = minOf(size(), BLOCK.toLong()).toInt()
    val video = text(0, n) + if (size() > n) text(size() - n, n) else ""
    if ("com.apple.quicktime.content.identifier" in video) {
        return appleId.findAll(photo.header).any { video.contains(it.value, ignoreCase = true) }
    }
    val id = vivoId.find(photo.tail)?.groupValues?.get(1)
    return id != null && id in video
}

private suspend fun FileChannel.findMotionClip(
    header: String,
    tail: String,
    size: Long,
): MotionClip? {
    // 优先使用 XMP 目录，三星可能另有一个更靠前的自动播放预览。
    val hasMotionTag = "MotionPhoto" in header || "MicroVideo" in header
    if (hasMotionTag) {
        val lengths =
            videoLength
                .findAll(header)
                .toList()
                .asReversed()
                .take(8)
        for (match in lengths) {
            val offset = size - match.groupValues[1].toLong()
            if (offset in 1..size - 16) movieAt(offset, size)?.let { return it }
        }
    }
    val heif = header.startsWith("ftyp", 4)
    if (heif) {
        // HEIC/AVIF 的 XMP 可能在图像数据之后，直接定位标准 mpvd 容器。
        var start = 0L
        for (index in 0 until 64) {
            val box = boxAt(start, size) ?: break
            if (box.type == "mpvd") return movieAt(start + box.headerSize, start + box.length)
            start += box.length
        }
    }
    val vendorTail = "LIVE_" in tail || "SEFT" in tail || "cameralbum!" in tail
    if (!vendorTail && !hasMotionTag && (heif || tail.endsWith("\u00ff\u00d9"))) return null
    // OPPO 的附加数据会使 XMP 偏移失准，早期三星和华为可只含私有尾标。
    var start = 0L
    while (start < size - 16) {
        currentCoroutineContext().ensureActive()
        val block = if (start == 0L) header else text(start, minOf(size - start, BLOCK.toLong()).toInt())
        var index = block.indexOf("ftyp")
        while (index >= 0) {
            val offset = start + index - 4
            if (offset > 0) movieAt(offset, size)?.let { return it }
            index = block.indexOf("ftyp", index + 4)
        }
        start += BLOCK - 3
    }
    return null
}

private data class Box(
    val type: String,
    val length: Long,
    val headerSize: Int,
)

private fun FileChannel.boxAt(
    offset: Long,
    size: Long,
): Box? {
    if (size - offset < 16) return null
    val box = readAt(offset, 16)
    val type = String(box.array(), 4, 4, Charsets.US_ASCII)
    val shortLength = box.int.toLong() and 0xffffffffL
    val length =
        when (shortLength) {
            0L -> size - offset
            1L -> box.getLong(8)
            else -> shortLength
        }
    val headerSize = if (shortLength == 1L) 16 else 8
    if (length < headerSize || length > size - offset) return null
    return Box(type, length, headerSize)
}

private fun FileChannel.movieAt(
    offset: Long,
    size: Long,
): MotionClip? {
    var position = offset
    var hasVideo = false
    var hasData = false
    repeat(64) {
        val (type, length, headerSize) = boxAt(position, size) ?: return null
        if (position == offset && (type != "ftyp" || length < 16)) return null
        when (type) {
            "moov" -> hasVideo = "vide" in text(position, minOf(length, BLOCK.toLong()).toInt())
            "mdat" -> hasData = length > headerSize
            "ftyp", "wide", "free", "skip", "uuid", "sidx", "moof" -> Unit
            else -> return null
        }
        position += length
        if (hasVideo && hasData) return MotionClip(offset, position - offset)
    }
    return null
}
