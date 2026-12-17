package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import coil3.compose.AsyncImage
import com.miniocean404.sdk.player.effect.PicturePreset
import com.miniocean404.sdk.player.effect.PictureProfile
import com.miniocean404.sdk.player.ui.state.PictureParamsState
import com.miniocean404.sdk.player.ui.state.TrackSheetOption
import com.miniocean404.sdk.player.ui.state.TrackSheetSection
import java.util.Locale
import com.miniocean404.sdk.player.R as CoreR

internal val TrackTileShape = RoundedCornerShape(8.dp)
internal val TrackTileGap = 6.dp

@Composable
internal fun <T> TrackTileGrid(
    items: List<T>,
    maxColumns: Int,
    minTileWidth: Dp,
    modifier: Modifier,
    tile: @Composable (T, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = ((maxWidth + TrackTileGap) / (minTileWidth + TrackTileGap)).toInt().coerceIn(1, maxColumns)
        TrackTileRows(items.chunked(columns), columns, tile)
    }
}

@Composable
internal fun <T> TrackTileRows(
    rows: List<List<T>>,
    columns: Int,
    tile: @Composable (T, Modifier) -> Unit,
) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(TrackTileGap)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TrackTileGap)) {
                row.forEach { item -> tile(item, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private val Format.resolutionLines: Int
    get() = if (width > 0 && height > 0) minOf(width, height) else height

internal fun Format.qualityLabel(): String? =
    when {
        resolutionLines == 2160 && maxOf(width, height) >= 3840 -> "4K"
        resolutionLines > 0 -> "${resolutionLines}P"
        else -> null
    }

@Composable
internal fun Format.qualityDescription(): String {
    val grade =
        when {
            resolutionLines >= 2160 -> stringResource(R.string.sdk_player_ui_player_tracks_quality_uhd)
            resolutionLines >= 1080 -> stringResource(R.string.sdk_player_ui_player_tracks_quality_hd)
            resolutionLines >= 720 -> stringResource(R.string.sdk_player_ui_player_tracks_quality_hd_ready)
            resolutionLines >= 480 -> stringResource(R.string.sdk_player_ui_player_tracks_quality_sd)
            else -> null
        }
    val range =
        when (colorInfo?.colorTransfer) {
            C.COLOR_TRANSFER_ST2084, C.COLOR_TRANSFER_HLG -> "HDR"
            C.COLOR_TRANSFER_SDR, C.COLOR_TRANSFER_SRGB, C.COLOR_TRANSFER_GAMMA_2_2 -> "SDR"
            else -> null
        }
    return listOfNotNull(grade, range).joinToString(" ")
}

internal fun TrackSheetOption.tileTitle(): String =
    format?.qualityLabel() ?: language?.takeIf { it.isNotBlank() } ?: label.substringBefore(" / ")

@Composable
internal fun Format.channelLabel(): String? =
    when {
        channelCount == 1 -> stringResource(CoreR.string.sdk_player_player_channel_mono)
        channelCount == 2 -> stringResource(CoreR.string.sdk_player_player_channel_stereo)
        channelCount > 2 -> stringResource(R.string.sdk_player_ui_player_audio_channels, channelCount)
        else -> null
    }

@Composable
internal fun AudioTrackOptionTile(
    track: TrackSheetOption,
    optionCount: Int,
    modifier: Modifier,
    onSelect: (TrackSheetOption) -> Unit,
) {
    val format = track.format
    val locale = LocalConfiguration.current.locales[0]
    val sourceLanguage = track.language?.takeIf { it.isNotBlank() }
    val languageTag = format?.language?.takeUnless { it.isBlank() || it.equals("und", ignoreCase = true) }
    val language =
        if (locale.language == Locale.CHINESE.language && sourceLanguage != null) {
            sourceLanguage
        } else {
            languageTag?.let { tag -> Locale.forLanguageTag(tag).getDisplayName(locale).ifBlank { tag } } ?: sourceLanguage
        }
    val name =
        format
            ?.labels
            ?.firstOrNull()
            ?.value
            ?.takeIf { it.isNotBlank() }
    val channels = format?.channelLabel()
    val standard =
        optionCount == 1 && format != null && format.channelCount in 1..2 &&
            (format.roleFlags == 0 || format.roleFlags == C.ROLE_FLAG_MAIN) && format.sampleMimeType != MimeTypes.AUDIO_E_AC3_JOC &&
            (name == null || name == language)
    val title =
        if (standard) {
            stringResource(R.string.sdk_player_ui_player_tracks_audio_standard_option)
        } else {
            language ?: name ?: channels ?: track.tileTitle()
        }
    val detail = if (standard) "" else listOfNotNull(name, channels).distinct().filterNot { it == title }.joinToString(" · ")
    TrackOptionTile(track, TrackSheetSection.Audio, track.selected, title, detail, modifier, onSelect)
}

@Composable
internal fun TrackOptionTile(
    track: TrackSheetOption,
    section: TrackSheetSection,
    selected: Boolean,
    title: String,
    detail: String,
    modifier: Modifier,
    onSelect: (TrackSheetOption) -> Unit,
) {
    val video = section == TrackSheetSection.Video
    TrackChoiceTile(
        title,
        detail,
        selected,
        if (video) 17.sp else 13.sp,
        if (video) FontWeight.SemiBold else FontWeight.Normal,
        modifier
            .clip(TrackTileShape)
            .testTag("playerTracks${section.name}Option_${track.id}")
            .selectable(selected = selected, role = Role.RadioButton) { onSelect(track) }
            .semantics { contentDescription = track.label },
    )
}

@Composable
internal fun TrackChoiceTile(
    title: String,
    detail: String,
    selected: Boolean,
    titleSize: TextUnit,
    titleWeight: FontWeight,
    modifier: Modifier,
) {
    val ink = if (selected) Color(0xFF141414) else Color.White
    Column(
        modifier
            .heightIn(min = 60.dp)
            .background(Color.White.copy(alpha = if (selected) 0.90f else 0.16f), TrackTileShape)
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            color = ink,
            letterSpacing = 0.sp,
            fontSize = titleSize,
            lineHeight = (titleSize.value + 3).sp,
            fontWeight = titleWeight,
            maxLines = if (detail.isEmpty()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (detail.isNotEmpty()) {
            Text(
                text = detail,
                color = ink,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun TrackInfoButton(
    title: String,
    tint: Color,
    modifier: Modifier,
    details: @Composable () -> String,
) {
    var showDetails by remember { mutableStateOf(false) }
    IconButton(onClick = { showDetails = true }, modifier = modifier) {
        Icon(Icons.Filled.Info, contentDescription = title, tint = tint, modifier = Modifier.size(14.dp))
    }
    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(title) },
            text = { Text(details()) },
            confirmButton = { TextButton(onClick = { showDetails = false }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
}

@Composable
internal fun TrackFilterInfo(state: PictureParamsState) {
    TrackInfoButton(
        stringResource(R.string.sdk_player_ui_player_tracks_filter_info),
        Color.White.copy(alpha = 0.25f),
        Modifier.size(20.dp).testTag("playerTracksFilterInfo"),
    ) {
        val preset = state.preset
        val profile = if (preset == PicturePreset.Custom) state.tuning else PictureProfile.of(preset)
        listOfNotNull(
            stringResource(preset.filterLabelRes()),
            String.format(
                LocalConfiguration.current.locales[0],
                "%s  %.2f",
                stringResource(R.string.sdk_player_ui_player_picture_saturation),
                profile.saturation,
            ),
            String.format(
                LocalConfiguration.current.locales[0],
                "%s  %.2f",
                stringResource(R.string.sdk_player_ui_player_picture_contrast),
                profile.contrast,
            ),
            state.unavailableReason.hintRes()?.let { stringResource(it) },
        ).joinToString("\n")
    }
}

private fun PicturePreset.filterLabelRes(): Int =
    if (this ==
        PicturePreset.Original
    ) {
        R.string.sdk_player_ui_player_tracks_original
    } else {
        labelRes()
    }

@Composable
internal fun TrackFilterPresets(
    state: PictureParamsState,
    artwork: String?,
) {
    TrackTileGrid(PicturePreset.entries, 2, 100.dp, Modifier.testTag("playerPicturePresets")) { preset, modifier ->
        val selected = state.preset == preset
        val profile = if (preset == PicturePreset.Custom) state.tuning else PictureProfile.of(preset)
        val colorFilter = remember(profile) { posterColorFilter(profile) }
        val label = stringResource(preset.filterLabelRes())
        Box(
            modifier
                .aspectRatio(16f / 9f)
                .clip(TrackTileShape)
                .background(Color.White.copy(alpha = 0.16f))
                .then(if (selected) Modifier.border(1.dp, Color.White, TrackTileShape) else Modifier)
                .testTag("playerPicturePreset_${preset.name}")
                .selectable(selected = selected, role = Role.RadioButton) { state.onPresetSelected(preset) },
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (!artwork.isNullOrBlank()) {
                AsyncImage(
                    model = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.75f),
                    ),
                ),
            )
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun posterColorFilter(profile: PictureProfile): ColorFilter? {
    if (profile.isColorNoOp) return null
    val matrix = ColorMatrix().apply { setToSaturation(profile.saturation) }
    val offset = (profile.brightness + (1f - profile.contrast) / 2f) * 255f
    floatArrayOf(profile.redGain, 1f, profile.blueGain).forEachIndexed { row, gain ->
        for (channel in 0..2) matrix[row, channel] = matrix[row, channel] * profile.contrast * gain
        matrix[row, 4] = offset * gain
    }
    return ColorFilter.colorMatrix(matrix)
}
