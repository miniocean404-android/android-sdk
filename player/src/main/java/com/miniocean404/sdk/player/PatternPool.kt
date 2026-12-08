package com.miniocean404.sdk.player

import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

public object PatternPool {
    private val cache = ConcurrentHashMap<String, Pattern>()

    public fun get(expression: String): Pattern = cache.computeIfAbsent(expression) { Pattern.compile(it) }
}
