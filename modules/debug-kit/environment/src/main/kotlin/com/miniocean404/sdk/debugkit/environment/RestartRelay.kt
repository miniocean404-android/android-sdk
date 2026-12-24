package com.miniocean404.sdk.debugkit.environment

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal object RestartRelay {
    const val ID = "operationId"
    const val TOKEN = "oldProcess"
    const val REPLY = "reply"
    const val TASK = "task"
    const val ERROR = "error"
    const val TIMEOUT = 20_000L
    private val processToken = Binder()

    fun action(context: Context): String = "${context.packageName}.debugkit.RESTART_CHANGED"

    fun notifyChanged(
        context: Context,
        operationId: String,
    ) {
        context.sendBroadcast(Intent(action(context)).setPackage(context.packageName).putExtra(ID, operationId))
    }

    suspend fun launcher(context: Context): Intent =
        withContext(Dispatchers.IO) {
            val manager = context.packageManager
            val launch = checkNotNull(manager.getLaunchIntentForPackage(context.packageName)) { "找不到应用启动入口" }
            val entry = checkNotNull(launch.component) { "应用启动入口必须是显式组件" }
            val info = manager.getActivityInfo(entry, 0)
            check(entry.packageName == context.packageName && info.processName == context.applicationInfo.processName) {
                "应用启动入口必须位于宿主主进程"
            }
            launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

    suspend fun validate(activity: Activity) {
        launcher(activity)
        withContext(Dispatchers.IO) {
            val manager = activity.packageManager
            val host = manager.getActivityInfo(activity.componentName, 0)
            check(host.processName == activity.applicationInfo.processName) { "只能从主进程发起重启" }
            val relay = manager.getActivityInfo(ComponentName(activity, RestartRelayActivity::class.java), 0)
            check(!relay.exported && relay.processName == activity.packageName + ":debugkit_restart") {
                "请检查重启中转组件的私有进程与导出配置"
            }
        }
        withContext(Dispatchers.Main.immediate) { requireForeground(activity) }
    }

    suspend fun awaitReady(
        activity: Activity,
        operationId: String,
    ) {
        validate(activity)
        withContext(Dispatchers.Main.immediate) {
            requireForeground(activity)
            val ready = CompletableDeferred<Unit>()
            val reply =
                object : ResultReceiver(Handler(Looper.getMainLooper())) {
                    override fun onReceiveResult(
                        resultCode: Int,
                        resultData: Bundle?,
                    ) {
                        if (resultData?.getString(ID) != operationId) return
                        if (resultCode == Activity.RESULT_OK) {
                            ready.complete(Unit)
                        } else {
                            ready.completeExceptionally(IllegalStateException(resultData.getString(ERROR) ?: "重启交接取消"))
                        }
                    }
                }
            val extras =
                Bundle().apply {
                    putString(ID, operationId)
                    putInt(TASK, activity.taskId)
                    putBinder(TOKEN, processToken)
                    putParcelable(REPLY, reply)
                }
            activity.startActivity(Intent(activity, RestartRelayActivity::class.java).putExtras(extras))
            check(withTimeoutOrNull(TIMEOUT) { ready.await() } != null) { "中转握手超时，请重试" }
        }
    }

    private fun requireForeground(activity: Activity) {
        check(!activity.isFinishing && !activity.isDestroyed && (activity.hasWindowFocus() || DebugPanelFocus.ownsFocus(activity))) {
            "请从可见的前台页面确认重启"
        }
    }
}
