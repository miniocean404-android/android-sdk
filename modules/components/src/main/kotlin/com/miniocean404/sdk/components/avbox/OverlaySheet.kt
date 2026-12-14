package com.miniocean404.sdk.components.avbox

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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 底部弹层入口:底部上滑面板([SheetVariant.BOTTOM])或右侧滑出面板([SheetVariant.END])。
 * 内容滚动、拖拽关闭、返回键、IME 适配均已内置。
 * 优先提交给上层 [SheetHost] 渲染(统一层级);无宿主时退化为就地渲染 [SheetOverlay]。
 *
 * @param onDismissRequest 请求关闭时回调(动画结束后触发);宿主层据此移除弹层状态
 * @param title 可选标题,渲染在拖拽把手下方
 * @param containerColor 面板底色,不传则用 Material3 BottomSheetDefaults
 * @param isScrollable 内容是否可滚动
 * @param headerContent 标题区自定义槽位(在拖拽把手之下、内容之上)
 * @param slideFromEnd true 时从右侧滑出(抽屉式),false 时从底部滑出
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun OverlaySheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    containerColor: Color? = null,
    isScrollable: Boolean = true,
    headerContent: (@Composable () -> Unit)? = null,
    slideFromEnd: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
): Unit =
    OverlayRequest(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = title,
        containerColor = containerColor,
        isScrollable = isScrollable,
        headerContent = headerContent,
        variant = if (slideFromEnd) SheetVariant.END else SheetVariant.BOTTOM,
        content = content,
    )

/**
 * 居中对话框式弹层入口:淡入 + 缩放进场,无拖拽把手。
 * 供需要自定义弹层形态的业务直接指定 [SheetVariant.CENTER] 使用。
 */
@Composable
public fun OverlayRequest(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    containerColor: Color? = null,
    isScrollable: Boolean = true,
    headerContent: (@Composable () -> Unit)? = null,
    variant: SheetVariant = SheetVariant.BOTTOM,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalSheetHost.current
    if (host == null) {
        SheetOverlay(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            title = title,
            containerColor = containerColor,
            isScrollable = isScrollable,
            headerContent = headerContent,
            variant = variant,
            dismissible = dismissible,
            content = content,
        )
    } else {
        val id = remember { Any() }
        SideEffect {
            host.submit(
                SheetRequest(
                    id,
                    onDismissRequest,
                    modifier,
                    title,
                    containerColor,
                    isScrollable,
                    headerContent,
                    variant,
                    dismissible,
                    content,
                ),
            )
        }
        DisposableEffect(id) {
            onDispose { host.clear(id) }
        }
    }
}

/** 弹层形态:底部面板 / 居中对话框 / 右侧抽屉 / 渐变右侧抽屉。 */
public enum class SheetVariant { BOTTOM, CENTER, END, END_GRADIENT }

/** 一次弹层展示请求;由 [OverlayRequest] 构造,经 [SheetHostState] 转交给 [SheetHost] 渲染。 */
public class SheetRequest(
    public val id: Any,
    public val onDismissRequest: () -> Unit,
    public val modifier: Modifier,
    public val title: String?,
    public val containerColor: Color?,
    public val isScrollable: Boolean,
    public val headerContent: (@Composable () -> Unit)?,
    public val variant: SheetVariant,
    public val dismissible: Boolean,
    public val content: @Composable ColumnScope.() -> Unit,
)

/** 弹层宿主状态:同一时刻只持有一个待渲染请求,后到者顶替先到者。 */
@Stable
public class SheetHostState {
    public var request: SheetRequest? by mutableStateOf<SheetRequest?>(null)
        private set

    public fun submit(newRequest: SheetRequest) {
        request = newRequest
    }

    public fun clear(id: Any) {
        if (request?.id === id) request = null
    }
}

/** 弹层宿主:在组合树中提供即启用统一渲染层级,未提供时弹层就地渲染。 */
public val LocalSheetHost: ProvidableCompositionLocal<SheetHostState?> =
    staticCompositionLocalOf { null }

/** 当前弹层的关闭动作;在弹层内容中调用即触发带动画的关闭。 */
public val LocalSheetDismiss: ProvidableCompositionLocal<() -> Unit> =
    staticCompositionLocalOf { {} }

/** 当前弹层的"关闭后执行"动作;先播关闭动画,再执行 [action],用于关闭后立即跳转等场景。 */
public val LocalSheetDismissThen: ProvidableCompositionLocal<(action: () -> Unit) -> Unit> =
    staticCompositionLocalOf { { it() } }

