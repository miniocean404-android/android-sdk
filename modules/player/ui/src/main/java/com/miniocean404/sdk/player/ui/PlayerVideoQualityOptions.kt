package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.state.TrackSheetOption
import com.miniocean404.sdk.player.ui.state.TrackSheetSection
import com.miniocean404.sdk.player.ui.state.TrackSheetState

@Composable
internal fun VideoQualityOptions(
    sheet: TrackSheetState,
    slideFromEnd: Boolean,
) {
    val tracks =
        remember(sheet.videoTracks) {
            sheet.videoTracks.sortedWith(
                compareByDescending<TrackSheetOption> { track ->
                    track.format?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toLong() * it.height } ?: 0L
                }.thenByDescending { it.format?.bitrate ?: 0 },
            )
        }
    val best = tracks.first()
    val policy = sheet.videoQuality
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TrackTileGap)) {
        key(best.contentGeneration, best.id) { FeaturedVideoQuality(best, sheet.onTrackSelected) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = ((maxWidth + TrackTileGap) / (76.dp + TrackTileGap)).toInt().coerceIn(1, 3)
            val indices = (0 until tracks.size + (if (policy == null) 0 else 1)).toList()
            // Preserve the final quality row above Audio even for a short real ladder.
            val rows =
                if (slideFromEnd && indices.size in 2..columns) {
                    listOf(indices.take(1), indices.drop(1))
                } else {
                    indices.chunked(columns)
                }
            TrackTileRows(rows, columns) { index, modifier ->
                val track = tracks.getOrNull(index)
                if (track != null) {
                    key(track.id) {
                        TrackOptionTile(
                            track,
                            TrackSheetSection.Video,
                            track.selected && policy?.automatic != true,
                            track.tileTitle(),
                            track.format?.qualityDescription().orEmpty(),
                            modifier,
                            sheet.onTrackSelected,
                        )
                    }
                } else if (policy != null) {
                    TrackChoiceTile(
                        stringResource(R.string.sdk_player_ui_player_tracks_auto_quality),
                        stringResource(
                            if (policy.adaptive) {
                                R.string.sdk_player_ui_player_tracks_auto_adaptive
                            } else {
                                R.string.sdk_player_ui_player_tracks_auto_default
                            },
                        ),
                        policy.automatic,
                        13.sp,
                        FontWeight.Medium,
                        modifier
                            .clip(TrackTileShape)
                            .testTag("playerTracksVideoAutomatic")
                            .selectable(selected = policy.automatic, role = Role.RadioButton) {
                                sheet.onAutomaticVideoSelected(best.contentGeneration)
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedVideoQuality(
    track: TrackSheetOption,
    onSelect: (TrackSheetOption) -> Unit,
) {
    val format = track.format
    val title =
        if (format != null && (format.height > 0 || format.bitrate > 0)) {
            stringResource(R.string.sdk_player_ui_player_tracks_best_quality, track.tileTitle())
        } else {
            track.tileTitle()
        }
    val details =
        listOfNotNull(
            format?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width} × ${it.height}" },
            format?.qualityDescription()?.takeIf { it.isNotEmpty() },
        ).joinToString("   ")
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(TrackTileShape)
            .background(Color.White.copy(alpha = 0.16f))
            .testTag("playerTracksVideoFeatured")
            .clickable(role = Role.Button) { onSelect(track) },
    ) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 12.dp, end = 40.dp, top = 4.dp, bottom = 4.dp)) {
            Text(
                title,
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                details,
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TrackInfoButton(
            stringResource(R.string.sdk_player_ui_player_tracks_format_info),
            Color.White.copy(alpha = 0.15f),
            Modifier.align(Alignment.BottomEnd).size(24.dp).testTag("playerTracksVideoFormatInfo"),
        ) {
            listOfNotNull(
                track.label,
                format?.sampleMimeType,
                format?.bitrate?.takeIf { it > 0 }?.let { "$it bit/s" },
                format?.frameRate?.takeIf { it > 0f }?.let { "$it fps" },
            ).joinToString("\n")
        }
    }
}
