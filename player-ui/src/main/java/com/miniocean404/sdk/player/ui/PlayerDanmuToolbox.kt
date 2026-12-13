package com.miniocean404.sdk.player.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.ui.panel.LocalPlayerPanelDismiss
import com.miniocean404.sdk.player.ui.panel.LocalPlayerPanelDismissThen
import com.miniocean404.sdk.player.ui.panel.PlayerPanel
import com.miniocean404.sdk.player.ui.state.DanmuSettingSheetState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private val ToolboxTile = RoundedCornerShape(9.dp)
private val ToolboxTileColor = Color(0xFF282828)
private val ToolboxLabelColor = Color(0xFFAEAEAE)
private val ToolboxSpeeds = listOf(2.4f, 1.8f, 1.5f, 1.25f, 1f)
private const val MAX_BLOCKED_WORDS = 50

private enum class DanmuToolboxPage(
    @StringRes val title: Int,
) {
    MAIN(R.string.sdk_player_ui_danmu_toolbox),
    INTERACTION(R.string.sdk_player_ui_danmu_interaction),
    WORDS(R.string.sdk_player_ui_danmu_blocked_words),
    CURRENT(R.string.sdk_player_ui_danmu_current_list),
}

@Composable
internal fun PlayerDanmuToolbox(
    sheet: DanmuSettingSheetState,
    mode: DanmuMode,
    slideFromEnd: Boolean,
    height: Dp,
    onDismiss: () -> Unit,
) {
    var page by remember { mutableStateOf(DanmuToolboxPage.MAIN) }
    var revision by remember { mutableIntStateOf(0) }
    val mainScroll = rememberScrollState()
    val filters = remember(revision) { DanmuHelper.filters() }
    val apply: (Boolean) -> Unit = { reload ->
        revision++
        sheet.onSettingsApplied(reload)
    }

    PlayerPanel(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("playerDanmuToolbox"),
        slideFromEnd = slideFromEnd,
        title = null,
        containerColor = Color(0xFF171717),
        isScrollable = false,
        headerContent = {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (page != DanmuToolboxPage.MAIN) {
                    ToolboxIconButton(
                        R.drawable.sdk_player_ui_player_ref_back,
                        "playerDanmuToolboxBack",
                        R.string.sdk_player_ui_common_back,
                    ) {
                        page = DanmuToolboxPage.MAIN
                    }
                }
                Text(
                    stringResource(page.title),
                    color = Color.White,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (page == DanmuToolboxPage.MAIN) {
                    Text(
                        stringResource(R.string.sdk_player_ui_danmu_toolbox_reset),
                        Modifier
                            .padding(start = 4.dp)
                            .testTag("playerDanmuReset")
                            .clickable(role = Role.Button) {
                                sheet.onReset()
                                revision++
                            }.padding(horizontal = 6.dp, vertical = 12.dp),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.weight(1f))
                ToolboxIconButton(
                    R.drawable.sdk_player_ui_player_ic_close,
                    "playerDanmuToolboxClose",
                    R.string.sdk_player_ui_player_panel_close,
                    LocalPlayerPanelDismiss.current,
                )
            }
        },
    ) {
        val scroll = if (page == DanmuToolboxPage.MAIN) mainScroll else rememberScrollState()
        val closeThen = LocalPlayerPanelDismissThen.current
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("playerDanmuToolboxScroll")
                .verticalScroll(scroll)
                .padding(start = 14.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (page) {
                DanmuToolboxPage.MAIN -> {
                    ToolboxSection(R.string.sdk_player_ui_danmu_display, false)
                    DanmuDisplaySliders(revision, if (slideFromEnd) (height * 0.315f).coerceIn(72.dp, 188.dp) else 104.dp, apply)
                    ToolboxSection(R.string.sdk_player_ui_danmu_mode, true)
                    ToolboxModeSelector(mode, sheet.onModeSelected)
                    ToolboxSection(R.string.sdk_player_ui_danmu_types, true)
                    ToolboxToggle(
                        R.string.sdk_player_ui_danmu_source_color,
                        "playerDanmuColor",
                        Icons.Outlined.ColorLens,
                        remember(revision) { DanmuHelper.showSourceColor() },
                    ) {
                        DanmuHelper.setShowSourceColor(it)
                        apply(true)
                    }
                    ToolboxToggle(
                        R.string.sdk_player_ui_danmu_skin,
                        "playerDanmuSkin",
                        Icons.Outlined.Checkroom,
                        remember(revision) { DanmuHelper.showSkin() },
                    ) {
                        DanmuHelper.setShowSkin(it)
                        apply(true)
                    }
                    ToolboxUnavailable(
                        R.string.sdk_player_ui_danmu_role,
                        R.string.sdk_player_ui_danmu_role_requirements,
                        "playerDanmuRole",
                        Icons.Outlined.PersonOutline,
                    )
                    ToolboxToggle(R.string.sdk_player_ui_danmu_top, "playerDanmuTop", Icons.Outlined.VerticalAlignTop, filters.top) {
                        DanmuHelper.setFilters(filters.copy(top = it))
                        apply(true)
                    }
                    ToolboxSection(R.string.sdk_player_ui_danmu_special, true)
                    ToolboxToggle(R.string.sdk_player_ui_danmu_effects, "playerDanmuEffects", Icons.Outlined.AutoAwesome, filters.effects) {
                        DanmuHelper.setFilters(filters.copy(effects = it))
                        apply(true)
                    }
                    ToolboxUnavailable(
                        R.string.sdk_player_ui_danmu_eggs,
                        R.string.sdk_player_ui_danmu_eggs_requirements,
                        "playerDanmuEggs",
                        Icons.Outlined.FavoriteBorder,
                    )
                    ToolboxLink(
                        R.string.sdk_player_ui_danmu_interaction,
                        "playerDanmuInteraction",
                        stringResource(R.string.sdk_player_ui_danmu_view_requirements),
                        Icons.Outlined.SwapHoriz,
                        stringResource(R.string.sdk_player_ui_danmu_source_unsupported),
                    ) { page = DanmuToolboxPage.INTERACTION }
                    ToolboxSection(R.string.sdk_player_ui_danmu_general, true)
                    ToolboxToggle(
                        R.string.sdk_player_ui_danmu_spoiler,
                        "playerDanmuSpoiler",
                        null,
                        filters.spoiler,
                        stringResource(R.string.sdk_player_ui_danmu_spoiler_rules),
                    ) {
                        DanmuHelper.setFilters(filters.copy(spoiler = it))
                        apply(true)
                    }
                    ToolboxLink(
                        R.string.sdk_player_ui_danmu_blocked_words,
                        "playerDanmuBlockedWords",
                        stringResource(R.string.sdk_player_ui_danmu_blocked_count, filters.blockedWords.size),
                        null,
                        null,
                    ) {
                        page = DanmuToolboxPage.WORDS
                    }
                    ToolboxLink(
                        R.string.sdk_player_ui_danmu_current_list,
                        "playerDanmuCurrentList",
                        stringResource(R.string.sdk_player_ui_danmu_go_view),
                        null,
                        null,
                    ) {
                        page = DanmuToolboxPage.CURRENT
                    }
                    ToolboxLink(R.string.sdk_player_ui_danmu_search_sources, "playerDanmuSearch", "", null, null) {
                        closeThen(sheet.onOpenSearch)
                    }
                    ToolboxToggle(
                        R.string.sdk_player_ui_danmu_random_color_option,
                        "playerDanmuRandomColor",
                        null,
                        remember(revision) { DanmuHelper.useRandomColor() },
                    ) {
                        if (it) DanmuHelper.setShowSourceColor(true)
                        DanmuHelper.setRandomColor(it)
                        apply(true)
                    }
                }

                DanmuToolboxPage.INTERACTION -> {
                    Text(stringResource(R.string.sdk_player_ui_danmu_source_unsupported), color = Color.White)
                    Text(stringResource(R.string.sdk_player_ui_danmu_interaction_requirements), color = ToolboxLabelColor)
                }

                DanmuToolboxPage.WORDS -> {
                    ToolboxBlockedWords(filters.blockedWords) {
                        DanmuHelper.setFilters(filters.copy(blockedWords = it))
                        apply(true)
                    }
                }

                DanmuToolboxPage.CURRENT -> {
                    ToolboxCurrentList(sheet)
                }
            }
        }
    }
}

@Composable
private fun ToolboxIconButton(
    drawable: Int,
    tag: String,
    description: Int,
    onClick: () -> Unit,
) {
    PlayerHitTarget(Modifier.size(42.dp), tag, stringResource(description), onClick, null) {
        Icon(painterResource(drawable), null, Modifier.size(17.dp), tint = Color.White)
    }
}

@Composable
private fun ToolboxSection(
    title: Int,
    spaced: Boolean,
) {
    Text(
        stringResource(title),
        Modifier.padding(top = if (spaced) 6.dp else 0.dp),
        color = ToolboxLabelColor,
        fontSize = 12.sp,
    )
}

@Composable
private fun DanmuDisplaySliders(
    revision: Int,
    height: Dp,
    apply: (Boolean) -> Unit,
) {
    val line = remember(revision) { DanmuHelper.getMaxLine() }
    val alpha = remember(revision) { DanmuHelper.getAlpha() }
    val speed = remember(revision) { ToolboxSpeeds.indices.minBy { abs(ToolboxSpeeds[it] - DanmuHelper.getSpeed()) } }
    val size = remember(revision) { DanmuHelper.getSizeScale() }
    val sizeFraction = if (size <= 0.8f) (size - 0.6f) / 0.4f else 0.5f + (size - 0.8f) / 2.4f
    val speedLabels =
        listOf(
            R.string.sdk_player_ui_danmu_speed_very_slow,
            R.string.sdk_player_ui_danmu_speed_slow,
            R.string.sdk_player_ui_danmu_speed_normal,
            R.string.sdk_player_ui_danmu_speed_fast,
            R.string.sdk_player_ui_danmu_speed_very_fast,
        )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val cell = Modifier.weight(1f)
        ToolboxSlider(
            cell,
            height,
            "playerDanmuLines",
            R.string.sdk_player_ui_danmu_lines_label,
            stringResource(R.string.sdk_player_ui_danmu_lines_compact, line),
            ((line - 1) / 14f).pow(0.65f),
        ) {
            val value = 1 + (it.pow(1f / 0.65f) * 14).roundToInt()
            if (value != DanmuHelper.getMaxLine()) {
                DanmuHelper.setMaxLine(value)
                apply(false)
            }
        }
        ToolboxSlider(
            cell,
            height,
            "playerDanmuOpacity",
            R.string.sdk_player_ui_danmu_opacity_label,
            stringResource(R.string.sdk_player_ui_danmu_opacity_value, (alpha * 100).roundToInt()),
            alpha,
        ) {
            val value = (it * 20).roundToInt().coerceAtLeast(2) / 20f
            if (value != DanmuHelper.getAlpha()) {
                DanmuHelper.setAlpha(value)
                apply(false)
            }
        }
        ToolboxSlider(
            cell,
            height,
            "playerDanmuSpeed",
            R.string.sdk_player_ui_danmu_speed_label,
            stringResource(speedLabels[speed]),
            speed / 4f,
        ) {
            val value = ToolboxSpeeds[(it * 4).roundToInt()]
            if (value != DanmuHelper.getSpeed()) {
                DanmuHelper.setSpeed(value)
                apply(false)
            }
        }
        val sizeLabel =
            when {
                size < 0.8f -> R.string.sdk_player_ui_danmu_size_small
                size > 0.8f -> R.string.sdk_player_ui_danmu_size_large
                else -> R.string.sdk_player_ui_danmu_speed_normal
            }
        ToolboxSlider(cell, height, "playerDanmuSize", R.string.sdk_player_ui_danmu_size_label, stringResource(sizeLabel), sizeFraction) {
            val factor = if (it <= 0.5f) 0.6f + it * 0.4f else 0.8f + (it - 0.5f) * 2.4f
            val value = (factor * 10).roundToInt() / 10f
            if (value != DanmuHelper.getSizeScale()) {
                DanmuHelper.setSizeScale(value)
                apply(false)
            }
        }
    }
}

