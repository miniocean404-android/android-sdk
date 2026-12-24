package com.miniocean404.sdkdemo.debugkit

import android.os.Process
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SampleScreen(app: SampleApplication) {
    var business by remember { mutableStateOf<RegistrationClient?>(null) }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(app) {
        try {
            business = app.business()
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            result = "启动失败（${failure.javaClass.simpleName}）"
        }
    }
    CompositionLocalProvider(LocalAdaptiveWindow provides currentAdaptiveWindow()) {
        HingeSafePane(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("PID ${Process.myPid()}", Modifier.testTag("demo.pid"))
                business?.let { client ->
                    val snapshot = client.snapshot
                    val target = snapshot.service("api").target.url
                    Text(snapshot.environmentId, Modifier.testTag("demo.environment"))
                    Text(NetworkRedaction.url(target.toString()), Modifier.testTag("demo.target"))
                    Text(snapshot.partitionKey, Modifier.testTag("demo.partition"))
                    if (target.host == "localhost" && snapshot.service("api").allowDeviceSerial) {
                        Button(
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        val code = withContext(Dispatchers.IO) { client.register() }
                                        result = "HTTP $code"
                                    } catch (failure: IOException) {
                                        result = "本地注册失败（${failure.javaClass.simpleName}）"
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("demo.register"),
                            enabled = !busy,
                        ) { Text("向本地服务注册") }
                    }
                }
                if (result.isNotEmpty()) Text(result, Modifier.testTag("demo.result"))
            }
        }
    }
}
