package com.miniocean404.sdk.player.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.danmu.DanmuPosition

private data class DanmuSkin(
    @StringRes val name: Int,
    val border: Color?,
    val sampleEmoji: String,
)

private val skins =
    listOf(
        DanmuSkin(R.string.sdk_player_ui_danmu_composer_skin_none, null, "🎬"),
        DanmuSkin(R.string.sdk_player_ui_danmu_composer_skin_gold, Color(0xFFFFCE68), "✨"),
        DanmuSkin(R.string.sdk_player_ui_danmu_composer_skin_cyan, Color(0xFF64DDF4), "🥤"),
        DanmuSkin(R.string.sdk_player_ui_danmu_composer_skin_pink, Color(0xFFFF9FC9), "❤️"),
        DanmuSkin(R.string.sdk_player_ui_danmu_composer_skin_purple, Color(0xFFBCACFF), "🎉"),
    )

private val textColors = listOf(0xFFFFFFFF, 0xFFFFDE73, 0xFF82E49D, 0xFF91D8FF, 0xFFFFA1BE, 0xFFD1BAFF)

private enum class StyleSection { Style, Skin, Color }

@Composable
internal fun DanmuComposerStyle(
    composer: DanmuComposer,
    height: Dp,
) {
    var section by remember { mutableStateOf(StyleSection.Style) }
    Column(
        Modifier
            .fillMaxWidth()
            .height(height)
            .testTag("playerDanmuComposerStylePanel")
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp),
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            ComposerStyleTab(
                R.string.sdk_player_ui_danmu_composer_style,
                "playerDanmuComposerStylePosition",
                section == StyleSection.Style,
            ) {
                section = StyleSection.Style
            }
            ComposerStyleTab(R.string.sdk_player_ui_danmu_skin, "playerDanmuComposerStyleSkin", section == StyleSection.Skin) {
                section = StyleSection.Skin
            }
            ComposerStyleTab(
                R.string.sdk_player_ui_danmu_composer_color,
                "playerDanmuComposerStyleAppearance",
                section == StyleSection.Color,
            ) {
                section = StyleSection.Color
            }
        }

        if (section == StyleSection.Color) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                textColors.forEachIndexed { index, value ->
                    val textColor = value.toInt().takeUnless { index == 0 }
                    val color = Color(value)
                    val selected = composer.textColor == textColor
                    Box(
                        Modifier
                            .size(48.dp)
                            .testTag("playerDanmuComposerTextColor_$index")
                            .selectable(selected, role = Role.RadioButton) { composer.textColor = textColor }
                            .semantics { contentDescription = "#${value.toString(16).takeLast(6).uppercase()}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .background(color, CircleShape)
                                .border(
                                    if (selected) 3.dp else 0.dp,
                                    if (selected) PlayerControlAccent else Color.Transparent,
                                    CircleShape,
                                ),
                        )
                    }
                }
            }
        } else {
            if (section == StyleSection.Style) {
                ComposerStyleRow(R.string.sdk_player_ui_danmu_composer_position) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        PositionChoice(R.string.sdk_player_ui_danmu_composer_position_scroll, "Scroll", DanmuPosition.SCROLL, composer)
                        PositionChoice(R.string.sdk_player_ui_danmu_composer_position_top, "Top", DanmuPosition.TOP, composer)
                    }
                }
            }
            ComposerStyleRow(R.string.sdk_player_ui_danmu_composer_skin) {
                FlowRow(maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    skins.forEachIndexed { index, skin ->
                        val border = skin.border?.toArgb()
                        val selected = composer.skinColor == border
                        val shape = RoundedCornerShape(7.dp)
                        val name = stringResource(skin.name)
                        Box(
                            Modifier
                                .width(112.dp)
                                .heightIn(min = 48.dp)
                                .testTag("playerDanmuComposerSkin_$index")
                                .selectable(selected, role = Role.RadioButton) { composer.skinColor = border }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 35.dp)
                                    .background(ComposerControl, shape)
                                    .then(if (selected) Modifier.border(2.dp, Color.White, shape) else Modifier)
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                // 本地皮肤只给弹幕文字加矩形边框，示例表情与输入面板使用相同的可发送字符。
                                Text(
                                    "${skin.sampleEmoji} $name",
                                    Modifier
                                        .then(if (skin.border != null) Modifier.border(1.dp, skin.border) else Modifier)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    color = composer.textColor?.let { Color(it) } ?: Color.White,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerStyleTab(
    @StringRes label: Int,
    tag: String,
    selected: Boolean,
    select: () -> Unit,
) {
    Text(
        stringResource(label),
        Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
            .selectable(selected, role = Role.Tab, onClick = select)
            .padding(vertical = 12.dp),
        color = if (selected) Color.White else Color.LightGray,
        fontSize = 15.sp,
    )
}

@Composable
private fun ComposerStyleRow(
    @StringRes label: Int,
    controls: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.widthIn(min = 36.dp).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            Text(stringResource(label), color = Color.White, fontSize = 14.sp)
        }
        Box(Modifier.weight(1f)) { controls() }
    }
}

@Composable
private fun PositionChoice(
    @StringRes label: Int,
    tag: String,
    position: DanmuPosition,
    composer: DanmuComposer,
) {
    val selected = composer.position == position
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .testTag("playerDanmuComposerPosition$tag")
            .selectable(selected, role = Role.RadioButton) { composer.position = position }
            .padding(vertical = 7.dp)
            .heightIn(min = 34.dp)
            .widthIn(min = 84.dp)
            .background(ComposerControl, shape)
            .border(if (selected) 2.dp else 0.dp, if (selected) Color.White else Color.Transparent, shape)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Subtitles, null, Modifier.size(20.dp), tint = Color.White)
        Text(stringResource(label), color = Color.White, fontSize = 14.sp)
    }
}

