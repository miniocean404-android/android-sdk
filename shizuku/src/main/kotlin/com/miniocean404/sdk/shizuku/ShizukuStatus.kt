package com.miniocean404.sdk.shizuku

import androidx.compose.runtime.Immutable

/**
 * Shizuku 授权状态。
 */
public enum class ShizukuPermissionState {
    Unknown,
    Denied,
    Granted,
}

/**
 * 状态页需要的三项事实：是否安装、服务是否运行、本应用是否已授权。
 */
@Immutable
public data class ShizukuStatus(
    val installed: Boolean,
    val running: Boolean,
    val permission: ShizukuPermissionState,
    val shouldShowRationale: Boolean,
    val emulator: Boolean,
    val serviceVersion: Int?,
    val checkedAtMillis: Long,
    val error: String?,
) {
    val canExecuteCommands: Boolean
        get() = installed && running && permission == ShizukuPermissionState.Granted
}

/**
 * 授权申请结果。
 */
public sealed interface ShizukuPermissionResult {
    public data object Granted : ShizukuPermissionResult

    public data object Denied : ShizukuPermissionResult

    public data object Timeout : ShizukuPermissionResult

    @Immutable
    public data class Failed(
        val message: String,
    ) : ShizukuPermissionResult
}

/**
 * 根据原始探测值派生状态，不读取系统、不做 IO。
 *
 * @param managerInstalled 是否检测到 Shizuku 管理端
 * @param binderAlive Shizuku 服务 binder 是否存活
 * @param permission 当前授权状态
 * @param rationale 是否应展示授权说明
 * @param emulator 是否运行在模拟器
 * @param serviceVersion 服务版本，未知时传 `null`
 * @param checkedAtMillis 本次检查时间
 * @param error 探测中的异常说明，成功时为 `null`
 * @returns 可直接驱动状态页的不可变状态
 */
public fun deriveShizukuStatus(
    managerInstalled: Boolean,
    binderAlive: Boolean,
    permission: ShizukuPermissionState,
    rationale: Boolean,
    emulator: Boolean,
    serviceVersion: Int?,
    checkedAtMillis: Long,
    error: String?,
): ShizukuStatus =
    ShizukuStatus(
        installed = managerInstalled || binderAlive,
        running = binderAlive,
        permission = permission,
        shouldShowRationale = rationale,
        emulator = emulator,
        serviceVersion = serviceVersion,
        checkedAtMillis = checkedAtMillis,
        error = error,
    )

/**
 * 为当前状态给出下一步动作。
 *
 * @param status 当前 Shizuku 状态
 * @returns 面向用户的恢复动作说明
 */
public fun recoveryHint(status: ShizukuStatus): String =
    when {
        !status.installed -> {
            "先安装 Shizuku，并按管理端说明启动服务。"
        }

        !status.running -> {
            "Shizuku 已安装但服务未运行，请打开 Shizuku 启动服务。"
        }

        status.permission == ShizukuPermissionState.Denied -> {
            "本应用尚未获得授权，请点击申请授权并在系统弹窗中允许。"
        }

        status.permission == ShizukuPermissionState.Unknown -> {
            "暂时无法读取授权状态，请重启 Shizuku 后刷新。"
        }

        status.emulator -> {
            "授权已就绪；模拟器无法验证 Shizuku 真机能力，结果仅作界面检查。"
        }

        else -> {
            "授权已就绪，可以执行预注册命令。"
        }
    }

/**
 * 识别模拟器。模拟器上的 Shizuku 能力不能作为真机验证结论。
 *
 * @param fingerprint Build.FINGERPRINT
 * @param model Build.MODEL
 * @param hardware Build.HARDWARE
 * @returns 是否为模拟器环境
 */
public fun isEmulatorEnvironment(
    fingerprint: String,
    model: String,
    hardware: String,
): Boolean {
    val normalizedFingerprint = fingerprint.lowercase()
    val normalizedModel = model.lowercase()
    val normalizedHardware = hardware.lowercase()
    return normalizedFingerprint.contains("generic") ||
        normalizedFingerprint.contains("emulator") ||
        normalizedModel.contains("sdk_gphone") ||
        normalizedModel.contains("emulator") ||
        normalizedHardware.contains("goldfish") ||
        normalizedHardware.contains("ranchu")
}
