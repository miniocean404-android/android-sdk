package com.miniocean404.sdk.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaEditTest {
    @Test
    fun fullTurnsKeepSourceWhileTrimmingAndMutingRequireExport() {
        val edit = MediaEdit(rotation = -360)
        assertFalse(edit.hasVisualEdits || edit.hasVideoEdits)
        assertTrue(edit.copy(crop = CropRect(top = .25f)).hasVisualEdits)
        assertTrue(edit.copy(startMs = 12L).hasVideoEdits)
        assertTrue(edit.copy(originalVolume = 0f).hasVideoEdits)
    }

    @Test
    fun rejectsImpossibleAndOverflowingSelections() {
        assertThrows(IllegalArgumentException::class.java) { CropRect(left = Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { CropRect(top = .4f, bottom = .4f) }
        assertThrows(IllegalArgumentException::class.java) { MediaEdit(rotation = 45) }
        assertThrows(IllegalArgumentException::class.java) { MediaEdit(startMs = 5, endMs = 5) }
        assertThrows(IllegalArgumentException::class.java) { MediaEdit(musicEndMs = Long.MAX_VALUE) }
        assertThrows(IllegalArgumentException::class.java) { MediaEdit(musicVolume = Float.NaN) }
    }
}