private val composerEmoji =
    listOf(
        "😄",
        "👋",
        "😲",
        "😉",
        "😎",
        "🤩",
        "🤔",
        "🥤",
        "🍉",
        "😭",
        "🐶",
        "🙌",
        "😥",
        "😂",
        "💔",
        "🔎",
        "❤️",
        "👍",
        "👏",
        "🎉",
        "✨",
        "🔥",
        "👩🏽‍🚀",
        "🐱",
        "🥰",
        "😅",
        "🫶",
        "🤝",
        "🌈",
        "🎬",
        "🙈",
        "💯",
    )

@Composable
internal fun DanmuComposerEmoji(
    composer: DanmuComposer,
    height: Dp,
) {
    Column(Modifier.fillMaxWidth().height(height).testTag("playerDanmuComposerEmojiPanel")) {
        Text(
            stringResource(R.string.sdk_player_ui_danmu_composer_emoji_title),
            Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
            color = Color.White,
            fontSize = 15.sp,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            LazyVerticalGrid(
                columns = GridCells.Fixed((maxWidth / 76.dp).toInt().coerceIn(1, 8)),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 48.dp),
            ) {
                items(composerEmoji.size) { index ->
                    val emoji = composerEmoji[index]
                    Box(
                        Modifier
                            .height(66.dp)
                            .testTag("playerDanmuComposerEmoji_$index")
                            .clickable(role = Role.Button) { composer.insert(emoji) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(emoji, fontSize = 48.sp, maxLines = 1)
                    }
                }
            }
            Box(
                Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(10.dp)).background(Color(0xEE262626)),
            ) {
                ComposerIcon(
                    Icons.AutoMirrored.Outlined.Backspace,
                    R.string.sdk_player_ui_danmu_composer_emoji_delete,
                    "playerDanmuComposerEmojiDelete",
                ) {
                    composer.delete()
                }
            }
        }
    }
}

@Composable
internal fun DanmuComposerVoice(
    speech: DanmuSpeechRecognition,
    height: Dp,
) {
    val status =
        when {
            speech.finishing -> R.string.sdk_player_ui_danmu_composer_voice_processing
            speech.hasResult -> R.string.sdk_player_ui_danmu_composer_voice_ready
            speech.ready -> R.string.sdk_player_ui_danmu_composer_voice_listening
            else -> R.string.sdk_player_ui_danmu_composer_voice_waiting
        }
    val levelLabel = stringResource(R.string.sdk_player_ui_danmu_composer_voice_level)
    Column(
        Modifier
            .fillMaxWidth()
            .height(height)
            .then(if (speech.ready && !speech.finishing) Modifier.testTag("playerDanmuComposerVoicePanel") else Modifier)
            .padding(top = 8.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(status), color = Color.White, fontSize = 14.sp)
        if (speech.ready && !speech.finishing) {
            val levels = speech.samples
            val level = if (speech.listening) levels.lastOrNull() ?: 0f else 0f
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("playerDanmuComposerVoiceWaveform")
                    .semantics {
                        contentDescription = levelLabel
                        progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                    },
            ) {
                val columns = (size.width / 8.dp.toPx()).toInt().coerceIn(1, 100)
                val spacing = size.width / columns
                val visible = levels.takeLast(columns)
                repeat(columns) { index ->
                    val sample = visible.getOrElse(index - columns + visible.size) { 0f }
                    val half = 1.dp.toPx() + sample * size.height * 0.33f
                    val x = (index + 0.5f) * spacing
                    drawLine(Color.White, Offset(x, center.y - half), Offset(x, center.y + half), 2.dp.toPx(), StrokeCap.Round)
                }
            }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ComposerControl)
                    .testTag("playerDanmuComposerVoiceDone")
                    .clickable(enabled = !speech.finishing, role = Role.Button, onClick = speech::finish)
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.sdk_player_ui_danmu_composer_voice_done), color = Color.White, fontSize = 15.sp)
            }
        }
    }
}
