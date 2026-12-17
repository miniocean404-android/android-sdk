package com.miniocean404.sdk.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.DefaultGainProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.TransformationRequest
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

@OptIn(UnstableApi::class)
internal suspend fun exportVideo(
    context: Context,
    source: Uri,
    edit: MediaEdit,
    output: File,
    onProgress: (Float) -> Unit,
): Unit =
    withContext(Dispatchers.Main.immediate) {
        val finished = CompletableDeferred<Unit>()
        val listener =
            object : Transformer.Listener {
                override fun onCompleted(
                    composition: Composition,
                    exportResult: ExportResult,
                ) {
                    finished.complete(Unit)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    finished.completeExceptionally(IOException("视频导出失败，请检查素材和设备编解码支持（${exportException.errorCodeName}）", exportException))
                }

                override fun onFallbackApplied(
                    composition: Composition,
                    originalTransformationRequest: TransformationRequest,
                    fallbackTransformationRequest: TransformationRequest,
                ) {
                    if (originalTransformationRequest.hdrMode != fallbackTransformationRequest.hdrMode) {
                        finished.completeExceptionally(IOException("设备无法保留 HDR，已停止导出。请使用支持 HDR 编码的设备"))
                    }
                }
            }
        val transformer = Transformer.Builder(context).addListener(listener).build()
        val movie =
            EditedMediaItem
                .Builder(clip(source, edit.startMs, edit.endMs))
                .setRemoveAudio(edit.originalVolume == 0f)
                .setEffects(Effects(volume(edit.originalVolume), edit.effects()))
                .build()
        try {
            if (edit.music == null || edit.musicVolume == 0f) {
                transformer.start(movie, output.path)
            } else {
                val main =
                    if (edit.originalVolume == 0f) {
                        EditedMediaItemSequence.withVideoFrom(listOf(movie))
                    } else {
                        EditedMediaItemSequence.withAudioAndVideoFrom(listOf(movie))
                    }
                val song =
                    EditedMediaItem
                        .Builder(clip(edit.music, edit.musicStartMs, edit.musicEndMs))
                        .setRemoveVideo(true)
                        .setEffects(Effects(volume(edit.musicVolume), emptyList()))
                        .build()
                val soundtrack =
                    EditedMediaItemSequence
                        .Builder(setOf(C.TRACK_TYPE_AUDIO))
                        .addItem(song)
                        .setIsLooping(true)
                        .build()
                transformer.start(Composition.Builder(main, soundtrack).build(), output.path)
            }
            val progress = ProgressHolder()
            while (withTimeoutOrNull(150L) { finished.await() } == null) {
                if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(progress.progress.coerceIn(0, 99) / 100f)
                }
            }
        } finally {
            transformer.cancel()
        }
    }

@OptIn(UnstableApi::class)
private fun clip(
    uri: Uri,
    start: Long,
    end: Long?,
): MediaItem {
    val clipping = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start)
    if (end != null) clipping.setEndPositionMs(end)
    return MediaItem
        .Builder()
        .setUri(uri)
        .setClippingConfiguration(clipping.build())
        .build()
}

@OptIn(UnstableApi::class)
private fun volume(gain: Float): List<AudioProcessor> =
    if (gain == 1f || gain == 0f) emptyList() else listOf(GainProcessor(DefaultGainProvider.Builder(gain).build()))

@OptIn(UnstableApi::class)
private fun MediaEdit.effects(): List<Effect> =
    buildList {
        overlay?.let { add(OverlayEffect(listOf(AnnotationOverlay(it)))) }
        if (crop != CropRect()) {
            // Media3 uses normalized device coordinates with the origin at the centre and Y pointing up.
            add(Crop(2 * crop.left - 1, 2 * crop.right - 1, 1 - 2 * crop.bottom, 1 - 2 * crop.top))
        }
        if (rotation % 360 != 0) {
            add(ScaleAndRotateTransformation.Builder().setRotationDegrees(-(rotation % 360).toFloat()).build())
        }
    }

@OptIn(UnstableApi::class)
private class AnnotationOverlay(
    private val bitmap: Bitmap,
) : BitmapOverlay() {
    private var settings = StaticOverlaySettings.Builder().build()

    override fun configure(videoSize: Size) {
        settings =
            StaticOverlaySettings
                .Builder()
                .setScale(videoSize.width.toFloat() / bitmap.width, videoSize.height.toFloat() / bitmap.height)
                .build()
    }

    override fun getOverlaySettings(presentationTimeUs: Long): StaticOverlaySettings = settings

    override fun getBitmap(presentationTimeUs: Long): Bitmap = bitmap
}
