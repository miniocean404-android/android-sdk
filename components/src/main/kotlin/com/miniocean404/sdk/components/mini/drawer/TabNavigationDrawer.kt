package com.miniocean404.sdk.components.mini.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniMotion
import com.miniocean404.sdk.components.mini.MiniTheme
import kotlinx.coroutines.launch

private val drawerEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

@Stable
public class TabNavigationDrawerState internal constructor(
    initiallyOpen: Boolean,
) {
    internal val drag = AnchoredDraggableState(initiallyOpen)
    internal var retainedForExit by mutableStateOf(false)
        private set
    internal val restoreOpen: Boolean get() = drag.settledValue && !retainedForExit

    internal val progress: Float
        get() {
            val end = drag.anchors.positionOf(true)
            return if (end.isNaN() || end == 0f) 0f else (drag.requireOffset() / end).coerceIn(0f, 1f)
        }

    public val isVisible: Boolean get() = progress > 0f
    internal val isFullyOpen: Boolean get() = drag.settledValue && progress == 1f

    internal fun resize(width: Int) {
        if (width <= 0) return
        drag.updateAnchors(
            DraggableAnchors {
                false at 0f
                true at width.toFloat()
            },
            drag.targetValue,
        )
    }

    public suspend fun open() {
        drag.animateTo(true, tween(MiniMotion.pageEnter, easing = drawerEasing))
    }

    public suspend fun close() {
        drag.animateTo(false, tween(MiniMotion.normal, easing = drawerEasing))
    }

    /** Keeps the open drawer visible and inert while the host animates this page away. */
    public fun retainOpenForExit() {
        retainedForExit = true
    }

    /** Handles return while the outgoing composition is still alive. */
    public suspend fun resetAfterExit() {
        if (retainedForExit) {
            drag.snapTo(false)
            retainedForExit = false
        }
    }
}

@Composable
public fun rememberTabNavigationDrawerState(): TabNavigationDrawerState =
    rememberSaveable(saver = Saver(save = { it.restoreOpen }, restore = ::TabNavigationDrawerState)) {
        TabNavigationDrawerState(false)
    }

/** 全屏导航的清晰度随拖动进度变化，页面位置固定。底部操作在打开锚点停稳后原地淡入。 */
@Composable
public fun TabNavigationDrawer(
    state: TabNavigationDrawerState,
    gesturesEnabled: Boolean,
    navigation: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val visible by remember(state) { derivedStateOf { state.isVisible } }
    val settledOpen by remember(state) { derivedStateOf { state.isFullyOpen } }
    val interactionSource = remember { MutableInteractionSource() }
    val dragging by interactionSource.collectIsDraggedAsState()
    val open = settledOpen && !dragging
    val interactive = !state.retainedForExit
    val dark = MiniTheme.isDark
    val surface = if (dark) Color.Black else Color.White

    BackHandler(enabled = visible && interactive) { scope.launch { state.close() } }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(surface)
            .onSizeChanged { state.resize(it.width) }
            .anchoredDraggable(
                state.drag,
                reverseDirection = false,
                orientation = Orientation.Horizontal,
                enabled = interactive && (gesturesEnabled || visible),
                interactionSource = interactionSource,
            ).testTag("tab_drawer_surface"),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (visible) Modifier.clearAndSetSemantics {} else Modifier)
                .drawerBlur { 28.dp.toPx() * state.progress },
        ) { content() }

        if (visible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val mist = if (dark) Color(0xFF515151) else Color(0xFFDEDEE0)
                        val edge = if (dark) Color(0xFF0D0D0D) else Color(0xFFF7F7F7)
                        val footer = if (dark) Color(0xFF212121) else Color(0xFFF1F1F1)
                        val sideShade =
                            Brush.horizontalGradient(
                                0f to mist.copy(alpha = 0.52f),
                                0.72f to mist.copy(alpha = 0.26f),
                                1f to edge,
                            )
                        val bottomShade = Brush.verticalGradient(0.84f to footer.copy(alpha = 0f), 0.98f to footer)
                        onDrawBehind {
                            drawRect(sideShade, alpha = state.progress)
                            drawRect(bottomShade, alpha = state.progress)
                        }
                    }.pointerInput(state) { detectTapGestures { if (!state.retainedForExit) scope.launch { state.close() } } },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = state.progress }
                    .drawerBlur { 20.dp.toPx() * (1f - state.progress) }
                    .blockDrawerActions(blocked = !open || !interactive),
            ) { navigation() }
        }

        AnimatedVisibility(
            visible = open,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
            enter = fadeIn(tween(MiniMotion.fast)),
            exit = fadeOut(tween(MiniMotion.fast)),
        ) {
            Box(Modifier.fillMaxWidth().blockDrawerActions(blocked = !open || !interactive)) {
                actions()
            }
        }
    }
}

private fun Modifier.blockDrawerActions(blocked: Boolean): Modifier =
    // A child can still hold focus after its semantics and touch actions are hidden.
    onPreviewKeyEvent {
        blocked &&
            when (it.key) {
                Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar -> true
                else -> false
            }
    }.then(
        if (blocked) {
            Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        // 松手时拦住点击；移动仍交给父级，允许在转场中接手或反向拖动。
                        event.changes.filter { it.previousPressed && !it.pressed }.forEach { it.consume() }
                    }
                }
            }
        } else {
            Modifier
        },
    )
