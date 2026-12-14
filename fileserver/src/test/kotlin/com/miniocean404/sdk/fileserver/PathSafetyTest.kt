package com.miniocean404.sdk.fileserver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PathSafetyTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun volumes(): List<StorageVolume> {
        val primary = temporaryFolder.newFolder("primary")
        return listOf(StorageVolume("primary", "内部存储", primary))
    }

    @Test
    fun `合法路径解析到存储卷内部`() {
        val volumes = volumes()
        val result = resolveRequestPath("/primary/Download/a.txt", volumes)
        assertTrue(result is PathResolution.Allowed)
        assertEquals(
            File(volumes.first().root, "Download/a.txt").canonicalPath,
            (result as PathResolution.Allowed).file.canonicalPath,
        )
    }

    @Test
    fun `拒绝目录穿越`() {
        val volumes = volumes()
        listOf(
            "/primary/../outside.txt",
            "/primary/Download/../../outside.txt",
            "/primary/%2e%2e/outside.txt",
            "/primary/Download/%2E%2E/%2E%2E/etc/passwd",
        ).forEach { path ->
            assertEquals(path, RejectReason.Traversal, (resolveRequestPath(path, volumes) as PathResolution.Rejected).reason)
        }
    }

    @Test
    fun `拒绝非法百分号编码与控制字符`() {
        val volumes = volumes()
        assertEquals(
            RejectReason.InvalidEncoding,
            (resolveRequestPath("/primary/%E0%A4%A", volumes) as PathResolution.Rejected).reason,
        )
        assertEquals(
            RejectReason.Traversal,
            (resolveRequestPath("/primary/a%00b", volumes) as PathResolution.Rejected).reason,
        )
    }

    @Test
    fun `拒绝未知存储卷`() {
        val volumes = volumes()
        assertEquals(
            RejectReason.UnknownVolume,
            (resolveRequestPath("/data/secret", volumes) as PathResolution.Rejected).reason,
        )
    }

    @Test
    fun `符号链接逃逸被拒绝`() {
        val volumes = volumes()
        val outside = temporaryFolder.newFolder("outside")
        val link = File(volumes.first().root, "escape")
        val created =
            runCatching {
                java.nio.file.Files
                    .createSymbolicLink(link.toPath(), outside.toPath())
            }.isSuccess
        if (!created) {
            org.junit.Assume.assumeTrue("当前系统不允许创建符号链接，跳过", false)
        }
        val result = resolveRequestPath("/primary/escape/secret.txt", volumes)
        assertTrue(result is PathResolution.Rejected)
    }

    @Test
    fun `文件名规范化拒绝路径分隔符与保留字符`() {
        assertEquals("normal.txt", sanitizeEntryName("  normal.txt "))
        listOf("../x", "a/b", "a\\b", "a:b", "a?b", "a*b", "", ".", "..", ".hidden.").forEach {
            assertNull(it, sanitizeEntryName(it))
        }
    }

    @Test
    fun `根路径本身不通过卷校验`() {
        val volumes = volumes()
        assertTrue(resolveRequestPath("/", volumes) is PathResolution.Rejected)
    }

    @Test
    fun `Windows 风格分隔符按分隔符处理`() {
        val volumes = volumes()
        val result = resolveRequestPath("/primary/a%5Cb.txt", volumes)
        assertTrue(result is PathResolution.Allowed)
        assertEquals(listOf("a", "b.txt"), (result as PathResolution.Allowed).segments)
    }

    @Test
    fun `根目录判断对同级路径返回 false`() {
        val root = temporaryFolder.newFolder("root")
        val sibling = temporaryFolder.newFile("root-sibling.txt")
        assertFalse(isWithinRoot(root, sibling))
    }
}
