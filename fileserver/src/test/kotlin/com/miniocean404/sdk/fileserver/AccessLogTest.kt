package com.miniocean404.sdk.fileserver

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessLogTest {
    @Test
    fun `日志只保留最近五百条`() {
        val store = AccessLogStore()
        repeat(520) { index ->
            store.append(AccessLogEntry(index.toLong(), "10.0.0.1", "GET", "/$index", 200))
        }
        val snapshot = store.snapshot()
        assertEquals(500, snapshot.size)
        assertEquals("/519", snapshot.first().path)
        assertEquals("/20", snapshot.last().path)
    }

    @Test
    fun `按 IP 路径 状态码与时间筛选`() {
        val entries =
            listOf(
                AccessLogEntry(1_700_000_000_000, "192.168.1.2", "GET", "/primary/a.txt", 200),
                AccessLogEntry(1_700_000_010_000, "10.0.0.5", "PUT", "/api/upload", 201),
                AccessLogEntry(1_700_000_020_000, "192.168.1.2", "GET", "/primary/missing", 404),
            )
        assertEquals(2, filterAccessLogs(entries, AccessLogFilter(ip = "192.168")).size)
        assertEquals(1, filterAccessLogs(entries, AccessLogFilter(path = "upload")).size)
        assertEquals(1, filterAccessLogs(entries, AccessLogFilter(statusCode = "404")).size)
        assertEquals(
            1,
            filterAccessLogs(
                entries,
                AccessLogFilter(
                    timeFrom = "2023-11-14T22:13:25Z",
                    timeTo = "2023-11-14T22:13:35Z",
                ),
            ).size,
        )
    }

    @Test
    fun `空筛选返回全部`() {
        val entries = listOf(AccessLogEntry(1, "ip", "GET", "/", 200))
        assertEquals(entries, filterAccessLogs(entries, AccessLogFilter()))
    }
}
