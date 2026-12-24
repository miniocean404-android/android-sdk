package com.miniocean404.sdk.debugkit.ui

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

public class QuickEntryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            if (QuickEntry.accepts(intent)) {
                val manager = requireNotNull(getSystemService(ActivityManager::class.java))
                val existing =
                    manager.appTasks.firstOrNull {
                        val base = it.taskInfo?.baseIntent?.component
                        base?.packageName == packageName && base != componentName
                    }
                if (existing != null) {
                    DebugKitPanel.open()
                    existing.moveToFront()
                } else {
                    packageManager.getLaunchIntentForPackage(packageName)?.let {
                        DebugKitPanel.open()
                        startActivity(it)
                    }
                }
            }
            finish()
        }
    }
}

public class NotificationPermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < 33) {
            finish()
        } else if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            QuickEntry.permissionResult(true)
            finish()
        } else if (savedInstanceState == null) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            QuickEntry.permissionResult(grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED)
            finish()
        }
    }
}
