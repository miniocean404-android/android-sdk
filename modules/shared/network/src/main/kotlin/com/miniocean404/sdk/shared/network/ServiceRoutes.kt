package com.miniocean404.sdk.shared.network

import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.environment.ManagedRoute
import com.miniocean404.sdk.infrastructure.environment.ServiceBinding
import okhttp3.HttpUrl
import okhttp3.Request
import java.io.IOException

internal class ServiceRoutes(
    private val snapshot: EnvironmentSnapshot,
    private val permitsCleartext: (String) -> Boolean,
) {
    fun resolve(request: Request): Request {
        val url = request.url
        validateUrl(url)
        val serviceId = match(url, source = true)
        if (serviceId == null) {
            if (!url.isHttps) throw IOException("Unregistered cleartext destination")
            return request.newBuilder().tag(ManagedRoute::class.java, null).build()
        }
        val binding = snapshot.service(serviceId)
        val sourcePath =
            binding.source.url.encodedPath
                .removeSuffix("/")
        val suffix = url.encodedPath.removePrefix(sourcePath)
        val target = binding.target.url
        val path = if (suffix.isEmpty()) target.encodedPath else target.encodedPath.removeSuffix("/") + suffix
        val query = listOfNotNull(target.encodedQuery, url.encodedQuery).takeIf { it.isNotEmpty() }?.joinToString("&")
        val routed =
            target
                .newBuilder()
                .encodedPath(path)
                .encodedQuery(query)
                .build()
        validateTarget(serviceId, routed)
        return request
            .newBuilder()
            .url(routed)
            .tag(ManagedRoute::class.java, ManagedRoute(serviceId, suffix.ifEmpty { "/" }))
            .build()
    }

    fun validateTarget(
        id: String,
        url: HttpUrl,
    ): ServiceBinding {
        validateUrl(url)
        val binding = snapshot.service(id)
        if (match(url, source = false) != id) throw IOException("Request left service destination")
        if (!url.isHttps && (!binding.allowCleartext || !permitsCleartext(url.host))) {
            throw IOException("Cleartext destination is not permitted")
        }
        return binding
    }

    fun redirect(
        serviceId: String?,
        url: HttpUrl,
    ): String {
        if (serviceId == null) throw IOException("Redirect from an unregistered service")
        val targetId = match(url, source = false) ?: throw IOException("Unregistered redirect destination")
        if (serviceId != targetId && targetId !in snapshot.service(serviceId).allowedRedirectServiceIds) {
            throw IOException("Service redirect is outside the allowed destinations")
        }
        validateTarget(targetId, url)
        return targetId
    }

    private fun match(
        url: HttpUrl,
        source: Boolean,
    ): String? {
        val matches =
            snapshot.services.mapNotNull { (id, binding) ->
                val base = if (source) binding.source.url else binding.target.url
                if (matches(url, base)) id to base.encodedPath.removeSuffix("/").length else null
            }
        val longest = matches.maxOfOrNull { it.second } ?: return null
        return matches.singleOrNull { it.second == longest }?.first ?: throw IOException("Ambiguous service address")
    }

    private fun matches(
        url: HttpUrl,
        base: HttpUrl,
    ): Boolean {
        val path = base.encodedPath
        return url.scheme == base.scheme && url.host == base.host && url.port == base.port &&
            (url.encodedPath == path || url.encodedPath.startsWith(if (path.endsWith('/')) path else "$path/"))
    }

    private fun validateUrl(url: HttpUrl) {
        if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null) {
            throw IOException("Request URL contains credentials or a fragment")
        }
    }
}
