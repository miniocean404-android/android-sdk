package com.miniocean404.sdk.fileserver

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordTest {
    @Test
    fun `正确密码通过校验`() {
        val digest = hashPassword("correct horse", ByteArray(16) { it.toByte() })
        assertTrue(verifyPassword("correct horse", digest))
    }

    @Test
    fun `错误密码被拒绝`() {
        val digest = hashPassword("correct horse", ByteArray(16) { it.toByte() })
        assertFalse(verifyPassword("wrong", digest))
        assertFalse(verifyPassword("", digest))
    }

    @Test
    fun `未启用密码时放行`() {
        assertTrue(verifyPassword("anything", null))
    }

    @Test
    fun `损坏摘要不会放行`() {
        assertFalse(verifyPassword("anything", PasswordDigest("bad", "bad")))
    }

    @Test
    fun `相同密码生成不同盐摘要`() {
        val first = hashPassword("same", ByteArray(16) { 1 })
        val second = hashPassword("same", ByteArray(16) { 2 })
        assertFalse(first.hashBase64 == second.hashBase64)
        assertTrue(verifyPassword("same", first))
        assertTrue(verifyPassword("same", second))
    }
}
