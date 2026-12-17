package com.miniocean404.sdk.editor.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class Track(
    val title: String,
) {
    Carefree("Carefree"),
    Monkeys("Monkeys Spinning Monkeys"),
    ;

    val uri: Uri get() = Uri.parse("https://incompetech.com/music/royalty-free/mp3-royaltyfree/${Uri.encode(title)}.mp3")
    val credit get() = "$title · Kevin MacLeod (incompetech.com) · CC BY 4.0 https://creativecommons.org/licenses/by/4.0/"
}

@Composable
internal fun MusicPanel(
    session: EditorSession,
    playback: EditorPlayback?,
    modifier: Modifier,
) {
    val mix = session.draft.mix

    fun update(next: Mix) {
        session.draft = session.draft.copy(mix = next)
    }
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf(false) }
    Column(modifier.background(Color.Black.copy(.6f)).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            EditorIcon("music_search", Icons.Default.Search, "搜索", {
                search = !search
                query = ""
            })
            if (search) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("music_query"),
                    cursorBrush = SolidColor(Color.White),
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                )
            } else {
                Text("搜索", color = Color.White)
                Spacer(Modifier.weight(1f))
            }
            if (mix.track != null) {
                EditorIcon(
                    "music_preview",
                    if (session.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (session.playing) "暂停试听" else "试听",
                    { session.playing = !session.playing },
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(horizontal = 36.dp),
        ) {
            items(Track.entries.filter { it.title.contains(query, ignoreCase = true) }) { track ->
                val selected = mix.track == track
                val color = if (selected || mix.track == null) Color.Black else Color.White
                Column(
                    Modifier
                        .width(296.dp)
                        .background(if (color == Color.Black) Color.White else Color.White.copy(.28f), RoundedCornerShape(16.dp))
                        .testTag("music_${track.name}")
                        .clickable {
                            update(mix.copy(track = track, cut = Cut(), volume = mix.volume.takeIf { it > 0f } ?: 1f))
                            session.playing = true
                        }.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, null, tint = color)
                        Text(track.title, color = color, fontSize = 15.sp, modifier = Modifier.weight(1f).basicMarquee())
                        if (selected) Icon(Icons.Default.CheckCircle, "已选择", tint = editorGreen)
                    }
                    Text(track.credit, color = color, fontSize = 11.sp, lineHeight = 14.sp)
                }
            }
        }
        Column(Modifier.padding(horizontal = 24.dp)) {
            if (mix.track != null) {
                val duration = playback?.duration ?: 0L
                if (duration > 0L) {
                    val end = mix.cut.end ?: duration
                    val rangeState =
                        remember(mix.track, duration) {
                            RangeSliderState(mix.cut.start.toFloat(), end.toFloat(), 0, 0f..duration.toFloat())
                        }
                    rangeState.startValue = mix.cut.start.toFloat()
                    rangeState.endValue = end.toFloat()
                    Text("配乐片段  ${clockText(mix.cut.start)} – ${clockText(end)}", fontSize = 12.sp, color = Color.White)
                    RangeSlider(
                        state = rangeState,
                        modifier = Modifier.testTag("music_range"),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = editorGreen),
                        onValueChange = { range ->
                            val left = range.start.toLong() != mix.cut.start
                            update(
                                mix.copy(
                                    cut =
                                        mix.cut.moveHandle(
                                            left,
                                            if (left) range.start.toLong() else range.endInclusive.toLong(),
                                            duration,
                                        ),
                                ),
                            )
                        },
                    )
                } else {
                    Text(playback?.error ?: "正在载入配乐…", color = Color.White, fontSize = 13.sp)
                }
                Text("分享时请附上曲目署名和许可链接，并注明剪辑。", color = Color.White, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Volume("music", "配乐", mix.volume, mix.track != null, Modifier.weight(1f)) { update(mix.copy(volume = it)) }
                Volume("original", "视频原声", mix.original, true, Modifier.weight(1f)) { update(mix.copy(original = it)) }
            }
            EditorActions({ session.choose(null) }, {
                if (mix.volume == 0f) update(Mix(original = mix.original))
                session.accept()
            })
        }
    }
}

@Composable
private fun Volume(
    tag: String,
    name: String,
    value: Float,
    enabled: Boolean,
    modifier: Modifier,
    change: (Float) -> Unit,
) {
    Column(modifier) {
        Row(
            Modifier.height(38.dp).testTag("toggle_$tag").clickable(enabled = enabled) { change(if (value > 0) 0f else 1f) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (value > 0 && enabled) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                null,
                modifier = Modifier.size(16.dp),
                tint = Color.White,
            )
            Text(" $name", color = Color.White, fontSize = 14.sp)
        }
        val volume = remember { SliderState(value = value, steps = 0, trackRange = 0f..1f) }
        volume.value = value
        Slider(
            state = volume,
            onValueChange = change,
            modifier = Modifier.height(32.dp).testTag("volume_$tag"),
            enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = editorGreen),
        )
    }
}
