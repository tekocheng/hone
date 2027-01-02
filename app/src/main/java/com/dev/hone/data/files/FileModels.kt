package com.dev.hone.data.files

import androidx.compose.runtime.Immutable

enum class FileSortBy(val label: String) {
    NAME("Name"),
    TYPE("Type"),
    SIZE("Size"),
    MODIFIED("Modified"),
}

enum class SortOrder(val label: String) {
    ASC("Ascending"),
    DESC("Descending"),
}

enum class FileAccessBackend(val label: String) {
    DIRECT("Direct"),
    SHELL("Root / Shizuku"),
}

@Immutable
data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean = false,
    val symlinkTarget: String = "",
    val sizeBytes: Long = 0L,
    val lastModifiedMs: Long = 0L,
    val permissions: String = "",
    val octalMode: String = "",
    val owner: String = "",
    val group: String = "",
) {
    val isHidden: Boolean get() = name.startsWith(".")
    val extension: String
        get() {
            if (isDirectory) return ""
            val idx = name.lastIndexOf('.')
            return if (idx > 0 && idx < name.length - 1) name.substring(idx + 1).lowercase() else ""
        }
}

@Immutable
data class FileProperties(
    val entry: FileEntry,
    val seLinuxContext: String = "",
    val itemCount: Int? = null,
    val backend: FileAccessBackend = FileAccessBackend.DIRECT,
)

@Immutable
data class StorageVolumeInfo(
    val path: String,
    val totalBytes: Long,
    val freeBytes: Long,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

enum class FileClipboardMode(val label: String) {
    COPY("Copy"),
    MOVE("Move"),
}

@Immutable
data class FileClipboard(
    val mode: FileClipboardMode,
    val sourcePaths: List<String>,
)

@Immutable
data class DirectoryListing(
    val path: String = FileManagerEngine.INTERNAL_STORAGE_PATH,
    val entries: List<FileEntry> = emptyList(),
    val backend: FileAccessBackend = FileAccessBackend.DIRECT,
    val loaded: Boolean = false,
    val error: String = "",
)

@Immutable
data class FolderBookmark(
    val label: String,
    val path: String,
)

@Immutable
data class ZipBrowseContext(
    val archivePath: String,
    val archiveName: String,
    val innerPath: String = "",
    val useShell: Boolean = false,
    val resolvedLocalPath: String? = null,
    val isStagedCopy: Boolean = false,
)

@Immutable
data class TextEditorChunk(
    val id: Long,
    val text: String,
    val startLine: Int,
    val lineCount: Int,
    val joinsNextWithoutNewline: Boolean = false,
)

@Immutable
data class FileBrowserTab(
    val id: Long,
    val path: String = FileManagerEngine.INTERNAL_STORAGE_PATH,
    val zipContext: ZipBrowseContext? = null,
) {
    val label: String
        get() = when {
            zipContext != null -> zipContext.archiveName
            path == FileManagerEngine.INTERNAL_STORAGE_PATH -> "Internal"
            else -> FileManagerEngine.defaultBookmarkLabel(path)
        }
}
