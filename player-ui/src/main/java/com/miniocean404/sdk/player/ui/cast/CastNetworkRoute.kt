package com.miniocean404.sdk.player.ui.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import java.net.InetAddress
import java.net.NetworkInterface

internal class CastNetworkRoute private constructor(
    private val connectivity: ConnectivityManager,
    private val network: Network?,
    private val address: InetAddress?,
) {
    fun isPresent(): Boolean {
        val local = address ?: return true
        if (network != null) {
            return connectivity.getLinkProperties(network)?.linkAddresses?.any { it.address == local } == true
        }
        // 某些热点接口没有对应的 ConnectivityManager Network。
        return NetworkInterface.getByInetAddress(local)?.isUp == true
    }

    companion object {
        @Suppress("DEPRECATION")
        fun capture(
            context: Context,
            address: InetAddress?,
        ): CastNetworkRoute {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val network =
                connectivity.allNetworks.firstOrNull { candidate ->
                    connectivity.getLinkProperties(candidate)?.linkAddresses?.any { it.address == address } == true
                }
            return CastNetworkRoute(connectivity, network, address)
        }
    }
}
