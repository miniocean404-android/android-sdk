package com.miniocean404.sdk.player

import androidx.media3.common.C
import java.util.Locale

public object TrackMemory {
    private const val TYPE_AUDIO = C.TRACK_TYPE_AUDIO
    private const val TYPE_VIDEO = C.TRACK_TYPE_VIDEO
    private const val TYPE_TEXT = C.TRACK_TYPE_TEXT

    private const val KEY_PREFIX = "track_mem_"
    private const val CONTENT_SEP = "@"
    private const val SLOT_AUDIO = "audio"
    private const val SLOT_VIDEO = "video"
    private const val SLOT_TEXT = "text"

    private const val MARK = "#"
    public const val SUBTITLE_OFF: String = "#off"
    private const val SUBTITLE_LOCAL = "#local:"
    private const val SUBTITLE_ONLINE = "#online:"
    private const val ONLINE_SEP = "|"

    @JvmStatic
    public fun contentKey(
        sourceKey: String?,
        vodId: String?,
    ): String {
        val source = trim(sourceKey)
        val id = trim(vodId)
        if (source.isEmpty() || id.isEmpty()) return ""
        return source + CONTENT_SEP + id
    }

    @JvmStatic
    internal fun audioFingerprint(
        language: String?,
        codec: String?,
        channels: Int,
    ): String = "A" + "/" + field(language) + "/" + fieldCodec(codec) + "/" + (if (channels > 0) channels.toString() else "")

    @JvmStatic
    internal fun videoFingerprint(
        codec: String?,
        width: Int,
        height: Int,
    ): String {
        val size = if (width > 0 && height > 0) width.toString() + "x" + height else ""
        return "V" + "/" + fieldCodec(codec) + "/" + size
    }

    @JvmStatic
    internal fun textFingerprint(
        language: String?,
        id: String?,
        label: String?,
        codec: String?,
    ): String = "T" + "/" + field(language) + "/" + field(id) + "/" + field(label) + "/" + fieldCodec(codec)

    @JvmStatic
    internal fun usable(fingerprint: String?): Boolean {
        if (fingerprint == null) return false
        val parts = fingerprint.split("/")
        if (parts.size < 2) return false
        for (i in 1 until parts.size) {
            if (parts[i].isNotEmpty()) return true
        }
        return false
    }

    @JvmStatic
    internal fun pick(
        available: List<String>?,
        remembered: String?,
    ): Int {
        if (available == null || available.isEmpty() || !usable(remembered)) return -1
        for (i in available.indices) {
            if (remembered == available[i]) return i
        }
        val language = fieldAt(remembered, 1)
        if (language.isEmpty()) return -1
        var matched = -1
        for (i in available.indices) {
            if (language != fieldAt(available[i], 1)) continue
            if (matched >= 0) return -1
            matched = i
        }
        return matched
    }

    @JvmStatic
    public fun subtitleLocal(path: String?): String {
        val value = trim(path)
        return if (value.isEmpty()) "" else SUBTITLE_LOCAL + value
    }

    @JvmStatic
    public fun subtitleOnline(
        releaseUrl: String?,
        fileName: String?,
    ): String {
        val release = trim(releaseUrl)
        if (release.isEmpty()) return ""
        return SUBTITLE_ONLINE + release + ONLINE_SEP + trim(fileName)
    }

    @JvmStatic
    public fun isSubtitleOff(record: String?): Boolean = SUBTITLE_OFF == record

    @JvmStatic
    public fun isSubtitleLocal(record: String?): Boolean = record != null && record.startsWith(SUBTITLE_LOCAL)

    @JvmStatic
    public fun isSubtitleOnline(record: String?): Boolean = record != null && record.startsWith(SUBTITLE_ONLINE)

    @JvmStatic
    public fun isSubtitleTrack(record: String?): Boolean = record != null && record.isNotEmpty() && !record.startsWith(MARK)

    @JvmStatic
    public fun localPath(record: String?): String {
        if (!isSubtitleLocal(record)) return ""
        val value = record ?: return ""
        return value.substring(SUBTITLE_LOCAL.length)
    }

