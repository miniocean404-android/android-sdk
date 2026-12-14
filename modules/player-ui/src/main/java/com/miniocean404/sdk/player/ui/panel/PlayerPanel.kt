package com.miniocean404.sdk.player.ui.panel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 将内嵌播放器的面板绘制在本页面上。宿主可把它放在播放器与其他页面内容的共同父级。 */
@Composable
public fun PlayerPanelHost(content: @Composable () -> Unit) {
    val host = remember { PlayerPanelHostState() }
    CompositionLocalProvider(LocalPlayerPanelHost provides host) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            host.request?.let { request ->
                key(request.id) { PlayerPanelOverlay(request) }
            }
        }
    }
}

@Composable
internal fun PlayerPanel(
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    title: String?,
    containerColor: Color,
    isScrollable: Boolean,
    headerContent: (@Composable () -> Unit)?,
    slideFromEnd: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalPlayerPanelHost.current
    val id = remember { Any() }
    val request =
        PlayerPanelRequest(
            id,
            onDismissRequest,
            modifier,
            title,
            containerColor,
            isScrollable,
            headerContent,
            slideFromEnd,
            content,
        )
    if (host == null) {
        PlayerPanelOverlay(request)
    } else {
        SideEffect { host.request = request }
        DisposableEffect(host, id) {
            onDispose { if (host.request?.id === id) host.request = null }
        }
    }
}

private class PlayerPanelRequest(
    val id: Any,
    val onDismissRequest: () -> Unit,
    val modifier: Modifier,
    val title: String?,
    val containerColor: Color,
    val isScrollable: Boolean,
    val headerContent: (@Composable () -> Unit)?,
    val slideFromEnd: Boolean,
    val content: @Composable ColumnScope.() -> Unit,
)

private class PlayerPanelHostState {
    var request by mutableStateOf<PlayerPanelRequest?>(null)
}

private val LocalPlayerPanelHost = staticCompositionLocalOf<PlayerPanelHostState?> { null }

/** 播放收起动画并关闭当前面板。 */
internal val LocalPlayerPanelDismiss: ProvidableCompositionLocal<() -> Unit> = staticCompositionLocalOf { {} }

/** 播放收起动画后执行调用者提供的状态切换。 */
internal val LocalPlayerPanelDismissThen: ProvidableCompositionLocal<(action: () -> Unit) -> Unit> =
    staticCompositionLocalOf { { it() } }

