package com.miniocean404.sdk.player.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private enum class ComposerPanel { Keyboard, Style, Emoji, Voice, None }

internal val ComposerControl = Color(0xFF303030)
private val ComposerSurface = Color(0xFF191919)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun PlayerDanmuComposer(
    composer: DanmuComposer,
    sender: DanmuSender,
) {
    var panel by remember { mutableStateOf(ComposerPanel.Keyboard) }
    var feedback by remember { mutableStateOf<Int?>(null) }
    var waitingForPermission by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val opening = composer.opening
    val speech =
        remember(context, composer, opening) {
            DanmuSpeechRecognition(
                context = context,
                onFinished = { text ->
                    if (composer.isOpen && composer.opening == opening && panel == ComposerPanel.Voice) {
                        composer.insert(text)
                        panel = ComposerPanel.None
                    }
                },
                onError = { message ->
                    if (composer.isOpen && composer.opening == opening && panel == ComposerPanel.Voice) {
                        feedback = message
                        panel = ComposerPanel.None
                    }
                },
            )
        }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (waitingForPermission && composer.isOpen && composer.opening == opening && panel == ComposerPanel.Voice) {
                waitingForPermission = false
                if (granted) {
                    speech.start()
                } else {
                    feedback = R.string.sdk_player_ui_danmu_composer_voice_permission_denied
                    panel = ComposerPanel.None
                }
            }
        }
    DisposableEffect(speech) {
        val cancel = speech::cancel
        composer.onClose = cancel
        onDispose {
            if (composer.onClose === cancel) composer.onClose = null
            cancel()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { composer.close() }
    val awaitingSpeech =
        panel == ComposerPanel.Voice && !waitingForPermission &&
            (!speech.ready || speech.finishing || (!speech.listening && !speech.hasResult))
    LaunchedEffect(awaitingSpeech, speech.ready, speech.finishing) {
        if (awaitingSpeech) {
            delay(15_000)
            speech.timeout()
        }
    }

    fun switchTo(next: ComposerPanel) {
        if (panel == next) return
        if (panel == ComposerPanel.Voice) speech.cancel()
        waitingForPermission = false
        panel = next
    }

    fun close() {
        speech.cancel()
        waitingForPermission = false
        composer.close()
    }

    fun send() {
        if (composer.draft.text.isNotBlank()) {
            if (composer.send(sender)) {
                close()
            } else {
                feedback = R.string.sdk_player_ui_danmu_composer_send_failed
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (panel == ComposerPanel.Keyboard || panel == ComposerPanel.None) {
                close()
            } else {
                switchTo(ComposerPanel.None)
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val windowInfo = LocalWindowInfo.current
        var fieldFocused by remember { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val closeLabel = stringResource(R.string.sdk_player_ui_danmu_composer_close)
        SideEffect { window?.setDimAmount(0.24f) }
        LaunchedEffect(panel) {
            if (panel == ComposerPanel.Keyboard) {
                snapshotFlow { windowInfo.isWindowFocused }.first { it }
                focus.requestFocus()
                snapshotFlow { fieldFocused && windowInfo.isWindowFocused }.first { it }
                val ime = WindowInsetsCompat.Type.ime()
                repeat(6) {
                    if (ViewCompat.getRootWindowInsets(view)?.isVisible(ime) == true) return@LaunchedEffect
                    if (!view.hasWindowFocus() || !fieldFocused) return@LaunchedEffect
                    // Compose reports a text editor once the platform input session is installed.
                    if (view.onCheckIsTextEditor()) {
                        keyboard?.show()
                        if (window != null) WindowInsetsControllerCompat(window, view).show(ime)
                    }
                    delay(120)
                }
            } else {
                focusManager.clearFocus(force = true)
                keyboard?.hide()
            }
        }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
                .imePadding()
                .testTag("playerDanmuComposer")
                .semantics { testTagsAsResourceId = true },
        ) {
            val edge = if (maxWidth >= 600.dp) (maxWidth * 0.08f).coerceAtMost(80.dp) else 8.dp
            val panelHeight =
                when (panel) {
                    ComposerPanel.Style -> (maxHeight * 0.71f - 56.dp).coerceIn(64.dp, 320.dp)
                    ComposerPanel.Emoji -> (maxHeight * 0.615f - 56.dp).coerceIn(64.dp, 280.dp)
                    else -> (maxHeight * 0.56f).coerceIn(64.dp, 230.dp)
                }
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("playerDanmuComposerClose")
                        .clickable(onClickLabel = closeLabel, role = Role.Button, onClick = ::close),
                )
                Column(Modifier.fillMaxWidth().background(ComposerSurface).padding(horizontal = edge)) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val styleOpen = panel == ComposerPanel.Style
                        ComposerIcon(
                            if (styleOpen) Icons.Outlined.Keyboard else Icons.Outlined.Checkroom,
                            if (styleOpen) R.string.sdk_player_ui_danmu_composer_keyboard else R.string.sdk_player_ui_danmu_composer_style,
                            if (styleOpen) "playerDanmuComposerKeyboard" else "playerDanmuComposerStyle",
                        ) { switchTo(if (styleOpen) ComposerPanel.Keyboard else ComposerPanel.Style) }

                        Box(Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .padding(vertical = 8.dp)
                                    .background(ComposerControl, RoundedCornerShape(8.dp)),
                            )
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicTextField(
                                    value = composer.draft,
                                    onValueChange = { composer.draft = it },
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp)
                                            .focusRequester(focus)
                                            .onFocusChanged {
                                                fieldFocused = it.isFocused
                                                if (it.isFocused) switchTo(ComposerPanel.Keyboard)
                                            }.testTag("playerDanmuComposerInput"),
                                    singleLine = true,
                                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                                    cursorBrush = SolidColor(PlayerControlAccent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { send() }),
                                    decorationBox = { innerField ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (composer.draft.text.isEmpty()) {
                                                Text(
                                                    stringResource(R.string.sdk_player_ui_danmu_composer_prompt),
                                                    color = Color(0xFFAAAAAA),
                                                    fontSize = 16.sp,
                                                    maxLines = 1,
                                                )
                                            }
                                            innerField()
                                        }
                                    },
                                )
                                val voiceOpen = panel == ComposerPanel.Voice
                                ComposerIcon(
                                    if (voiceOpen) Icons.Outlined.Keyboard else Icons.Outlined.MicNone,
                                    if (voiceOpen) {
                                        R.string.sdk_player_ui_danmu_composer_voice_cancel
                                    } else {
                                        R.string.sdk_player_ui_danmu_composer_voice
                                    },
                                    if (voiceOpen) "playerDanmuComposerVoiceCancel" else "playerDanmuComposerVoice",
                                ) {
                                    if (voiceOpen) {
                                        switchTo(ComposerPanel.Keyboard)
                                    } else {
                                        feedback = null
                                        switchTo(ComposerPanel.Voice)
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                            PackageManager.PERMISSION_GRANTED
                                        ) {
                                            speech.start()
                                        } else {
                                            waitingForPermission = true
                                            permission.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                }

                                val emojiOpen = panel == ComposerPanel.Emoji
                                ComposerIcon(
                                    if (emojiOpen) Icons.Outlined.Keyboard else Icons.Outlined.EmojiEmotions,
                                    if (emojiOpen) {
                                        R.string.sdk_player_ui_danmu_composer_keyboard
                                    } else {
                                        R.string.sdk_player_ui_danmu_composer_emoji
                                    },
                                    if (emojiOpen) "playerDanmuComposerKeyboard" else "playerDanmuComposerEmoji",
                                ) { switchTo(if (emojiOpen) ComposerPanel.Keyboard else ComposerPanel.Emoji) }
                            }
                        }

                        val canSend = composer.draft.text.isNotBlank()
                        Box(
                            Modifier
                                .size(width = 62.dp, height = 48.dp)
                                .testTag("playerDanmuComposerSend")
                                .clickable(enabled = canSend, role = Role.Button, onClick = ::send)
                                .padding(vertical = 8.dp)
                                .background(if (canSend) Color.White else Color(0xFF757575), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.sdk_player_ui_danmu_composer_send),
                                color = Color.Black,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    feedback?.let { message ->
                        val tag =
                            when (message) {
                                R.string.sdk_player_ui_danmu_composer_voice_permission_denied -> "playerDanmuComposerVoicePermissionDenied"

                                R.string.sdk_player_ui_danmu_composer_voice_unavailable,
                                R.string.sdk_player_ui_danmu_composer_voice_model_unavailable,
                                -> "playerDanmuComposerVoiceUnavailable"

                                else -> "playerDanmuComposerFeedback"
                            }
                        Text(
                            stringResource(message),
                            Modifier
                                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                                .testTag(tag)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            color = Color.White,
                            fontSize = 13.sp,
                        )
                    }

                    when (panel) {
                        ComposerPanel.Style -> {
                            DanmuComposerStyle(composer, panelHeight)
                        }

                        ComposerPanel.Emoji -> {
                            DanmuComposerEmoji(composer, panelHeight)
                        }

                        ComposerPanel.Voice -> {
                            if (!waitingForPermission) {
                                DanmuComposerVoice(speech, panelHeight)
                            }
                        }

                        ComposerPanel.Keyboard, ComposerPanel.None -> {
                            Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ComposerIcon(
    icon: ImageVector,
    @StringRes label: Int,
    tag: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).testTag(tag)) {
        Icon(icon, stringResource(label), tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
