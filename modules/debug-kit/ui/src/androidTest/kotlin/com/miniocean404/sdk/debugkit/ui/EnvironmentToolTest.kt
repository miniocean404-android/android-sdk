package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentDefinition
import com.miniocean404.sdk.debugkit.environment.EnvironmentPresets
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class EnvironmentToolTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun savingInactiveDefinitionNeedsNoRestartAndCancellingAddressSwitchKeepsLiveConfig() {
        val activity = compose.activity
        val folder = File(activity.cacheDir, "editor-" + UUID.randomUUID())
        val context =
            object : ContextWrapper(activity.applicationContext) {
                override fun getApplicationContext(): Context = this

                override fun getNoBackupFilesDir(): File = folder
            }
        val presets =
            EnvironmentPresets(
                1,
                "prod",
                mapOf(
                    "prod" to EnvironmentDefinition("正式", mapOf("api" to "https://api.example/")),
                ),
            )
        val session =
            DebugSession(
                context,
                presets,
                resolve = { it.resolve(presets, "host") { _, address -> ServiceBinding(address, address) } },
                openResources = { _, _ -> },
                stopRequests = { error("Inactive definitions must not restart") },
            )
        val initial = runBlocking { session.environmentStartup.await() }
        compose.setContent {
            CompositionLocalProvider(LocalDebugActivity provides activity) { EnvironmentTool(session) }
        }

        fun awaitNode(id: String) {
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("env.$id").fetchSemanticsNodes().isNotEmpty() }
        }

        fun click(id: String) {
            awaitNode(id)
            compose.onNodeWithTag("env.$id").performScrollTo().performClick()
        }

        fun enter(
            id: String,
            value: String,
        ) = compose.onNodeWithTag("env.$id").performScrollTo().performTextReplacement(value)

        click("add")
        enter("id", "staging")
        enter("name", "预发")
        enter("address.api", "bad address")
        click("saveForm")
        compose.onNodeWithTag("env.formError").assertTextContains("api", substring = true)
        enter("address.api", "https://staging.example/v2/")
        click("saveForm")
        click("preview")
        click("confirm")
        compose.waitUntil(5_000) {
            session.config.value
                ?.customEnvironments
                ?.containsKey("staging") == true
        }
        assertEquals("prod", session.config.value!!.environmentId)
        click("select.staging")
        click("preview")
        awaitNode("final.api")
        compose.onNodeWithTag("env.final.api").assertTextContains("https://staging.example/v2/", substring = true)
        click("cancelPreview")
        assertEquals("prod", session.config.value!!.environmentId)
        assertEquals(initial.partitionKey, session.environmentStartup.requireReady().partitionKey)
        click("select.prod")
        click("override.api")
        enter("address.api", "https://override.example/")
        click("saveForm")
        click("preview")
        awaitNode("final.api")
        compose.onNodeWithTag("env.final.api").assertTextContains("单服务覆盖", substring = true)
        click("cancelPreview")
        click("resetService.api")
        compose.onNodeWithTag("env.preview").assertIsNotEnabled()
        click("select.staging")
        click("edit")
        enter("name", "联调")
        click("saveForm")
        click("restore")
        click("preview")
        click("confirm")
        compose.waitUntil(5_000) {
            session.config.value
                ?.customEnvironments
                ?.get("staging")
                ?.displayName == "联调"
        }
        click("select.staging")
        click("delete")
        click("preview")
        click("confirm")
        compose.waitUntil(5_000) {
            session.config.value
                ?.customEnvironments
                ?.isEmpty() == true
        }
        assertEquals(initial.partitionKey, session.environmentStartup.requireReady().partitionKey)
    }
}
