package com.miniocean404.sdk.debugkit.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class ToolCatalogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reopeningDetailRestoresItsInputAndBackRestoresTheSearch() {
        val open = mutableStateOf(true)
        compose.runOnIdle {
            ToolCatalog.register("test.log", "日志测试", "诊断") {
                val input = rememberSaveable { mutableStateOf("") }
                androidx.compose.material3.TextField(input.value, { input.value = it }, Modifier.testTag("test.input"))
            }
        }
        compose.setContent { if (open.value) ToolCatalog.Home() }
        compose.onNodeWithTag("catalog.search").performTextReplacement("日志测试")
        compose.onNodeWithTag("catalog.tool.test.log").performClick()
        compose.onNodeWithTag("test.input").performTextReplacement("保留")
        compose.runOnIdle { open.value = false }
        compose.waitForIdle()
        compose.runOnIdle { open.value = true }
        compose.onNodeWithTag("test.input").assertTextContains("保留")
        compose.runOnIdle { check(ToolCatalog.back()) }
        compose.onNodeWithTag("catalog.search").assertTextContains("日志测试")
        compose.onNodeWithTag("catalog.search").performTextReplacement("")
    }
}