@Composable
private fun ToolboxSlider(
    modifier: Modifier,
    height: Dp,
    tag: String,
    label: Int,
    value: String,
    fraction: Float,
    onSet: (Float) -> Unit,
) {
    val name = stringResource(label)
    val update by rememberUpdatedState(onSet)
    val fill = fraction.coerceIn(0f, 1f)
    val textMeasurer = rememberTextMeasurer()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(ToolboxTile)
                .background(ToolboxTileColor)
                .testTag(tag)
                .semantics {
                    contentDescription = name
                    stateDescription = value
                    progressBarRangeInfo = ProgressBarRangeInfo(fill, 0f..1f)
                    setProgress {
                        update(it.coerceIn(0f, 1f))
                        true
                    }
                }.drawWithCache {
                    val text = textMeasurer.measure(value, TextStyle(fontSize = 14.sp), maxLines = 1)
                    val textOrigin = Offset((size.width - text.size.width) / 2f, 3.dp.toPx())
                    val fillTop = size.height - (height * fill).roundToPx()
                    onDrawBehind {
                        drawRect(
                            Color.White,
                            topLeft = Offset(0f, fillTop),
                            size =
                                Size(
                                    size.width,
                                    size.height - fillTop,
                                ),
                        )
                        clipRect(bottom = fillTop) { drawText(text, Color.White, topLeft = textOrigin) }
                        clipRect(top = fillTop) { drawText(text, Color.Black, topLeft = textOrigin) }
                    }
                }.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        update((1f - down.position.y / size.height).coerceIn(0f, 1f))
                        down.consume()
                        do {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed && change.position != change.previousPosition) {
                                update((1f - change.position.y / size.height).coerceIn(0f, 1f))
                                change.consume()
                            }
                        } while (change.pressed)
                    }
                },
        )
        Text(name, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun ToolboxModeSelector(
    mode: DanmuMode,
    onSelect: (DanmuMode) -> Unit,
) {
    Row(Modifier.fillMaxWidth().background(ToolboxTileColor, ToolboxTile).padding(5.dp)) {
        listOf(DanmuMode.FULL, DanmuMode.SELECTED).forEach { option ->
            val active = mode == option
            val full = option == DanmuMode.FULL
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) Color.White else Color.Transparent)
                    .testTag(if (full) "playerDanmuModeFull" else "playerDanmuModeSelected")
                    .selectable(active, role = Role.Tab) { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (full) R.string.sdk_player_ui_danmu_mode_full else R.string.sdk_player_ui_danmu_mode_selected),
                    color = if (active) Color.Black else Color.White,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
private fun ToolboxToggle(
    title: Int,
    tag: String,
    icon: ImageVector?,
    checked: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    ToolboxRow(title, icon, subtitle, Modifier.testTag(tag).toggleable(checked, role = Role.Switch, onValueChange = onChange)) {
        PlayerDrawerSwitchThumb(checked)
    }
}

@Composable
private fun ToolboxUnavailable(
    title: Int,
    requirements: Int,
    tag: String,
    icon: ImageVector,
) {
    val unavailable = stringResource(R.string.sdk_player_ui_danmu_source_unsupported)
    ToolboxRow(title, icon, stringResource(requirements), Modifier.testTag(tag).semantics { stateDescription = unavailable }) {
        Text(stringResource(R.string.sdk_player_ui_danmu_unsupported_short), color = ToolboxLabelColor, fontSize = 12.sp)
    }
}

@Composable
private fun ToolboxLink(
    title: Int,
    tag: String,
    value: String,
    icon: ImageVector?,
    subtitle: String?,
    onClick: () -> Unit,
) {
    ToolboxRow(title, icon, subtitle, Modifier.testTag(tag).clickable(role = Role.Button, onClick = onClick)) {
        Text(if (value.isEmpty()) "›" else "$value ›", color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun ToolboxRow(
    title: Int,
    icon: ImageVector?,
    subtitle: String?,
    action: Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ToolboxTile)
            .background(ToolboxTileColor)
            .then(action)
            .heightIn(min = 42.dp)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(19.dp), tint = Color.White)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), color = Color.White, fontSize = 14.sp)
            if (subtitle != null) Text(subtitle, color = ToolboxLabelColor, fontSize = 12.sp)
        }
        trailing()
    }
}

