package com.miniocean404.sdk.editor.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import com.miniocean404.sdk.editor.MediaEdit
import com.miniocean404.sdk.editor.exportMedia
import com.miniocean404.sdk.editor.exportMotionPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

internal enum class Output { Photo, Video, Motion }

@Composable
internal fun LiveOptions(
    session: EditorSession,
    available: Boolean,
    export: (Output) -> Unit,
) {
    fun close() {
        session.showLiveOptions = false
    }
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text("实况照片") },
        text = {
            Column {
                if (!available) Text("无法读取动态片段，只能导出普通照片。")
                TextButton({
                    close()
                    session.choose(Tool.COVER)
                }, Modifier.testTag("editor_live_cover"), enabled = available) { Text("选择封面") }
                TextButton({
                    close()
                    export(Output.Photo)
                }, Modifier.testTag("editor_live_photo")) { Text("导出普通照片") }
                TextButton({
                    close()
                    export(Output.Video)
                }, Modifier.testTag("editor_live_video"), enabled = available) { Text("导出视频") }
            }
        },
        confirmButton = { TextButton(::close) { Text("取消") } },
    )
}

@Composable
internal fun ExportDialog(
    source: Uri,
    video: Boolean,
    hdr: Boolean,
    live: Boolean,
    companion: Uri?,
    output: Output,
    changes: Changes,
    size: IntSize,
    mosaic: Bitmap?,
    dismiss: () -> Unit,
    done: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val notice =
        buildList {
            if (hdr && output != Output.Video) add("编辑后的照片可能转为 SDR，无法保留 HDR 效果。")
            if (live && output != Output.Motion) add("将导出${if (output == Output.Video) "视频" else "普通照片"}，不再包含实况配对信息。")
            changes.mix.track?.let { add("分享时请附上以下署名，并注明剪辑。\n${it.credit}") }
        }.joinToString("\n")
    var exporting by remember { mutableStateOf(notice.isEmpty()) }
    var progress by remember { mutableStateOf(0f) }
    var failure by remember { mutableStateOf<String?>(null) }
    if (exporting) {
        LaunchedEffect(Unit) {
            val uri =
                try {
                    if (size.width <= 0 || size.height <= 0) throw IOException("请等待素材加载完毕后重试")
                    val edit =
                        withContext(Dispatchers.Default) {
                            changes.toEdit(size, mosaic, output, live)
                        }
                    when (output) {
                        Output.Motion -> {
                            exportMotionPhoto(context, source, requireNotNull(companion), edit) { progress = it }
                        }

                        Output.Video -> {
                            exportMedia(context, if (video) source else requireNotNull(companion), true, edit) { progress = it }
                        }

                        Output.Photo -> {
                            val frame = changes.coverMs != null
                            exportMedia(context, if (frame) requireNotNull(companion) else source, frame, edit) { progress = it }
                        }
                    }
                } catch (error: IOException) {
                    failure = error.message ?: "导出失败，请检查存储空间"
                    return@LaunchedEffect
                } catch (error: IllegalArgumentException) {
                    failure = error.message ?: "素材参数无效，请检查选择的范围"
                    return@LaunchedEffect
                }
            dismiss()
            done(uri)
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = {
            Text(
                if (failure != null) {
                    "导出失败"
                } else if (exporting) {
                    "正在导出 ${(progress * 100).toInt()}%"
                } else {
                    "确认导出"
                },
            )
        },
        text = {
            Column {
                if (exporting && failure == null) LinearProgressIndicator(progress = { progress })
                SelectionContainer { Text(failure ?: notice) }
            }
        },
        confirmButton = {
            if (!exporting) {
                TextButton({ exporting = true }, Modifier.testTag("editor_export_confirm")) { Text("继续导出") }
            }
        },
        dismissButton = {
            TextButton(dismiss, Modifier.testTag("editor_export_cancel")) { Text(if (failure == null) "取消" else "关闭") }
        },
    )
}

private fun Changes.toEdit(
    size: IntSize,
    mosaic: Bitmap?,
    output: Output,
    live: Boolean,
): MediaEdit =
    MediaEdit(
        crop = layers.crop,
        rotation = layers.rotation,
        overlay = layers.overlay(size.width, size.height, mosaic),
        startMs = videoCut.start,
        endMs = videoCut.end,
        music = mix.track?.uri,
        musicStartMs = mix.cut.start,
        musicEndMs = mix.cut.end,
        originalVolume = mix.original,
        musicVolume = mix.volume,
        frameMs = coverMs.takeUnless { output == Output.Video },
        flattenPhoto = live && output == Output.Photo,
        copyVideo = live && output == Output.Video,
    )
