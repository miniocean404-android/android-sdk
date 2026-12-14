package com.miniocean404.sdk.shizuku

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeoutException
import javax.inject.Inject
import javax.inject.Singleton

private const val COMMAND_TIMEOUT_MILLIS = 20_000L

/**
 * 统一执行入口：超时、服务中断、权限与数据异常都转换成可恢复的失败结果。
 */
@Singleton
public class ShizukuCommandExecutor
    @Inject
    constructor(
        private val source: ShizukuCommandSource,
    ) {
        /**
         * 执行一条预注册命令。调用方只能提供命令 ID。
         *
         * @param commandId 白名单命令 ID
         * @returns 成功产物或带恢复信息的失败
         */
        public suspend fun execute(commandId: ShizukuCommandId): ShizukuCommandResult {
            if (!isRegisteredCommand(commandId)) {
                return ShizukuCommandResult.Failure(
                    commandId = commandId,
                    failure = ShizukuFailure.ExecutionFailed,
                    message = "未注册的命令，已拒绝执行。",
                )
            }
            return try {
                val output =
                    withTimeout(COMMAND_TIMEOUT_MILLIS) {
                        source.execute(commandId)
                    }
                ShizukuCommandResult.Success(output)
            } catch (_: TimeoutCancellationException) {
                ShizukuCommandResult.Failure(
                    commandId = commandId,
                    failure = ShizukuFailure.Timeout,
                    message = "命令超时，系统服务可能繁忙。请稍后重试。",
                )
            } catch (error: SecurityException) {
                ShizukuCommandResult.Failure(
                    commandId = commandId,
                    failure = ShizukuFailure.PermissionDenied,
                    message = "授权已失效：${error.message ?: "请重新申请授权"}",
                )
            } catch (error: IllegalStateException) {
                ShizukuCommandResult.Failure(
                    commandId = commandId,
                    failure = ShizukuFailure.ServiceInterrupted,
                    message = error.message ?: "Shizuku 服务已中断，请重启服务后重试。",
                )
            } catch (error: Throwable) {
                ShizukuCommandResult.Failure(
                    commandId = commandId,
                    failure = ShizukuFailure.ExecutionFailed,
                    message = "命令执行失败：${error.message ?: error.javaClass.simpleName}",
                )
            }
        }
    }
