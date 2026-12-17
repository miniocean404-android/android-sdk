package com.miniocean404.sdk.editor.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.InsertEmoticon
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Rotate90DegreesCcw
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material.icons.outlined.AutoFixOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.editor.CropRect

internal val editorGreen = Color(0xFF54BE6D)

@Composable
internal fun EditorIcon(
    tag: String,
    image: ImageVector,
    name: String,
    click: () -> Unit,
    tint: Color = Color.White,
    enabled: Boolean = true,
) {
    Box(
        Modifier.size(44.dp).testTag("editor_$tag").clickable(enabled = enabled, role = Role.Button, onClick = click),
        contentAlignment = Alignment.Center,
    ) {
        Icon(image, name, tint = if (enabled) tint else tint.copy(.28f), modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun Done(
    tag: String,
    enabled: Boolean,
    click: () -> Unit,
) {
    Text(
        "完成",
        color = Color.White,
        fontSize = 15.sp,
        modifier =
            Modifier
                .background(editorGreen.copy(if (enabled) 1f else .5f), RoundedCornerShape(5.dp))
                .testTag(tag)
                .clickable(enabled = enabled, role = Role.Button, onClick = click)
                .padding(horizontal = 15.dp, vertical = 6.dp),
    )
}

@Composable
internal fun EditorActions(
    cancel: () -> Unit,
    done: () -> Unit,
    enabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("取消", color = Color.White, modifier = Modifier.testTag("editor_panel_cancel").clickable(onClick = cancel).padding(8.dp))
        Spacer(Modifier.weight(1f))
        Done("editor_panel_done", enabled, done)
    }
}

@Composable
internal fun EditorHeader(
    session: EditorSession,
    video: Boolean,
    live: Boolean,
    modifier: Modifier,
    cancel: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (video) {
            Box(
                Modifier.size(48.dp).testTag("editor_cancel").clickable(onClick = cancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.Undo,
                    "返回",
                    Modifier.size(25.dp).background(Color.White, CircleShape).padding(4.dp),
                    tint = Color.Black,
                )
            }
        } else {
            Text("取消", Modifier.testTag("editor_cancel").clickable(onClick = cancel).padding(6.dp), color = Color.White)
        }
        Spacer(Modifier.weight(1f))
        if (live) {
            Text(
                "◉ 实况  ▾",
                color = Color.White,
                fontSize = 14.sp,
                modifier =
                    Modifier
                        .background(Color.Black.copy(.42f), CircleShape)
                        .testTag("editor_live")
                        .clickable { session.showLiveOptions = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.weight(1f))
        }
        if (!video || session.canUndo || session.canRedo) {
            EditorIcon("undo", Icons.AutoMirrored.Outlined.Undo, "撤销", session::undo, enabled = session.canUndo)
            EditorIcon("redo", Icons.AutoMirrored.Outlined.Redo, "重做", session::redo, enabled = session.canRedo)
        }
    }
}

@Composable
internal fun EditorToolbar(
    session: EditorSession,
    video: Boolean,
    source: Uri,
    onAi: ((Uri) -> Unit)?,
    modifier: Modifier,
    done: () -> Unit,
) {
    val tool = session.tool
    val gradient = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.56f)))
    Column(modifier.fillMaxWidth().background(gradient).padding(top = 18.dp, bottom = 4.dp)) {
        if (tool == Tool.PEN || tool == Tool.MOSAIC) {
            ColorRow(session, false)
        }
        Row(
            Modifier.fillMaxWidth().height(if (video) 64.dp else 52.dp).padding(horizontal = if (video) 14.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                @Composable
                fun toolButton(
                    key: Tool,
                    icon: ImageVector,
                    name: String,
                ) {
                    EditorIcon(key.name.lowercase(), icon, name, {
                        session.choose(if (tool == key) null else key)
                        if (key == Tool.MUSIC) session.playing = true
                    }, if (tool == key) editorGreen else Color.White)
                }
                if (!video) toolButton(Tool.PEN, Icons.Default.Edit, "涂鸦")
                toolButton(Tool.STICKER, Icons.Default.InsertEmoticon, "表情")
                toolButton(Tool.TEXT, Icons.Default.TextFields, "文字")
                if (video) {
                    toolButton(Tool.MUSIC, Icons.Default.MusicNote, "配乐")
                    toolButton(Tool.TRIM, Icons.Default.VideoSettings, "剪辑")
                    toolButton(Tool.PEN, Icons.Default.Edit, "涂鸦")
                }
                toolButton(Tool.CROP, Icons.Default.CropRotate, "裁剪与旋转")
                if (!video) toolButton(Tool.MOSAIC, Icons.Default.GridOn, "马赛克")
            }
            if (video) Done("editor_done", true, done)
        }
        if (!video) {
            HorizontalDivider(color = Color.White.copy(.08f))
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .background(Color.DarkGray.copy(.65f), CircleShape)
                        .testTag("editor_ai")
                        .clickable(enabled = onAi != null, role = Role.Button) { onAi?.invoke(source) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(2) {
                        Box(Modifier.size(5.dp, 8.dp).background(Color.White, CircleShape))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(" AI处理", fontSize = 13.sp, color = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Done("editor_done", true, done)
            }
        }
    }
}

@Composable
internal fun ColorRow(
    session: EditorSession,
    text: Boolean,
) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (text) {
            Icon(Icons.Default.TextFields, "文字颜色", tint = Color.White)
        } else {
            EditorIcon("erase", Icons.Outlined.AutoFixOff, "橡皮擦", {
                session.eraser = !session.eraser
            }, if (session.eraser) editorGreen else Color.White)
        }
        if (session.tool == Tool.MOSAIC) {
            EditorIcon("pixelate", Icons.Default.GridOn, "马赛克", { session.eraser = false })
            Spacer(Modifier.weight(1f))
        } else {
            palette.forEachIndexed { index, color ->
                val selected = session.color == color && !session.eraser
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("editor_color_$index")
                        .semantics { contentDescription = listOf("白", "黑", "红", "橙", "黄", "浅绿", "绿", "蓝")[index] }
                        .clickable {
                            session.eraser = false
                            session.color = color
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 25.dp else 18.dp)
                            .background(color, CircleShape)
                            .border(if (selected) 2.dp else 1.dp, Color.White, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CropActions(
    session: EditorSession,
    modifier: Modifier,
) {
    val layers = session.draft.layers
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            EditorIcon("rotate", Icons.Default.Rotate90DegreesCcw, "逆时针旋转", {
                session.updateLayers(layers.copy(rotation = (layers.rotation + 270) % 360))
            })
            Spacer(Modifier.weight(1f))
            Text(
                "还原",
                color = Color.White,
                modifier =
                    Modifier
                        .testTag("editor_reset")
                        .clickable {
                            session.updateLayers(layers.copy(crop = CropRect(), rotation = 0))
                        }.padding(12.dp),
            )
        }
        HorizontalDivider(color = Color.White.copy(.1f))
        Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            EditorIcon("panel_cancel", Icons.Default.Close, "取消", { session.choose(null) })
            Spacer(Modifier.weight(1f))
            EditorIcon("panel_done", Icons.Default.Check, "完成", session::accept)
        }
    }
}
