package com.miniocean404.sdk.debugkit.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentDefinition
import com.miniocean404.sdk.debugkit.environment.EnvironmentPresets
import com.miniocean404.sdk.debugkit.environment.ProtocolChoice
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProtocolSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun globalSwitchPreservesIndependentChoicesAndFollowClearsOnlyItsLevel() {
        val presets = EnvironmentPresets(1, "lab", mapOf("lab" to EnvironmentDefinition("测试", mapOf("api" to "https://api.example"))))
        val session = DebugSession(compose.activity, presets, { error("Editing a draft must not resolve it") }, { _, _ -> }, {})
        var edited = presets.defaults()
        compose.setContent {
            var draft by remember { mutableStateOf(edited) }
            Column {
                ProtocolSettings(session, draft) {
                    edited = it
                    draft = it
                }
            }
        }

        fun select(
            tag: String,
            choice: ProtocolChoice,
        ) {
            compose.onNodeWithTag(tag).performClick()
            compose.onNodeWithTag(tag + "." + choice.name).performClick()
        }

        select("protocol.service.api", ProtocolChoice.HTTPS)
        select("protocol.global", ProtocolChoice.HTTP)
        compose.onNodeWithTag("protocol.retained").assertTextContains("api", substring = true)
        compose.runOnIdle { assertEquals(mapOf("api" to ProtocolChoice.HTTPS), edited.serviceProtocols) }
        select("protocol.service.api", ProtocolChoice.FOLLOW)
        compose.onNodeWithTag("protocol.retained").assertDoesNotExist()
        compose.runOnIdle { assertEquals(presets.defaults().copy(protocol = ProtocolChoice.HTTP), edited) }
        select("protocol.global", ProtocolChoice.FOLLOW)
        compose.runOnIdle { assertEquals(presets.defaults(), edited) }
    }
}
