package com.miniocean404.sdk.player.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.miniocean404.sdk.player.ui.danmu.DanmuPosition

internal fun interface DanmuSender {
    fun append(
        text: String,
        position: DanmuPosition,
        textColor: Int?,
        skinColor: Int?,
    ): Boolean
}

internal class DanmuComposer {
    var draft by mutableStateOf(TextFieldValue())
    var position by mutableStateOf(DanmuPosition.SCROLL)
    var textColor by mutableStateOf<Int?>(null)
    var skinColor by mutableStateOf<Int?>(null)
    var isOpen by mutableStateOf(false)
        private set

    var opening = 0
        private set

    private var episodeKey: String? = null
    var onClose: (() -> Unit)? = null

    fun changeEpisode(key: String?) {
        if (episodeKey == key) return
        episodeKey = key
        close()
        draft = TextFieldValue()
        position = DanmuPosition.SCROLL
        textColor = null
        skinColor = null
    }

    fun open() {
        if (isOpen) return
        opening++
        isOpen = true
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        onClose?.invoke()
    }

    fun insert(text: String) {
        replace(draft.selection.min, draft.selection.max, text)
    }

    fun delete() {
        val selection = draft.selection
        if (!selection.collapsed) {
            replace(selection.min, selection.max, "")
        } else if (selection.start > 0) {
            val previous = grapheme.findAll(draft.text).first { selection.start <= it.range.last + 1 }
            replace(previous.range.first, previous.range.last + 1, "")
        }
    }

    fun send(sender: DanmuSender): Boolean {
        if (!isOpen || draft.text.isBlank()) return false
        if (!sender.append(draft.text, position, textColor, skinColor)) return false
        draft = TextFieldValue()
        close()
        return true
    }

    private fun replace(
        start: Int,
        end: Int,
        text: String,
    ) {
        draft = TextFieldValue(draft.text.replaceRange(start, end, text), TextRange(start + text.length))
    }
}

private val grapheme = Regex("\\X")
