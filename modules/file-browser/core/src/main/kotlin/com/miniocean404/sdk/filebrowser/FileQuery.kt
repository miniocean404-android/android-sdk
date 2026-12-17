package com.miniocean404.sdk.filebrowser

public enum class FileCategory {
    Documents,
    Images,
    Videos,
    Audio,
    Archives,
    Packages,
    Folders,
    Downloads,
    Camera,
    Screenshots,
    Recordings,
    ;

    public fun accepts(entry: FileEntry): Boolean {
        if (entry.isDirectory) return this == Folders
        val ext = entry.extension
        return when (this) {
            Documents -> {
                entry.mimeType.startsWith("text/") || ext in documents || entry.mimeType == "application/pdf"
            }

            Images -> {
                entry.mimeType.startsWith("image/") || ext in images
            }

            Videos -> {
                entry.mimeType.startsWith("video/") || ext in videos
            }

            Audio -> {
                entry.mimeType.startsWith("audio/") || ext in audio
            }

            Archives -> {
                ext in archives
            }

            Packages -> {
                ext == "apk" || entry.mimeType == "application/vnd.android.package-archive"
            }

            Folders -> {
                false
            }

            Downloads -> {
                entry.from("download", "downloads", "下载")
            }

            Camera -> {
                entry.from("camera", "相机")
            }

            Screenshots -> {
                entry.from("screenshots", "screenrecordings", "screenshots_and_screenrecordings", "截屏录屏") ||
                    entry.name.startsWith("Screenshot", true) || entry.name.startsWith("Screenrecorder", true)
            }

            Recordings -> {
                entry.from("recordings", "recorder", "sound_recorder", "录音")
            }
        }
    }
}

private fun FileEntry.from(vararg names: String): Boolean = parents.any { it.name.lowercase() in names }

private val documents = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "pdf", "txt", "md", "csv", "rtf", "odt", "epub")
private val images = setOf("png", "jpg", "jpeg", "webp", "heic", "gif", "avif", "bmp")
private val videos = setOf("mov", "mkv", "webm", "mp4", "avi", "3gp")
private val audio = setOf("mp3", "aac", "flac", "ogg", "m4a", "wav")
private val archives = setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz")

public enum class FileSort { Name, Size, Modified, Type }

public fun Iterable<FileEntry>.queryFiles(
    query: String = "",
    category: FileCategory? = null,
    sort: FileSort = FileSort.Name,
    descending: Boolean = false,
): List<FileEntry> {
    val term = query.trim()
    val ordering: Comparator<FileEntry> =
        when (sort) {
            FileSort.Name -> compareBy<FileEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
            FileSort.Size -> compareBy { it.sizeBytes }
            FileSort.Modified -> compareBy { it.modifiedMillis }
            FileSort.Type -> compareBy { it.extension }
        }
    return filter { it.name.contains(term, ignoreCase = true) && category?.accepts(it) != false }
        .sortedWith(
            compareByDescending<FileEntry> { it.isDirectory }
                .then(if (descending) ordering.reversed() else ordering)
                .thenBy { it.name },
        )
}
