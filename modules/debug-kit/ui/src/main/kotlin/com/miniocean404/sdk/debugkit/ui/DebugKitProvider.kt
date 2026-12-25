package com.miniocean404.sdk.debugkit.ui

import android.app.ActivityManager
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Process
import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner

public class DebugKitProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = requireNotNull(context).applicationContext as Application
        val process =
            if (Build.VERSION.SDK_INT >= 28) {
                Application.getProcessName()
            } else {
                val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                manager.runningAppProcesses?.firstOrNull { it.pid == Process.myPid() }?.processName
            }
        if (process == app.applicationInfo.processName) {
            (app as? EnvironmentOwner)?.environmentStartup?.start()
            DebugKitWindows.install(app)
            loadPanelPreferences()
            QuickEntry.install(app)
            WindowEntry.install(app)
            DebugKitPanel.container = { content ->
                DebugTheme { ResizablePanel(ToolCatalog::back, catalog = true, content = content) }
            }
            DebugKitPanel.content = { ToolCatalog.Home() }
            ToolCatalog.addSettings {
                DebugBadgeSettings()
                PanelSettings()
                SystemWindowSettings()
                QuickEntry.Settings()
                WindowEntry.Settings()
            }
            val kit = (app as? DebugKitOwner)?.debugKit
            if (kit != null) {
                ToolCatalog.register("network", "网络抓包", "诊断", "检查请求、响应和耗时", R.drawable.debug_tool_network) { NetworkTool() }
            }
            ToolCatalog.register("logcat", "日志", "诊断", "查看和筛选当前进程的日志", R.drawable.debug_tool_logcat, 0xFF7857D5, 0xFFA18BFF) {
                LogcatTool(kit?.sensitiveSerials.orEmpty())
            }
            kit?.installTools()
        }
        return true
    }

    override fun getType(uri: Uri): String? = null

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = throw UnsupportedOperationException("Startup provider")

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = throw UnsupportedOperationException("Startup provider")

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Startup provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Startup provider")
}
