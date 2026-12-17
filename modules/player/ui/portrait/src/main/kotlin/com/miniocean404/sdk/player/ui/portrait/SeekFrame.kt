package com.miniocean404.sdk.player.ui.portrait

import android.content.ContentResolver
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

@Composable
internal fun SeekFrame(
    uri: Uri?,
    provider: (suspend (Long) -> Bitmap?)?,
    positionMs: Long,
    short: Boolean,
) {
    val local = uri?.scheme == ContentResolver.SCHEME_FILE || uri?.scheme == ContentResolver.SCHEME_CONTENT
    if (provider == null && !local) return
    val context = LocalContext.current
    val position by rememberUpdatedState(positionMs)
    val request by rememberUpdatedState(provider)
    var frame by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri, provider != null) {
        try {
            withContext(Dispatchers.IO) {
                val reader = if (provider == null) MediaMetadataRetriever() else null
                try {
                    reader?.setDataSource(context, requireNotNull(uri))
                    // 一次拖动只打开一次解码器，解码期间跳过过时的中间位置。
                    snapshotFlow { position }.collect { ms ->
                        frame = if (reader == null) request?.invoke(ms) else reader.thumbnail(ms)
                        error = if (frame == null) "该位置无预览" else null
                        delay(80)
                    }
                } finally {
                    reader?.release()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            error = "视频读取权限已失效"
        } catch (_: IOException) {
            error = "无法读取预览图"
        } catch (_: IllegalArgumentException) {
            error = "视频格式不支持预览"
        } catch (_: IllegalStateException) {
            error = "无法解码预览图"
        } catch (failure: RuntimeException) {
            // 部分平台的原生解码器在 setDataSource 失败时只抛出 RuntimeException。
            if (provider != null || failure.javaClass != RuntimeException::class.java) throw failure
            error = "系统解码器不支持该视频的预览"
        }
    }
    val failure = error
    if (failure != null) {
        Text(failure, color = Color.White, fontSize = 12.sp)
    } else {
        frame?.let {
            val shape = RoundedCornerShape(8.dp)
            Image(
                it.asImageBitmap(),
                "进度预览",
                Modifier
                    .testTag("portrait.preview")
                    .sizeIn(maxWidth = 176.dp, maxHeight = if (short) 80.dp else 152.dp)
                    .clip(shape)
                    .border(2.dp, Color.White, shape),
            )
        }
    }
}

private fun MediaMetadataRetriever.thumbnail(ms: Long): Bitmap? {
    val timeUs = ms * 1000L
    if (Build.VERSION.SDK_INT >= 27) {
        return getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, 320, 320)
    }
    val frame = getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
    val scale = 320f / maxOf(frame.width, frame.height)
    if (scale >= 1f) return frame
    return frame.scale(
        (frame.width * scale).toInt().coerceAtLeast(1),
        (frame.height * scale).toInt().coerceAtLeast(1),
        true,
    )
}
