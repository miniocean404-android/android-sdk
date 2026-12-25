package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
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
import com.miniocean404.sdk.debugkit.environment.SerialPolicy
import com.miniocean404.sdk.debugkit.environment.SerialSelection
import com.miniocean404.sdk.debugkit.environment.SerialSource
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class EnvironmentToolTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previewMasksHostPresetAndUncommittedIdentity() {
        val activity = compose.activity
        val host = "HOST-2024"
        val preset = "LAB-2025"
        val candidate = "CUSTOM-2026"
        val policy = SerialPolicy({ host }, mapOf("device1" to preset), setOf("api")) { true }
        val initial = EnvironmentPresets(1, host, mapOf(host to EnvironmentDefinition("正式", mapOf("api" to "https://sdk.example/"))))
        val active = initial.defaults().copy(serial = SerialSelection(SerialSource.PRESET, "device1"))
        val session =
            DebugSession(
                activity,
                initial,
                resolve = { it.resolve(initial, "identity") { _, address -> ServiceBinding(address, address) } },
                openResources = { _, _ -> },
                stopRequests = {},
            )
        val target =
            active.copy(
                environmentId = preset,
                customEnvironments =
                    mapOf(
                        preset to
                            EnvironmentDefinition(
                                host + candidate,
                                mapOf(
                                    "api" to "https://sdk.example/%48OST-2024/lab-2025/CUSTOM-2026?sn=raw",
                                ),
                            ),
                    ),
                serial = SerialSelection(SerialSource.CUSTOM, candidate),
            )
        val running = session.preview(active)
        try {
            NetworkRedaction.replaceSerialNumbers(policy.redactions(active.serial))
            compose.setContent {
                EnvironmentPreview(session, active, target, running, {}, {})
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("env.final.api").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("env.summary").assertTextContains("生效环境：[redacted] → [redacted]")
            compose.onNodeWithTag("env.definition.[redacted]").assertTextContains("新增环境：[redacted]•••• · [redacted]")
            compose.onNodeWithTag("env.final.api").assertTextContains("https://sdk.example/****/****/****?••••", substring = true)
            // The resource index stores the effective environment ID even when the preview masks it.
            val kit = DebugKit(activity, initial, serial = policy)
            assertThrows(IllegalArgumentException::class.java) { kit.session.preview(initial.defaults()) }
            val ordinary = EnvironmentPresets(1, "qa-east", mapOf("qa-east" to initial.environments.getValue(host)))
            val inactive = SerialPolicy({ host }, mapOf("unused" to "QA"), setOf("api")) { true }
            val startup = DebugKit(activity, ordinary, serial = inactive).session.preview(ordinary.defaults())
            assertEquals("qa-east", startup.environmentId)
        } finally {
            NetworkRedaction.replaceSerialNumbers(emptyList())
        }
    }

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
        val visible = mutableStateOf(true)
        val parent = SaveableStateRegistry(null) { true }
        var navigations = 0
        compose.setContent {
            if (visible.value) {
                ResizablePanel(onNavigateBack = {
                    navigations++
                    true
                }) {
                    CompositionLocalProvider(LocalSaveableStateRegistry provides parent, LocalDebugActivity provides activity) {
                        EnvironmentTool(session)
                    }
                }
            }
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
        compose.onNodeWithTag("env.id").assertExists()
        compose.onNodeWithTag("debugkit.panel.back").performClick()
        compose.runOnIdle { assertEquals("The environment form should consume panel back", 0, navigations) }
        click("add")
        enter("id", "staging")
        enter("name", "预发")
        compose.runOnIdle {
            check(parent.performSave().isEmpty())
            visible.value = false
        }
        compose.waitForIdle()
        compose.runOnIdle { visible.value = true }
        awaitNode("name")
        compose.onNodeWithTag("env.name").assertTextContains("预发")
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
        click("dismissMessage")
        val recovery = File(folder, "debug-kit/recovery")
        check(recovery.isDirectory && recovery.renameTo(File(folder, "saved-recovery")))
        check(recovery.createNewFile())
        click("confirm")
        compose.waitUntil(5_000) { session.message.value != null }
        val message = requireNotNull(session.message.value)
        assertEquals(
            emptySet<String>(),
            session.config.value!!
                .customEnvironments.keys,
        )
        assertEquals(initial.partitionKey, session.environmentStartup.requireReady().partitionKey)
        assertTrue(message, message.contains("配置已生效") && message.contains("备份失败"))
    }
}
