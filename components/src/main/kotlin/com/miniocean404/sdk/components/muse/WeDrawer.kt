package com.miniocean404.sdk.components.muse

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 抽屉开合状态。
 */
public enum class WeDrawerValue {
    Closed,
    Open,
}

/**
 * 抽屉几何与手感常量，供组件与测试共用。
 */
public object WeDrawerMetrics {
    /** 完全展开时，面板占宿主可用宽度的五分之四。 */
    public const val WIDTH_FRACTION: Float = 0.80f

    internal fun contentCornerRadius(progress: Float): Dp = 48.dp * progress

    /** 打开成功阈值：拖动距离超过面板宽度一半视为打开成功。 */
    public const val OPEN_THRESHOLD_FRACTION: Float = 0.5f

    /** 主区域遮罩最大不透明度（随打开进度线性加深）。 */
    public const val MAX_SCRIM_ALPHA: Float = 0.4f

    /** 视为快速轻扫的最小速度（dp/s）。 */
    public val FLING_VELOCITY: Dp = 375.dp
}

/**
 * 由拖动落点与速度判定松手后的吸附目标，语义与 anchoredDraggable 的内部判定一致。
 *
 * @param offsetFraction 松手时的打开进度（0..1）
 * @param velocityFractionPerSecond 松手速度（进度/秒），向右为正；进度 1 = 面板全宽
 * @param flingThresholdFraction 快速轻扫的速度阈值（进度/秒）
 * @return 吸附到的锚点
 */
public fun settleTarget(
    offsetFraction: Float,
    velocityFractionPerSecond: Float,
    flingThresholdFraction: Float,
): WeDrawerValue =
    when {
        abs(velocityFractionPerSecond) >= flingThresholdFraction -> {
            if (velocityFractionPerSecond > 0f) WeDrawerValue.Open else WeDrawerValue.Closed
        }

        offsetFraction >= WeDrawerMetrics.OPEN_THRESHOLD_FRACTION -> {
            WeDrawerValue.Open
        }

        else -> {
            WeDrawerValue.Closed
        }
    }

/**
 * 左侧抽屉状态。锚点在壳层副作用中按面板实际宽度写入。
 *
 * @param velocityThresholdPx 松手吸附的速度阈值（px/s）
 */
@Stable
public class WeDrawerState(
    internal val velocityThresholdPx: () -> Float,
) {
    internal val anchoredState = AnchoredDraggableState(initialValue = WeDrawerValue.Closed)

    private val settleAnimationSpec: AnimationSpec<Float> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

    /** 当前面板宽度（px），锚点写入前为 0。 */
    internal var widthPx: Float by mutableFloatStateOf(0f)
        private set

    /** 抽屉是否完全展开。 */
    public val isOpen: Boolean
        get() = anchoredState.currentValue == WeDrawerValue.Open

    /** 是否有吸附动画在进行中；拖动跟手阶段为 `false`。 */
    public val isAnimating: Boolean
        get() = anchoredState.isAnimationRunning

    /**
     * 当前打开进度（0..1）。锚点未就绪时返回 0。
     */
    public val offsetFraction: Float
        get() {
            if (widthPx <= 0f) return 0f
            return (anchoredState.requireOffset() / widthPx).coerceIn(0f, 1f)
        }

    /** 面板右缘、页面左缘和遮罩命中共用同一个像素边界。 */
    internal val contentOffsetPx: Int
        get() = (offsetFraction * widthPx).roundToInt()

    /**
     * 写入锚点；宽度变化时重置锚点。
     *
     * @param widthPx 面板宽度（px）
     */
    internal fun updateAnchors(widthPx: Float) {
        if (this.widthPx == widthPx) return
        this.widthPx = widthPx
        anchoredState.updateAnchors(
            DraggableAnchors {
                WeDrawerValue.Closed at 0f
                WeDrawerValue.Open at widthPx
            },
            newTarget = anchoredState.targetValue,
        )
    }

    /**
     * 展开抽屉。
     */
    public suspend fun open() {
        anchoredState.animateTo(WeDrawerValue.Open, settleAnimationSpec)
    }

    /**
     * 收起抽屉。
     */
    public suspend fun close() {
        anchoredState.animateTo(WeDrawerValue.Closed, settleAnimationSpec)
    }

    /** 进行中的吸附动画宿主；主区域与面板两处手势共用。 */
    internal var settleJob: Job? = null
        private set

    /**
     * 取消进行中的吸附动画。拖动跟手前必须先取消，否则动画与 dispatchRawDelta 双写偏移会抖动。
     */
    internal fun cancelSettle() {
        settleJob?.cancel()
        settleJob = null
    }

    /**
     * 吸附到目标锚点（自动取消旧动画）。松手吸附与横滑让位共用此入口，语义与 [settleTarget] 一致。
     *
     * @param scope 吸附动画的宿主协程作用域
     * @param target 目标锚点
     */
    internal fun settleTo(
        scope: CoroutineScope,
        target: WeDrawerValue,
    ) {
        cancelSettle()
        settleJob = scope.launch { anchoredState.animateTo(target, settleAnimationSpec) }
    }
}

