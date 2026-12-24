package com.miniocean404.sdk.infrastructure.environment

/** Logical identity of the original request before environment routing, retained across redirects. */
public data class ManagedRoute(
    public val serviceId: String,
    public val logicalPath: String,
)
