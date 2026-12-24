package com.miniocean404.sdk.debugkit.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.WindowWidthClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.ProtocolChoice
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import java.util.WeakHashMap

internal typealias EnvironmentSetting = @Composable (DebugEnvironmentConfig, (DebugEnvironmentConfig) -> Unit) -> Unit

private class EditorMemory(
    val active: DebugEnvironmentConfig,
) {
    val draft = mutableStateOf(active)
    var fields: Map<String, List<Any?>>? = null
}

private val editors = WeakHashMap<DebugSession, EditorMemory>()

@Composable
internal fun EnvironmentTool(
    session: DebugSession,
    mode: EnvironmentSetting = { _, _ -> },
    serial: EnvironmentSetting = { _, _ -> },
    protocol: EnvironmentSetting = { _, _ -> },
) {
    val config by session.config.collectAsState()
    val message by session.message.collectAsState()
    var running by remember(session) { mutableStateOf<EnvironmentSnapshot?>(null) }
    LaunchedEffect(session, config != null) {
        if (config != null) running = session.environmentStartup.await()
    }
    val active = config
    val snapshot = running
    if (active == null || snapshot == null) {
        Text("正在读取生效环境")
        return
    }

    EnvironmentEditorState(session, active) { editor ->
        var draft by editor.draft
        val secrets = listOfNotNull(active.serial.value, draft.serial.value)

        fun safe(value: String) = redactedEnvironmentText(value, secrets)
        var page by rememberSaveable { mutableStateOf("list") }
        var item by rememberSaveable { mutableStateOf("") }

        fun back() {
            page = "list"
        }
        if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler(page != "list", ::back)
        val definitions = session.presets.environments + draft.customEnvironments
        val selected = definitions.getValue(draft.environmentId)
        val activity = LocalDebugActivity.current
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val inset = if (classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact) 12.dp else 24.dp
            key(page, item) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .verticalScroll(rememberScrollState())
                        .padding(inset),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    message?.let {
                        Text(safe(it), Modifier.testTag("env.message"))
                        TextButton(session::dismissMessage, Modifier.testTag("env.dismissMessage")) { Text("关闭提示") }
                    }
                    when (page) {
                        "preview" -> {
                            EnvironmentPreview(session, active, draft, snapshot, onBack = ::back) {
                                session.apply(activity, active, draft)
                                back()
                            }
                        }

                        "add", "edit", "override" -> {
                            EnvironmentForm(
                                kind = page,
                                item = item,
                                config = draft,
                                definition = selected,
                                redact = ::safe,
                                presets = session.presets,
                                onBack = ::back,
                                onSave = {
                                    draft = it
                                    back()
                                },
                            )
                        }

                        else -> {
                            mode(draft) {
                                draft = it
                                page = "preview"
                            }
                            Text("生效环境 · " + safe(snapshot.environmentId), style = MaterialTheme.typography.titleMedium)
                            FilterChip(
                                draft.enabled,
                                { draft = draft.copy(enabled = !draft.enabled) },
                                { Text(if (draft.enabled) "已启用环境配置" else "使用宿主默认环境") },
                                modifier = Modifier.testTag("env.enabled"),
                            )
                            definitions.forEach { (id, definition) ->
                                FilterChip(
                                    draft.environmentId == id,
                                    {
                                        if (draft.environmentId != id) draft = draft.selectEnvironment(id)
                                    },
                                    { Text(safe(definition.displayName + " · " + id)) },
                                    modifier =
                                        Modifier.testTag("env.select." + safe(id)),
                                )
                            }
                            TextButton({ page = "add" }, Modifier.testTag("env.add")) { Text("新增自定义环境") }
                            if (draft.environmentId in draft.customEnvironments) {
                                TextButton({ page = "edit" }, Modifier.testTag("env.edit")) { Text("编辑当前选项") }
                                val id = draft.environmentId
                                TextButton({
                                    draft =
                                        draft
                                            .selectEnvironment(session.presets.defaultEnvironmentId)
                                            .copy(customEnvironments = draft.customEnvironments - id)
                                }, Modifier.testTag("env.delete"), enabled = id != snapshot.environmentId) {
                                    Text("删除此环境")
                                }
                            }
                            TextButton({
                                draft =
                                    draft.selectEnvironment(session.presets.defaultEnvironmentId).copy(
                                        enabled = true,
                                        protocol = ProtocolChoice.FOLLOW,
                                        serviceProtocols = emptyMap(),
                                    )
                            }, Modifier.testTag("env.restore")) { Text("恢复宿主默认环境与地址") }

                            Text("单服务地址", style = MaterialTheme.typography.titleMedium)
                            selected.services.forEach { (id, _) ->
                                TextButton({
                                    item = id
                                    page = "override"
                                }, Modifier.testTag("env.override." + safe(id))) {
                                    Text("编辑 " + safe(id) + " 地址")
                                }
                                if (id in draft.serviceOverrides) {
                                    TextButton(
                                        { draft = draft.copy(serviceOverrides = draft.serviceOverrides - id) },
                                        Modifier.testTag("env.resetService." + safe(id)),
                                    ) { Text(safe(id) + " 恢复环境地址") }
                                }
                            }
                            protocol(draft) { draft = it }
                            serial(draft) { draft = it }

                            Button({ page = "preview" }, Modifier.testTag("env.preview"), enabled = draft != active) { Text("预览更改") }
                            if (draft == active) {
                                Text("当前配置已生效，无需切换")
                            } else {
                                TextButton({ draft = active }, Modifier.testTag("env.discard")) { Text("放弃草稿") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvironmentEditorState(
    session: DebugSession,
    active: DebugEnvironmentConfig,
    content: @Composable (EditorMemory) -> Unit,
) {
    key(session, active) {
        val editor =
            remember {
                editors[session]?.takeIf { it.active == active } ?: EditorMemory(active).also { editors[session] = it }
            }
        // Form inputs and slot state may contain serials. Keep the registry detached from Activity saved state.
        val registry = remember { SaveableStateRegistry(editor.fields) { true } }
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { content(editor) }
        DisposableEffect(registry) { onDispose { editor.fields = registry.performSave() } }
    }
}

private fun DebugEnvironmentConfig.selectEnvironment(id: String): DebugEnvironmentConfig =
    copy(environmentId = id, serviceOverrides = emptyMap())
