package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.components.mini.MiniTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

@Serializable
private data class BadgePreference(
    val enabled: Boolean = true,
    val right: Boolean = true,
    val heightFraction: Float = 0.5f,
    val halfHidden: Boolean = false,
    val opacity: Float = 1f,
) {
    init {
        require(heightFraction in 0f..1f && opacity in 0.25f..1f) { "Invalid saved badge position or opacity" }
    }
}

private object BadgeState {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writes = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private const val KEY = "badge.v1"
    var preference: BadgePreference? by mutableStateOf(null)
        private set
    var temporarilyHidden: Boolean by mutableStateOf(false)

    fun load() {
        scope.launch {
            DebugUiPreferences.load(KEY, "{}", { json.decodeFromString<BadgePreference>(it) }) { preference = it }
        }
    }

    fun save(value: BadgePreference) {
        preference = value
        scope.launch { writes.withLock { DebugUiPreferences.write(KEY, json.encodeToString(value)) } }
    }
}

internal fun loadBadgePreferences() {
    BadgeState.load()
}

/** Settings shared by the floating panel and the tool catalog. */
@Composable
public fun DebugBadgeSettings() {
    val value = BadgeState.preference ?: return
    var opacity by remember(value.opacity) { mutableFloatStateOf(value.opacity) }
    DebugSection("角标外观") {
        DebugSwitchRow(
            label = "浮窗角标",
            checked = value.enabled,
            onCheckedChange = { BadgeState.save(value.copy(enabled = it)) },
            tag = "debugkit.badge.enabled",
        )
        DebugSwitchRow(
            label = "贴边半隐藏",
            checked = value.halfHidden,
            onCheckedChange = { BadgeState.save(value.copy(halfHidden = it)) },
            tag = "debugkit.badge.halfHidden",
        )
        DebugHint("角标透明度 ${(opacity * 100).roundToInt()}%")
        DebugSlider(
            value = opacity,
            onValueChange = { opacity = it },
            modifier = Modifier.testTag("debugkit.badge.opacity").semantics { contentDescription = "角标透明度" },
            valueRange = 0.25f..1f,
            onValueChangeFinished = { BadgeState.save(value.copy(opacity = opacity)) },
        )
        if (BadgeState.temporarilyHidden) {
            OutlinedButton({ BadgeState.temporarilyHidden = false }, Modifier.testTag("debugkit.badge.restore")) { Text("恢复角标") }
        } else {
            OutlinedButton({
                BadgeState.temporarilyHidden = true
                DebugKitPanel.close()
            }, Modifier.testTag("debugkit.badge.hide")) { Text("本次运行隐藏角标") }
        }
    }
}

@Composable
internal fun FloatingBadge(system: Boolean = false) {
    val value = BadgeState.preference ?: return
    if (!value.enabled || BadgeState.temporarilyHidden) return
    HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize().testTag("debugkit.badge.area")) {
            var size by remember { mutableStateOf(IntSize.Zero) }
            var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val maxX = (constraints.maxWidth - size.width).coerceAtLeast(0).toFloat()
            val maxY = (constraints.maxHeight - size.height).coerceAtLeast(0).toFloat()
            val overhang = if (value.halfHidden) size.width / 2f else 0f
            val docked = Offset(if (value.right) maxX + overhang else -overhang, value.heightFraction * maxY)
            var dragged by remember(maxX, maxY) { mutableStateOf<Offset?>(null) }
            val position = dragged ?: docked
            // Decor can align the measured child on its first frame; the system window uses an absolute origin.
            val alignRight = !system && value.right
            val placement =
                Modifier
                    .align(if (alignRight) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                    .absoluteOffset {
                        val x = if (alignRight) position.x - maxX else position.x
                        IntOffset(x.roundToInt(), position.y.roundToInt())
                    }
            val button: @Composable () -> Unit = {
                Button(
                    onClick = DebugKitPanel::open,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MiniTheme.colors.popover,
                            contentColor = MiniTheme.colors.popoverForeground,
                        ),
                    border = BorderStroke(1.dp, MiniTheme.colors.border),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier =
                        Modifier
                            .widthIn(max = 164.dp)
                            .systemGestureExclusion()
                            .onGloballyPositioned { coordinates = it }
                            .onSizeChanged { size = it }
                            .alpha(value.opacity)
                            .pointerInput(value, maxX, maxY) {
                                // The pointer's local origin moves with the badge. Include the lift event even if moves were batched.
                                var start = Offset.Zero

                                fun positionAt(local: Offset): Offset {
                                    val screen = checkNotNull(coordinates).localToScreen(local)
                                    val point = docked + (screen - start)
                                    return Offset(point.x.coerceIn(0f, maxX), point.y.coerceIn(0f, maxY))
                                }

                                detectDragGestures(
                                    orientationLock = null,
                                    onDragStart = { down, _, _ -> start = checkNotNull(coordinates).localToScreen(down.position) },
                                    onDragCancel = { dragged = null },
                                    onDragEnd = { up ->
                                        val point = positionAt(up.position)
                                        val fraction = if (maxY > 0) point.y / maxY else value.heightFraction
                                        BadgeState.save(value.copy(right = point.x >= maxX / 2f, heightFraction = fraction))
                                        dragged = null
                                    },
                                    shouldAwaitTouchSlop = { true },
                                ) { change, _ ->
                                    change.consume()
                                    dragged = positionAt(change.position)
                                }
                            }.testTag("debugkit.open"),
                ) {
                    Box(Modifier.size(7.dp).background(MiniTheme.colors.success, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(DebugKitPanel.badgeText, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            if (system) {
                SystemBadgeWindow(placement, button)
            } else {
                Box(placement) { button() }
            }
        }
    }
}
