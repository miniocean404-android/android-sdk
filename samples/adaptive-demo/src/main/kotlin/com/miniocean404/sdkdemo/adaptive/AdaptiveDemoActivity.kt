package com.miniocean404.sdkdemo.adaptive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow

class AdaptiveDemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AdaptiveDemoScreen() }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AdaptiveDemoScreen() {
    val window = currentAdaptiveWindow()
    var selected by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalAdaptiveWindow provides window) {
        HingeSafePane(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFDCEAFB))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp)
                    .testTag("adaptive_demo_pane"),
            ) {
                val pane = classifyWindowSize(maxWidth, maxHeight)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BasicText(
                        stringResource(
                            R.string.adaptive_demo_window_size,
                            window.size.width,
                            window.size.height,
                            window.size.widthClass,
                            window.size.heightClass,
                        ),
                        Modifier.testTag("adaptive_demo_window_size"),
                    )
                    BasicText(
                        stringResource(R.string.adaptive_demo_pane_size, pane.width, pane.height, pane.widthClass, pane.heightClass),
                        Modifier.testTag("adaptive_demo_pane_size"),
                    )
                    BasicText(
                        stringResource(R.string.adaptive_demo_hinge_count, window.hinges.size),
                        Modifier.testTag("adaptive_demo_hinge_count"),
                    )
                    for ((index, hinge) in window.hinges.withIndex()) {
                        BasicText(
                            stringResource(R.string.adaptive_demo_hinge_bounds, hinge.orientation, hinge.bounds),
                            Modifier.testTag("adaptive_demo_hinge_$index"),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(if (selected) Color(0xFFA6C8EE) else Color.White)
                            .testTag("adaptive_demo_selection")
                            .selectable(selected, role = Role.RadioButton) { selected = !selected }
                            .padding(16.dp),
                    ) {
                        BasicText(stringResource(R.string.adaptive_demo_selection))
                    }
                }
            }
        }
    }
}
