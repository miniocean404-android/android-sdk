package com.miniocean404.sdk.debugkit.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.miniocean404.sdk.adaptive.HingeSafePane

public object DebugKitPanel {
    internal var isOpen: Boolean by mutableStateOf(false)
        private set

    public var badgeText: String by mutableStateOf("调试")
    public var content: @Composable () -> Unit by mutableStateOf<@Composable () -> Unit>({
        Column(Modifier.verticalScroll(rememberScrollState())) { DebugBadgeSettings() }
    })
    public var container: @Composable (@Composable () -> Unit) -> Unit by
        mutableStateOf<@Composable (@Composable () -> Unit) -> Unit>({ body -> DefaultPanel(body) })

    public fun open() {
        isOpen = true
    }

    public fun close() {
        isOpen = false
    }
}

@Composable
private fun DefaultPanel(body: @Composable () -> Unit) {
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler { DebugKitPanel.close() }
    Surface(Modifier.fillMaxSize()) {
        HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column {
                Button(DebugKitPanel::close, Modifier.testTag("debugkit.close")) { Text("收起调试面板") }
                body()
            }
        }
    }
}
