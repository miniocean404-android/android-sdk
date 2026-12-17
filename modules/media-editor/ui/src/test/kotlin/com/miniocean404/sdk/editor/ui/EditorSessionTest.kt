package com.miniocean404.sdk.editor.ui

import androidx.compose.ui.geometry.Offset
import com.miniocean404.sdk.editor.CropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class EditorSessionTest {
    @Test
    fun cancellingCropKeepsHistoryAndNextEditDropsRedo() {
        val session = EditorSession()
        session.choose(Tool.TEXT)
        session.addLabel("相片")
        val labelled = session.current
        session.choose(Tool.CROP)
        session.updateLayers(labelled.layers.copy(rotation = 90))
        assertEquals(90, session.visible.layers.rotation)
        session.choose(null)
        assertEquals(labelled, session.visible)
        session.undo()
        assertEquals(Changes(), session.current)
        session.redo()
        assertEquals(labelled, session.current)
        session.undo()
        assertTrue(session.canRedo)
        session.choose(Tool.CROP)
        session.updateLayers(Layers(crop = CropRect(.2f, 0f, .8f, 1f)))
        session.accept()
        assertFalse(session.canRedo)
        session.choose(Tool.STICKER)
        session.addLabel("🎉")
        assertEquals(
            Offset(.5f, .5f),
            session.current.layers.marks
                .single()
                .points
                .single(),
        )
    }

    @Test
    fun trimHandlesCannotCrossOrExtendPastTheClip() {
        val cut = Cut().moveHandle(true, 3000, 4000)
        assertEquals(Cut(3000, 3250), cut.moveHandle(false, 500, 4000))
        assertEquals(cut, cut.moveHandle(false, 8000, 4000))
        assertEquals(Cut(), Cut().moveHandle(true, 200, 100))
        assertEquals(Cut(), Cut().moveHandle(false, 0, 100))
    }
}
