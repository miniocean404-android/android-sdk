package com.miniocean404.sdk.filebrowser

import android.net.Uri
import android.provider.DocumentsContract.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class FileBrowserTest {
    @Test
    fun queryUsesSourceAndKeepsFoldersAheadOfDescendingFiles() {
        val root = FileEntry(Uri.EMPTY, "Download", Document.MIME_TYPE_DIR)
        val pdf = FileEntry(Uri.EMPTY, "Report.PDF", "application/octet-stream", 42, parents = listOf(root))
        val png = FileEntry(Uri.EMPTY, "Report.png", "image/png", 104)
        val entries = listOf(pdf, png, root)
        assertEquals(listOf(pdf), entries.queryFiles(" report ", FileCategory.Documents))
        assertEquals(listOf(pdf), entries.queryFiles(category = FileCategory.Downloads))
        assertEquals(listOf(root, png, pdf), entries.queryFiles(sort = FileSort.Size, descending = true))
        assertEquals(listOf(root), entries.queryFiles(category = FileCategory.Folders))
    }

    @Test
    fun folderNameIsASingleSegment() {
        assertEquals("照片 2026", validateFolderName(" 照片 2026 "))
        listOf("", " ", ".", "..", "a/b", "a\\b", "a\u0000b").forEach { name ->
            assertThrows(IllegalArgumentException::class.java) { validateFolderName(name) }
        }
    }
}
