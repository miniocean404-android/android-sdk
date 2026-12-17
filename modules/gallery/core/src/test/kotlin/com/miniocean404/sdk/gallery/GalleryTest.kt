package com.miniocean404.sdk.gallery

import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class GalleryTest {
    @get:Rule val files = TemporaryFolder()
    private val context get() = RuntimeEnvironment.getApplication()
    private val photo get() = GalleryMedia(Uri.parse("content://media/1"), "1.jpg", 1441, 2561, 0, 10, "1", "相机", false)
    private val video get() = photo.copy(uri = Uri.parse("content://media/2"), isVideo = true, durationMillis = 100)

    @Test
    fun selectedAccessAndImagesOnlyStayDistinctFromFullLibraryAccess() {
        val app = shadowOf(context)
        app.denyPermissions(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(GalleryAccess.Denied, galleryAccess(context, true))
        assertFalse(READ_MEDIA_VIDEO in galleryPermissions(false))
        app.grantPermissions(READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(GalleryAccess.Partial, galleryAccess(context, true))
        app.grantPermissions(READ_MEDIA_IMAGES)
        assertEquals(GalleryAccess.Full, galleryAccess(context, false))
        assertEquals(GalleryAccess.Partial, galleryAccess(context, true))
        app.grantPermissions(READ_MEDIA_VIDEO)
        assertEquals(GalleryAccess.Full, galleryAccess(context, true))
    }

    @Test
    fun fullscreenUsesStrictPortraitDimensionsBeforeCroppingAndIncludesLivePhotos() {
        val live = photo.copy(isLive = true)
        assertTrue(GalleryFilter.Photos.matches(live))
        assertTrue(GalleryFilter.Live.matches(live))
        assertTrue(GalleryFilter.Fullscreen.matches(live))
        assertFalse(video.isFullscreen)
        assertFalse(photo.copy(width = 1440).isFullscreen)
        assertFalse(photo.copy(height = 2560).isFullscreen)
        assertFalse(photo.copy(width = 2561).isFullscreen)
        assertFalse(photo.copy(width = 2562).isFullscreen)
        assertTrue(photo.copy(width = 2560).isFullscreen)
        assertThrows(IllegalArgumentException::class.java) { GalleryCrop(0f, 0f, 1f, Float.NaN) }
    }

    @Test
    fun selectionEnforcesLimitsAndSingleSelectionReplaces() {
        val options = GalleryOptions(maxSelection = 2, allowMixed = false, maxDurationMillis = 100, maxSizeBytes = 10)
        assertNull(options.selectionError(emptyList(), video))
        assertNotNull(options.selectionError(emptyList(), video.copy(durationMillis = 101)))
        assertNotNull(options.selectionError(emptyList(), video.copy(durationMillis = 0)))
        assertNotNull(options.selectionError(emptyList(), photo.copy(sizeBytes = 11)))
        assertNotNull(options.selectionError(listOf(photo), video))
        assertNotNull(options.copy(allowVideos = false).selectionError(emptyList(), video))
        assertNull(options.copy(maxSelection = 1).selectionError(listOf(photo), video))
        val full = listOf(photo, photo.copy(uri = Uri.parse("content://media/3")))
        assertNull(options.selectionError(full, photo))
        assertNotNull(options.copy(allowMixed = true).selectionError(full, video))
    }

    @Test
    fun extractOnlyMovieBoxesAndCleanUpWithoutTouchingOriginal() =
        runBlocking {
            val file = files.newFile("motion.jpg")
            val movie = requireNotNull(javaClass.getResourceAsStream("/player-multitrack.mp4")).use { it.readBytes() }
            val source = photo.copy(uri = Uri.fromFile(file))
            file.outputStream().use {
                Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
            }
            assertFalse(inspectGalleryMedia(context, source).isLive)
            file.appendBytes(movie)
            file.appendText("v6_f0".padEnd(20) + "0:30".padEnd(20) + ("LIVE_" + (movie.size + 20)).padEnd(20))
            val original = file.readBytes()
            assertTrue(inspectGalleryMedia(context, source).isLive)
            val result = requireNotNull(openLiveVideo(context, source))
            val extracted = java.io.File(requireNotNull(result.uri.path))
            result.use { assertArrayEquals(movie, extracted.readBytes()) }
            assertFalse(extracted.exists())
            assertArrayEquals(original, file.readBytes())
            file.writeBytes(original.copyOf(original.size - 80))
            assertNull(openLiveVideo(context, source))
        }
}
