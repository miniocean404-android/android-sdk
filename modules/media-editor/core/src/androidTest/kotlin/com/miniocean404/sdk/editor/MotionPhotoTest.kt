package com.miniocean404.sdk.editor

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MotionPhotoTest {
    @Test
    fun exportsClippedMovieWithSoundtrackAndMatchingCover() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original =
            instrumentation.context.assets
                .open("player-multitrack.mp4")
                .use { it.readBytes() }
        val input = File.createTempFile("input", ".mp4", context.cacheDir)
        val extracted = File.createTempFile("embedded", ".mp4", context.cacheDir)
        var result: Uri? = null
        try {
            input.writeBytes(original)
            val video = Uri.fromFile(input)
            val edit =
                MediaEdit(
                    frameMs = 500,
                    startMs = 200,
                    endMs = 2200,
                    crop = CropRect(left = .1f, right = .9f),
                    rotation = 90,
                    music = video,
                    musicStartMs = 300,
                    musicEndMs = 1300,
                    originalVolume = .6f,
                    musicVolume = .4f,
                )
            val uri =
                runBlocking {
                    withTimeout(60_000L) { exportMotionPhoto(context, video, video, edit) }
                }
            result = uri
            assertArrayEquals(original, input.readBytes())
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
            val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertEquals(90, image.width)
            assertEquals(128, image.height)
            val xmp = bytes.inputStream().use { ExifInterface(it).getAttribute(ExifInterface.TAG_XMP) }
            val length = Regex("""Item:Length="(\d+)"""").find(requireNotNull(xmp))!!.groupValues[1].toInt()
            extracted.outputStream().use { it.write(bytes, bytes.size - length, length) }
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(extracted.path)
                assertEquals("yes", metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))
                assertEquals("yes", metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                assertTrue(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() in 1800..2200)
            } finally {
                metadata.release()
            }
        } finally {
            result?.let { context.contentResolver.delete(it, null, null) }
            input.delete()
            extracted.delete()
        }
    }
}
