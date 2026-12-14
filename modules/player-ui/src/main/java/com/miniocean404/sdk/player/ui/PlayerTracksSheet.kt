package com.miniocean404.sdk.player.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.PlaybackService
import com.miniocean404.sdk.player.effect.PicturePreset
import com.miniocean404.sdk.player.ui.panel.LocalPlayerPanelDismiss
import com.miniocean404.sdk.player.ui.panel.PlayerPanel
import com.miniocean404.sdk.player.ui.state.TrackSheetOption
import com.miniocean404.sdk.player.ui.state.TrackSheetSection
import com.miniocean404.sdk.player.ui.state.TrackSheetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TRACK_SOURCE_CHECK_INTERVAL_MS = 750L

@Composable
internal fun PlayerTracksSheet(
    sheet: TrackSheetState,
    slideFromEnd: Boolean,
    onDismiss: () -> Unit,
) {
    val list = key(sheet) { rememberLazyListState(initialFirstVisibleItemIndex = sheet.initialSection.ordinal) }
    val audioPeek = with(LocalDensity.current) { 80.dp.roundToPx() }
    var customizing by remember(sheet) { mutableStateOf(false) }
    val activeSection by remember(list, sheet) {
        derivedStateOf {
            val layout = list.layoutInfo
            val first = layout.visibleItemsInfo.firstOrNull()
            if (first == null) {
                sheet.initialSection
            } else {
                // Let the next heading take focus while the previous tiles are still leaving the viewport.
                val quarter = (layout.viewportEndOffset - layout.viewportStartOffset) / 4
                val lead = minOf(quarter, first.size / 2)
                val remaining = first.offset + first.size - layout.viewportStartOffset
                val index = if (remaining <= lead) first.index + 1 else first.index
                TrackSheetSection.entries[index.coerceAtMost(TrackSheetSection.Filter.ordinal)]
            }
        }
    }
    val scope = rememberCoroutineScope()
    val pane = stringResource(R.string.sdk_player_ui_player_tracks_panel_title)
    val startMargin = if (slideFromEnd) 23.5.dp else 16.dp
    val endMargin = if (slideFromEnd) 24.5.dp else 16.dp

    var source by remember(sheet) { mutableStateOf(sheet.trackSource()) }
    LaunchedEffect(sheet) {
        while (true) {
            // The view may acquire a different native engine while the drawer is open.
            source = sheet.trackSource()
            if (source.changes == null) sheet.refreshTracks()
            delay(TRACK_SOURCE_CHECK_INTERVAL_MS)
        }
    }
    LaunchedEffect(sheet, source) { source.changes?.collect { sheet.refreshTracks() } }
    val hasVideo = sheet.videoTracks.isNotEmpty()
    LaunchedEffect(list, hasVideo) {
        if (hasVideo && sheet.initialSection == TrackSheetSection.Audio) {
            snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
            if (list.firstVisibleItemIndex == TrackSheetSection.Audio.ordinal && list.firstVisibleItemScrollOffset == 0) {
                list.scrollToItem(TrackSheetSection.Audio.ordinal, list.sectionOffset(TrackSheetSection.Audio, audioPeek, sheet))
            }
        }
    }
    PlayerPanel(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("playerTracksPanel").semantics { paneTitle = pane },
        containerColor = Color(0xFF171717),
        isScrollable = false,
        slideFromEnd = slideFromEnd,
        title = null,
        headerContent = {
            val insets =
                if (slideFromEnd) {
                    Modifier
                } else {
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    )
                }
            TrackSheetHeader(
                sheet,
                activeSection,
                insets.padding(start = startMargin, end = if (slideFromEnd) 12.dp else 4.dp, top = if (slideFromEnd) 4.dp else 0.dp),
            ) { section ->
                customizing = false
                scope.launch { list.animateScrollToItem(section.ordinal, list.sectionOffset(section, audioPeek, sheet)) }
            }
        },
    ) {
        BackHandler(enabled = customizing) {
            customizing = false
            scope.launch { list.scrollToItem(TrackSheetSection.Video.ordinal) }
        }
        val insets =
            if (slideFromEnd) {
                Modifier
            } else {
                Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
            }
        MaterialTheme(colorScheme = PlayerPanelScheme) {
            BoxWithConstraints(Modifier.fillMaxSize().then(insets).padding(start = startMargin, end = endMargin)) {
                val viewportHeight = maxHeight
                LazyColumn(modifier = Modifier.fillMaxSize().testTag("playerTracksScroll"), state = list) {
                    item(key = TrackSheetSection.Video.name) {
                        val picture = sheet.picture
                        TrackSection(TrackSheetSection.Video, Modifier, action = {
                            if (picture != null && sheet.videoTracks.isNotEmpty()) {
                                Spacer(Modifier.weight(1f))
                                TrackCustomAction(customizing) { customizing = !customizing }
                            }
                        }) {
                            when {
                                sheet.videoTracks.isEmpty() -> {
                                    EmptyTrackSection(TrackSheetSection.Video, R.string.sdk_player_ui_player_no_video_track)
                                }

                                customizing && picture != null -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        picture.unavailableReason.hintRes()?.let { PlayerDrawerValue(stringResource(it)) }
                                        PictureTuningControls(picture.tuning, "playerTracksCustom") { profile ->
                                            picture.updateTuning(profile)
                                            if (picture.preset != PicturePreset.Custom) picture.onPresetSelected(PicturePreset.Custom)
                                        }
                                    }
                                }

                                else -> {
                                    VideoQualityOptions(sheet, slideFromEnd)
                                }
                            }
                        }
                    }
                    item(key = TrackSheetSection.Audio.name) {
                        TrackSection(TrackSheetSection.Audio, Modifier, null) {
                            if (sheet.audioTracks.isEmpty()) {
                                EmptyTrackSection(TrackSheetSection.Audio, R.string.sdk_player_ui_player_no_audio_track)
                            } else {
                                TrackTileGrid(sheet.audioTracks, 2, 76.dp, Modifier) { track, modifier ->
                                    key(track.id) {
                                        AudioTrackOptionTile(track, sheet.audioTracks.size, modifier, sheet.onTrackSelected)
                                    }
                                }
                            }
                        }
                    }
                    item(key = TrackSheetSection.Filter.name) {
                        // A short final section still needs space to reach the top of the viewport.
                        val picture = sheet.picture
                        TrackSection(TrackSheetSection.Filter, Modifier.heightIn(min = viewportHeight), action = {
                            if (picture != null) TrackFilterInfo(picture)
                        }) {
                            if (picture == null) {
                                EmptyTrackSection(TrackSheetSection.Filter, R.string.sdk_player_ui_player_tracks_filter_unavailable)
                            } else {
                                val generation =
                                    sheet.videoTracks.firstOrNull()?.contentGeneration
                                        ?: sheet.audioTracks.firstOrNull()?.contentGeneration
                                val artwork =
                                    remember(sheet, generation) {
                                        PlaybackService
                                            .peek()
                                            ?.controller()
                                            ?.vod()
                                            ?.pic
                                    }
                                PictureParams(picture, Modifier) { TrackFilterPresets(picture, artwork) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSheetHeader(
    sheet: TrackSheetState,
    active: TrackSheetSection,
    modifier: Modifier,
    onSectionSelected: (TrackSheetSection) -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).testTag("playerTracksTabs")) {
            val gap = minOf(14.dp, maxWidth * 0.045f)
            val maxTabWidth = maxOf((maxWidth - gap * 2) / 3, 48.dp * LocalDensity.current.fontScale)
            Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                TrackSheetSection.entries.forEach { section ->
                    val summary =
                        when (section) {
                            TrackSheetSection.Video -> {
                                val policy = sheet.videoQuality
                                policy?.takeIf { it.automatic }?.playingFormat?.qualityLabel()
                                    ?: selectedTrackSummary(sheet.videoTracks) { it.tileTitle() }
                            }

                            TrackSheetSection.Audio -> {
                                selectedTrackSummary(sheet.audioTracks) { track ->
                                    val format = track.format
                                    if (format?.channelCount ==
                                        2
                                    ) {
                                        stringResource(R.string.sdk_player_ui_player_audio_standard)
                                    } else {
                                        format?.channelLabel()
                                    }
                                }
                            }

                            TrackSheetSection.Filter -> {
                                null
                            }
                        }
                    TrackHeaderTab(section, summary, active == section, maxTabWidth) { onSectionSelected(section) }
                }
            }
        }
        PlayerHitTarget(
            modifier = Modifier.size(48.dp),
            testTag = "playerTracksClose",
            contentDescription = stringResource(R.string.sdk_player_ui_player_panel_close),
            onClick = LocalPlayerPanelDismiss.current,
            onLongClick = null,
        ) {
            Icon(painterResource(R.drawable.sdk_player_ui_player_ic_close), null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun TrackHeaderTab(
    section: TrackSheetSection,
    summary: String?,
    selected: Boolean,
    maxWidth: Dp,
    onClick: () -> Unit,
) {
    val ink = Color.White.copy(alpha = if (selected) 1f else 0.50f)
    Box(
        Modifier
            .widthIn(max = maxWidth)
            .heightIn(min = 48.dp)
            .testTag("playerTracksTab${section.name}")
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.offset(y = (-1.5f).dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                stringResource(section.labelRes()),
                Modifier.alignByBaseline(),
                color = ink,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                // Reserve the reference summary widths so a shorter language or resolution keeps the next tab aligned.
                val summaryWidth =
                    with(LocalDensity.current) {
                        (if (section == TrackSheetSection.Audio) 27.sp else 21.sp).toDp()
                    }
                Text(
                    summary,
                    Modifier.alignByBaseline().widthIn(min = summaryWidth),
                    color = ink,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@StringRes
private fun TrackSheetSection.labelRes(): Int =
    when (this) {
        TrackSheetSection.Video -> R.string.sdk_player_ui_player_tracks_video
        TrackSheetSection.Audio -> R.string.sdk_player_ui_player_tracks_audio
        TrackSheetSection.Filter -> R.string.sdk_player_ui_player_tracks_filter
    }

@Composable
private fun selectedTrackSummary(
    tracks: List<TrackSheetOption>,
    summary: @Composable (TrackSheetOption) -> String?,
): String? {
    val selected = tracks.filter { it.selected }
    return when {
        tracks.isEmpty() -> stringResource(R.string.sdk_player_ui_player_tracks_no_tracks)
        selected.isEmpty() -> stringResource(R.string.sdk_player_ui_player_tracks_unselected)
        selected.size > 1 -> stringResource(R.string.sdk_player_ui_player_tracks_selected_count, selected.size)
        else -> summary(selected.single())
    }
}

@Composable
private fun TrackSection(
    section: TrackSheetSection,
    modifier: Modifier,
    action: (@Composable RowScope.() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val headingHeight = with(LocalDensity.current) { 20.sp.toDp().coerceAtLeast(20.dp) }
    Column(modifier.fillMaxWidth().testTag("playerTracksSection${section.name}").padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).height(headingHeight), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(section.labelRes()),
                modifier = Modifier.semantics { heading() },
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Normal,
            )
            action?.invoke(this)
        }
        content()
    }
}

@Composable
private fun TrackCustomAction(
    editing: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier.testTag("playerTracksVideoCustom").clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            stringResource(
                if (editing) R.string.sdk_player_ui_player_tracks_custom_done else R.string.sdk_player_ui_player_picture_preset_custom,
            ),
            color = Color.White,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp,
        )
        if (!editing) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

private fun LazyListState.sectionOffset(
    section: TrackSheetSection,
    peek: Int,
    sheet: TrackSheetState,
): Int = if (section == TrackSheetSection.Audio && sheet.videoTracks.isNotEmpty()) -minOf(peek, layoutInfo.viewportSize.height / 4) else 0

@Composable
private fun EmptyTrackSection(
    section: TrackSheetSection,
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        modifier = Modifier.testTag("playerTracksEmpty${section.name}").fillMaxWidth().padding(vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
