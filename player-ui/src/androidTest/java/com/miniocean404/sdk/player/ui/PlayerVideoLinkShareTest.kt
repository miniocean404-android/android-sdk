package com.miniocean404.sdk.player.ui

import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlayerVideoLinkShareTest {
    @Test
    fun sharesTheCompleteStreamUrlAsText() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val stream = "https://media.example/episode.m3u8?episode=4&lang=zh#track"
            val intent = playerShareIntent(context, Uri.parse(stream), "Episode 4", shareAuthority = null)
            assertEquals(Intent.ACTION_SEND, intent.action)
            assertEquals("text/plain", intent.type)
            assertEquals(stream, intent.getStringExtra(Intent.EXTRA_TEXT))
            assertFalse(intent.hasExtra(Intent.EXTRA_STREAM))
            assertEquals(0, intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
}