@Composable
private fun ToolboxBlockedWords(
    words: List<String>,
    onUpdate: (List<String>) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val word = draft.trim()
    val canAdd = word.isNotEmpty() && words.size < MAX_BLOCKED_WORDS && words.none { it.equals(word, true) }
    val add = {
        if (canAdd) {
            onUpdate(words + word)
            draft = ""
            keyboard?.hide()
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SheetInput(
            draft,
            { draft = it.filterNot(Char::isISOControl).take(40) },
            stringResource(R.string.sdk_player_ui_danmu_blocked_words),
            Modifier.weight(1f).testTag("playerDanmuBlockedInput"),
            add,
        )
        Text(
            stringResource(R.string.sdk_player_ui_danmu_blocked_add),
            Modifier
                .testTag("playerDanmuBlockedAdd")
                .clickable(enabled = canAdd, role = Role.Button, onClick = add)
                .padding(12.dp),
            color = if (canAdd) Color.White else ToolboxLabelColor,
        )
    }
    words.forEachIndexed { index, text ->
        Row(
            Modifier.fillMaxWidth().background(ToolboxTileColor, ToolboxTile).padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f), color = Color.White)
            ToolboxIconButton(
                R.drawable.sdk_player_ui_player_ic_close,
                "playerDanmuBlockedRemove_$index",
                R.string.sdk_player_ui_danmu_blocked_remove,
            ) {
                onUpdate(words - text)
            }
        }
    }
}

@Composable
private fun ToolboxCurrentList(sheet: DanmuSettingSheetState) {
    var entries by remember(sheet) { mutableStateOf(sheet.currentDanmu()) }
    LaunchedEffect(sheet) {
        while (true) {
            entries = sheet.currentDanmu()
            delay(250)
        }
    }
    if (entries.isEmpty()) {
        Text(stringResource(R.string.sdk_player_ui_danmu_current_empty), Modifier.padding(vertical = 16.dp), color = ToolboxLabelColor)
    }
    entries.forEachIndexed { index, cue ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(ToolboxTileColor, ToolboxTile)
                .testTag("playerDanmuListItem_$index")
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                UiPlayerUtils.stringForTime(cue.timeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                Modifier.widthIn(min = 42.dp),
                color = ToolboxLabelColor,
            )
            Text(cue.text, Modifier.weight(1f), color = Color.White)
        }
    }
}
