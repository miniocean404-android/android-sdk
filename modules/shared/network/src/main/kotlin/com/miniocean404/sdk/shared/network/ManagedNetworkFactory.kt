package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.infrastructure.auth.PartitionedSessions
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ManagedRoute
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.Closeable
import java.io.IOException

public class BusinessSerial(
    public val value: String,
    public val testOnly: Boolean = false,
)

/**
 * The host supplies the serial and signing key authorized for each service and URL.
 * [afterRouting] runs business interceptors after routing and Mock, before hop authorization, on every client.
 * [onNetworkRequest] observes network traffic only for recordable clients.
 */
public class ManagedNetworkFactory(
    private val snapshot: EnvironmentSnapshot,
    private val sessions: PartitionedSessions? = null,
    private val accountId: () -> String? = { null },
    permitsCleartext: (host: String) -> Boolean = { false },
    private val serialHeader: String = "X-Device-SN",
    private val deviceSerial: (String, HttpUrl) -> BusinessSerial? = { _, _ -> null },
    signatureHeaderNames: Set<String> = emptySet(),
    private val sign: (String, Request) -> Headers = { _, _ -> Headers.Builder().build() },
    private val signTestHttp: (String, Request) -> Headers = { _, _ -> Headers.Builder().build() },
    afterRouting: List<Interceptor> = emptyList(),
    private val onNetworkRequest: (Request) -> Unit = {},
) : Closeable {
    private val signatureNames = signatureHeaderNames.map(String::lowercase).toSet()
    private val businessHeaders = signatureNames + listOf(serialHeader, "Authorization", "Cookie", "Proxy-Authorization")
    private val afterRouting = afterRouting.toList()
    private val routes = ServiceRoutes(snapshot, permitsCleartext)
    private val clients = mutableListOf<OkHttpClient>()

    @Volatile
    private var accepting = true

    init {
        val reserved = setOf("host", "authorization", "cookie", "proxy-authorization", "content-length", "transfer-encoding", "connection")
        require(serialHeader.lowercase() !in reserved && signatureNames.none { it in reserved || it == serialHeader.lowercase() }) {
            "Business header names conflict with transport or credential headers"
        }
        (signatureNames + serialHeader).forEach { Headers.Builder().add(it, "") }
    }

    /** Supply a fresh builder per client. Dedicated transport, DNS, TLS and timeout settings are preserved. */
    @Synchronized
    public fun create(
        builder: OkHttpClient.Builder = OkHttpClient.Builder(),
        recordable: Boolean = true,
    ): OkHttpClient {
        check(accepting) { "Network factory is stopping" }
        require(builder.interceptors().isEmpty() && builder.networkInterceptors().isEmpty()) {
            "Install application interceptors through afterRouting"
        }
        builder
            .followRedirects(false)
            .followSslRedirects(false)
            .authenticator(Authenticator.NONE)
            .proxyAuthenticator(Authenticator.NONE)
            .cookieJar(CookieJar.NO_COOKIES)
            .addInterceptor { chain ->
                chain.proceed(resolveRequest(chain.request()))
            }
        afterRouting.forEach(builder::addInterceptor)
        builder.addInterceptor(::executeHops)
        builder.addNetworkInterceptor { chain -> verifyNetworkRequest(chain, recordable) }
        return buildClient(builder, snapshot, recordable).also(clients::add)
    }

    @Synchronized
    internal fun register(
        active: EnvironmentSnapshot,
        client: OkHttpClient,
    ) {
        ensureAccepting()
        if (active !== snapshot) throw IOException("Network factory and startup must use the same snapshot")
        clients.add(client)
    }

    // The Hilt client can be injected before startup. Resolve the host's business steps only after routing.
    internal fun interceptRecorded(
        chain: Interceptor.Chain,
        index: Int = 0,
    ): Response {
        val interceptor = afterRouting.getOrNull(index) ?: return executeHops(chain)
        return interceptor.intercept(
            object : Interceptor.Chain by chain {
                override fun proceed(request: Request): Response {
                    val next =
                        object : Interceptor.Chain by chain {
                            override fun request(): Request = request
                        }
                    return interceptRecorded(next, index + 1)
                }
            },
        )
    }

    @Synchronized
    public fun stopAcceptingRequests() {
        accepting = false
    }

    @Synchronized
    override fun close() {
        stopAcceptingRequests()
        clients.forEach { it.dispatcher.cancelAll() }
        clients.forEach {
            it.connectionPool.evictAll()
            it.dispatcher.executorService.shutdown()
        }
        clients.mapNotNull { it.cache }.distinct().forEach { it.close() }
        clients.clear()
    }

    internal fun resolveRequest(request: Request): Request {
        ensureAccepting()
        return routes.resolve(request)
    }

    internal fun executeHops(chain: Interceptor.Chain): Response {
        val hop = chain.call().tag(HopAuthorization::class) { HopAuthorization() }
        var request = chain.request()
        var id = request.tag(ManagedRoute::class.java)?.serviceId
        val account = id?.let { accountId() }
        var previous: Response? = null
        val visited = mutableSetOf<Pair<String, HttpUrl>>()
        while (true) {
            ensureAccepting()
            if (!visited.add(request.method to request.url) || visited.size > 21) throw IOException("Redirect loop or limit reached")
            val outgoing = id?.let { authorize(request, it, account) } ?: request
            hop.request = outgoing
            val exchange =
                try {
                    chain.proceed(outgoing)
                } finally {
                    hop.request = null
                }
            val response = previous?.let { exchange.newBuilder().priorResponse(it).build() } ?: exchange
            val location = response.header("Location")
            if (location == null || response.code !in redirectCodes) return response
            response.use {
                val next = redirectUrl(request.url, location)
                val nextId = routes.redirect(id, next)
                request = redirectRequest(request, next, response.code, nextId != id)
                previous = response.newBuilder().body(ByteArray(0).toResponseBody()).build()
                id = nextId
            }
        }
    }

    internal fun verifyNetworkRequest(
        chain: Interceptor.Chain,
        recordable: Boolean,
    ): Response {
        val actual = chain.request()
        val expected = chain.call().tag(HopAuthorization::class)?.request ?: throw IOException("Missing hop authorization")
        val authority = expected.header("Host") ?: expected.url.toUri().rawAuthority
        if (actual.url != expected.url || actual.method != expected.method || actual.body !== expected.body ||
            actual.headers.values("Host") != listOf(authority) ||
            businessHeaders.any { actual.headers.values(it) != expected.headers.values(it) }
        ) {
            throw IOException("Request changed after hop authorization")
        }
        if (recordable) onNetworkRequest(actual)
        return chain.proceed(actual)
    }

    private class HopAuthorization(
        var request: Request? = null,
    )

    private fun authorize(
        request: Request,
        id: String,
        account: String?,
    ): Request {
        val binding = routes.validateTarget(id, request.url)
        val builder = request.newBuilder()
        (businessHeaders + "Host").forEach(builder::removeHeader)
        val credentials = account?.let { sessions?.credentialsFor(it, id, request.url) }
        credentials?.token?.let { builder.header("Authorization", "Bearer $it") }
        if (credentials != null && credentials.cookies.isNotEmpty()) {
            builder.header("Cookie", credentials.cookies.joinToString("; ") { "${it.name}=${it.value}" })
        }
        if (binding.allowDeviceSerial) {
            deviceSerial(id, request.url)?.let { serial ->
                if (!request.url.isHttps && !serial.testOnly) throw IOException("Host device serial cannot travel over HTTP")
                builder.header(serialHeader, serial.value)
            }
        }
        if (binding.credentialScope != null) {
            val signer = if (request.url.isHttps) sign else signTestHttp
            for ((name, value) in signer(id, builder.build())) {
                if (name.lowercase() !in signatureNames) throw IOException("Signer returned an undeclared header")
                builder.header(name, value)
            }
        }
        return builder.build()
    }

    private fun ensureAccepting() {
        if (!accepting) throw IOException("Network factory is stopping")
    }
}
