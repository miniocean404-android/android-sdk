package com.miniocean404.sdk.editor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

internal val palette =
    listOf(
        Color.White,
        Color.Black,
        Color(0xFFEB462A),
        Color(0xFFF3A044),
        Color(0xFFFCC557),
        Color(0xFFABD441),
        Color(0xFF53B13F),
        Color(0xFF4FADFA),
    )

internal data class Cut(
    val start: Long = 0,
    val end: Long? = null,
) {
    fun moveHandle(
        startHandle: Boolean,
        time: Long,
        duration: Long,
    ): Cut {
        val minimum = minOf(duration, 250L)
        return if (startHandle) {
            copy(start = time.coerceIn(0L, (end ?: duration) - minimum))
        } else {
            copy(end = time.coerceIn(start + minimum, duration).takeIf { it < duration })
        }
    }
}

internal data class Mix(
    val track: Track? = null,
    val cut: Cut = Cut(),
    val original: Float = 1f,
    val volume: Float = 1f,
)

internal data class Changes(
    val layers: Layers = Layers(),
    val videoCut: Cut = Cut(),
    val mix: Mix = Mix(),
    val coverMs: Long? = null,
)

internal class EditorSession {
    private val history = mutableStateListOf(Changes())
    private var index by mutableStateOf(0)
    val current get() = history[index]
    val canUndo get() = index > 0
    val canRedo get() = index < history.lastIndex

    var tool by mutableStateOf<Tool?>(null)
        private set
    var color by mutableStateOf(palette[2])
    var draft by mutableStateOf(current)
    var eraser by mutableStateOf(false)
    var playing by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var showLiveOptions by mutableStateOf(false)
    val visible get() = if (tool == Tool.CROP || tool == Tool.TRIM || tool == Tool.MUSIC || tool == Tool.COVER) draft else current

    fun choose(next: Tool?) {
        draft = current
        eraser = false
        tool = next
    }

    fun commit(change: Changes) {
        if (current == change) return
        history.subList(index + 1, history.size).clear()
        history.add(change)
        index++
    }

    fun accept() {
        commit(draft)
        choose(null)
    }

    fun undo() {
        if (canUndo) index--
    }

    fun redo() {
        if (canRedo) index++
    }

    fun updateLayers(layers: Layers) {
        if (tool == Tool.CROP) {
            draft = draft.copy(layers = layers)
        } else {
            commit(current.copy(layers = layers))
        }
    }

    fun addLabel(text: String) {
        val layer = current.layers
        val area = layer.crop
        val center = Offset((area.left + area.right) / 2, (area.top + area.bottom) / 2)
        val label = Mark(checkNotNull(tool), listOf(center), color, text)
        updateLayers(layer.copy(marks = layer.marks + label))
        choose(null)
    }
}
