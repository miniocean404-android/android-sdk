package com.miniocean404.sdk.editor.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

internal fun clockText(ms: Long): String = String.format(Locale.ROOT, "%d:%02d.%d", ms / 60000, ms / 1000 % 60, ms / 100 % 10)

private const val FRAME_COUNT = 10

@Composable
internal fun EditorTimeline(
    session: EditorSession,
    uri: Uri,
    playback: EditorPlayback,
    modifier: Modifier,
) {
    val duration = playback.duration
    val cover = session.tool == Tool.COVER
    val cut = session.draft.videoCut
    val end = cut.end ?: duration
    val frames = remember(uri) { mutableStateListOf<Bitmap>() }
    var failure by remember(uri) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    LaunchedEffect(uri, duration) {
        if (duration <= 0) return@LaunchedEffect
        frames.clear()
        withContext(Dispatchers.IO) {
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, uri)
                repeat(FRAME_COUNT) { i ->
                    val timeUs = duration * 1000 * i / FRAME_COUNT
                    val option = MediaMetadataRetriever.OPTION_CLOSEST
                    val frame =
                        if (Build.VERSION.SDK_INT >= 27) {
                            reader.getScaledFrameAtTime(timeUs, option, 96, 144)
                        } else {
                            reader.getFrameAtTime(timeUs, option)?.let { Bitmap.createScaledBitmap(it, 96, 144, true) }
                        } ?: throw IOException("视频不含可读取的帧")
                    withContext(Dispatchers.Main) { frames.add(frame) }
                }
            } catch (error: IOException) {
                failure = error.message
            } catch (_: IllegalArgumentException) {
                failure = "视频格式不支持缩略图"
            } catch (_: IllegalStateException) {
                failure = "无法读取视频帧"
            } catch (_: SecurityException) {
                failure = "视频读取权限已失效"
            } finally {
                reader.release()
            }
        }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 30.dp)) {
        if (duration > 0) {
            val time = session.draft.coverMs ?: 0
            Text(
                failure ?: if (cover) "设为封面  ${clockText(time)}" else "${clockText(cut.start)} – ${clockText(end)}",
                color = Color.LightGray,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.End).padding(end = 26.dp),
            )

            fun seek(
                fraction: Float,
                startHandle: Boolean,
            ) {
                val target = (duration * fraction).toLong().coerceIn(0, duration - 1)
                if (cover) {
                    session.draft = session.draft.copy(coverMs = target)
                    playback.player.seekTo(target)
                } else {
                    val result = session.draft.videoCut.moveHandle(startHandle, (duration * fraction).toLong(), duration)
                    session.draft = session.draft.copy(videoCut = result)
                    playback.player.seekTo(if (startHandle) result.start else (result.end ?: duration) - 1)
                }
            }
            val currentCut by rememberUpdatedState(cut)
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp)
                    .height(46.dp)
                    .testTag("editor_timeline")
                    .pointerInput(duration, cover) {
                        detectTapGestures { seek(it.x / size.width, it.x / size.width < 0.5f) }
                    }.pointerInput(duration, cover) {
                        var left = false
                        detectDragGestures(onDragStart = {
                            left = it.x / size.width < (currentCut.start + (currentCut.end ?: duration)) / (2f * duration)
                        }) { change, _ -> seek(change.position.x / size.width, left) }
                    },
            ) {
                Row(Modifier.matchParentSize()) {
                    frames.forEach {
                        Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                    }
                }
                Canvas(Modifier.matchParentSize()) {
                    if (cover) {
                        val x = size.width * time / duration
                        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
                    } else {
                        val l = size.width * cut.start / duration
                        val r = size.width * end / duration
                        drawRect(Color.Black.copy(.6f), size = Size(l, size.height))
                        drawRect(Color.Black.copy(.6f), Offset(r, 0f), Size(size.width - r, size.height))
                        drawRect(Color.White, Offset(l, 0f), Size(r - l, size.height), style = Stroke(1.dp.toPx()))
                        for (x in listOf(l, r)) {
                            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 7.dp.toPx())
                        }
                    }
                }
            }
        }
        EditorActions({ session.choose(null) }, {
            if (cover && session.draft.coverMs == null) session.draft = session.draft.copy(coverMs = 0)
            if (!cover) playback.player.seekTo(cut.start)
            session.accept()
        }, enabled = duration > 0)
    }
}