@Composable
private fun PlayerPanelOverlay(request: PlayerPanelRequest) {
    val scope = rememberCoroutineScope()
    val collapse = remember { Animatable(1f) }
    var entered by remember { mutableStateOf(false) }
    var dismissing by remember { mutableStateOf(false) }
    var plainDismissPending by remember { mutableStateOf(false) }
    val latestDismiss by rememberUpdatedState(request.onDismissRequest)
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        collapse.animateTo(0f, tween(SHEET_SLIDE_DURATION_MS))
        entered = true
    }

    fun dismissWithAnimation(after: (() -> Unit)?) {
        if (dismissing) return
        dismissing = true
        plainDismissPending = after == null
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        scope.launch {
            collapse.animateTo(1f, tween(SHEET_SLIDE_DURATION_MS))
            if (after == null) {
                plainDismissPending = false
                latestDismiss()
            } else {
                after()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { if (plainDismissPending) latestDismiss() }
    }

    BackHandler { dismissWithAnimation(null) }

    PlayerPanelSurface(
        request = request,
        collapse = collapse,
        entered = entered && !dismissing,
        scope = scope,
        dismiss = { dismissWithAnimation(null) },
        dismissThen = { action -> dismissWithAnimation(action) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerPanelSurface(
    request: PlayerPanelRequest,
    collapse: Animatable<Float, AnimationVector1D>,
    entered: Boolean,
    scope: CoroutineScope,
    dismiss: () -> Unit,
    dismissThen: (action: () -> Unit) -> Unit,
) {
    val fromEnd = request.slideFromEnd
    var panelHeightPx by remember { mutableIntStateOf(0) }
    var panelWidthPx by remember { mutableIntStateOf(0) }
    // 内容列表到达边缘后，让拖动继续驱动面板。
    val sheetDragNestedScroll =
        remember(collapse, entered, fromEnd) {
            SheetDragNestedScroll(
                collapse = collapse,
                vertical = !fromEnd,
                panelSpanPx = { if (fromEnd) panelWidthPx else panelHeightPx },
                enabled = { entered },
                durationMs = SHEET_SLIDE_DURATION_MS,
                scope = scope,
                dismiss = dismiss,
            )
        }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelMaxHeight = maxHeight * SHEET_MAX_HEIGHT_FRACTION
        val panelMaxWidth = minOf(SheetMaxWidth, (maxWidth * 0.412f).coerceAtLeast(296.dp), maxWidth * 0.66f)
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - collapse.value }
                    .then(
                        if (fromEnd) {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    0.427f to Color.Transparent,
                                    0.663f to Color(0xCC000000),
                                    0.833f to Color.Black,
                                    1f to Color.Black,
                                ),
                            )
                        } else {
                            Modifier.background(BottomSheetDefaults.ScrimColor)
                        },
                    ).pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.positionChanged() }) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }.clickable(
                        enabled = entered,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { dismiss() },
                    ),
        )
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = if (fromEnd) Alignment.CenterEnd else Alignment.BottomCenter,
        ) {
            Surface(
                modifier =
                    Modifier
                        .then(request.modifier)
                        .nestedScroll(sheetDragNestedScroll)
                        .then(
                            when {
                                fromEnd -> {
                                    Modifier
                                        .widthIn(max = panelMaxWidth)
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                }

                                else -> {
                                    Modifier
                                        .widthIn(max = SheetMaxWidth)
                                        .fillMaxWidth()
                                        .heightIn(max = panelMaxHeight)
                                }
                            },
                        ).graphicsLayer {
                            if (fromEnd) {
                                translationX = collapse.value * size.width
                            } else {
                                translationY = collapse.value * size.height
                            }
                        }.onGloballyPositioned {
                            panelHeightPx = it.size.height
                            panelWidthPx = it.size.width
                        },
                shape = if (fromEnd) RectangleShape else PlayerPanelTopShape,
                color = if (fromEnd) Color.Transparent else request.containerColor,
            ) {
                CompositionLocalProvider(
                    LocalPlayerPanelDismiss provides { dismiss() },
                    LocalPlayerPanelDismissThen provides { action -> dismissThen(action) },
                ) {
                    Column(
                        modifier =
                            if (fromEnd) {
                                Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical),
                                    )
                            } else {
                                Modifier.imePadding()
                            },
                    ) {
                        Column(
                            modifier =
                                Modifier.draggable(
                                    state =
                                        sheetDragState(
                                            collapse,
                                            entered,
                                            if (fromEnd) panelWidthPx else panelHeightPx,
                                        ),
                                    orientation = if (fromEnd) Orientation.Horizontal else Orientation.Vertical,
                                    enabled = entered,
                                    onDragStopped = { velocity ->
                                        if (!entered) return@draggable
                                        if (sheetDragShouldDismiss(collapse.value, velocity)) {
                                            dismiss()
                                        } else {
                                            scope.launch { collapse.animateTo(0f, tween(SHEET_SLIDE_DURATION_MS)) }
                                        }
                                    },
                                ),
                        ) {
                            if (!fromEnd) {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    BottomSheetDefaults.DragHandle()
                                }
                            }
                            request.headerContent?.invoke()
                            request.title?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier =
                                        if (fromEnd) {
                                            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                                        } else {
                                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        },
                                )
                            }
                        }
                        if (request.isScrollable) {
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f, fill = false)
                                        .verticalScroll(rememberScrollState()),
                                content = request.content,
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f, fill = false), content = request.content)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sheetDragState(
    collapse: Animatable<Float, AnimationVector1D>,
    entered: Boolean,
    panelSpanPx: Int,
): DraggableState {
    val scope = rememberCoroutineScope()
    return rememberDraggableState { delta ->
        if (entered && panelSpanPx > 0) {
            scope.launch {
                collapse.snapTo(
                    (collapse.value + delta / panelSpanPx).coerceIn(0f, 1f),
                )
            }
        }
    }
}

