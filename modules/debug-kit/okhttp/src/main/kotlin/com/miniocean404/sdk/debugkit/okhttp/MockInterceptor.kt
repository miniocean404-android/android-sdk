package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.mock.MockRule
import com.miniocean404.sdk.debugkit.core.mock.matchesScope
import com.miniocean404.sdk.infrastructure.environment.ManagedRoute
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

public class MockInterceptor(
    private val rules: StateFlow<List<MockRule>>,
    private val environmentId: () -> String,
    private val enabled: () -> Boolean,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!enabled()) return chain.proceed(request)
        val route = request.tag(ManagedRoute::class.java)
        val env = environmentId()
        val rule =
            rules.value.firstOrNull {
                it.enabled &&
                    matchesScope(it, env, request.method, request.url.host, request.url.encodedPath, route?.serviceId, route?.logicalPath)
            } ?: return chain.proceed(request)
        DebugNetwork.markMock(request, rule.name)
        simulateMock(rule, chain.call())
        val headers = Headers.Builder().apply { rule.headers.forEach { add(it.name, it.value) } }.build()
        val bytes = if (request.method == "HEAD") byteArrayOf() else rule.body.toByteArray()
        return Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(rule.status)
            .message("Mock")
            .headers(headers)
            .body(bytes.toResponseBody(headers["Content-Type"]?.toMediaTypeOrNull()))
            .build()
    }
}
