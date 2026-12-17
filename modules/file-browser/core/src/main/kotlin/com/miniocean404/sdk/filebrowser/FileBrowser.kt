package com.miniocean404.sdk.filebrowser

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

public class FileEntry(
    public val uri: Uri,
    public val name: String,
    public val mimeType: String,
    public val sizeBytes: Long? = null,
    public val modifiedMillis: Long? = null,
    public val canCreate: Boolean = false,
    public val parents: List<FileEntry> = emptyList(),
) {
    public val isDirectory: Boolean get() = mimeType == Document.MIME_TYPE_DIR
    public val extension: String get() = name.substringAfterLast('.', "").lowercase()
}

/** 只查询调用方提供的 SAF 树。目录 ID 由提供方定义，不能当作路径拼接。 */
public class FileBrowser(
    private val resolver: ContentResolver,
) {
    public suspend fun root(tree: Uri): FileEntry =
        withContext(Dispatchers.IO) {
            require(tree.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(tree)) { "请选择有效的文件夹" }
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val root = query(uri, emptyList()).singleOrNull()
            if (root == null || !root.isDirectory || root.uri != uri) throw IOException("无法读取所选目录，请重新选择文件夹")
            root
        }

    public suspend fun list(
        directory: FileEntry,
        recursive: Boolean = false,
    ): List<FileEntry> =
        withContext(Dispatchers.IO) {
            require(directory.isDirectory) { "请选择文件夹" }
            val result = mutableListOf<FileEntry>()
            val queue = ArrayDeque<FileEntry>()
            val seen = (directory.parents + directory).mapTo(hashSetOf()) { it.uri }
            queue.add(directory)
            while (queue.isNotEmpty()) {
                ensureActive()
                val parent = queue.removeFirst()
                val uri = DocumentsContract.buildChildDocumentsUriUsingTree(parent.uri, DocumentsContract.getDocumentId(parent.uri))
                for (child in query(uri, parent.parents + parent)) {
                    if (!seen.add(child.uri)) continue
                    result.add(child)
                    if (recursive && child.isDirectory) queue.add(child)
                }
            }
            result
        }

    public suspend fun createFolder(
        directory: FileEntry,
        name: String,
    ): Uri =
        withContext(Dispatchers.IO) {
            require(directory.isDirectory && directory.canCreate) { "该目录不支持新建文件夹" }
            val validName = validateFolderName(name)
            DocumentsContract.createDocument(resolver, directory.uri, Document.MIME_TYPE_DIR, validName)
                ?: throw IOException("创建失败，请检查目录写入权限和可用空间")
        }

    private suspend fun query(
        uri: Uri,
        parents: List<FileEntry>,
    ): List<FileEntry> {
        val cursor =
            resolver.query(uri, columns, null, null, null)
                ?: throw IOException("文件提供方未返回数据，请刷新重试")
        return cursor.use {
            val rows = mutableListOf<FileEntry>()
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = it.required(Document.COLUMN_DOCUMENT_ID)
                val type = it.required(Document.COLUMN_MIME_TYPE)
                val flags = it.number(Document.COLUMN_FLAGS)?.toInt() ?: 0
                rows.add(
                    FileEntry(
                        uri = DocumentsContract.buildDocumentUriUsingTree(uri, id),
                        name = it.required(Document.COLUMN_DISPLAY_NAME),
                        mimeType = type,
                        sizeBytes = it.number(Document.COLUMN_SIZE)?.takeIf { size -> size >= 0 },
                        modifiedMillis = it.number(Document.COLUMN_LAST_MODIFIED)?.takeIf { time -> time > 0 },
                        canCreate = flags and Document.FLAG_DIR_SUPPORTS_CREATE != 0,
                        parents = parents,
                    ),
                )
            }
            if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) throw IOException("文件仍在加载，请稍后刷新")
            if (it.extras.containsKey(DocumentsContract.EXTRA_ERROR)) throw IOException("文件提供方读取失败，请刷新重试")
            rows
        }
    }
}

private val columns =
    arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED,
        Document.COLUMN_FLAGS,
    )

private fun Cursor.required(column: String): String =
    getString(getColumnIndexOrThrow(column))?.takeIf { it.isNotEmpty() } ?: throw IOException("文件提供方缺少字段 $column")

private fun Cursor.number(column: String): Long? = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let { getLong(it) }

internal fun validateFolderName(name: String): String {
    val value = name.trim()
    require(value.isNotEmpty() && value != "." && value != ".." && value.none { it == '/' || it == '\\' || it.isISOControl() }) {
        "请输入有效的文件夹名称，不能包含路径分隔符或控制字符"
    }
    return value
}