/** 把手拖拽与内容嵌套滚动共用的松手判定:位移过阈值或下滑速度过快即关闭。 */
private fun sheetDragShouldDismiss(
    collapseValue: Float,
    velocity: Float,
): Boolean = collapseValue > SHEET_DRAG_DISMISS_FRACTION || velocity > SHEET_DRAG_DISMISS_VELOCITY

/**
 * 内容区嵌套滚动桥:列表滚到拖拽轴边缘后,把剩余位移转成面板位移,
 * 与把手拖拽共用同一份 [collapse] 状态和关闭阈值。
 *
 * @param vertical true 底部弹层(Y 轴,下拖关闭),false 右侧抽屉(X 轴,右拖关闭,RTL 未适配)
 * @param panelSpanPx 弹层在拖拽轴上的像素尺寸,位移换算比例用
 * @param enabled 入场动画结束后才响应
 */
private class SheetDragNestedScroll(
    private val collapse: Animatable<Float, AnimationVector1D>,
    private val vertical: Boolean,
    private val panelSpanPx: () -> Int,
    private val enabled: () -> Boolean,
    private val durationMs: Int,
    private val scope: CoroutineScope,
    private val dismiss: () -> Unit,
) : NestedScrollConnection {
    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        val amount = axis(available)
        if (!enabled() || collapse.value <= 0f || amount >= 0f) return Offset.Zero
        // 反向手递手:弹层被拉下后,上滑先推回弹层,推回后剩余位移才交给内容列表
        val spanPx = panelSpanPx()
        if (spanPx <= 0) return Offset.Zero
        val taken = amount.coerceAtLeast(-collapse.value * spanPx)
        scope.launch { collapse.snapTo((collapse.value + taken / spanPx).coerceIn(0f, 1f)) }
        return consumed(taken)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        val amount = axis(available)
        // 列表已滚到顶,继续往关闭方向(下/右)拖的剩余位移直接驱动弹层,跟手
        if (!enabled() || amount <= 0f) return Offset.Zero
        val spanPx = panelSpanPx()
        if (spanPx <= 0) return Offset.Zero
        scope.launch { collapse.snapTo((collapse.value + amount / spanPx).coerceIn(0f, 1f)) }
        return consumed(amount)
    }

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity {
        if (!enabled()) return Velocity.Zero
        val velocity = axis(available)
        if (collapse.value <= 0f && velocity <= 0f) return Velocity.Zero
        if (sheetDragShouldDismiss(collapse.value, velocity)) {
            dismiss()
        } else {
            collapse.animateTo(0f, tween(durationMs))
        }
        return available
    }

    private fun axis(value: Offset): Float = if (vertical) value.y else value.x

    private fun axis(value: Velocity): Float = if (vertical) value.y else value.x

    private fun consumed(amount: Float): Offset = if (vertical) Offset(0f, amount) else Offset(amount, 0f)
}

private val SheetMaxWidth = 640.dp
private const val SHEET_MAX_HEIGHT_FRACTION = 0.9f
private const val SHEET_SLIDE_DURATION_MS = 280
private const val SHEET_DRAG_DISMISS_FRACTION = 0.25f
private const val SHEET_DRAG_DISMISS_VELOCITY = 1400f

private val PlayerPanelTopShape: Shape =
    ContinuousRoundedRectangle(
        topStart = CornerSize(36.dp),
        topEnd = CornerSize(36.dp),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp),
    )
