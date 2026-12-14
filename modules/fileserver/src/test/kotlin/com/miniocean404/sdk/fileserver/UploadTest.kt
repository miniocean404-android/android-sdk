package com.miniocean404.sdk.fileserver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

class UploadTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `超过上限的声明长度被提前拒绝`() {
        val directory = temporaryFolder.newFolder()
        val result =
            receiveUpload(
                source = ByteArrayInputStream(ByteArray(10)),
                targetDirectory = directory,
                fileName = "big.bin",
                maxBytes = 5,
                declaredLength = 10,
            )
        assertTrue(result is UploadResult.TooLarge)
        assertEquals(0, directory.listFiles()?.size ?: 0)
    }

    @Test
    fun `流式写入超过上限时删除半成品`() {
        val directory = temporaryFolder.newFolder()
        val result =
            receiveUpload(
                source = ByteArrayInputStream(ByteArray(20)),
                targetDirectory = directory,
                fileName = "big.bin",
                maxBytes = 10,
                declaredLength = -1,
            )
        assertTrue(result is UploadResult.TooLarge)
        assertEquals(0, directory.listFiles()?.size ?: 0)
    }

    @Test
    fun `正常上传只留下最终文件`() {
        val directory = temporaryFolder.newFolder()
        val result =
            receiveUpload(
                source = ByteArrayInputStream("hello".toByteArray()),
                targetDirectory = directory,
                fileName = "a.txt",
                maxBytes = 1024,
                declaredLength = 5,
            )
        assertTrue(result is UploadResult.Written)
        assertEquals("hello", java.io.File(directory, "a.txt").readText())
        assertEquals(1, directory.listFiles()?.size ?: 0)
    }

    @Test
    fun `解析上传上限的人类可读单位`() {
        assertEquals(4L * 1024 * 1024 * 1024, parseByteSize("4GB"))
        assertEquals(512L * 1024 * 1024, parseByteSize("512 mb"))
        assertEquals(1024L, parseByteSize("1024"))
        assertEquals(null, parseByteSize("abc"))
    }
}
