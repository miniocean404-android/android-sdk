package com.miniocean404.sdk.debugkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
        val secrets = listOfNotNull(active.customSerial, draft.customSerial)

        fun safe(value: String) = redactedEnvironmentText(value, secrets)
        var page by rememberSaveable { mutableStateOf("list") }
        var item by rememberSaveable { mutableStateOf("") }

        fun back() {
            page = "list"
        }
        ToolBackHandler(page != "list", ::back)
        val definitions = session.presets.environments + draft.customEnvironments
        val selected = definitions.getValue(draft.environmentId)
        val activity = LocalDebugActivity.current
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val inset = if (classifyWindowSize(maxWidth, maxHeight).widthClass == WindowWidthClass.Compact) 16.dp else 24.dp
            val listScroll = rememberScrollState()
            key(page, item) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .verticalScroll(if (page == "list") listScroll else rememberScrollState())
                        .padding(inset),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    message?.let {
                        Text(safe(it), Modifier.testTag("env.message"))
                        TextButton(session::dismissMessage, Modifier.testTag("env.dismissMessage")) { Text("关闭提示") }
                    }
                    when (page) {
                        "preview" -> {
                            DebugSection {
                                EnvironmentPreview(session, active, draft, snapshot, onBack = ::back) {
                                    session.apply(activity, active, draft)
                                    back()
                                }
                            }
                        }

                        "add", "edit", "override" -> {
                            DebugSection {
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
                        }

                        else -> {
                            mode(draft) {
                                draft = it
                                page = "preview"
                            }
                            val environmentTitle =
                                if (draft.environmentId == snapshot.environmentId) "生效环境" else "生效环境 · " + safe(snapshot.environmentId)
                            DebugSection(environmentTitle) {
                                DebugSwitchRow(
                                    "启用环境配置",
                                    draft.enabled,
                                    { draft = draft.copy(enabled = it) },
                                    "env.enabled",
                                )
                                if (!draft.enabled) DebugHint("当前使用宿主默认环境")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    definitions.forEach { (id, definition) ->
                                        FilterChip(
                                            draft.environmentId == id,
                                            { if (draft.environmentId != id) draft = draft.selectEnvironment(id) },
                                            { Text(safe(definition.displayName + " · " + id)) },
                                            modifier = Modifier.testTag("env.select." + safe(id)),
                                        )
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton({ page = "add" }, Modifier.testTag("env.add")) { Text("新增环境") }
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
                                    }, Modifier.testTag("env.restore")) { Text("恢复默认环境和地址") }
                                }
                            }

                            DebugSection("服务地址与协议") {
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
                            }
                            serial(draft) { draft = it }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button({ page = "preview" }, Modifier.testTag("env.preview"), enabled = draft != active) { Text("预览更改") }
                                if (draft != active) {
                                    TextButton({ draft = active }, Modifier.testTag("env.discard")) { Text("放弃草稿") }
                                }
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
