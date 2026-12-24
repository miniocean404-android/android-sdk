package com.miniocean404.sdk.debugkit.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import com.miniocean404.sdk.debugkit.core.mock.MockRules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class MockToolTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun phoneEditsSurviveReopeningAndCanBeDisabledAndDeleted() {
        val env = "mock-ui-${UUID.randomUUID()}"
        val preferences = DebugPreferenceStore(compose.activity)
        val rules = MockRules(preferences)

        fun restored() =
            MockRules(preferences)
                .also { runBlocking { it.load() } }
                .rules.value
                .filter { it.environmentId == env }
        runBlocking { rules.load() }
        try {
            compose.setContent { MockTool(rules, env) }
            compose.onNodeWithTag("mock.add").performClick()
            compose.onNodeWithTag("mock.name").performScrollTo().performTextReplacement("phone")
            compose.onNodeWithTag("mock.host").performScrollTo().performTextReplacement("example.test")
            compose.onNodeWithTag("mock.body").performScrollTo().performTextReplacement("first")
            compose.onNodeWithTag("mock.save").performScrollTo().performClick()
            compose.waitUntil { rules.count(env) == 1 }
            val id = restored().single().id
            assertTrue(rules.bytes(env) > 0L)
            compose.onNodeWithTag("mock.edit.$id").performClick()
            compose.onNodeWithTag("mock.body").performScrollTo().performTextReplacement("edited")
            compose.onNodeWithTag("mock.save").performScrollTo().performClick()
            compose.waitUntil {
                rules.rules.value
                    .single { it.id == id }
                    .body == "edited"
            }
            compose.onNodeWithTag("mock.toggle.$id").performClick()
            compose.waitUntil {
                !rules.rules.value
                    .single { it.id == id }
                    .enabled
            }
            val persisted = restored().single()
            assertEquals("edited", persisted.body)
            assertFalse(persisted.enabled)
            compose.onNodeWithTag("mock.delete.$id").performClick()
            compose.onNodeWithTag("mock.delete.confirm").performClick()
            compose.waitUntil { rules.count(env) == 0 }
            assertEquals(0L, rules.bytes(env))
            assertEquals(emptyList<Any>(), restored())
        } finally {
            runBlocking { rules.clear(env) }
        }
    }
}
