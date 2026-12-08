package com.miniocean404.sdkdemo.adaptivelegacy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.minitool.adaptive.HingeSafePane
import com.minitool.adaptive.LocalAdaptiveWindow
import com.minitool.adaptive.classifyWindowSize
import com.minitool.adaptive.currentAdaptiveWindow

class LegacyAdaptiveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LegacyAdaptiveScreen() }
    }
}

@Composable
private fun LegacyAdaptiveScreen() {
    val window = currentAdaptiveWindow()
    CompositionLocalProvider(LocalAdaptiveWindow provides window) {
        HingeSafePane(Modifier.fillMaxSize()) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFFDCEAFB))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp),
            ) {
                val pane = classifyWindowSize(maxWidth, maxHeight)
                Column {
                    BasicText(
                        stringResource(
                            R.string.window_size,
                            window.size.width,
                            window.size.height,
                            window.size.widthClass,
                            window.size.heightClass,
                        ),
                    )
                    BasicText(
                        stringResource(
                            R.string.pane_size,
                            pane.width,
                            pane.height,
                            pane.widthClass,
                            pane.heightClass,
                        ),
                    )
                    BasicText(stringResource(R.string.hinge_count, window.hinges.size))
                    for (hinge in window.hinges) {
                        BasicText(stringResource(R.string.hinge_bounds, hinge.orientation, hinge.bounds))
                    }
                }
            }
        }
    }
}
