package com.miniocean404.sdk.editor

import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Replaces the still with [MediaEdit.frameMs] when set. The movie and cover share the same visual
 * edits. [motionVideo] must be a playable video URI, not the containing JPEG.
 */
public suspend fun exportMotionPhoto(
    context: Context,
    source: Uri,
    motionVideo: Uri,
    edit: MediaEdit,
    onProgress: (Float) -> Unit = {},
): Uri {
    require(!edit.flattenPhoto && !edit.copyVideo) { "导出普通照片或视频请使用 exportMedia" }
    val frame = edit.frameMs
    require(frame == null || (frame >= edit.startMs && (edit.endMs == null || frame < edit.endMs))) { "封面必须在视频选区内" }
    if (frame == null && !edit.hasVisualEdits && !edit.hasVideoEdits) {
        return exportMedia(context, source, false, edit, onProgress)
    }

    return exportResult(context, ".jpg", onProgress) { photo ->
        val video = File(photo.parentFile, photo.nameWithoutExtension + ".mp4")
        try {
            val cover = if (frame == null) source else motionVideo
            exportPhoto(context, cover, edit, photo, { onProgress(it * .25f) }, motion = true)
            exportVideo(context, motionVideo, edit, video) { onProgress(.25f + .7f * it) }
            val size = video.length()
            if (size == 0L) throw IOException("实况视频为空，请检查配对视频")
            ExifInterface(photo).apply {
                setAttribute(ExifInterface.TAG_XMP, motionXmp(size, frame?.let { (it - edit.startMs) * 1000L } ?: -1L))
                saveAttributes()
            }
            FileOutputStream(photo, true).use { output ->
                video.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            }
        } finally {
            video.discard()
        }
    }
}

private fun motionXmp(
    length: Long,
    timestampUs: Long,
): String =
    """
    <x:xmpmeta xmlns:x="adobe:ns:meta/">
      <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
        <rdf:Description rdf:about=""
          xmlns:Camera="http://ns.google.com/photos/1.0/camera/"
          xmlns:Container="http://ns.google.com/photos/1.0/container/"
          xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
          Camera:MotionPhoto="1" Camera:MotionPhotoVersion="1"
          Camera:MotionPhotoPresentationTimestampUs="$timestampUs">
          <Container:Directory>
            <rdf:Seq>
              <rdf:li rdf:parseType="Resource">
                <Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary"/>
              </rdf:li>
              <rdf:li rdf:parseType="Resource">
                <Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="$length"/>
              </rdf:li>
            </rdf:Seq>
          </Container:Directory>
        </rdf:Description>
      </rdf:RDF>
    </x:xmpmeta>
    """.trimIndent()
