package com.miniocean404.sdk.debugkit.core.mock

import org.junit.Assert.assertThrows
import org.junit.Test

class MockRuleTest {
    @Test
    fun rejectsInvalidMatchHeadersStatusAndResponseBeforeSaving() {
        val rule = MockRule("r", "one", "dev", MockPattern("GET"), MockPattern("api.example"), MockPattern("/"))
        val json = listOf(MockHeader("Content-Type", "application/json"))
        rule.copy(headers = json, body = """{"items":[]}""").validate()
        for (invalid in listOf(
            rule.copy(path = MockPattern("(", MockMatch.REGEX)),
            rule.copy(status = 700),
            rule.copy(status = 204, body = "nonempty"),
            rule.copy(headers = listOf(MockHeader("X-Test", "a\r\nb"))),
            rule.copy(headers = listOf(MockHeader("Content-Length", "7")), body = "é"),
            rule.copy(headers = json, body = "not json"),
        )) {
            assertThrows(IllegalArgumentException::class.java, invalid::validate)
        }
    }
}
