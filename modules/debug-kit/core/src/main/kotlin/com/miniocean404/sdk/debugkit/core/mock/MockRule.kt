package com.miniocean404.sdk.debugkit.core.mock

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull

@Serializable
public enum class MockMatch { EXACT, PREFIX, REGEX }

@Serializable
public data class MockPattern(
    public val value: String,
    public val mode: MockMatch = MockMatch.EXACT,
) {
    private val expression by lazy { Regex(value) }
    private val foldedExpression by lazy { Regex(value, RegexOption.IGNORE_CASE) }

    public fun matches(
        candidate: String,
        ignoreCase: Boolean = false,
    ): Boolean =
        when (mode) {
            MockMatch.EXACT -> candidate.equals(value, ignoreCase)
            MockMatch.PREFIX -> candidate.startsWith(value, ignoreCase)
            MockMatch.REGEX -> (if (ignoreCase) foldedExpression else expression).matches(candidate)
        }

    internal fun validate(label: String) {
        require(value.isNotBlank()) { "请填写${label}匹配条件" }
        if (mode == MockMatch.REGEX) {
            try {
                expression
            } catch (_: java.util.regex.PatternSyntaxException) {
                throw IllegalArgumentException("${label}正则表达式无效")
            }
        }
    }
}

@Serializable
public enum class MockFailure { NONE, TIMEOUT, OFFLINE }

@Serializable
public data class MockHeader(
    public val name: String,
    public val value: String,
)

private val token = Regex("""[!#$%&'*+.^_`|~0-9A-Za-z-]+""")

@Serializable
public data class MockRule(
    public val id: String,
    public val name: String,
    public val environmentId: String,
    public val method: MockPattern,
    public val host: MockPattern,
    public val path: MockPattern,
    public val enabled: Boolean = true,
    public val status: Int = 200,
    public val headers: List<MockHeader> = emptyList(),
    public val body: String = "",
    public val serviceId: String? = null,
    public val delayMillis: Long = 0,
    public val failure: MockFailure = MockFailure.NONE,
) {
    public fun validate() {
        require(id.isNotBlank() && environmentId.isNotBlank() && name.isNotBlank()) { "规则名称、标识和所属环境不能为空" }
        method.validate("方法")
        require(method.mode == MockMatch.REGEX || token.matches(method.value)) { "HTTP 方法无效" }
        if (serviceId == null) {
            host.validate("主机")
            require(host.mode == MockMatch.REGEX || host.value.none { it.isWhitespace() || it in "/?#@" }) { "主机不能包含路径或凭据" }
        } else {
            require(serviceId.isNotBlank()) { "请选择已登记的服务" }
        }
        path.validate("路径")
        require(path.mode == MockMatch.REGEX || path.value.startsWith('/')) { "路径须以 / 开头" }
        require(delayMillis >= 0) { "延迟不能小于零" }
        require(status in 100..599) { "响应状态码须在 100–599 之间" }
        require(body.isEmpty() || (status >= 200 && status !in setOf(204, 205, 304))) { "此状态码不允许响应正文" }
        require(Charsets.UTF_8.newEncoder().canEncode(body)) { "响应正文含有无效 Unicode 字符" }
        for (header in headers) {
            require(token.matches(header.name)) { "响应头名称无效" }
            require(header.value.all { it == '\t' || it.code in 32..126 }) { "响应头值含有无效字符" }
        }
        val contentTypes = headers.filter { it.name.equals("Content-Type", true) }
        require(contentTypes.size <= 1) { "Content-Type 只能设置一次" }
        contentTypes.singleOrNull()?.let {
            val type = requireNotNull(it.value.toMediaTypeOrNull()) { "Content-Type 无效" }
            val charset = type.parameter("charset")
            require(charset == null || charset.equals("utf-8", true)) { "响应正文使用 UTF-8，请调整 Content-Type" }
            if (body.isNotEmpty() && (type.subtype == "json" || type.subtype.endsWith("+json"))) {
                try {
                    Json.parseToJsonElement(body)
                } catch (_: IllegalArgumentException) {
                    throw IllegalArgumentException("响应正文不是有效的 JSON")
                }
            }
        }
        val lengths = headers.filter { it.name.equals("Content-Length", true) }
        require(lengths.size <= 1 && lengths.all { it.value.toLongOrNull() == body.toByteArray().size.toLong() }) {
            "Content-Length 须等于 UTF-8 正文长度"
        }
    }
}
