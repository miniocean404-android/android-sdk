package com.miniocean404.sdk.fileserver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeTest {
    @Test
    fun `解析普通闭区间`() {
        assertEquals(RangeResult.Satisfiable(0, 99), parseRange("bytes=0-99", 1000))
    }

    @Test
    fun `解析开放结尾区间`() {
        assertEquals(RangeResult.Satisfiable(500, 999), parseRange("bytes=500-", 1000))
    }

    @Test
    fun `解析后缀区间`() {
        assertEquals(RangeResult.Satisfiable(900, 999), parseRange("bytes=-100", 1000))
    }

    @Test
    fun `多区间与越界返回不可满足`() {
        assertEquals(RangeResult.Unsatisfiable, parseRange("bytes=0-10,20-30", 1000))
        assertEquals(RangeResult.Unsatisfiable, parseRange("bytes=1000-", 1000))
        assertEquals(RangeResult.Unsatisfiable, parseRange("bytes=abc-def", 1000))
    }

    @Test
    fun `未请求区间`() {
        assertEquals(RangeResult.NotRequested, parseRange(null, 100))
    }

    @Test
    fun `中文附件名提供 ASCII 回退`() {
        val header = contentDisposition("报告 2026.txt")
        assertTrue(header.contains("filename*=UTF-8''"))
        assertTrue(header.contains("%E6%8A%A5%E5%91%8A"))
    }
}
