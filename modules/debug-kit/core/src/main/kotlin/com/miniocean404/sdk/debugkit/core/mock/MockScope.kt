package com.miniocean404.sdk.debugkit.core.mock

public fun matchesScope(
    rule: MockRule,
    environmentId: String,
    method: String,
    host: String,
    path: String,
    serviceId: String?,
    logicalPath: String?,
): Boolean {
    if (!rule.method.matches(method, ignoreCase = true)) return false
    return if (rule.serviceId == null) {
        rule.environmentId == environmentId && rule.host.matches(host, ignoreCase = true) && rule.path.matches(path)
    } else {
        rule.serviceId == serviceId && logicalPath != null && rule.path.matches(logicalPath)
    }
}
