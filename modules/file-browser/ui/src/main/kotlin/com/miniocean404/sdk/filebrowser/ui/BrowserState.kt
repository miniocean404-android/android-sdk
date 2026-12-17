package com.miniocean404.sdk.filebrowser.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.miniocean404.sdk.filebrowser.FileBrowser
import com.miniocean404.sdk.filebrowser.FileCategory
import com.miniocean404.sdk.filebrowser.FileEntry
import com.miniocean404.sdk.filebrowser.FileSort
import com.miniocean404.sdk.filebrowser.queryFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date

private val Context.browserPreferences by preferencesDataStore("sdk_file_browser")
private val favoritesKey = stringSetPreferencesKey("favorites")

internal enum class Page(
    val title: String,
) {
    Home("浏览"),
    Folder("我的手机"),
    Recent("最近"),
    Category("分类"),
    Search("搜索"),
    Favorites("收藏"),
}

internal enum class DocumentType(
    val label: String,
    vararg val extensions: String,
) {
    All("全部"),
    Doc("DOC", "doc", "docx"),
    Xls("XLS", "xls", "xlsx"),
    Pdf("PDF", "pdf"),
    Ppt("PPT", "ppt", "pptx"),
    Other("其他"),
    ;

    fun accepts(entry: FileEntry): Boolean =
        when (this) {
            All -> true
            Other -> entries.none { entry.extension in it.extensions }
            else -> entry.extension in extensions
        }
}

internal class BrowserState(
    private val context: Context,
) {
    private val browser = FileBrowser(context.contentResolver)
    var page by mutableStateOf(Page.Home)
        private set
    var directory by mutableStateOf<FileEntry?>(null)
        private set
    var root by mutableStateOf<FileEntry?>(null)
        private set
    var category by mutableStateOf<FileCategory?>(null)
    var query by mutableStateOf("")
    var documentType by mutableStateOf(DocumentType.All)
    var grid by mutableStateOf(false)
    var sort by mutableStateOf(FileSort.Name)
    var descending by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var creating by mutableStateOf(false)
    var revision by mutableIntStateOf(0)
    var favorites by mutableStateOf(emptySet<String>())
        private set
    var files by mutableStateOf(emptyList<FileEntry>())
        private set
    var selectedTree: Uri? = null
        private set
    var groups by mutableStateOf(emptyMap<String, List<FileEntry>>())
        private set
    private var loaded: Pair<Uri, Boolean>? = null

    val title: String get() = if (page == Page.Category) category!!.title else page.title
    val searchHints: Boolean get() = page == Page.Search && query.isBlank() && category == null
    val location: FileEntry? get() =
        when {
            page == Page.Home || searchHints -> null
            page == Page.Folder -> directory
            else -> root
        }

    fun show(
        next: Page,
        folder: FileEntry? = null,
        filter: FileCategory? = null,
    ) {
        if (next == page && folder == directory && filter == category) return
        val withinFolder = page == Page.Folder && next == Page.Folder
        page = next
        directory = folder
        category = filter
        query = ""
        documentType = DocumentType.All
        if (!withinFolder) {
            grid = next == Page.Recent || next == Page.Category
            sort = if (grid) FileSort.Modified else FileSort.Name
            descending = grid
        }
        groups = emptyMap()
        error = null
    }

    fun back(exit: () -> Unit) {
        val parent = directory?.parents?.lastOrNull()
        when {
            parent != null -> show(Page.Folder, parent)
            page != Page.Home -> show(Page.Home)
            else -> exit()
        }
    }

    suspend fun select(tree: Uri) {
        access {
            val entry = browser.root(tree)
            favorites =
                context.browserPreferences.data
                    .first()[favoritesKey]
                    .orEmpty()
            selectedTree = tree
            root = entry
            if (page == Page.Home || page == Page.Folder) show(Page.Folder, entry)
            refresh()
        }
    }

    fun refresh() {
        loaded = null
        revision++
    }

    suspend fun load() {
        val target = location ?: return
        val key = target.uri to (page != Page.Folder)
        if (loaded == key) return
        loaded = null
        files = emptyList()
        groups = emptyMap()
        access {
            files = browser.list(target, key.second)
            loaded = key
        }
    }

    suspend fun filter() {
        val target = location ?: return
        if (loaded != (target.uri to (page != Page.Folder))) return
        val byDate = page != Page.Folder && sort == FileSort.Modified
        groups =
            withContext(Dispatchers.Default) {
                val result =
                    files.queryFiles(query, category, sort, descending).filter {
                        when {
                            page == Page.Favorites -> it.uri.toString() in favorites
                            page == Page.Recent -> !it.isDirectory
                            category == FileCategory.Documents -> documentType.accepts(it)
                            else -> true
                        }
                    }
                if (result.isEmpty()) return@withContext emptyMap()
                if (!byDate) return@withContext mapOf("" to result)
                val date = DateFormat.getDateInstance()
                result.groupBy { entry -> entry.modifiedMillis?.let { date.format(Date(it)) } ?: "未知时间" }
            }
    }

    suspend fun favorite(entry: FileEntry) {
        val id = entry.uri.toString()
        access(showProgress = false) {
            favorites =
                context.browserPreferences
                    .edit { settings ->
                        val current = settings[favoritesKey].orEmpty()
                        settings[favoritesKey] = if (id in current) current - id else current + id
                    }[favoritesKey]
                    .orEmpty()
        }
    }

    suspend fun create(name: String) {
        val folder = directory ?: return
        creating = true
        try {
            access {
                browser.createFolder(folder, name)
                refresh()
            }
        } finally {
            creating = false
        }
    }

    private suspend fun access(
        showProgress: Boolean = true,
        action: suspend () -> Unit,
    ) {
        if (showProgress) loading = true
        error = null
        try {
            action()
        } catch (e: IOException) {
            error = e.message ?: "文件读取失败，请刷新重试"
        } catch (e: SecurityException) {
            error = "无法访问该目录，请重新授权或选择其他文件夹"
        } catch (e: IllegalArgumentException) {
            error = e.message ?: "文件无效，请重新选择目录"
        } catch (e: UnsupportedOperationException) {
            error = "文件提供方不支持此操作，请选择其他目录"
        } finally {
            if (showProgress) loading = false
        }
    }
}

internal val FileCategory.title: String
    get() =
        when (this) {
            FileCategory.Documents -> "文档"
            FileCategory.Images -> "图片"
            FileCategory.Videos -> "视频"
            FileCategory.Audio -> "音乐"
            FileCategory.Archives -> "压缩包"
            FileCategory.Packages -> "安装包"
            FileCategory.Folders -> "文件夹"
            FileCategory.Downloads -> "下载"
            FileCategory.Camera -> "相机"
            FileCategory.Screenshots -> "截屏录屏"
            FileCategory.Recordings -> "录音机"
        }
