package com.miniocean404.sdk.fileserver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConflictPolicyTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `目标不存在时直接写入`() {
        val directory = temporaryFolder.newFolder()
        val result = resolveConflict(directory, "a.txt", null)
        assertTrue(result is ConflictResolution.Write)
        assertEquals("a.txt", (result as ConflictResolution.Write).file.name)
    }

    @Test
    fun `未选择策略时返回冲突`() {
        val directory = temporaryFolder.newFolder()
        File(directory, "a.txt").writeText("old")
        assertEquals(ConflictResolution.Conflict, resolveConflict(directory, "a.txt", null))
    }

    @Test
    fun `覆盖策略保留原文件名`() {
        val directory = temporaryFolder.newFolder()
        File(directory, "a.txt").writeText("old")
        val result = resolveConflict(directory, "a.txt", ConflictPolicy.Overwrite)
        assertEquals("a.txt", (result as ConflictResolution.Write).file.name)
    }

    @Test
    fun `重命名策略生成递增名称`() {
        val directory = temporaryFolder.newFolder()
        File(directory, "a.txt").writeText("old")
        File(directory, "a (1).txt").writeText("old")
        val result = resolveConflict(directory, "a.txt", ConflictPolicy.Rename)
        assertEquals("a (2).txt", (result as ConflictResolution.Write).file.name)
    }

    @Test
    fun `无扩展名文件也能递增`() {
        val directory = temporaryFolder.newFolder()
        File(directory, "README").writeText("old")
        val result = resolveConflict(directory, "README", ConflictPolicy.Rename)
        assertEquals("README (1)", (result as ConflictResolution.Write).file.name)
    }

    @Test
    fun `跳过策略不创建目标`() {
        val directory = temporaryFolder.newFolder()
        File(directory, "a.txt").writeText("old")
        assertEquals(ConflictResolution.Skipped, resolveConflict(directory, "a.txt", ConflictPolicy.Skip))
    }

    @Test
    fun `重命名目标已存在时拒绝`() {
        val directory = temporaryFolder.newFolder()
        val source = File(directory, "a.txt").apply { writeText("x") }
        val target = File(directory, "b.txt").apply { writeText("y") }
        assertTrue(!canRenameTo(source, target))
    }
}
