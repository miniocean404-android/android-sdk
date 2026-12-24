package com.miniocean404.sdkdemo.debugkit

import android.security.NetworkSecurityPolicy
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.shared.network.BusinessSerial
import com.miniocean404.sdk.shared.network.ManagedNetworkFactory
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.Closeable
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal class RegistrationClient(
    val snapshot: EnvironmentSnapshot,
    private val identity: BusinessSerial,
) : Closeable {
    private val factory =
        ManagedNetworkFactory(
            snapshot,
            permitsCleartext = { it == "localhost" && NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(it) },
            deviceSerial = { _, _ -> identity },
            signatureHeaderNames = setOf("X-Demo-Signature"),
            sign = ::signature,
            signTestHttp = ::signature,
        )
    private val client by lazy { factory.create() }

    private fun signature(
        serviceId: String,
        request: Request,
    ): Headers {
        check(serviceId == "api")
        val sn = requireNotNull(request.header("X-Device-SN"))
        // This public fixture key allows the loopback server to independently check identity selection.
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec("sample-fixture-key".toByteArray(), "HmacSHA256"))
        val proof = mac.doFinal("${request.method}\n${request.url.encodedPath}\n$sn".toByteArray()).toHexString()
        return Headers.Builder().add("X-Demo-Signature", proof).build()
    }

    fun register(transport: OkHttpClient.Builder? = null): Int {
        val service = snapshot.service("api")
        require(service.allowDeviceSerial && (service.target.url.isHttps || identity.testOnly)) {
            "当前目的地址未获准接收注册身份"
        }
        val address =
            service.source.url
                .newBuilder()
                .addPathSegment("register")
                .addQueryParameter("device_sn", identity.value)
                .build()
        val request = Request.Builder().url(address).build()
        return (transport?.let { factory.create(it) } ?: client).newCall(request).execute().use { it.code }
    }

    override fun close() = factory.close()
}
