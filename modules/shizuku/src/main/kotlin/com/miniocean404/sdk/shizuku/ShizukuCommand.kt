package com.miniocean404.sdk.shizuku

import androidx.compose.runtime.Immutable

/**
 * 受控命令的稳定 ID。外部只能从这里选择，不能传入任意命令字符串。
 */
public enum class ShizukuCommandId {
    DeviceInfo,
    InstalledApps,
    NetworkStatus,
    StorageStatus,
}

/**
 * 命令失败分类。每一种都对应一个可恢复动作。
 */
public enum class ShizukuFailure {
    NotInstalled,
    ServiceNotRunning,
    PermissionDenied,
    Timeout,
    ServiceInterrupted,
    ExecutionFailed,
}

/**
 * 命令执行结果中的一行键值。
 */
@Immutable
public data class ShizukuCommandRow(
    val label: String,
    val value: String,
)

/**
 * 预注册命令的成功产物。
 */
@Immutable
public data class ShizukuCommandOutput(
    val commandId: ShizukuCommandId,
    val title: String,
    val summary: String,
    val rows: List<ShizukuCommandRow>,
)

/**
 * 命令执行结果。失败时只携带可展示的恢复信息，不伪造数据。
 */
public sealed interface ShizukuCommandResult {
    @Immutable
    public data class Success(
        val output: ShizukuCommandOutput,
    ) : ShizukuCommandResult

    @Immutable
    public data class Failure(
        val commandId: ShizukuCommandId,
        val failure: ShizukuFailure,
        val message: String,
    ) : ShizukuCommandResult
}

/**
 * 白名单命令的展示元数据。
 */
@Immutable
public data class ShizukuCommandDescriptor(
    val id: ShizukuCommandId,
    val title: String,
    val description: String,
)

private val CommandTable =
    mapOf(
        ShizukuCommandId.DeviceInfo to
            ShizukuCommandDescriptor(
                id = ShizukuCommandId.DeviceInfo,
                title = "设备信息",
                description = "查看设备型号、系统版本和 CPU 架构。",
            ),
        ShizukuCommandId.InstalledApps to
            ShizukuCommandDescriptor(
                id = ShizukuCommandId.InstalledApps,
                title = "已安装应用",
                description = "列出应用名称与脱敏后的包名标识。",
            ),
        ShizukuCommandId.NetworkStatus to
            ShizukuCommandDescriptor(
                id = ShizukuCommandId.NetworkStatus,
                title = "网络状态",
                description = "查看当前网络类型、连接能力与计费状态。",
            ),
        ShizukuCommandId.StorageStatus to
            ShizukuCommandDescriptor(
                id = ShizukuCommandId.StorageStatus,
                title = "存储状态",
                description = "查看内部存储的总量与可用空间。",
            ),
    )

/**
 * 四个预注册命令的唯一目录。顺序与页面展示顺序一致。
 */
public val ShizukuCommandCatalog: List<ShizukuCommandDescriptor> =
    ShizukuCommandId.entries.map { CommandTable.getValue(it) }

/**
 * 按 ID 取命令元数据。
 *
 * @param commandId 预注册命令 ID
 * @returns 对应的展示元数据
 */
public fun descriptorFor(commandId: ShizukuCommandId): ShizukuCommandDescriptor = CommandTable.getValue(commandId)

/**
 * 把包名转换为不可逆的展示标识，避免完整包名出现在界面、日志或持久化内容中。
 *
 * @param packageName 应用完整包名
 * @returns 保留短前缀与四位稳定签名的脱敏标识
 */
public fun maskPackageName(packageName: String): String {
    if (packageName.isEmpty()) return "***"
    val prefix = packageName.take(3)
    val signature =
        packageName
            .hashCode()
            .toUInt()
            .toString(16)
            .padStart(8, '0')
            .takeLast(4)
    return "$prefix***$signature"
}