    @JvmStatic
    public fun onlineRelease(record: String?): String {
        if (!isSubtitleOnline(record)) return ""
        val value = record ?: return ""
        val rest = value.substring(SUBTITLE_ONLINE.length)
        val sep = rest.indexOf(ONLINE_SEP)
        return if (sep < 0) rest else rest.substring(0, sep)
    }

    @JvmStatic
    public fun onlineFileName(record: String?): String {
        if (!isSubtitleOnline(record)) return ""
        val value = record ?: return ""
        val rest = value.substring(SUBTITLE_ONLINE.length)
        val sep = rest.indexOf(ONLINE_SEP)
        return if (sep < 0) "" else rest.substring(sep + ONLINE_SEP.length)
    }

    @JvmStatic
    internal fun saveTrack(
        contentKey: String?,
        type: Int,
        fingerprint: String?,
    ) {
        if (type != TYPE_AUDIO && type != TYPE_VIDEO) return
        if (isEmpty(contentKey) || !usable(fingerprint)) return
        val key = contentKey ?: return
        PlayerKv.put(slotKey(key, type), fingerprint)
        PlayerLog.i("echo-track-memory save " + slot(type) + "=" + fingerprint)
    }

    @JvmStatic
    public fun saveSubtitle(
        contentKey: String?,
        record: String?,
    ) {
        if (isEmpty(contentKey) || isEmpty(record)) return
        if (isSubtitleTrack(record) && !usable(record)) {
            PlayerLog.i("echo-track-memory skip unusable text=" + record)
            return
        }
        val key = contentKey ?: return
        PlayerKv.put(slotKey(key, TYPE_TEXT), record)
        PlayerLog.i("echo-track-memory save text=" + record)
    }

    @JvmStatic
    internal fun loadTrack(
        contentKey: String?,
        type: Int,
    ): String? {
        if (type != TYPE_AUDIO && type != TYPE_VIDEO) return null
        if (isEmpty(contentKey)) return null
        val key = contentKey ?: return null
        val value = PlayerKv.get(slotKey(key, type), "")
        return if (usable(value)) value else null
    }

    internal fun clearVideoTrack(contentKey: String) {
        if (contentKey.isNotBlank()) PlayerKv.delete(slotKey(contentKey, TYPE_VIDEO))
    }

    @JvmStatic
    public fun loadSubtitle(contentKey: String?): String? {
        if (isEmpty(contentKey)) return null
        val key = contentKey ?: return null
        val value = PlayerKv.get(slotKey(key, TYPE_TEXT), "")
        return if (isEmpty(value)) null else value
    }

    @JvmStatic
    public fun delete(contentKey: String?) {
        if (isEmpty(contentKey)) return
        val key = contentKey ?: return
        PlayerKv.delete(slotKey(key, TYPE_AUDIO))
        PlayerKv.delete(slotKey(key, TYPE_VIDEO))
        PlayerKv.delete(slotKey(key, TYPE_TEXT))
    }

    @JvmStatic
    public fun deleteAll() {
        for (key in PlayerKv.keys(KEY_PREFIX)) {
            PlayerKv.delete(key)
        }
    }

    private fun slotKey(
        contentKey: String,
        type: Int,
    ): String = KEY_PREFIX + contentKey + "_" + slot(type)

    private fun slot(type: Int): String {
        if (type == TYPE_AUDIO) return SLOT_AUDIO
        if (type == TYPE_VIDEO) return SLOT_VIDEO
        return SLOT_TEXT
    }

    private fun isEmpty(text: String?): Boolean = text == null || text.isEmpty()

    private fun trim(text: String?): String = if (text == null) "" else text.trim { it <= ' ' }

    private fun field(text: String?): String = trim(text).replace("/", " ")

    private fun fieldCodec(codec: String?): String = field(codec).lowercase(Locale.ROOT)

    private fun fieldAt(
        fingerprint: String?,
        index: Int,
    ): String {
        if (fingerprint == null) return ""
        val parts = fingerprint.split("/")
        return if (index >= 0 && index < parts.size) parts[index] else ""
    }
}
