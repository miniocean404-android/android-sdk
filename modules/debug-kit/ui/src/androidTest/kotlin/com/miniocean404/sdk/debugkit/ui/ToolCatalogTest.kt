package com.miniocean404.sdk.debugkit.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ToolCatalogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun startInGridLayout() {
        DebugUiPreferences.initialize(compose.activity.applicationContext)
        runBlocking { check(DebugUiPreferences.write("catalog.grid", "true")) }
    }

    @Test
    fun reopeningDetailRestoresItsInputAndBackRestoresTheSearch() {
        val open = mutableStateOf(true)
        compose.runOnIdle {
            ToolCatalog.register("test.log", "日志测试", "诊断", "输入内容", R.drawable.debug_tool_logcat) {
                val input = rememberSaveable { mutableStateOf("") }
                androidx.compose.material3.TextField(input.value, { input.value = it }, Modifier.testTag("test.input"))
            }
        }
        compose.setContent { if (open.value) DebugKitPanel.container { ToolCatalog.Home() } }
        compose.onNodeWithTag("catalog.grid").assertIsDisplayed()
        compose.onNodeWithTag("catalog.search").performClick()
        compose.onNodeWithTag("catalog.list").assertIsDisplayed()
        compose.onNodeWithTag("catalog.search").performTextReplacement("日志测试")
        compose.onNodeWithTag("catalog.tool.test.log").performClick()
        compose.onNodeWithTag("test.input").performTextReplacement("保留")
        compose.runOnIdle { open.value = false }
        compose.waitForIdle()
        compose.runOnIdle { open.value = true }
        compose.onNodeWithTag("test.input").assertTextContains("保留")
        compose.onNodeWithTag("debugkit.panel.back").performClick()
        compose.onNodeWithTag("catalog.search").assertTextContains("日志测试")
        compose.onNodeWithTag("catalog.cancel").performClick()
        compose.onNodeWithTag("catalog.grid").assertIsDisplayed()
    }

    @Test
    fun layoutMenuSwitchesToListAndBackToGrid() {
        compose.setContent { DebugKitPanel.container { ToolCatalog.Home() } }
        compose.onNodeWithTag("catalog.grid").assertIsDisplayed()
        compose.onNodeWithTag("catalog.layout").performClick()
        compose.onNodeWithTag("catalog.layout.list").performClick()
        compose.onNodeWithTag("catalog.list").assertIsDisplayed()
        compose.onNodeWithTag("catalog.layout").performClick()
        compose.onNodeWithTag("catalog.layout.grid").performClick()
        compose.onNodeWithTag("catalog.grid").assertIsDisplayed()
    }
}
