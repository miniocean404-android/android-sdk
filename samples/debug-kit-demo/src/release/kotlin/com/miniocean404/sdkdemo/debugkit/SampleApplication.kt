package com.miniocean404.sdkdemo.debugkit

import android.app.Application
import android.view.Gravity
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.miniocean404.sdk.infrastructure.environment.EnvironmentOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.EnvironmentStartup
import com.miniocean404.sdk.infrastructure.environment.ServiceAddress
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import com.miniocean404.sdk.shared.network.ManagedNetworkFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class SampleApplication :
    Application(),
    EnvironmentOwner {
    override val environmentStartup =
        EnvironmentStartup {
            val address = ServiceAddress.parse(PRODUCTION_API)
            EnvironmentSnapshot("production", mapOf("api" to ServiceBinding(address, address)), "host")
        }

    private val client by lazy { ManagedNetworkFactory(environmentStartup.requireReady()).create() }

    suspend fun businessClient(): OkHttpClient =
        withContext(Dispatchers.IO) {
            environmentStartup.await()
            client
        }

    internal fun show(activity: ComponentActivity) {
        val label = TextView(activity).apply { gravity = Gravity.CENTER }
        activity.setContentView(label)
        activity.lifecycleScope.launch {
            val protocols = businessClient().protocols.joinToString()
            label.text = "正式服务 · $PRODUCTION_API\n$protocols"
        }
    }
}
