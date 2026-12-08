package com.miniocean404.sdk.player.ui.danmu

import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.UnknownHostException
import java.security.GeneralSecurityException
import java.util.LinkedList
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

internal class SSLSocketFactoryCompat(
    tm: X509TrustManager?,
) : SSLSocketFactory() {
    private val defaultFactory: SSLSocketFactory

    companion object {
        @JvmField
        var protocols: Array<String>? = null

        @JvmField
        var cipherSuites: Array<String>? = null

        init {
            try {
                val socket = SSLSocketFactory.getDefault().createSocket() as SSLSocket
                val protocols = LinkedList<String>()
                for (protocol in socket.supportedProtocols) {
                    if (!protocol.uppercase().contains("SSL")) {
                        protocols.add(protocol)
                    }
                }
                SSLSocketFactoryCompat.protocols = protocols.toTypedArray()
            } catch (e: IOException) {
                throw RuntimeException(e)
            }
        }
    }

    init {
        defaultFactory =
            try {
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, if (tm != null) arrayOf<TrustManager>(tm) else null, null)
                sslContext.socketFactory
            } catch (e: GeneralSecurityException) {
                throw AssertionError()
            }
    }

    private fun upgradeTLS(ssl: SSLSocket) {
        val tlsProtocols = protocols
        if (tlsProtocols != null) {
            ssl.enabledProtocols = tlsProtocols
        }
        val tlsCipherSuites = cipherSuites
        if (tlsCipherSuites != null) {
            ssl.enabledCipherSuites = tlsCipherSuites
        }
    }

    override fun getDefaultCipherSuites(): Array<String>? = cipherSuites

    override fun getSupportedCipherSuites(): Array<String>? = cipherSuites

    @Throws(IOException::class)
    override fun createSocket(
        s: Socket,
        host: String,
        port: Int,
        autoClose: Boolean,
    ): Socket {
        val ssl = defaultFactory.createSocket(s, host, port, autoClose)
        if (ssl is SSLSocket) {
            upgradeTLS(ssl)
        }
        return ssl
    }

    @Throws(IOException::class, UnknownHostException::class)
    override fun createSocket(
        host: String,
        port: Int,
    ): Socket {
        val ssl = defaultFactory.createSocket(host, port)
        if (ssl is SSLSocket) {
            upgradeTLS(ssl)
        }
        return ssl
    }

    @Throws(IOException::class, UnknownHostException::class)
    override fun createSocket(
        host: String,
        port: Int,
        localHost: InetAddress,
        localPort: Int,
    ): Socket {
        val ssl = defaultFactory.createSocket(host, port, localHost, localPort)
        if (ssl is SSLSocket) {
            upgradeTLS(ssl)
        }
        return ssl
    }

    @Throws(IOException::class)
    override fun createSocket(
        host: InetAddress,
        port: Int,
    ): Socket {
        val ssl = defaultFactory.createSocket(host, port)
        if (ssl is SSLSocket) {
            upgradeTLS(ssl)
        }
        return ssl
    }

    @Throws(IOException::class)
    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket {
        val ssl = defaultFactory.createSocket(address, port, localAddress, localPort)
        if (ssl is SSLSocket) {
            upgradeTLS(ssl)
        }
        return ssl
    }
}
