package com.miniocean404.sdk.debugkit.okhttp

import com.miniocean404.sdk.debugkit.core.network.NetworkHeader
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull

/** Shared by collection, legacy import and export. Supply all host and test serials before installing the recorder. */
public object NetworkRedaction {
    internal const val MASK = "[redacted]"
    internal const val UNSAFE_BODY = "[omitted: unrecognized or unsafe body]"

    @Volatile
    private var serials: List<String> = emptyList()

    public fun replaceSerialNumbers(values: Collection<String>) {
        serials = values.filter(String::isNotEmpty).distinct().sortedByDescending(String::length)
    }

    @Volatile
    private var businessFields: Set<String> = emptySet()

    /** Names are compared without case or punctuation, for both imported and live records. */
    public fun replaceSensitiveFields(values: Collection<String>) {
        businessFields = values.map(::normalizeName).filter(String::isNotEmpty).toSet()
    }

    internal fun label(value: String): String =
        if (looksLikeCredential(value) || labelField.findAll(value).any { sensitiveName(it.value) }) MASK else text(value)

    private val labelField = Regex("""[\p{L}\p{N}_.-]+(?=\s*[:=])""")

    /** Masks registered serials in otherwise trusted labels. Raw exception messages should be discarded. */
    public fun text(value: String): String = serials.fold(value) { result, serial -> result.replace(serial, MASK, ignoreCase = true) }

    public fun url(value: String): String = value.toHttpUrlOrNull()?.let(::url) ?: "[omitted: invalid URL]"

    internal fun url(value: HttpUrl): String {
        if (text(value.host) != value.host) return "[omitted: sensitive host]"
        val builder =
            value
                .newBuilder()
                .username("")
                .password("")
                .fragment(null)
                .query(null)
        for ((index, segment) in value.pathSegments.withIndex()) {
            val followsSecret = index > 0 && sensitiveName(value.pathSegments[index - 1])
            val safe = if (followsSecret || segment.any { it in "%=:;?&#/" } || looksLikeCredential(segment)) MASK else text(segment)
            builder.setPathSegment(index, safe)
        }
        for (index in 0 until value.querySize) {
            val name = value.queryParameterName(index)
            builder.addQueryParameter(safeName(name), if (value.queryParameterValue(index) != null) MASK else null)
        }
        return text(builder.build().toString())
    }

    public fun headers(values: List<NetworkHeader>): List<NetworkHeader> =
        values.map { (name, value) ->
            val safe =
                when (name.lowercase()) {
                    "content-type" -> value.toMediaTypeOrNull()?.let { "${it.type}/${it.subtype}" } ?: MASK
                    "content-length" -> value.toLongOrNull()?.takeIf { it >= 0 }?.toString() ?: MASK
                    "location", "content-location", "referer" -> url(value)
                    else -> MASK
                }
            NetworkHeader(safeName(name), text(safe))
        }

    public fun body(
        value: String?,
        contentType: String?,
        limitBytes: Int,
    ): String? {
        if (value == null) return null
        if (limitBytes <= 0 || value.length > limitBytes || value.toByteArray().size > limitBytes) return "[omitted: body exceeds limit]"
        val type = contentType?.substringBefore(';')?.trim()?.lowercase()
        val safe =
            when {
                type == "application/x-www-form-urlencoded" -> {
                    val fields = ("https://local.invalid/?$value").toHttpUrlOrNull() ?: return UNSAFE_BODY
                    url(fields).toHttpUrlOrNull()?.encodedQuery ?: UNSAFE_BODY
                }

                type == "application/json" || type?.endsWith("+json") == true ||
                    ((type == null || type == "text/plain") && value.trimStart().firstOrNull() in listOf('{', '[')) -> {
                    redactJson(value)
                }

                else -> {
                    UNSAFE_BODY
                }
            }
        return if (safe.toByteArray().size <= limitBytes) safe else "[omitted: body exceeds limit]"
    }

    private fun redactJson(value: String): String {
        // Bound nesting before parsing and walking untrusted JSON.
        var depth = 0
        var quoted = false
        var escaped = false
        for (char in value) {
            when {
                escaped -> escaped = false
                quoted && char == '\\' -> escaped = true
                char == '"' -> quoted = !quoted
                !quoted && (char == '{' || char == '[') -> if (++depth > 64) return UNSAFE_BODY
                !quoted && (char == '}' || char == ']') -> depth--
            }
        }
        return try {
            val element = Json.parseToJsonElement(value)
            if (element is JsonPrimitive) UNSAFE_BODY else safeJson(element).toString()
        } catch (_: SerializationException) {
            UNSAFE_BODY
        }
    }

    private fun safeJson(element: JsonElement): JsonElement =
        when (element) {
            is JsonObject -> {
                JsonObject(
                    element.entries.associate { (key, child) ->
                        safeName(key) to if (sensitiveName(key)) JsonPrimitive(MASK) else safeJson(child)
                    },
                )
            }

            is JsonArray -> {
                JsonArray(element.map(::safeJson))
            }

            is JsonPrimitive -> {
                val raw = element.content
                when {
                    !element.isString && raw !in setOf("null", "true", "false") && !numericLiteral.matches(raw) -> JsonPrimitive(MASK)
                    looksLikeCredential(raw) || raw.contains("://") || raw.any { it in "=&%{}[]" } -> JsonPrimitive(MASK)
                    text(raw) != raw -> JsonPrimitive(text(raw))
                    else -> element
                }
            }
        }

    private fun safeName(name: String): String =
        if (name.isNotEmpty() && name.all { it.isLetterOrDigit() || it in "._-" }) text(name) else MASK

    private fun sensitiveName(name: String): Boolean {
        val key = normalizeName(name)
        return key.endsWith("sn") || key in credentialNames || key in businessFields ||
            sensitiveParts.any(key::contains)
    }

    private fun normalizeName(name: String): String = name.lowercase().filter(Char::isLetterOrDigit)

    private val credentialNames = setOf("sid", "pin", "pincode", "totp", "hotp", "mfa", "2fa", "验证码", "校验码", "短信码", "序列号")
    private val numericLiteral = Regex("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?")
    private val sensitiveParts =
        listOf(
            "auth",
            "cookie",
            "token",
            "secret",
            "pass",
            "credential",
            "sign",
            "key",
            "serial",
            "session",
            "ticket",
            "otp",
            "verificationcode",
            "verifycode",
            "smscode",
            "securitycode",
            "recoverycode",
            "backupcode",
            "mfacode",
            "2facode",
        )

    private fun looksLikeCredential(value: String): Boolean =
        value.startsWith("bearer ", ignoreCase = true) || value.startsWith("basic ", ignoreCase = true) ||
            (value.startsWith("eyJ") && value.count { it == '.' } == 2)
}
