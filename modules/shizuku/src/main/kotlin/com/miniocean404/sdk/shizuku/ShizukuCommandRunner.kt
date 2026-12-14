package com.miniocean404.sdk.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 四个固定命令的数据端口。实现只能按命令 ID 返回对应数据，不能接收任意字符串。
 */
public interface ShizukuCommandSource {
    /**
     * 执行一条预注册命令。
     *
     * @param commandId 白名单命令 ID
     * @returns 该命令的结构化产物
     */
    public suspend fun execute(commandId: ShizukuCommandId): ShizukuCommandOutput
}

/**
 * 通过 Shizuku 远程进程执行四个固定命令。调用方只能提供命令 ID，不能传入任意字符串。
 */
@Singleton
public class ShizukuShellCommandSource
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : ShizukuCommandSource {
        override suspend fun execute(commandId: ShizukuCommandId): ShizukuCommandOutput =
            withContext(Dispatchers.IO) {
                if (!isRegisteredCommand(commandId)) {
                    throw IllegalArgumentException("未注册的 Shizuku 命令：$commandId")
                }
                val output = runFixedCommand(commandLineFor(commandId))
                when (commandId) {
                    ShizukuCommandId.DeviceInfo -> {
                        parseDeviceInfoOutput(output)
                    }

                    ShizukuCommandId.InstalledApps -> {
                        buildAnonymizedAppsOutput(
                            packageNames = parsePackageNames(output),
                        )
                    }

                    ShizukuCommandId.NetworkStatus -> {
                        parseNetworkStatusOutput(output)
                    }

                    ShizukuCommandId.StorageStatus -> {
                        parseStorageStatusOutput(output)
                    }
                }
            }

        /**
         * 通过 Shizuku 服务创建远程进程并读取标准输出。超时会销毁进程。
         *
         * @param command 固定 argv
         * @returns 标准输出
         */
        private fun runFixedCommand(command: Array<String>): String {
            val binder = Shizuku.getBinder()
            if (binder == null || !binder.pingBinder()) {
                throw IllegalStateException("Shizuku 服务未运行，请先启动服务。")
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                throw SecurityException("Shizuku 授权已被拒绝，请重新申请授权。")
            }
            val service = IShizukuService.Stub.asInterface(binder)
            val remote = service.newProcess(command, null, null)
            val process = ShizukuRemoteProcessHandle(remote)
            try {
                if (!remote.waitForTimeout(COMMAND_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS.name)) {
                    throw TimeoutException("命令超过 ${COMMAND_TIMEOUT_MILLIS / 1000} 秒未返回")
                }
                return process.inputStream.bufferedReader().use { reader -> reader.readText() }
            } finally {
                process.close()
            }
        }

        /**
         * 返回固定命令的 argv。命令正文来自白名单映射，不拼接用户输入。
         *
         * @param commandId 已注册的命令 ID
         * @returns 可直接交给 Shizuku 服务端执行器的参数数组
         */
        private fun commandLineFor(commandId: ShizukuCommandId): Array<String> =
            when (commandId) {
                ShizukuCommandId.DeviceInfo -> arrayOf("getprop")
                ShizukuCommandId.InstalledApps -> arrayOf("pm", "list", "packages", "-3")
                ShizukuCommandId.NetworkStatus -> arrayOf("dumpsys", "connectivity")
                ShizukuCommandId.StorageStatus -> arrayOf("df", "-k", "/data")
            }
    }

/**
 * 安全关闭 Shizuku 远程进程的文件描述符和进程。
 */
private class ShizukuRemoteProcessHandle(
    private val remote: IRemoteProcess,
) : AutoCloseable {
    private val descriptor: ParcelFileDescriptor = remote.inputStream
    val inputStream = ParcelFileDescriptor.AutoCloseInputStream(descriptor)

    override fun close() {
        runCatching { inputStream.close() }
        runCatching { remote.destroy() }
    }
}

private const val COMMAND_TIMEOUT_MILLIS = 20_000L

/**
 * 只根据包名构造列表。应用名称使用包名脱敏后的稳定标识，避免把完整包名带入界面。
 *
 * @param packageNames 完整包名列表，函数返回前全部脱敏
 * @returns 已安装应用产物
 */
public fun buildAnonymizedAppsOutput(packageNames: List<String>): ShizukuCommandOutput {
    val masked = packageNames.distinct().sorted().map(::maskPackageName)
    return ShizukuCommandOutput(
        commandId = ShizukuCommandId.InstalledApps,
        title = "已安装应用",
        summary = "共 ${masked.size} 个第三方应用，包名已脱敏",
        rows = masked.map { ShizukuCommandRow(maskedLabel(it), it) },
    )
}

/**
 * 从脱敏标识生成可读行标题。
 *
 * @param masked 脱敏包名
 * @returns 行标题
 */
private fun maskedLabel(masked: String): String = "应用 $masked"

/**
 * 从 `getprop` 输出解析设备信息。
 *
 * @param raw `getprop` 原始输出
 * @returns 设备信息产物
 */
