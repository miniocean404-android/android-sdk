package com.miniocean404.sdk.debugkit.ui

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.DebugSession
import com.miniocean404.sdk.debugkit.environment.EnvironmentMode
import com.miniocean404.sdk.debugkit.environment.ProtocolChoice
import com.miniocean404.sdk.debugkit.environment.SerialSelection
import com.miniocean404.sdk.debugkit.environment.SerialSource
import com.miniocean404.sdk.debugkit.okhttp.NetworkRedaction
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EnvironmentPreview(
    session: DebugSession,
    active: DebugEnvironmentConfig,
    candidate: DebugEnvironmentConfig,
    running: EnvironmentSnapshot,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
) {
    var next by remember(candidate) { mutableStateOf<EnvironmentSnapshot?>(null) }
    var problem by remember(candidate) { mutableStateOf<String?>(null) }
    val secrets = listOfNotNull(active.customSerial, candidate.customSerial)
    LaunchedEffect(candidate) {
        try {
            next = withContext(Dispatchers.IO) { session.preview(candidate) }
        } catch (e: IllegalArgumentException) {
            problem = safeReason(e, secrets)
        } catch (e: IllegalStateException) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            problem = safeReason(e, secrets)
        }
    }
    Text("确认环境配置", style = MaterialTheme.typography.titleLarge)
    val target = next
    if (target != null) {
        Text(
            redactedEnvironmentText("生效环境：" + running.environmentId + " → " + target.environmentId, secrets),
            Modifier.testTag("env.summary"),
        )
        val definitions = active.customEnvironments.keys + candidate.customEnvironments.keys
        definitions.forEach { id ->
            val before = active.customEnvironments[id]
            val after = candidate.customEnvironments[id]
            if (before != after) {
                Text(
                    redactedEnvironmentText(
                        when {
                            after == null -> "删除环境定义：" + id + "（保留历史数据）"
                            before == null -> "新增环境：" + after.displayName + " · " + id
                            else -> "编辑环境：" + after.displayName + " · " + id
                        },
                        secrets,
                    ),
                    Modifier.testTag("env.definition." + redactedEnvironmentText(id, secrets)),
                )
            }
        }
        target.services.forEach { (id, binding) ->
            val old = running.service(id)
            Text(redactedEnvironmentText(id, secrets), style = MaterialTheme.typography.titleMedium)
            Text("当前 · " + active.addressSource(id) + "：" + old.target.displayAddress(secrets))
            Text(
                "目标 · " + candidate.addressSource(id) + "：" + binding.target.displayAddress(secrets),
                Modifier.testTag("env.final." + redactedEnvironmentText(id, secrets)),
            )
            Text("请求来源：" + binding.source.displayAddress(secrets))
            if (old.target.url.encodedQuery != binding.target.url.encodedQuery) Text("查询参数已变化（值已隐藏）")
        }
        Text(
            "设备 SN：" + active.serial.label(secrets) + " → " + candidate.serial.label(secrets) +
                if (active.serial != candidate.serial) "（已更改）" else "",
        )
        val oldMock = active.mockEnabled[running.environmentId] == true
        val newMock = candidate.mockEnabled[target.environmentId] == true
        Text("Mock：" + onOff(oldMock) + " → " + onOff(newMock))
        if (candidate.mode == EnvironmentMode.PRODUCTION || target.environmentId == session.presets.defaultEnvironmentId) {
            Text("将访问宿主正式服务")
        }
        if (target.services.values.any { !it.target.url.isHttps }) Text("HTTP 明文传输，网络中的其他设备可能读取请求内容。")
        val restart = running.partitionKey != target.partitionKey
        Text(if (restart) "将停止旧环境的请求和写入，然后重启应用。请先保存页面上未提交的内容。" else "有效环境和设备身份相同，无需重启。")
        if (candidate == active) {
            Text("当前配置已生效，无需切换")
        } else {
            Button(onConfirm, Modifier.testTag("env.confirm")) { Text(if (restart) "确认并重启" else "确认保存") }
        }
    } else {
        Text(problem ?: "正在校验配置", Modifier.testTag("env.validation"))
    }
    TextButton(onBack, Modifier.testTag("env.cancelPreview")) { Text("取消并返回编辑") }
}

private fun DebugEnvironmentConfig.addressSource(id: String): String {
    val address =
        when {
            !enabled -> "宿主默认"
            id in serviceOverrides -> "单服务覆盖"
            environmentId in customEnvironments -> "自定义环境"
            else -> "宿主预设"
        }
    if (!enabled) return address
    val choice = serviceProtocols[id]?.takeUnless { it == ProtocolChoice.FOLLOW }
    return when {
        choice != null -> address + " / 服务 " + choice.name
        protocol != ProtocolChoice.FOLLOW -> address + " / 统一 " + protocol.name
        else -> address
    }
}

// Preset values are identifiers such as "A". The actual host and preset serials are redacted by NetworkRedaction.
internal val DebugEnvironmentConfig.customSerial: String?
    get() = serial.value?.takeIf { serial.source == SerialSource.CUSTOM }

private fun SerialSelection.label(secrets: List<String>): String =
    when (source) {
        SerialSource.HOST -> {
            "跟随宿主"
        }

        SerialSource.PRESET -> {
            "测试项 " + redactedEnvironmentText(value.orEmpty(), secrets)
        }

        SerialSource.CUSTOM -> {
            val tail =
                value
                    .orEmpty()
                    .takeIf { it.length >= 6 }
                    ?.takeLast(2)
                    .orEmpty()
            "自定义 ••••" + redactedEnvironmentText(tail, secrets)
        }
    }

private fun onOff(enabled: Boolean): String = if (enabled) "开启" else "关闭"

private fun ServiceAddress.displayAddress(secrets: List<String>): String {
    val builder = url.newBuilder().encodedQuery(null)
    url.pathSegments.forEachIndexed { index, segment ->
        if (redactedEnvironmentText(segment, secrets) != segment) builder.setPathSegment(index, "****")
    }
    val safeUrl = builder.build()
    val host = if (':' in safeUrl.host) "[" + safeUrl.host + "]" else safeUrl.host
    val query = if (url.encodedQuery != null) "?••••" else ""
    val display = safeUrl.scheme + "://" + host + (explicitPort?.let { ":" + it }.orEmpty()) + safeUrl.encodedPath + query
    return redactedEnvironmentText(display, secrets)
}

private fun safeReason(
    error: RuntimeException,
    secrets: List<String>,
): String {
    val reason = error.message.orEmpty().replace(Regex("(?i)https?://\\S+"), "服务地址")
    return "配置校验失败：" + redactedEnvironmentText(reason.ifBlank { "请检查地址及宿主访问策略" }, secrets)
}

internal fun redactedEnvironmentText(
    value: String,
    secrets: List<String>,
): String =
    secrets.sortedByDescending(String::length).fold(NetworkRedaction.text(value)) { text, secret ->
        text.replace(secret, "••••", ignoreCase = true)
    }
