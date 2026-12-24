package com.miniocean404.sdk.debugkit.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.AdaptiveWindowInfo
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.classifyWindowSize

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ResizablePanel(
    onNavigateBack: () -> Boolean,
    content: @Composable () -> Unit,
) {
    val state = PanelWindowState
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val systemHostHeight = LocalPanelHostHeightPx.current
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val view = LocalView.current
    val priorFocus = remember(view) { view.rootView.findFocus() }
    val stopEditing = {
        keyboard?.hide()
        focus.clearFocus(force = true)
        state.editing = false
    }
    val goBack by rememberUpdatedState {
        if (state.editing) {
            stopEditing()
        } else if (!onNavigateBack()) {
            DebugKitPanel.close()
        }
    }
    DisposableEffect(view) {
        val back = { goBack() }
        state.onBack = back
        onDispose {
            if (state.onBack === back) {
                state.onBack = null
                state.editing = false
            }
            if (view.hasFocus() && priorFocus != view && priorFocus?.isAttachedToWindow == true) priorFocus.requestFocus()
        }
    }
    DisposableEffect(landscape, state.half) {
        onDispose { state.clearDrag() }
    }
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val imePreviouslyVisible = remember { booleanArrayOf(false) }
    LaunchedEffect(imeVisible) {
        if (!imeVisible && imePreviouslyVisible[0] && state.editing) stopEditing()
        imePreviouslyVisible[0] = imeVisible
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = systemHostHeight == null || !state.half || state.editing) { goBack() }
    }

    val hinges = LocalAdaptiveWindow.current?.hinges.orEmpty()
    val half = state.half
    val backdrop = if (half) Modifier else Modifier.background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}
    BoxWithConstraints(Modifier.fillMaxSize().then(backdrop).safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) {
        val availablePx = systemHostHeight ?: constraints.maxHeight
        val minimumPx = with(density) { 160.dp.roundToPx() }
        val heightPx = if (half && systemHostHeight == null) state.halfHeight(availablePx, minimumPx, landscape) else constraints.maxHeight
        val panelHeight = with(density) { heightPx.toDp() }
        Surface(Modifier.fillMaxWidth().height(panelHeight).testTag("debugkit.panel")) {
            val window = AdaptiveWindowInfo(classifyWindowSize(maxWidth, panelHeight), hinges)
            CompositionLocalProvider(LocalAdaptiveWindow provides window) {
                HingeSafePane(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        if (half) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .testTag("debugkit.panel.handle")
                                    .semantics { contentDescription = "拖动调整面板高度" }
                                    .pointerInput(availablePx, minimumPx, landscape) {
                                        if (availablePx <= 0) return@pointerInput
                                        var draggedPx = 0f
                                        detectVerticalDragGestures(
                                            onDragStart = { draggedPx = state.halfHeight(availablePx, minimumPx, landscape).toFloat() },
                                            onDragEnd = { state.finishDrag(landscape) },
                                            onDragCancel = state::clearDrag,
                                        ) { change, delta ->
                                            change.consume()
                                            draggedPx =
                                                (draggedPx - delta).coerceIn(
                                                    minimumPx.coerceAtMost(availablePx).toFloat(),
                                                    availablePx.toFloat(),
                                                )
                                            state.drag(draggedPx / availablePx)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(40.dp, 4.dp).background(MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)))
                            }
                        }
                        Row {
                            TextButton({ goBack() }, Modifier.testTag("debugkit.panel.back")) { Text("返回") }
                            TextButton({
                                if (state.editing) stopEditing()
                                DebugKitPanel.close()
                            }, Modifier.testTag("debugkit.close")) { Text("收起") }
                        }
                        InterceptPlatformTextInput(
                            interceptor =
                                remember {
                                    androidx.compose.ui.platform.PlatformTextInputInterceptor { request, next ->
                                        state.editing = true
                                        try {
                                            next.startInputMethod(request)
                                        } finally {
                                            state.editing = false
                                        }
                                    }
                                },
                        ) {
                            if (state.preference != null) content()
                        }
                    }
                }
            }
        }
    }
}
