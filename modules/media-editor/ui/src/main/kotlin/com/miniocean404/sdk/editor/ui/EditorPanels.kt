package com.miniocean404.sdk.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun TextPanel(session: EditorSession) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(.5f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp),
    ) {
        EditorActions({ session.choose(null) }, { session.addLabel(text) }, text.isNotBlank())
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BasicTextField(
                text,
                { text = it },
                Modifier.fillMaxWidth().focusRequester(focus).testTag("editor_input"),
                singleLine = true,
                textStyle = TextStyle(color = session.color, fontSize = 28.sp, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(editorGreen),
            )
        }
        ColorRow(session, true)
    }
    LaunchedEffect(focus) { focus.requestFocus() }
}

@Composable
internal fun StickerPanel(
    session: EditorSession,
    modifier: Modifier,
) {
    val stickers =
        listOf(
            "😀",
            "😆",
            "🥰",
            "🤣",
            "🐱",
            "🐶",
            "🐣",
            "🤔",
            "😍",
            "😭",
            "😎",
            "🐼",
            "🤩",
            "🥳",
            "🙈",
            "👍",
            "❤️",
            "🎉",
            "👏",
            "🌈",
            "🤗",
            "🌸",
            "🥹",
            "🔥",
            "🫶",
            "🦊",
            "🐰",
            "🍒",
            "🌙",
            "🌻",
        )
    Column(modifier.fillMaxWidth().background(Color(0xFF303030))) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .background(Color(0xFF464646))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.FavoriteBorder, null, tint = Color.White)
            Text("  表情贴纸", color = Color.White)
            Spacer(Modifier.weight(1f))
            EditorIcon("close_stickers", Icons.Default.KeyboardArrowDown, "收起", { session.choose(null) })
        }
        LazyVerticalGrid(GridCells.Fixed(5), Modifier.height(250.dp).padding(horizontal = 8.dp)) {
            items(stickers.size) { index ->
                Text(
                    stickers[index],
                    fontSize = 42.sp,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .testTag("editor_sticker_$index")
                            .clickable {
                                session.addLabel(stickers[index])
                            }.padding(vertical = 10.dp),
                )
            }
        }
    }
}
