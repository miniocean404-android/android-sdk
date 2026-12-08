package com.miniocean404.sdk.player

import com.miniocean404.sdk.player.model.MediaEpisode
import com.miniocean404.sdk.player.model.PlaybackMedia
import java.util.ArrayList
import java.util.Locale
import java.util.regex.Pattern

public object EpisodeMatcher {
    private fun isEmpty(text: String?): Boolean = text == null || text.length == 0

    @JvmStatic
    public fun lineFlagsInDisplayOrder(vod: PlaybackMedia?): List<String> {
        val lineFlags = ArrayList<String>()
        if (vod == null) {
            return lineFlags
        }
        val seriesMap = vod.series ?: return lineFlags
        for (flag in seriesMap.keys) {
            if (!flag.isNullOrEmpty() && !lineFlags.contains(flag)) {
                lineFlags.add(flag)
            }
        }
        return lineFlags
    }

    @JvmStatic
    public fun lineFlagIndex(
        lineFlags: List<String>?,
        currentFlag: String?,
    ): Int {
        if (lineFlags == null || currentFlag.isNullOrEmpty()) {
            return -1
        }
        for (i in lineFlags.indices) {
            if (currentFlag == lineFlags[i]) {
                return i
            }
        }
        return -1
    }

    @JvmStatic
    public fun sameEpisodeIndex(
        currentSeries: MediaEpisode?,
        targetList: List<MediaEpisode>?,
        fallbackIndex: Int,
    ): Int {
        if (targetList == null || targetList.isEmpty()) {
            return 0
        }
        if (targetList.size == 1) {
            return 0
        }
        if (currentSeries == null || currentSeries.name.isNullOrEmpty()) {
            return Math.max(0, Math.min(fallbackIndex, targetList.size - 1))
        }
        val currentEpisode = extractEpisodeNumber(currentSeries.name)
        var matchedIndex = -1
        var bestScore = 0
        for (i in targetList.indices) {
            val score = episodeMatchScore(currentSeries.name, currentEpisode, targetList[i].name)
            if (score > bestScore) {
                bestScore = score
                matchedIndex = i
            }
        }
        if (matchedIndex >= 0) {
            return matchedIndex
        }
        return Math.max(0, Math.min(fallbackIndex, targetList.size - 1))
    }

    @JvmStatic
    internal fun episodeMatchScore(
        currentName: String?,
        currentEpisode: Int,
        targetName: String?,
    ): Int {
        if (currentName.isNullOrEmpty() || targetName.isNullOrEmpty()) {
            return 0
        }
        if (targetName.equals(currentName, ignoreCase = true)) {
            return 100
        }
        if (currentEpisode >= 0 && extractEpisodeNumber(targetName) == currentEpisode) {
            return 80
        }
        val currentLower = currentName.lowercase(Locale.ROOT)
        val targetLower = targetName.lowercase(Locale.ROOT)
        if (currentEpisode < 0 && currentName.length >= 2 && targetLower.contains(currentLower)) {
            return 70
        }
        if (currentEpisode < 0 && targetName.length >= 2 && currentLower.contains(targetLower)) {
            return 60
        }
        return 0
    }

    @JvmStatic
    public fun extractEpisodeNumber(name: String?): Int {
        val raw = name ?: return -1
        if (raw.isEmpty()) {
            return -1
        }
        try {
            var text = raw.replace(Regex("\\[.*?\\]|\\(.*?\\)"), "")
            text = text.replace(Regex("\\b(19|20)\\d{2}\\b"), "")
            text = text.lowercase(Locale.ROOT).replace(Regex("2160p|1080p|720p|480p|4k|h26[45]|x26[45]|mp4"), "")
            val matcher = Pattern.compile("(?i)(?:ep|\\u7b2c|e|[\\-\\.\\s])\\s?(\\d{1,4})").matcher(text)
            if (matcher.find()) {
                val matched = matcher.group(1) ?: return -1
                return Integer.parseInt(matched)
            }
            val number = text.replace(Regex("\\D+"), "")
            if (!isEmpty(number)) {
                return Integer.parseInt(number)
            }
        } catch (ignored: Exception) {
            PlayerLog.d("EpisodeMatcher", "episode number extract failed, name=$name")
        }
        return -1
    }
}
