package com.miniocean404.sdk.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

private const val SHIZUKU_MANAGER_PACKAGE = "moe.shizuku.privileged.api"
private const val PERMISSION_REQUEST_CODE = 4106
private const val PERMISSION_TIMEOUT_MILLIS = 30_000L

/**
 * Shizuku 状态与授权入口。只暴露查询和申请，不暴露任意命令执行。
 */
@Singleton
public class ShizukuRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /**
         * 读取安装、运行、授权三项状态。
         *
         * @returns 状态页可直接消费的快照
         */
        public suspend fun readStatus(): ShizukuStatus =
            withContext(Dispatchers.IO) {
                val installed = isManagerInstalled()
                val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                val permission =
                    when {
                        !running -> {
                            ShizukuPermissionState.Unknown
                        }

                        else -> {
                            runCatching {
                                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                                    ShizukuPermissionState.Granted
                                } else {
                                    ShizukuPermissionState.Denied
                                }
                            }.getOrDefault(ShizukuPermissionState.Unknown)
                        }
                    }
                val rationale =
                    if (running && permission == ShizukuPermissionState.Denied) {
                        runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
                    } else {
                        false
                    }
                val version = if (running) runCatching { Shizuku.getVersion() }.getOrNull() else null
                deriveShizukuStatus(
                    managerInstalled = installed,
                    binderAlive = running,
                    permission = permission,
                    rationale = rationale,
                    emulator = isEmulatorEnvironment(Build.FINGERPRINT, Build.MODEL, Build.HARDWARE),
                    serviceVersion = version,
                    checkedAtMillis = System.currentTimeMillis(),
                    error = null,
                )
            }

        /**
         * 申请 Shizuku 授权并等待结果。
         *
         * @returns 授权成功、拒绝、超时或失败
         */
        public suspend fun requestPermission(): ShizukuPermissionResult =
            withContext(Dispatchers.Main) {
                if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                    return@withContext ShizukuPermissionResult.Failed("Shizuku 服务未运行，无法申请授权。")
                }
                try {
                    withTimeout(PERMISSION_TIMEOUT_MILLIS) {
                        suspendCancellableCoroutine { continuation ->
                            lateinit var listener: Shizuku.OnRequestPermissionResultListener
                            listener =
                                Shizuku.OnRequestPermissionResultListener { code, result ->
                                    if (code == PERMISSION_REQUEST_CODE && continuation.isActive) {
                                        Shizuku.removeRequestPermissionResultListener(listener)
                                        val value =
                                            if (result == PackageManager.PERMISSION_GRANTED) {
                                                ShizukuPermissionResult.Granted
                                            } else {
                                                ShizukuPermissionResult.Denied
                                            }
                                        continuation.resumeWith(Result.success(value))
                                    }
                                }
                            continuation.invokeOnCancellation {
                                Shizuku.removeRequestPermissionResultListener(listener)
                            }
                            Shizuku.addRequestPermissionResultListener(listener)
                            try {
                                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
                            } catch (error: Throwable) {
                                Shizuku.removeRequestPermissionResultListener(listener)
                                continuation.resumeWith(
                                    Result.success(
                                        ShizukuPermissionResult.Failed(
                                            "授权请求发送失败：${error.message ?: error.javaClass.simpleName}",
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                } catch (_: TimeoutCancellationException) {
                    ShizukuPermissionResult.Timeout
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    ShizukuPermissionResult.Failed("授权请求异常：${error.message ?: error.javaClass.simpleName}")
                }
            }

        /**
         * 探测管理端是否安装。
         *
         * @returns 是否安装 Shizuku
         */
        private fun isManagerInstalled(): Boolean =
            runCatching {
                context.packageManager.getPackageInfo(SHIZUKU_MANAGER_PACKAGE, 0)
            }.isSuccess
    }
