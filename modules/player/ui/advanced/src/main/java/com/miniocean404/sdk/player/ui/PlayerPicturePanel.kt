package com.miniocean404.sdk.player.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.player.effect.PictureEffectUnavailableReason
import com.miniocean404.sdk.player.effect.PicturePreset
import com.miniocean404.sdk.player.effect.PictureProfile
import com.miniocean404.sdk.player.ui.state.PictureParamsState
import java.util.Locale

private val PictureTileShape = RoundedCornerShape(8.dp)

@Composable
internal fun PictureParams(state: PictureParamsState) {
    PictureParams(state, Modifier.padding(vertical = 8.dp)) {
        PicturePresets(state.preset, state.onPresetSelected)
    }
}

@Composable
internal fun PictureParams(
    state: PictureParamsState,
    modifier: Modifier,
    presets: @Composable () -> Unit,
) {
    DisposableEffect(Unit) {
        onDispose { state.onCompareChanged(false) }
    }
    Column(
        modifier
            .fillMaxWidth()
            .testTag("playerPictureParams"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        state.unavailableReason.hintRes()?.let { hintRes ->
            PlayerDrawerValue(stringResource(hintRes))
        }
        presets()
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PlayerDrawerSwitchRow(
            modifier = Modifier,
            horizontalPadding = 0.dp,
            label = stringResource(R.string.sdk_player_ui_player_anime4k_title),
            value = state.anime4kTierText,
            checked = state.anime4kEnabled,
            testTag = "playerPictureAnime4k",
            onCheckedChange = state.onAnime4kToggled,
        )
        if (state.anime4kEnabled) {
            PlayerDrawerSwitchRow(
                modifier = Modifier,
                horizontalPadding = 0.dp,
                label = stringResource(R.string.sdk_player_ui_player_anime4k_deblur),
                value = null,
                checked = state.anime4kDeblur,
                testTag = "playerPictureDeblur",
                onCheckedChange = state.onAnime4kDeblurToggled,
            )
            PictureSlider(
                R.string.sdk_player_ui_player_anime4k_sharpen,
                state.anime4kSharpen,
                0f..1f,
                "%.2f",
                "playerPictureSharpen",
                state::updateAnime4kSharpen,
            )
        }
        if (state.anime4kUnavailable) {
            PlayerDrawerValue(stringResource(R.string.sdk_player_ui_player_anime4k_unavailable))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (state.preset.adjustable) {
            PictureTuningControls(state.tuning, "playerPicture", state::updateTuning)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Row(
            Modifier.fillMaxWidth().testTag("playerPictureActions"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HoldCompareButton(state, Modifier.weight(1f))
            PictureTile(
                label = stringResource(R.string.sdk_player_ui_player_picture_reset),
                highlighted = false,
                iconRes = R.drawable.sdk_player_ui_player_ic_params_reset,
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(PictureTileShape)
                        .testTag("playerPictureReset")
                        .clickable(role = Role.Button, onClick = state.onReset),
            )
        }
    }
}

@Composable
internal fun PictureTuningControls(
    tuning: PictureProfile,
    tagPrefix: String,
    onChange: (PictureProfile) -> Unit,
) {
    PictureSlider(
        R.string.sdk_player_ui_player_picture_saturation,
        tuning.saturation,
        PictureProfile.MIN_SATURATION..PictureProfile.MAX_SATURATION,
        "%.2f",
        "${tagPrefix}Saturation",
    ) {
        onChange(tuning.copy(saturation = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_contrast,
        tuning.contrast,
        PictureProfile.MIN_CONTRAST..PictureProfile.MAX_CONTRAST,
        "%.2f",
        "${tagPrefix}Contrast",
    ) {
        onChange(tuning.copy(contrast = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_brightness,
        tuning.brightness,
        PictureProfile.MIN_BRIGHTNESS..PictureProfile.MAX_BRIGHTNESS,
        "%+.3f",
        "${tagPrefix}Brightness",
    ) {
        onChange(tuning.copy(brightness = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_gamma,
        tuning.gamma,
        PictureProfile.MIN_GAMMA..PictureProfile.MAX_GAMMA,
        "%.2f",
        "${tagPrefix}Gamma",
    ) {
        onChange(tuning.copy(gamma = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_hue,
        tuning.hue,
        PictureProfile.MIN_HUE..PictureProfile.MAX_HUE,
        "%+.0f",
        "${tagPrefix}Hue",
    ) {
        onChange(tuning.copy(hue = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_temperature,
        tuning.temperature,
        PictureProfile.MIN_TEMPERATURE..PictureProfile.MAX_TEMPERATURE,
        "%+.0f",
        "${tagPrefix}Temperature",
    ) {
        onChange(tuning.copy(temperature = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_sharpness,
        tuning.sharpness,
        PictureProfile.MIN_SHARPNESS..PictureProfile.MAX_SHARPNESS,
        "%.2f",
        "${tagPrefix}Sharpness",
    ) {
        onChange(tuning.copy(sharpness = it))
    }
    PictureSlider(
        R.string.sdk_player_ui_player_picture_shadow,
        tuning.shadowLift,
        PictureProfile.MIN_SHADOW_LIFT..PictureProfile.MAX_SHADOW_LIFT,
        "%.2f",
        "${tagPrefix}Shadow",
    ) {
        onChange(tuning.copy(shadowLift = it))
    }
}

@Composable
private fun PicturePresets(
    selectedPreset: PicturePreset,
    onSelect: (PicturePreset) -> Unit,
) {
    val gap = 6.dp
    Column(
        Modifier.fillMaxWidth().testTag("playerPicturePresets"),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        PlayerDrawerLabel(stringResource(R.string.sdk_player_ui_player_picture_preset), Modifier)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = ((maxWidth + gap) / (64.dp + gap)).toInt().coerceIn(1, 4)
            Column(
                Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                PicturePreset.entries.chunked(columns).forEach { presets ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        presets.forEach { preset ->
                            val selected = preset == selectedPreset
                            PictureTile(
                                label = stringResource(preset.labelRes()),
                                highlighted = selected,
                                iconRes = null,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(PictureTileShape)
                                        .testTag("playerPicturePreset_${preset.name}")
                                        .selectable(selected, role = Role.RadioButton) { onSelect(preset) },
                            )
                        }
                        repeat(columns - presets.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PictureSlider(
    @StringRes labelRes: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: String,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    val sliderState =
        remember(range) {
            SliderState(value = value, steps = 0, trackRange = range)
        }
    sliderState.value = value
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayerDrawerLabel(stringResource(labelRes), Modifier.weight(5f))
        val colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant)
        Slider(
            state = sliderState,
            onValueChange = onValueChange,
            colors = colors,
            modifier = Modifier.weight(7f).testTag(testTag),
            thumb = {
                Canvas(Modifier.size(width = 12.dp, height = 48.dp)) {
                    drawCircle(PlayerControlAccent, radius = size.width / 2)
                }
            },
            track = { slider ->
                SliderDefaults.Track(
                    sliderState = slider,
                    modifier = Modifier.height(4.dp),
                    colors = colors,
                    drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                )
            },
        )
        Box(Modifier.widthIn(min = 44.dp), contentAlignment = Alignment.CenterEnd) {
            PlayerDrawerValue(String.format(Locale.US, format, value))
        }
    }
}

@Composable
private fun HoldCompareButton(
    state: PictureParamsState,
    modifier: Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val onCompareChanged by rememberUpdatedState(state.onCompareChanged)
    PictureTile(
        label = stringResource(R.string.sdk_player_ui_player_picture_compare),
        highlighted = pressed,
        iconRes = R.drawable.sdk_player_ui_player_ic_params_compare,
        modifier =
            modifier
                .clip(PictureTileShape)
                .testTag("playerPictureCompare")
                .semantics(mergeDescendants = true) { role = Role.Button }
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        pressed = true
                        try {
                            onCompareChanged(true)
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                            onCompareChanged(false)
                        }
                    })
                },
    )
}

@Composable
private fun PictureTile(
    label: String,
    highlighted: Boolean,
    @DrawableRes iconRes: Int?,
    modifier: Modifier,
) {
    val contentColor = if (highlighted) PlayerControlAccent else Color.White
    Row(
        modifier
            .heightIn(min = 36.dp)
            .background(Color.White.copy(alpha = if (highlighted) 0.17f else 0.09f), PictureTileShape)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (iconRes != null) {
            Icon(painterResource(iconRes), null, tint = contentColor, modifier = Modifier.size(18.dp))
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

internal fun PictureEffectUnavailableReason.hintRes(): Int? =
    when (this) {
        PictureEffectUnavailableReason.None -> null
        PictureEffectUnavailableReason.Tunneling -> R.string.sdk_player_ui_player_picture_unavailable_tunnel
        PictureEffectUnavailableReason.Hdr -> R.string.sdk_player_ui_player_picture_unavailable_hdr
        PictureEffectUnavailableReason.DecoderUnsupported -> R.string.sdk_player_ui_player_picture_unavailable_decoder
    }

@StringRes
internal fun PicturePreset.labelRes(): Int =
    when (this) {
        PicturePreset.Original -> R.string.sdk_player_ui_player_scale_origin
        PicturePreset.Natural -> R.string.sdk_player_ui_player_picture_preset_natural
        PicturePreset.Vivid -> R.string.sdk_player_ui_player_picture_preset_vivid
        PicturePreset.Clear -> R.string.sdk_player_ui_player_picture_preset_clear
        PicturePreset.Bright -> R.string.sdk_player_ui_player_picture_preset_bright
        PicturePreset.Cinema -> R.string.sdk_player_ui_player_picture_preset_cinema
        PicturePreset.Soft -> R.string.sdk_player_ui_player_picture_preset_soft
        PicturePreset.Warm -> R.string.sdk_player_ui_player_picture_preset_warm
        PicturePreset.Cool -> R.string.sdk_player_ui_player_picture_preset_cool
        PicturePreset.Comfort -> R.string.sdk_player_ui_player_picture_preset_comfort
        PicturePreset.Anime -> R.string.sdk_player_ui_player_picture_preset_anime
        PicturePreset.Sport -> R.string.sdk_player_ui_player_picture_preset_sport
        PicturePreset.Game -> R.string.sdk_player_ui_player_picture_preset_game
        PicturePreset.Custom -> R.string.sdk_player_ui_player_picture_preset_custom
    }