/**
 * 创建并持有抽屉状态。
 */
@Composable
public fun rememberWeDrawerState(): WeDrawerState {
    val density by rememberUpdatedState(LocalDensity.current)
    return remember {
        WeDrawerState(
            velocityThresholdPx = { with(density) { WeDrawerMetrics.FLING_VELOCITY.toPx() } },
        )
    }
}

/**
 * Muse 推挤抽屉。面板从左缘滑出，主内容随手指右移，圆角和遮罩随同一进度变化。
 * 纵向手势交给页面滚动。宿主可用 [gestureEnabled] 控制主区域横滑。
 *
 * @param state 抽屉状态
 * @param drawerContent 抽屉面板内容
 * @param gestureEnabled 主区域横滑是否可用
 * @param modifier 容器修饰符
 * @param content 主区域内容
 */
@Composable
public fun WeDrawer(
    state: WeDrawerState,
    drawerContent: @Composable () -> Unit,
    gestureEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    BoxWithConstraints(
        modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.background),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        val drawerWidthPx = (constraints.maxWidth * WeDrawerMetrics.WIDTH_FRACTION).roundToInt()
        SideEffect { state.updateAnchors(drawerWidthPx.toFloat()) }

        // 页面在面板上方绘制，面板仍后组合以保留其内部返回处理器的优先级。
        Box(
            Modifier
                .zIndex(1f)
                .fillMaxSize()
                .absoluteOffset { IntOffset(state.contentOffsetPx, 0) }
                .graphicsLayer {
                    val progress = state.offsetFraction
                    shape = RoundedCornerShape(WeDrawerMetrics.contentCornerRadius(progress))
                    clip = progress > 0f
                }.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(
                    if (gestureEnabled) {
                        Modifier.weDrawerDrag(
                            state = state,
                            drawerWidthPx = drawerWidthPx.toFloat(),
                            scope = scope,
                            onWillOpen = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            },
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            content()

            // 弹簧收尾时，页面左缘一旦归零，首个触摸便能到达页面。
            val scrimVisible by remember(state) { derivedStateOf { state.contentOffsetPx > 0 } }
            val scrimDismissEnabled by remember(state) {
                derivedStateOf { state.anchoredState.targetValue == WeDrawerValue.Open }
            }
            if (scrimVisible) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = state.offsetFraction * WeDrawerMetrics.MAX_SCRIM_ALPHA }
                        .background(Color.Black)
                        // 关闭开始就移除命中节点；动画淡出期间的新触摸直接交给页面。
                        .then(
                            if (scrimDismissEnabled) {
                                Modifier.pointerInput(state) {
                                    detectTapGestures {
                                        scope.launch { state.close() }
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }

        // 面板与圆角后方共用容器底色。draggable 等到横拖越过触摸阈值才接管，保留首击。
        Box(
            Modifier
                .fillMaxWidth(WeDrawerMetrics.WIDTH_FRACTION)
                .fillMaxHeight()
                .absoluteOffset { IntOffset(state.contentOffsetPx - drawerWidthPx, 0) }
                .draggable(
                    state = rememberDraggableState { state.anchoredState.dispatchRawDelta(it) },
                    orientation = Orientation.Horizontal,
                    onDragStarted = { state.cancelSettle() },
                    onDragStopped = { velocity ->
                        val velocityFraction = if (drawerWidthPx > 0) velocity / drawerWidthPx else 0f
                        val flingThresholdFraction =
                            if (drawerWidthPx > 0) state.velocityThresholdPx() / drawerWidthPx else Float.MAX_VALUE
                        state.settleTo(
                            scope,
                            settleTarget(state.offsetFraction, velocityFraction, flingThresholdFraction),
                        )
                    },
                ),
        ) {
            drawerContent()
        }
    }
}

/**
 * 主区域横滑手势：任意位置起手，在 [PointerEventPass.Initial] 先于子组件判定——
 * **触摸后第一次滑动越过 slop 时的方向即锁定本次手势的轴向**（松手重置，不反复判定）：
 * 锁定为横向则接管抽屉并消费后续事件（防止滚动容器抢走），锁定为竖向则不消费、让位给页面滚动。
 * 接管后横滑驱动抽屉开合（关闭态向右拉打开、展开态向左拉关闭），松手按位置/速度吸附；
 * 只要判定本次手势会打开抽屉就立即回调 [onWillOpen]（拖动越阈或松手吸附皆算）。
 *
 * @param state 抽屉状态
 * @param drawerWidthPx 面板宽度（px），用于把速度换算成进度/秒
 * @param onWillOpen 本次手势判定将打开抽屉时回调（每次手势至多一次）
 * @param scope 吸附动画的宿主协程作用域（PointerInputScope 非 CoroutineScope，需外部传入）
 */
private fun Modifier.weDrawerDrag(
    state: WeDrawerState,
    drawerWidthPx: Float,
    scope: CoroutineScope,
    onWillOpen: () -> Unit,
): Modifier =
    pointerInput(state, drawerWidthPx, onWillOpen) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val tracker = VelocityTracker()
                // 容器跟手平移会让本地坐标测出的速度趋近 0，快速轻扫因此永远达不到吸附阈值；
                // 与 foundation 拖拽手势的补偿一致，采样时补回自按下起的容器位移，把速度还原到屏幕系
                val containerOffsetAtDown = state.anchoredState.requireOffset()
                tracker.addPointerInputChange(down, Offset.Zero)
                var totalX = 0f
                var totalY = 0f
                var axisLocked = false
                var horizontal = false
                var vibrated = false
                var armed = false
                var target: WeDrawerValue? = null
                var waitForGestureEnd = false
                var gestureDone = false
                while (target == null && !waitForGestureEnd && !gestureDone) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) {
                        if (event.changes.any { it.pressed }) {
                            waitForGestureEnd = true
                        } else {
                            gestureDone = true
                        }
                        continue
                    }
                    val dx = change.positionChangeIgnoreConsumed().x
                    val dy = change.positionChangeIgnoreConsumed().y
                    if (change.changedToUpIgnoreConsumed()) {
                        if (!axisLocked || !horizontal) {
                            gestureDone = true
                        } else {
                            val velocityPx = tracker.calculateVelocity().x
                            val velocityFraction = if (drawerWidthPx > 0f) velocityPx / drawerWidthPx else 0f
                            val flingThresholdFraction =
                                if (drawerWidthPx > 0f) state.velocityThresholdPx() / drawerWidthPx else Float.MAX_VALUE
                            target = settleTarget(state.offsetFraction, velocityFraction, flingThresholdFraction)
                            if (target == WeDrawerValue.Open && !vibrated) {
                                vibrated = true
                                onWillOpen()
                            }
                        }
                    } else if (!axisLocked) {
                        totalX += dx
                        totalY += dy
                        val slop = viewConfiguration.touchSlop
                        if (abs(totalX) >= slop || abs(totalY) >= slop) {
                            // 触摸后第一次滑动越 slop：方向即锁定，本次手势不再改判，松手重置
                            axisLocked = true
                            horizontal = abs(totalX) >= abs(totalY)
                            if (!horizontal) {
                                // 竖直意图：不消费，让位给页面滚动
                                waitForGestureEnd = true
                                continue
                            }
                            armed = state.offsetFraction < WeDrawerMetrics.OPEN_THRESHOLD_FRACTION
                            // 新滑动接管：取消进行中的吸附动画，从当前位置跟手
                            state.cancelSettle()
                            // 位移增量必须在 dispatch 前读取：此时容器还停在事件捕获时的位置
                            val containerShift = state.anchoredState.requireOffset() - containerOffsetAtDown
                            state.anchoredState.dispatchRawDelta(totalX)
                            tracker.addPointerInputChange(change, Offset(containerShift, 0f))
                            change.consume()
                        }
                    } else if (horizontal) {
                        val containerShift = state.anchoredState.requireOffset() - containerOffsetAtDown
                        if (dx != 0f) {
                            state.anchoredState.dispatchRawDelta(dx)
                        }
                        tracker.addPointerInputChange(change, Offset(containerShift, 0f))
                        change.consume()
                    }
                    // 首个横移事件也可能直接越过半程。
                    if (!vibrated && armed && state.offsetFraction >= WeDrawerMetrics.OPEN_THRESHOLD_FRACTION) {
                        vibrated = true
                        onWillOpen()
                    }
                }
                if (waitForGestureEnd) {
                    // 不消费剩余事件，等待本次手势结束后继续监听下一次按下。
                    var pressed = true
                    while (pressed) {
                        pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                    }
                } else {
                    target?.let { state.settleTo(scope, it) }
                }
            }
        }
    }
