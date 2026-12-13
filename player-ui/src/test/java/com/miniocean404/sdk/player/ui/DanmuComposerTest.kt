package com.miniocean404.sdk.player.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmuComposerTest {
    @Test
    fun emojiReplacesSelectionAndDeletesTheWholeGraphemeAtTheCursor() {
        val composer = DanmuComposer()
        composer.draft = TextFieldValue("前替换后", TextRange(3, 1))
        composer.insert("👩🏽‍🚀")
        assertEquals("前👩🏽‍🚀后", composer.draft.text)
        assertEquals(composer.draft.text.length - 1, composer.draft.selection.start)
        composer.delete()
        assertEquals(TextFieldValue("前后", TextRange(1)), composer.draft)

        composer.draft = TextFieldValue("前e\u0301后", TextRange(3))
        composer.delete()
        assertEquals(TextFieldValue("前后", TextRange(1)), composer.draft)
    }

    @Test
    fun closeAndFailedSendKeepDraftButSuccessfulSendAndEpisodeChangeClearIt() {
        val composer = DanmuComposer()
        composer.changeEpisode("first")
        composer.open()
        composer.insert("当前弹幕")
        composer.close()
        assertFalse(composer.isOpen)
        composer.changeEpisode("first")
        composer.open()
        assertEquals("当前弹幕", composer.draft.text)
        composer.send { _, _, _, _ -> false }
        assertTrue(composer.isOpen)
        assertEquals("当前弹幕", composer.draft.text)
        composer.send { text, _, _, _ ->
            assertEquals("当前弹幕", text)
            true
        }
        assertFalse(composer.isOpen)
        assertEquals("", composer.draft.text)
        composer.open()
        composer.insert("上一集")
        composer.changeEpisode("second")
        assertFalse(composer.isOpen)
        assertEquals("", composer.draft.text)
    }
}