public fun parseDeviceInfoOutput(raw: String): ShizukuCommandOutput {
    val properties =
        raw
            .lineSequence()
            .mapNotNull { line ->
                val match = Regex("""^\[(.+?)]\s*:\s*\[(.*)]$""").matchEntire(line.trim())
                match?.let { it.groupValues[1] to it.groupValues[2] }
            }.toMap()

    fun property(key: String): String = properties[key]?.takeIf(String::isNotBlank) ?: "未提供"
    return ShizukuCommandOutput(
        commandId = ShizukuCommandId.DeviceInfo,
        title = "设备信息",
        summary = "${property("ro.product.brand")} ${property("ro.product.model")}".trim(),
        rows =
            listOf(
                ShizukuCommandRow("型号", property("ro.product.model")),
                ShizukuCommandRow("品牌", property("ro.product.brand")),
                ShizukuCommandRow("Android 版本", property("ro.build.version.release")),
                ShizukuCommandRow("SDK", property("ro.build.version.sdk")),
                ShizukuCommandRow("CPU 架构", property("ro.product.cpu.abi")),
                ShizukuCommandRow("构建标识", property("ro.build.id")),
            ),
    )
}

/**
 * 从 `pm list packages -3` 输出提取完整包名，仅供内部立刻脱敏使用。
 *
 * @param raw `pm` 原始输出
 * @returns 包名列表
 */
public fun parsePackageNames(raw: String): List<String> =
    raw
        .lineSequence()
        .map(String::trim)
        .filter { it.startsWith("package:") }
        .map { it.removePrefix("package:") }
        .filter(String::isNotBlank)
        .distinct()
        .sorted()
        .toList()

/**
 * 从 `dumpsys connectivity` 输出构造网络状态。
 *
 * @param raw `dumpsys connectivity` 原始输出
 * @returns 网络状态产物
 */
public fun parseNetworkStatusOutput(raw: String): ShizukuCommandOutput {
    val lines = raw.lineSequence().map(String::trim).toList()
    val active =
        lines
            .firstOrNull { it.startsWith("Active default network:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf(String::isNotBlank)
    val connected = active != null && !active.contains("none", ignoreCase = true)
    val transport =
        listOf("WIFI", "CELLULAR", "ETHERNET", "VPN")
            .firstOrNull { raw.contains("TRANSPORT_$it") }
            ?.lowercase()
            ?.replaceFirstChar(Char::uppercase)
    return ShizukuCommandOutput(
        commandId = ShizukuCommandId.NetworkStatus,
        title = "网络状态",
        summary = if (connected) (transport ?: "已连接") else "未连接",
        rows =
            listOf(
                ShizukuCommandRow("连接", if (connected) "已连接" else "未连接"),
                ShizukuCommandRow("默认网络", active ?: "无"),
                ShizukuCommandRow("传输类型", transport ?: "未提供"),
                ShizukuCommandRow("原始行数", lines.size.toString()),
            ),
    )
}

/**
 * 从 `df -k /data` 输出构造存储状态。
 *
 * @param raw `df` 原始输出
 * @returns 存储状态产物
 */
public fun parseStorageStatusOutput(raw: String): ShizukuCommandOutput {
    val dataLine =
        raw
            .lineSequence()
            .map(String::trim)
            .lastOrNull { it.endsWith("/data") }
    val cells = dataLine?.split(Regex("\\s+"))?.filter(String::isNotBlank).orEmpty()
    val totalKb = cells.getOrNull(1)?.toLongOrNull()
    val usedKb = cells.getOrNull(2)?.toLongOrNull()
    val availableKb = cells.getOrNull(3)?.toLongOrNull()
    if (totalKb == null || usedKb == null || availableKb == null) {
        return ShizukuCommandOutput(
            commandId = ShizukuCommandId.StorageStatus,
            title = "存储状态",
            summary = "未读取到内部存储容量",
            rows = listOf(ShizukuCommandRow("说明", "命令未返回预期格式")),
        )
    }
    val ratio = if (totalKb > 0) usedKb.toDouble() / totalKb else 0.0
    return ShizukuCommandOutput(
        commandId = ShizukuCommandId.StorageStatus,
        title = "存储状态",
        summary = "已用 ${formatKb(usedKb)} / ${formatKb(totalKb)}",
        rows =
            listOf(
                ShizukuCommandRow("总容量", formatKb(totalKb)),
                ShizukuCommandRow("已用", formatKb(usedKb)),
                ShizukuCommandRow("可用", formatKb(availableKb)),
                ShizukuCommandRow("使用率", "${(ratio * 100).toInt()}%"),
            ),
    )
}

/**
 * 把 KB 数格式化为可读单位。
 *
 * @param kb 千字节数
 * @returns 带单位的文本
 */
public fun formatKb(kb: Long): String {
    if (kb < 1024) return "$kb KB"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = kb.toDouble() / 1024
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index += 1
    }
    return String.format(Locale.ROOT, "%.1f %s", value, units[index])
}

/**
 * 校验命令 ID 是否属于白名单。接口本身只接受枚举，这里再兜底拒绝未知实现。
 *
 * @param commandId 调用方传入的命令 ID
 * @returns 是否为受支持的预注册命令
 */
public fun isRegisteredCommand(commandId: ShizukuCommandId): Boolean = ShizukuCommandId.entries.any { it == commandId }