/** 弹层渲染出口:消费 [SheetHostState] 中待渲染的请求。 */
@Composable
public fun SheetHost(state: SheetHostState) {
    state.request?.let { req ->
        key(req.id) {
            SheetOverlay(
                onDismissRequest = req.onDismissRequest,
                modifier = req.modifier,
                title = req.title,
                containerColor = req.containerColor,
                isScrollable = req.isScrollable,
                headerContent = req.headerContent,
                variant = req.variant,
                dismissible = req.dismissible,
                content = req.content,
            )
        }
    }
}

/** 便捷脚手架:提供 [LocalSheetHost] 并把 [SheetHost] 挂在内容之上,弹层渲染在整棵子树顶层。 */
@Composable
public fun SheetHostScaffold(content: @Composable () -> Unit) {
    val host = remember { SheetHostState() }
    CompositionLocalProvider(LocalSheetHost provides host) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            SheetHost(host)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetOverlay(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    containerColor: Color? = null,
    isScrollable: Boolean = true,
    headerContent: (@Composable () -> Unit)? = null,
    variant: SheetVariant = SheetVariant.BOTTOM,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val collapse = remember { Animatable(1f) }
    var entered by remember { mutableStateOf(false) }
    var dismissing by remember { mutableStateOf(false) }
    var plainDismissPending by remember { mutableStateOf(false) }
    val centered = variant == SheetVariant.CENTER
    val durationMs = if (centered) DIALOG_FADE_DURATION_MS else SHEET_SLIDE_DURATION_MS

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        collapse.animateTo(0f, tween(durationMs))
        entered = true
    }

    fun dismissWithAnimation(after: (() -> Unit)? = null) {
        if (dismissing) return
        if (!dismissible && after == null) {
            onDismissRequest()
            return
        }
        dismissing = true
        plainDismissPending = after == null
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        scope.launch {
            collapse.animateTo(1f, tween(durationMs))
            if (after == null) {
                plainDismissPending = false
                onDismissRequest()
            } else {
                after()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { if (plainDismissPending) onDismissRequest() }
    }

    BackHandler(enabled = entered || variant == SheetVariant.END_GRADIENT) { dismissWithAnimation() }

    val scrimColor =
        when (variant) {
            SheetVariant.CENTER -> BottomSheetDefaults.ScrimColor.copy(alpha = DIALOG_SCRIM_ALPHA)
            else -> BottomSheetDefaults.ScrimColor
        }

    SheetSurface(
        collapse = collapse,
        scrimColor = scrimColor,
        entered = entered && !dismissing,
        variant = variant,
        dismissible = dismissible,
        durationMs = durationMs,
        scope = scope,
        dismiss = { dismissWithAnimation() },
        dismissThen = { action -> dismissWithAnimation(action) },
        modifier = modifier,
        title = title,
        containerColor = containerColor,
        isScrollable = isScrollable,
        headerContent = headerContent,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetSurface(
    collapse: Animatable<Float, AnimationVector1D>,
    scrimColor: Color,
    entered: Boolean,
    variant: SheetVariant,
    dismissible: Boolean,
    durationMs: Int,
    scope: CoroutineScope,
    dismiss: () -> Unit,
    dismissThen: (action: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    containerColor: Color? = null,
    isScrollable: Boolean = true,
    headerContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val centered = variant == SheetVariant.CENTER
    val gradientEnd = variant == SheetVariant.END_GRADIENT
    val fromEnd = variant == SheetVariant.END || gradientEnd
    var panelHeightPx by remember { mutableIntStateOf(0) }
    var panelWidthPx by remember { mutableIntStateOf(0) }
    // 内容区滚动与弹层位移的嵌套滚动桥;居中弹窗无拖拽位移、不可关闭弹窗不做拖拽关闭,均不启用
    val sheetDragNestedScroll =
        remember(collapse, entered, variant, dismissible, durationMs) {
            SheetDragNestedScroll(
                collapse = collapse,
                vertical = !fromEnd,
                panelSpanPx = { if (fromEnd) panelWidthPx else panelHeightPx },
                enabled = { entered },
                durationMs = durationMs,
                scope = scope,
                dismiss = dismiss,
            )
        }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelMaxHeight = maxHeight * SHEET_MAX_HEIGHT_FRACTION
        val endWidth = maxWidth * SHEET_END_WIDTH_FRACTION
        val panelMaxWidth =
            if (gradientEnd) {
                minOf(SheetMaxWidth, (maxWidth * 0.412f).coerceAtLeast(296.dp), maxWidth * 0.66f)
            } else {
                minOf(SheetMaxWidth, endWidth)
            }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - collapse.value }
                    .then(
                        if (gradientEnd) {
                            Modifier.background(
                                Brush.horizontalGradient(
                                    0.427f to Color.Transparent,
                                    0.663f to Color(0xCC000000),
                                    0.833f to Color.Black,
                                    1f to Color.Black,
                                ),
                            )
                        } else {
                            Modifier.background(scrimColor)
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
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (centered) Modifier.imePadding() else Modifier),
            contentAlignment =
                when {
                    centered -> Alignment.Center
                    fromEnd -> Alignment.CenterEnd
                    else -> Alignment.BottomCenter
                },
        ) {
            Surface(
                modifier =
                    Modifier
                        .then(modifier)
                        .then(
                            if (centered || !dismissible) {
                                Modifier
                            } else {
                                Modifier.nestedScroll(sheetDragNestedScroll)
                            },
                        ).then(
                            when {
                                centered -> {
                                    Modifier
                                        .padding(horizontal = DIALOG_HORIZONTAL_MARGIN)
                                        .widthIn(min = DialogMinWidth, max = DialogMaxWidth)
                                        .fillMaxWidth()
                                        .heightIn(max = panelMaxHeight)
                                }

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
                            if (centered) {
                                val progress = 1f - collapse.value
                                val scale = DIALOG_ENTER_SCALE + (1f - DIALOG_ENTER_SCALE) * progress
                                scaleX = scale
                                scaleY = scale
                                alpha = progress
                            } else if (fromEnd) {
                                translationX = collapse.value * size.width
                            } else {
                                translationY = collapse.value * size.height
                            }
                        }.onGloballyPositioned {
                            panelHeightPx = it.size.height
                            panelWidthPx = it.size.width
                        },
                shape =
                    when {
                        centered -> ContinuousDialog
                        gradientEnd -> RectangleShape
                        fromEnd -> ContinuousSheetStart
                        else -> ContinuousSheetTop
                    },
                color = if (gradientEnd) Color.Transparent else containerColor ?: BottomSheetDefaults.ContainerColor,
            ) {
                CompositionLocalProvider(
                    LocalSheetDismiss provides { dismiss() },
                    LocalSheetDismissThen provides { action -> dismissThen(action) },
                ) {
                    Column(
                        modifier =
                            when {
                                gradientEnd -> {
                                    Modifier
                                        .fillMaxSize()
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical),
                                        )
                                }

                                centered || fromEnd -> {
                                    Modifier
                                }

                                else -> {
                                    Modifier.imePadding()
                                }
                            },
                    ) {
                        if (!centered) {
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
                                        enabled = entered && dismissible,
                                        onDragStopped = { velocity ->
                                            if (!entered) return@draggable
                                            if (sheetDragShouldDismiss(collapse.value, velocity)) {
                                                dismiss()
                                            } else {
                                                scope.launch { collapse.animateTo(0f, tween(durationMs)) }
                                            }
                                        },
                                    ),
                            ) {
                                if (!fromEnd) {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        BottomSheetDefaults.DragHandle()
                                    }
                                }
                                headerContent?.invoke()
                                title?.let {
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
                        }
                        if (isScrollable) {
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f, fill = false)
                                        .verticalScroll(rememberScrollState()),
                                content = content,
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f, fill = false), content = content)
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
 * 内容区嵌套滚动桥:列表滚到拖拽轴边缘后,把剩余位移转成弹层位移(手递手),
 * 与把手拖拽共用同一份 [collapse] 状态和阈值常量,两套手势不打架。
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

private const val SHEET_END_WIDTH_FRACTION = 0.45f

private const val SHEET_SLIDE_DURATION_MS = 280

private const val DIALOG_FADE_DURATION_MS = 220
private const val DIALOG_ENTER_SCALE = 0.90f
private const val DIALOG_SCRIM_ALPHA = 0.6f
private val DialogMinWidth = 280.dp
private val DialogMaxWidth = 560.dp
private val DIALOG_HORIZONTAL_MARGIN = 24.dp

private const val SHEET_DRAG_DISMISS_FRACTION = 0.25f
private const val SHEET_DRAG_DISMISS_VELOCITY = 1400f
