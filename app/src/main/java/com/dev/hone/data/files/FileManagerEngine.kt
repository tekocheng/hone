package com.dev.hone.data.files

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dev.hone.data.shell.ShellRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermission
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object FileManagerEngine {
    const val INTERNAL_STORAGE_PATH = "/storage/emulated/0"
    const val MAX_TEXT_EDITOR_BYTES = 1024 * 1024
    const val MAX_STAGE_SHARE_BYTES = 50L * 1024L * 1024L
    const val MAX_STAGE_ZIP_BROWSE_BYTES = 100L * 1024L * 1024L
    const val MAX_ZIP_EXTRACT_BYTES = 512L * 1024L * 1024L
    const val EDITOR_MIN_FONT_SP = 8f
    const val EDITOR_MAX_FONT_SP = 24f
    const val EDITOR_DEFAULT_FONT_SP = 12f
    const val MAX_FILE_TABS = 8

    private val OCTAL_MODE_RE = Regex("^[0-7]{3,4}$")
    private val TIMESTAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
    private val PROTECTED_PATHS = setOf(
        "/",
        "/system",
        "/data",
        "/vendor",
        "/product",
        "/system_ext",
        "/odm",
        "/proc",
        "/sys",
        "/dev",
        "/apex",
        "/storage",
        "/storage/emulated",
        "/storage/emulated/0",
        "/sdcard",
    )

    private val TEXT_EXTENSIONS = setOf(
        "txt", "log", "md", "json", "xml", "yml", "yaml", "toml", "ini", "cfg", "conf", "prop",
        "sh", "bash", "zsh", "rc", "kt", "kts", "java", "py", "js", "ts", "css", "html", "htm",
        "c", "h", "cpp", "hpp", "rs", "go", "gradle", "properties", "csv", "tsv", "env", "gitignore",
    )

    fun isLikelyTextFile(entry: FileEntry): Boolean {
        if (entry.isDirectory) return false
        val ext = entry.extension
        if (ext in TEXT_EXTENSIONS) return true
        val lower = entry.name.lowercase(Locale.US)
        return lower == "build.prop" || lower == "hosts" || lower == "fstab" || lower == "makefile" || lower == "readme"
    }

    fun normalizePath(raw: String): String {
        if (raw.isEmpty()) return "/"
        require(!raw.contains('\u0000') && !raw.contains('\n') && !raw.contains('\r')) {
            "Path contains illegal control characters."
        }
        val parts = ArrayDeque<String>()
        for (segment in raw.split('/')) {
            when {
                segment.isEmpty() || segment == "." -> Unit
                segment == ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return if (parts.isEmpty()) "/" else "/" + parts.joinToString("/")
    }

    fun parentPath(path: String): String {
        val norm = normalizePath(path)
        if (norm == "/") return "/"
        val idx = norm.lastIndexOf('/')
        return if (idx <= 0) "/" else norm.substring(0, idx)
    }

    fun childPath(parentDir: String, name: String): String {
        require(isValidEntryName(name)) { "Invalid file or folder name." }
        val base = normalizePath(parentDir)
        return if (base == "/") "/$name" else "$base/$name"
    }

    fun isValidEntryName(name: String): Boolean {
        if (name.isEmpty() || name == "." || name == "..") return false
        return name.none { it == '/' || it == '\u0000' || it == '\n' || it == '\r' }
    }

    fun isProtectedPath(path: String): Boolean = normalizePath(path) in PROTECTED_PATHS

    fun isDescendantOrSame(sourcePath: String, destDir: String): Boolean {
        val src = normalizePath(sourcePath)
        val dst = normalizePath(destDir)
        return dst == src || dst.startsWith(if (src == "/") "/" else "$src/")
    }

    fun parseOctalMode(raw: String): Int? {
        val clean = raw.trim()
        if (!OCTAL_MODE_RE.matches(clean)) return null
        return clean.toIntOrNull(8)
    }

    fun formatOctalMode(modeInt: Int): String =
        String.format(Locale.US, "%04o", modeInt and 0xFFF)

    fun octalToSymbolic(modeInt: Int, isDir: Boolean): String {
        val sb = StringBuilder(10)
        sb.append(if (isDir) 'd' else '-')
        sb.append(if ((modeInt and 0x100) != 0) 'r' else '-')
        sb.append(if ((modeInt and 0x080) != 0) 'w' else '-')
        val ownerExec = (modeInt and 0x040) != 0
        val suid = (modeInt and 0x800) != 0
        sb.append(when {
            suid && ownerExec -> 's'
            suid -> 'S'
            ownerExec -> 'x'
            else -> '-'
        })
        sb.append(if ((modeInt and 0x020) != 0) 'r' else '-')
        sb.append(if ((modeInt and 0x010) != 0) 'w' else '-')
        val groupExec = (modeInt and 0x008) != 0
        val sgid = (modeInt and 0x400) != 0
        sb.append(when {
            sgid && groupExec -> 's'
            sgid -> 'S'
            groupExec -> 'x'
            else -> '-'
        })
        sb.append(if ((modeInt and 0x004) != 0) 'r' else '-')
        sb.append(if ((modeInt and 0x002) != 0) 'w' else '-')
        val otherExec = (modeInt and 0x001) != 0
        val sticky = (modeInt and 0x200) != 0
        sb.append(when {
            sticky && otherExec -> 't'
            sticky -> 'T'
            otherExec -> 'x'
            else -> '-'
        })
        return sb.toString()
    }

    fun breadcrumbSegments(path: String): List<Pair<String, String>> {
        val norm = normalizePath(path)
        if (norm == "/") return listOf("/" to "/")
        val result = mutableListOf("/" to "/")
        val acc = StringBuilder()
        for (part in norm.removePrefix("/").split('/')) {
            acc.append('/').append(part)
            result += part to acc.toString()
        }
        return result
    }

    fun sortEntries(entries: List<FileEntry>, sortBy: FileSortBy, order: SortOrder): List<FileEntry> {
        val itemOrder = when (sortBy) {
            FileSortBy.TYPE -> {
                val extCmp = compareBy<FileEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.extension }
                compareBy<FileEntry> { it.extension.isEmpty() }
                    .then(if (order == SortOrder.ASC) extCmp else extCmp.reversed())
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            }
            FileSortBy.NAME -> {
                val cmp = compareBy<FileEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
                if (order == SortOrder.ASC) cmp else cmp.reversed()
            }
            FileSortBy.SIZE -> {
                val cmp = compareBy<FileEntry> { it.sizeBytes }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                if (order == SortOrder.ASC) cmp else cmp.reversed()
            }
            FileSortBy.MODIFIED -> {
                val cmp = compareBy<FileEntry> { it.lastModifiedMs }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                if (order == SortOrder.ASC) cmp else cmp.reversed()
            }
        }
        return entries.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.then(itemOrder))
    }

    fun defaultBookmarkLabel(path: String): String {
        val norm = normalizePath(path)
        return if (norm == "/") "Root /" else norm.substringAfterLast('/').ifBlank { norm }
    }

    fun encodeBookmarks(bookmarks: List<FolderBookmark>): String {
        val encoder = Base64.getEncoder()
        return bookmarks.mapNotNull { bm ->
            val norm = runCatching { normalizePath(bm.path) }.getOrNull() ?: return@mapNotNull null
            val label = bm.label.trim().ifBlank { defaultBookmarkLabel(norm) }
            val bLabel = encoder.encodeToString(label.toByteArray(Charsets.UTF_8))
            val bPath = encoder.encodeToString(norm.toByteArray(Charsets.UTF_8))
            "$bLabel\t$bPath"
        }.joinToString("\n")
    }

    fun decodeBookmarks(raw: String): List<FolderBookmark> {
        if (raw.isBlank()) return emptyList()
        val decoder = Base64.getDecoder()
        val seen = HashSet<String>()
        val out = mutableListOf<FolderBookmark>()
        for (line in raw.lineSequence()) {
            val tab = line.indexOf('\t')
            if (tab <= 0 || tab + 1 >= line.length) continue
            val label = runCatching {
                String(decoder.decode(line.substring(0, tab)), Charsets.UTF_8)
            }.getOrNull()?.trim().orEmpty()
            val path = runCatching {
                normalizePath(String(decoder.decode(line.substring(tab + 1)), Charsets.UTF_8))
            }.getOrNull() ?: continue
            if (seen.add(path)) {
                out += FolderBookmark(
                    label = label.ifBlank { defaultBookmarkLabel(path) },
                    path = path,
                )
            }
        }
        return out
    }

    fun splitTextIntoChunks(
        content: String,
        maxLinesPerChunk: Int = 35,
        maxCharsPerChunk: Int = 3_072,
    ): List<TextEditorChunk> {
        if (content.isEmpty()) {
            return listOf(TextEditorChunk(id = 0L, text = "", startLine = 1, lineCount = 1))
        }
        val out = ArrayList<TextEditorChunk>()
        var chunkId = 0L
        var curStart = 0
        var curLine = 1
        var chunkStartLine = 1
        var linesInChunk = 0
        var i = 0
        val len = content.length
        while (i < len) {
            val ch = content[i]
            if (ch == '\n') {
                linesInChunk++
                val chunkLen = i - curStart
                val hasMore = i + 1 < len
                if ((linesInChunk >= maxLinesPerChunk || chunkLen >= maxCharsPerChunk) && hasMore) {
                    out += TextEditorChunk(
                        id = chunkId++,
                        text = content.substring(curStart, i),
                        startLine = chunkStartLine,
                        lineCount = linesInChunk,
                        joinsNextWithoutNewline = false,
                    )
                    curLine += linesInChunk
                    chunkStartLine = curLine
                    linesInChunk = 0
                    curStart = i + 1
                }
                i++
            } else if (i - curStart >= maxCharsPerChunk) {
                val seg = content.substring(curStart, i)
                out += TextEditorChunk(
                    id = chunkId++,
                    text = seg,
                    startLine = chunkStartLine,
                    lineCount = linesInChunk + 1,
                    joinsNextWithoutNewline = true,
                )
                curLine += linesInChunk
                chunkStartLine = curLine
                linesInChunk = 0
                curStart = i
            } else {
                i++
            }
        }
        if (curStart < len || out.isEmpty()) {
            val tail = content.substring(curStart)
            var tailLines = 1
            for (k in 0 until tail.length) {
                if (tail[k] == '\n') tailLines++
            }
            out += TextEditorChunk(
                id = chunkId++,
                text = tail,
                startLine = chunkStartLine,
                lineCount = tailLines,
                joinsNextWithoutNewline = false,
            )
        }
        return out
    }

    fun joinEditorChunks(chunks: List<TextEditorChunk>): String {
        if (chunks.isEmpty()) return ""
        val sb = StringBuilder(chunks.sumOf { it.text.length + 1 })
        chunks.forEachIndexed { idx, chunk ->
            sb.append(chunk.text)
            if (idx < chunks.lastIndex && !chunk.joinsNextWithoutNewline) {
                sb.append('\n')
            }
        }
        return sb.toString()
    }

    fun recomputeChunkLines(chunks: List<TextEditorChunk>): List<TextEditorChunk> {
        var line = 1
        return chunks.map { chunk ->
            var nl = 0
            for (k in 0 until chunk.text.length) {
                if (chunk.text[k] == '\n') nl++
            }
            val linesInText = nl + 1
            val start = line
            line += if (chunk.joinsNextWithoutNewline) nl else linesInText
            if (chunk.startLine == start && chunk.lineCount == linesInText) {
                chunk
            } else {
                chunk.copy(startLine = start, lineCount = linesInText)
            }
        }
    }

    fun findMatchingChunkIndices(chunks: List<TextEditorChunk>, query: String): List<Int> {
        if (query.isEmpty()) return emptyList()
        val matches = ArrayList<Int>()
        chunks.forEachIndexed { idx, chunk ->
            if (chunk.text.contains(query, ignoreCase = true)) {
                matches += idx
            }
        }
        return matches
    }

    fun maxChunkLineLength(chunks: List<TextEditorChunk>): Int {
        var best = 0
        var run = 0
        for (chunk in chunks) {
            for (ch in chunk.text) {
                if (ch == '\n') {
                    if (run > best) best = run
                    run = 0
                } else {
                    run++
                }
            }
            if (!chunk.joinsNextWithoutNewline) {
                if (run > best) best = run
                run = 0
            }
        }
        if (run > best) best = run
        return best
    }

    fun sanitizeZipEntryPath(raw: String): String? {
        if (raw.contains('\u0000') || raw.contains('\n') || raw.contains('\r')) return null
        val normalized = raw.replace('\\', '/').trim('/')
        if (normalized.isEmpty()) return ""
        val parts = ArrayList<String>()
        for (seg in normalized.split('/')) {
            when {
                seg.isEmpty() || seg == "." -> Unit
                seg == ".." -> return null
                else -> parts += seg
            }
        }
        return parts.joinToString("/")
    }

    fun zipBreadcrumbSegments(archiveName: String, innerPath: String): List<Pair<String, String>> {
        val normInner = sanitizeZipEntryPath(innerPath).orEmpty()
        if (normInner.isEmpty()) return listOf(archiveName to "")
        val result = mutableListOf(archiveName to "")
        val acc = StringBuilder()
        for (part in normInner.split('/')) {
            if (acc.isNotEmpty()) acc.append('/')
            acc.append(part)
            result += part to acc.toString()
        }
        return result
    }

    fun listZipDirectoryDirect(zipFile: File, innerPath: String = ""): DirectoryListing {
        val normInner = sanitizeZipEntryPath(innerPath)
            ?: return DirectoryListing(path = "", backend = FileAccessBackend.DIRECT, loaded = false, error = "Invalid archive path.")
        if (!zipFile.isFile) {
            return DirectoryListing(path = normInner, backend = FileAccessBackend.DIRECT, loaded = false, error = "ZIP archive not found.")
        }
        return runCatching {
            val prefix = if (normInner.isEmpty()) "" else "$normInner/"
            val children = LinkedHashMap<String, FileEntry>()
            ZipFile(zipFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val clean = sanitizeZipEntryPath(entry.name) ?: continue
                    if (clean.isEmpty()) continue
                    if (prefix.isNotEmpty() && !clean.startsWith(prefix)) continue
                    val rel = if (prefix.isEmpty()) clean else clean.removePrefix(prefix)
                    if (rel.isEmpty()) continue
                    val slashIdx = rel.indexOf('/')
                    val mtime = entry.time.takeIf { it > 0L } ?: 0L
                    if (slashIdx >= 0 || entry.isDirectory) {
                        val dirName = if (slashIdx >= 0) rel.substring(0, slashIdx) else rel
                        if (dirName.isEmpty()) continue
                        val dirPath = if (prefix.isEmpty()) dirName else "$prefix$dirName"
                        val existing = children[dirName]
                        if (existing == null || !existing.isDirectory) {
                            children[dirName] = FileEntry(
                                name = dirName,
                                path = dirPath,
                                isDirectory = true,
                                sizeBytes = 0L,
                                lastModifiedMs = mtime,
                            )
                        } else if (existing.lastModifiedMs <= 0L && mtime > 0L) {
                            children[dirName] = existing.copy(lastModifiedMs = mtime)
                        }
                    } else {
                        val filePath = if (prefix.isEmpty()) rel else "$prefix$rel"
                        if (children[rel]?.isDirectory != true) {
                            children[rel] = FileEntry(
                                name = rel,
                                path = filePath,
                                isDirectory = false,
                                sizeBytes = entry.size.coerceAtLeast(0L),
                                lastModifiedMs = mtime,
                            )
                        }
                    }
                }
            }
            DirectoryListing(
                path = normInner,
                entries = children.values.toList(),
                backend = FileAccessBackend.DIRECT,
                loaded = true,
            )
        }.getOrElse { err ->
            DirectoryListing(
                path = normInner,
                backend = FileAccessBackend.DIRECT,
                loaded = false,
                error = err.message?.takeIf { it.isNotBlank() } ?: "Could not read ZIP archive.",
            )
        }
    }

    fun readZipEntryTextDirect(zipFile: File, entryPath: String): Result<String> = runCatching {
        val target = sanitizeZipEntryPath(entryPath)?.takeIf { it.isNotEmpty() }
            ?: error("Invalid archive entry path.")
        require(zipFile.isFile) { "ZIP archive not found." }
        ZipFile(zipFile).use { zip ->
            val match = findZipEntry(zip, target) ?: error("Entry not found inside ZIP.")
            if (match.isDirectory) error("Cannot open a directory in text viewer.")
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            zip.getInputStream(match).use { input ->
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_TEXT_EDITOR_BYTES) {
                        error("File exceeds ${MAX_TEXT_EDITOR_BYTES / 1024} KiB viewer limit.")
                    }
                    out.write(buf, 0, n)
                }
            }
            val bytes = out.toByteArray()
            if (bytes.any { it == 0.toByte() }) {
                throw IllegalArgumentException("Binary file cannot be opened in the text viewer.")
            }
            bytes.toString(Charsets.UTF_8)
        }
    }

    fun extractZipEntriesDirect(zipFile: File, entryPaths: List<String>, destDir: File): Result<Int> = runCatching {
        require(zipFile.isFile) { "ZIP archive not found." }
        val cleanTargets = entryPaths.mapNotNull { sanitizeZipEntryPath(it)?.takeIf { p -> p.isNotEmpty() } }.distinct()
        require(cleanTargets.isNotEmpty()) { "Select at least one archive entry to extract." }
        if (Files.isSymbolicLink(destDir.toPath())) error("Refusing to extract through symlink destination.")
        if (destDir.exists() && !destDir.isDirectory) error("Destination exists and is not a folder.")
        destDir.mkdirs()
        val canonicalDest = destDir.canonicalPath + File.separator
        var extracted = 0
        var totalBytes = 0L
        val buffer = ByteArray(8192)
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val clean = sanitizeZipEntryPath(entry.name) ?: continue
                if (clean.isEmpty()) continue
                val matchedRoot = cleanTargets.firstOrNull { tgt ->
                    clean == tgt || clean.startsWith("$tgt/")
                } ?: continue
                val baseParent = matchedRoot.substringBeforeLast('/', "")
                val relOut = if (baseParent.isEmpty()) clean else clean.removePrefix("$baseParent/")
                if (relOut.isEmpty()) continue
                val outFile = File(destDir, relOut)
                val canonicalOut = outFile.canonicalPath
                if (canonicalOut != destDir.canonicalPath && !canonicalOut.startsWith(canonicalDest)) {
                    error("Blocked unsafe ZIP entry path: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                            while (true) {
                                val n = input.read(buffer)
                                if (n <= 0) break
                                totalBytes += n
                                if (totalBytes > MAX_ZIP_EXTRACT_BYTES) {
                                    error("ZIP extraction exceeded safety size cap.")
                                }
                                bos.write(buffer, 0, n)
                            }
                        }
                    }
                }
                extracted++
            }
        }
        if (extracted == 0) error("Selected entry was not found in archive.")
        extracted
    }

    private fun findZipEntry(zip: ZipFile, normalizedPath: String): ZipEntry? {
        zip.getEntry(normalizedPath)?.let { if (!it.isDirectory) return it }
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (!e.isDirectory && sanitizeZipEntryPath(e.name) == normalizedPath) return e
        }
        return null
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return ""
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIMESTAMP_FMT)
    }

    fun hasDirectStoragePermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
            val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
            read && write
        }

    fun isUnderInternalStorage(path: String): Boolean {
        val norm = normalizePath(path)
        return norm == INTERNAL_STORAGE_PATH ||
            norm.startsWith("$INTERNAL_STORAGE_PATH/") ||
            norm == "/sdcard" ||
            norm.startsWith("/sdcard/")
    }

    fun isAndroidRestrictedStoragePath(path: String): Boolean {
        val norm = normalizePath(path)
        val canonical = when {
            norm == "/sdcard" -> INTERNAL_STORAGE_PATH
            norm.startsWith("/sdcard/") -> INTERNAL_STORAGE_PATH + norm.removePrefix("/sdcard")
            else -> norm
        }
        return canonical == "$INTERNAL_STORAGE_PATH/Android/data" ||
            canonical.startsWith("$INTERNAL_STORAGE_PATH/Android/data/") ||
            canonical == "$INTERNAL_STORAGE_PATH/Android/obb" ||
            canonical.startsWith("$INTERNAL_STORAGE_PATH/Android/obb/")
    }

    fun isRestrictedInternalSubdir(path: String): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isAndroidRestrictedStoragePath(path)

    fun buildManageAllFilesIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun readInternalStorageInfo(): StorageVolumeInfo? = runCatching {
        val dir = File(INTERNAL_STORAGE_PATH)
        if (!dir.exists()) return@runCatching null
        val stat = StatFs(dir.absolutePath)
        StorageVolumeInfo(
            path = INTERNAL_STORAGE_PATH,
            totalBytes = stat.totalBytes,
            freeBytes = stat.availableBytes,
        )
    }.getOrNull()

    private fun stageBaseDir(context: Context): File =
        context.externalCacheDir ?: context.cacheDir

    private fun runShellStreamingCapture(
        script: String,
        timeoutSeconds: Long,
        maxLines: Int = 50_000,
    ): Pair<Int, List<String>> {
        val lines = ArrayList<String>()
        val rc = ShellRunner.runShellStreaming(
            script = script,
            onLine = { line ->
                synchronized(lines) {
                    if (lines.size < maxLines) lines.add(line)
                }
            },
            timeoutSeconds = timeoutSeconds,
        )
        return rc to synchronized(lines) { lines.toList() }
    }

    fun buildListDirectoryScript(path: String): String {
        val norm = normalizePath(path)
        val qDir = ShellRunner.shellQuote(norm)
        return """
            dir=$qDir
            if [ ! -e "${'$'}dir" ] && [ ! -L "${'$'}dir" ]; then
              echo "FM_ERR|Path does not exist."
              exit 2
            fi
            if [ ! -d "${'$'}dir" ]; then
              echo "FM_ERR|Path is not a directory."
              exit 2
            fi
            if [ ! -r "${'$'}dir" ] || [ ! -x "${'$'}dir" ]; then
              echo "FM_ERR|Permission denied."
              exit 2
            fi
            find "${'$'}dir/." -mindepth 1 -maxdepth 1 -exec stat -c 'FM_ITEM|%F|%s|%Y|%a|%A|%U|%G|%n' {} + 2>/dev/null
            rc=${'$'}?
            _pfx="${'$'}{dir%/}"
            for _s in "${'$'}_pfx"/.* "${'$'}_pfx"/*; do
              [ -L "${'$'}_s" ] || continue
              _base="${'$'}{_s##*/}"
              [ "${'$'}_base" = "." ] || [ "${'$'}_base" = ".." ] && continue
              _d=0
              [ -d "${'$'}_s" ] && _d=1
              _t="${'$'}(readlink "${'$'}_s" 2>/dev/null || true)"
              printf 'FM_LINK|%s|%s\nFM_LINK_TGT|%s\n' "${'$'}_d" "${'$'}_base" "${'$'}_t"
            done
            echo "FM_DONE|${'$'}rc"
        """.trimIndent()
    }

    fun parseListDirectoryLines(parentPath: String, lines: List<String>): DirectoryListing {
        val normParent = normalizePath(parentPath)
        val err = lines.firstOrNull { it.startsWith("FM_ERR|") }?.removePrefix("FM_ERR|")
        if (err != null) {
            return DirectoryListing(path = normParent, backend = FileAccessBackend.SHELL, loaded = false, error = err)
        }
        val doneLine = lines.lastOrNull { it.startsWith("FM_DONE|") }
        if (doneLine == null) {
            val detail = lines.firstOrNull { it.isNotBlank() }.orEmpty().ifBlank { "Directory listing failed." }
            return DirectoryListing(path = normParent, backend = FileAccessBackend.SHELL, loaded = false, error = detail)
        }
        val doneRc = doneLine.removePrefix("FM_DONE|").trim().toIntOrNull() ?: 1
        val entries = mutableListOf<FileEntry>()
        val linkInfo = HashMap<String, Pair<Boolean, String>>()
        var pendingLinkName: String? = null
        var pendingLinkIsDir = false
        for (line in lines) {
            when {
                line.startsWith("FM_ITEM|") -> {
                    val parts = line.split('|', limit = 9)
                    if (parts.size < 9) continue
                    val typeStr = parts[1].trim()
                    val size = parts[2].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    val mtimeSec = parts[3].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    val octalRaw = parts[4].trim()
                    val permStr = parts[5].trim()
                    val owner = parts[6].trim()
                    val group = parts[7].trim()
                    val rawFull = parts[8]
                    val name = rawFull.substringAfterLast('/')
                    if (name.isEmpty() || name == "." || name == "..") continue
                    val fullPath = if (normParent == "/") "/$name" else "$normParent/$name"
                    val isDir = typeStr.equals("directory", ignoreCase = true)
                    val isSym = typeStr.equals("symbolic link", ignoreCase = true)
                    entries += FileEntry(
                        name = name,
                        path = fullPath,
                        isDirectory = isDir,
                        isSymlink = isSym,
                        sizeBytes = if (isDir) 0L else size,
                        lastModifiedMs = mtimeSec * 1000L,
                        permissions = permStr,
                        octalMode = octalRaw.padStart(3, '0'),
                        owner = owner,
                        group = group,
                    )
                }
                line.startsWith("FM_LINK|") -> {
                    val parts = line.split('|', limit = 3)
                    if (parts.size == 3) {
                        pendingLinkIsDir = parts[1] == "1"
                        pendingLinkName = parts[2]
                    }
                }
                line.startsWith("FM_LINK_TGT|") -> {
                    val name = pendingLinkName
                    if (name != null) {
                        linkInfo[name] = pendingLinkIsDir to line.removePrefix("FM_LINK_TGT|")
                        pendingLinkName = null
                    }
                }
            }
        }
        val enriched = if (linkInfo.isEmpty()) {
            entries
        } else {
            entries.map { e ->
                val info = if (e.isSymlink) linkInfo[e.name] else null
                if (info != null) {
                    e.copy(
                        isDirectory = info.first,
                        symlinkTarget = info.second,
                        sizeBytes = if (info.first) 0L else e.sizeBytes,
                    )
                } else {
                    e
                }
            }
        }
        if (doneRc != 0 && enriched.isEmpty()) {
            return DirectoryListing(
                path = normParent,
                backend = FileAccessBackend.SHELL,
                loaded = false,
                error = "Permission denied or unable to read directory.",
            )
        }
        return DirectoryListing(
            path = normParent,
            entries = enriched,
            backend = FileAccessBackend.SHELL,
            loaded = true,
        )
    }

    private fun shouldPreferDirect(path: String, hasDirectStorage: Boolean, hasShell: Boolean): Boolean {
        val norm = normalizePath(path)
        if (!isUnderInternalStorage(norm)) return false
        if (hasShell && isRestrictedInternalSubdir(norm)) return false
        return hasDirectStorage
    }

    suspend fun listDirectory(
        path: String,
        hasShell: Boolean,
        hasDirectStorage: Boolean,
    ): DirectoryListing = withContext(Dispatchers.IO) {
        val norm = normalizePath(path)
        val tryDirect = shouldPreferDirect(norm, hasDirectStorage, hasShell)
        if (tryDirect) {
            val dir = File(norm)
            val directEntries = if (dir.isDirectory) {
                runCatching {
                    val out = ArrayList<FileEntry>()
                    Files.newDirectoryStream(dir.toPath()).use { stream ->
                        for (child in stream) {
                            val name = child.fileName?.toString().orEmpty()
                            if (name.isEmpty()) continue
                            val attrs = runCatching {
                                Files.readAttributes(child, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                            }.getOrNull() ?: continue
                            val isSym = attrs.isSymbolicLink
                            val isDir = if (isSym) runCatching { Files.isDirectory(child) }.getOrDefault(false) else attrs.isDirectory
                            val target = if (isSym) runCatching { Files.readSymbolicLink(child).toString() }.getOrDefault("") else ""
                            val fullPath = if (norm == "/") "/$name" else "$norm/$name"
                            out += FileEntry(
                                name = name,
                                path = fullPath,
                                isDirectory = isDir,
                                isSymlink = isSym,
                                symlinkTarget = target,
                                sizeBytes = if (isDir) 0L else attrs.size().coerceAtLeast(0L),
                                lastModifiedMs = attrs.lastModifiedTime().toMillis().coerceAtLeast(0L),
                            )
                        }
                    }
                    out
                }.getOrNull()
            } else {
                null
            }
            if (directEntries != null) {
                return@withContext DirectoryListing(
                    path = norm,
                    entries = directEntries,
                    backend = FileAccessBackend.DIRECT,
                    loaded = true,
                )
            }
        }
        if (hasShell) {
            val (_, lines) = runShellStreamingCapture(buildListDirectoryScript(norm), timeoutSeconds = 20L)
            return@withContext parseListDirectoryLines(norm, lines)
        }
        val errMsg = if (isUnderInternalStorage(norm) && !hasDirectStorage) {
            "Grant All Files Access or connect Root/Shizuku to browse internal storage."
        } else {
            "Root or Shizuku is required to browse $norm."
        }
        DirectoryListing(path = norm, backend = FileAccessBackend.DIRECT, loaded = false, error = errMsg)
    }

    suspend fun resolvesToDirectory(path: String, useShell: Boolean): Boolean = withContext(Dispatchers.IO) {
        val norm = normalizePath(path)
        if (!useShell) return@withContext File(norm).isDirectory
        val q = ShellRunner.shellQuote(norm)
        val (rc, _) = ShellRunner.runShellCaptureChecked("[ -d $q ]", timeoutSeconds = 5L)
        rc == 0
    }

    fun buildCreateScript(targetPath: String, isDirectory: Boolean): String {
        val q = ShellRunner.shellQuote(normalizePath(targetPath))
        return if (isDirectory) {
            """
                p=$q
                if [ -e "${'$'}p" ] || [ -L "${'$'}p" ]; then echo "Target already exists."; exit 1; fi
                mkdir -p "${'$'}p" 2>&1
            """.trimIndent()
        } else {
            """
                p=$q
                if [ -e "${'$'}p" ] || [ -L "${'$'}p" ]; then echo "Target already exists."; exit 1; fi
                : > "${'$'}p" 2>&1
            """.trimIndent()
        }
    }

    suspend fun createEntry(
        parentDir: String,
        name: String,
        isDirectory: Boolean,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidEntryName(name)) {
            return@withContext Result.failure(IllegalArgumentException("Name cannot be empty, '.', '..', or contain '/'."))
        }
        val target = childPath(parentDir, name)
        if (!useShell) {
            val f = File(target)
            if (f.exists()) return@withContext Result.failure(IllegalStateException("'$name' already exists."))
            val ok = runCatching { if (isDirectory) f.mkdir() else f.createNewFile() }.getOrDefault(false)
            if (ok) return@withContext Result.success(target)
            if (!hasShell) return@withContext Result.failure(IllegalStateException("Could not create '$name'."))
        }
        val (rc, lines) = ShellRunner.runShellCaptureChecked(buildCreateScript(target, isDirectory), timeoutSeconds = 10L)
        if (rc == 0) Result.success(target)
        else Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Create failed (exit $rc)."))
    }

    fun buildRenameScript(sourcePath: String, destPath: String): String {
        val qSrc = ShellRunner.shellQuote(normalizePath(sourcePath))
        val qDst = ShellRunner.shellQuote(normalizePath(destPath))
        return """
            src=$qSrc
            dst=$qDst
            if [ -e "${'$'}dst" ] || [ -L "${'$'}dst" ]; then echo "A file or folder with that name already exists."; exit 1; fi
            mv -- "${'$'}src" "${'$'}dst" 2>&1
        """.trimIndent()
    }

    suspend fun renameEntry(
        sourcePath: String,
        newName: String,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isValidEntryName(newName)) {
            return@withContext Result.failure(IllegalArgumentException("Name cannot be empty, '.', '..', or contain '/'."))
        }
        val src = normalizePath(sourcePath)
        if (isProtectedPath(src)) {
            return@withContext Result.failure(IllegalArgumentException("Protected system path cannot be renamed."))
        }
        val dst = childPath(parentPath(src), newName)
        if (src == dst) return@withContext Result.success(dst)
        if (!useShell) {
            val srcFile = File(src)
            val dstFile = File(dst)
            if (dstFile.exists()) return@withContext Result.failure(IllegalStateException("'$newName' already exists."))
            if (srcFile.renameTo(dstFile)) return@withContext Result.success(dst)
            if (!hasShell) return@withContext Result.failure(IllegalStateException("Could not rename '${srcFile.name}'."))
        }
        val (rc, lines) = ShellRunner.runShellCaptureChecked(buildRenameScript(src, dst), timeoutSeconds = 10L)
        if (rc == 0) Result.success(dst)
        else Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Rename failed (exit $rc)."))
    }

    fun buildDeleteScript(paths: List<String>): String {
        val safePaths = paths.map { normalizePath(it) }.filter { !isProtectedPath(it) }
        if (safePaths.isEmpty()) return "echo 'No deletable paths.'; exit 2"
        return buildString {
            appendLine("rc=0")
            for (p in safePaths) {
                val q = ShellRunner.shellQuote(p)
                appendLine("rm -rf -- $q 2>&1 || rc=1")
            }
            appendLine("exit \"\$rc\"")
        }.trimEnd()
    }

    suspend fun deleteEntries(
        paths: List<String>,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val normalized = paths.map { normalizePath(it) }.distinct()
        val blocked = normalized.firstOrNull { isProtectedPath(it) }
        if (blocked != null) {
            return@withContext Result.failure(IllegalArgumentException("Refusing to delete protected path: $blocked"))
        }
        if (normalized.isEmpty()) return@withContext Result.success(0)
        val remaining = if (!useShell) {
            val failed = mutableListOf<String>()
            for (p in normalized) {
                val f = File(p)
                val ok = if (runCatching { Files.isSymbolicLink(f.toPath()) }.getOrDefault(false)) {
                    f.delete()
                } else {
                    f.deleteRecursively()
                }
                if (!ok && f.exists()) {
                    if (!hasShell) return@withContext Result.failure(IllegalStateException("Could not delete ${f.name}."))
                    failed += p
                }
            }
            if (failed.isEmpty()) return@withContext Result.success(normalized.size)
            failed
        } else {
            normalized
        }
        val (rc, lines) = ShellRunner.runShellCaptureChecked(buildDeleteScript(remaining), timeoutSeconds = 30L)
        if (rc == 0) Result.success(normalized.size)
        else Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Delete failed (exit $rc)."))
    }

    fun buildTransferScript(sourcePaths: List<String>, destDir: String, move: Boolean): String {
        val normDest = normalizePath(destDir)
        val qDest = ShellRunner.shellQuote(normDest)
        val destIsFuse = isUnderInternalStorage(normDest)
        // FUSE /sdcard rejects chown/chmod preservation from cp -a; use cp -dR for FUSE targets.
        val copyCmd = if (destIsFuse) "cp -dR --" else "cp -a --"
        return buildString {
            appendLine("dest=$qDest")
            appendLine("if [ ! -d \"\$dest\" ]; then echo 'Destination is not a directory.'; exit 2; fi")
            appendLine("rc=0")
            for (raw in sourcePaths) {
                val src = normalizePath(raw)
                val name = src.substringAfterLast('/')
                if (!isValidEntryName(name)) continue
                val dst = childPath(normDest, name)
                val qSrc = ShellRunner.shellQuote(src)
                val qDst = ShellRunner.shellQuote(dst)
                val qExistsMsg = ShellRunner.shellQuote("Already exists: $name")
                val actionCmd = when {
                    !move -> "$copyCmd $qSrc $qDst 2>&1"
                    destIsFuse && !isUnderInternalStorage(src) -> "($copyCmd $qSrc $qDst 2>&1 && rm -rf -- $qSrc 2>&1)"
                    else -> "mv -- $qSrc $qDst 2>&1"
                }
                appendLine("if [ -e $qDst ] || [ -L $qDst ]; then echo $qExistsMsg; rc=1; else $actionCmd || rc=1; fi")
            }
            appendLine("exit \"\$rc\"")
        }.trimEnd()
    }

    private fun copyPathDirectNoFollow(src: File, dst: File): Boolean {
        val srcPath = src.toPath()
        if (Files.isSymbolicLink(srcPath)) {
            val target = Files.readSymbolicLink(srcPath)
            Files.createSymbolicLink(dst.toPath(), target)
            return true
        }
        if (src.isDirectory) {
            if (!dst.mkdirs() && !dst.isDirectory) return false
            val children = src.listFiles() ?: return false
            for (child in children) {
                if (!copyPathDirectNoFollow(child, File(dst, child.name))) return false
            }
            return true
        }
        if (src.isFile) {
            src.copyTo(dst, overwrite = false)
            return true
        }
        return false
    }

    private fun cleanupPartialTarget(dst: File) {
        runCatching {
            if (Files.isSymbolicLink(dst.toPath())) dst.delete() else dst.deleteRecursively()
        }
    }

    suspend fun copyOrMoveEntries(
        sourcePaths: List<String>,
        destDir: String,
        move: Boolean,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val normDest = normalizePath(destDir)
        val sources = sourcePaths.map { normalizePath(it) }.distinct()
        if (sources.isEmpty()) return@withContext Result.success(0)
        for (src in sources) {
            if (move && isProtectedPath(src)) {
                return@withContext Result.failure(IllegalArgumentException("Protected path cannot be moved: $src"))
            }
            if (isDescendantOrSame(src, normDest)) {
                return@withContext Result.failure(IllegalArgumentException("Cannot transfer '${src.substringAfterLast('/')}' into itself."))
            }
        }
        val canDirect = !useShell &&
            isUnderInternalStorage(normDest) &&
            !isRestrictedInternalSubdir(normDest) &&
            sources.all { isUnderInternalStorage(it) && !isRestrictedInternalSubdir(it) && File(it).canRead() } &&
            File(normDest).canWrite()
        if (canDirect) {
            var count = 0
            for (src in sources) {
                val srcFile = File(src)
                val dstFile = File(normDest, srcFile.name)
                if (dstFile.exists() || runCatching { Files.isSymbolicLink(dstFile.toPath()) }.getOrDefault(false)) {
                    return@withContext Result.failure(IllegalStateException("'${srcFile.name}' already exists here."))
                }
                val ok = runCatching {
                    if (move && srcFile.renameTo(dstFile)) {
                        true
                    } else {
                        val copied = copyPathDirectNoFollow(srcFile, dstFile)
                        if (!copied) {
                            cleanupPartialTarget(dstFile)
                            false
                        } else if (move) {
                            if (Files.isSymbolicLink(srcFile.toPath())) srcFile.delete() else srcFile.deleteRecursively()
                        } else {
                            true
                        }
                    }
                }.getOrElse {
                    cleanupPartialTarget(dstFile)
                    false
                }
                if (!ok) {
                    return@withContext Result.failure(IllegalStateException("Failed to ${if (move) "move" else "copy"} '${srcFile.name}'."))
                }
                count++
            }
            return@withContext Result.success(count)
        }
        if (!hasShell) {
            return@withContext Result.failure(IllegalStateException("Root or Shizuku is required to transfer these items."))
        }
        val (rc, lines) = ShellRunner.runShellCaptureChecked(
            buildTransferScript(sources, normDest, move),
            timeoutSeconds = 120L,
        )
        if (rc == 0) Result.success(sources.size)
        else Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Transfer failed (exit $rc)."))
    }

    fun buildChmodScript(path: String, octalMode: String): String {
        val parsed = parseOctalMode(octalMode) ?: return "echo 'Invalid octal mode.'; exit 2"
        val modeStr = String.format(Locale.US, "%o", parsed)
        val q = ShellRunner.shellQuote(normalizePath(path))
        return "chmod $modeStr -- $q 2>&1"
    }

    suspend fun chmodEntry(path: String, octalMode: String, useShell: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = parseOctalMode(octalMode)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid octal permission mode: $octalMode"))
        val norm = normalizePath(path)
        if (!useShell) {
            return@withContext runCatching {
                val perms = buildSet {
                    if ((parsed and 0x100) != 0) add(PosixFilePermission.OWNER_READ)
                    if ((parsed and 0x080) != 0) add(PosixFilePermission.OWNER_WRITE)
                    if ((parsed and 0x040) != 0) add(PosixFilePermission.OWNER_EXECUTE)
                    if ((parsed and 0x020) != 0) add(PosixFilePermission.GROUP_READ)
                    if ((parsed and 0x010) != 0) add(PosixFilePermission.GROUP_WRITE)
                    if ((parsed and 0x008) != 0) add(PosixFilePermission.GROUP_EXECUTE)
                    if ((parsed and 0x004) != 0) add(PosixFilePermission.OTHERS_READ)
                    if ((parsed and 0x002) != 0) add(PosixFilePermission.OTHERS_WRITE)
                    if ((parsed and 0x001) != 0) add(PosixFilePermission.OTHERS_EXECUTE)
                }
                Files.setPosixFilePermissions(File(norm).toPath(), perms)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = {
                    Result.failure(IllegalStateException("Filesystem does not allow chmod directly here (needs Root/Shizuku or Linux fs)."))
                },
            )
        }
        val (rc, lines) = ShellRunner.runShellCaptureChecked(buildChmodScript(norm, octalMode), timeoutSeconds = 10L)
        if (rc == 0) Result.success(Unit)
        else Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "chmod failed (exit $rc)."))
    }

    fun buildPropertiesScript(path: String): String {
        val q = ShellRunner.shellQuote(normalizePath(path))
        return """
            p=$q
            stat -c 'PROP_STAT|%F|%s|%Y|%a|%A|%U|%G' "${'$'}p" 2>/dev/null || true
            sel="${'$'}(stat -c '%C' "${'$'}p" 2>/dev/null || ls -ldZ "${'$'}p" 2>/dev/null | awk '{print ${'$'}5}')"
            echo "PROP_SELINUX|${'$'}sel"
            if [ -L "${'$'}p" ]; then
              tgt="${'$'}(readlink "${'$'}p" 2>/dev/null || true)"
              echo "PROP_LINK|${'$'}tgt"
            fi
            if [ -d "${'$'}p" ]; then
              cnt="${'$'}(find "${'$'}p/." -mindepth 1 -maxdepth 1 2>/dev/null | wc -l | tr -d '[:space:]')"
              echo "PROP_COUNT|${'$'}cnt"
            fi
        """.trimIndent()
    }

    suspend fun readProperties(entry: FileEntry, hasShell: Boolean): FileProperties = withContext(Dispatchers.IO) {
        if (hasShell) {
            val (rc, lines) = ShellRunner.runShellCaptureChecked(buildPropertiesScript(entry.path), timeoutSeconds = 10L)
            if (rc == 0 || lines.any { it.startsWith("PROP_") }) {
                var enriched = entry
                lines.firstOrNull { it.startsWith("PROP_STAT|") }?.split('|', limit = 8)?.let { p ->
                    if (p.size >= 8) {
                        enriched = enriched.copy(
                            sizeBytes = p[2].trim().toLongOrNull()?.coerceAtLeast(0L) ?: enriched.sizeBytes,
                            lastModifiedMs = (p[3].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L) * 1000L,
                            octalMode = p[4].trim().padStart(3, '0'),
                            permissions = p[5].trim(),
                            owner = p[6].trim(),
                            group = p[7].trim(),
                        )
                    }
                }
                val link = lines.firstOrNull { it.startsWith("PROP_LINK|") }?.removePrefix("PROP_LINK|")?.trim().orEmpty()
                if (link.isNotEmpty()) enriched = enriched.copy(symlinkTarget = link)
                val selinux = lines.firstOrNull { it.startsWith("PROP_SELINUX|") }?.removePrefix("PROP_SELINUX|")?.trim().orEmpty()
                val count = lines.firstOrNull { it.startsWith("PROP_COUNT|") }?.removePrefix("PROP_COUNT|")?.trim()?.toIntOrNull()
                return@withContext FileProperties(
                    entry = enriched,
                    seLinuxContext = selinux.takeUnless { it == "?" }.orEmpty(),
                    itemCount = count,
                    backend = FileAccessBackend.SHELL,
                )
            }
        }
        val f = File(entry.path)
        val count = if (f.isDirectory) f.listFiles()?.size else null
        FileProperties(entry = entry, itemCount = count, backend = FileAccessBackend.DIRECT)
    }

    fun buildReadTextScript(path: String): String {
        val q = ShellRunner.shellQuote(normalizePath(path))
        return """
            p=$q
            if [ ! -f "${'$'}p" ]; then echo "TXT_ERR|Not a regular file."; exit 2; fi
            if [ ! -r "${'$'}p" ]; then echo "TXT_ERR|Permission denied."; exit 2; fi
            sz="${'$'}(stat -c '%s' "${'$'}p" 2>/dev/null || wc -c < "${'$'}p" | tr -d '[:space:]')"
            case "${'$'}sz" in ''|*[!0-9]*) echo "TXT_ERR|Could not inspect file size."; exit 2 ;; esac
            if [ "${'$'}sz" -gt $MAX_TEXT_EDITOR_BYTES ]; then echo "TXT_ERR|File exceeds ${MAX_TEXT_EDITOR_BYTES / 1024} KiB editor limit."; exit 2; fi
            echo "TXT_BEGIN"
            if ! base64 "${'$'}p" 2>/dev/null; then
              echo "TXT_ERR|Could not read file content."
              exit 1
            fi
            echo "TXT_END"
        """.trimIndent()
    }

    fun parseReadTextLines(rc: Int, lines: List<String>): Result<String> {
        val err = lines.firstOrNull { it.startsWith("TXT_ERR|") }?.removePrefix("TXT_ERR|")
        if (err != null) return Result.failure(IllegalStateException(err))
        val startIdx = lines.indexOf("TXT_BEGIN")
        val endIdx = lines.lastIndexOf("TXT_END")
        if (rc != 0 || startIdx < 0 || endIdx <= startIdx) {
            return Result.failure(IllegalStateException("Could not read file via shell (exit $rc)."))
        }
        val b64 = lines.subList(startIdx + 1, endIdx).joinToString("")
        val bytes = runCatching { Base64.getMimeDecoder().decode(b64) }.getOrElse {
            return Result.failure(IllegalStateException("Failed to decode file content."))
        }
        if (bytes.any { it == 0.toByte() }) {
            return Result.failure(IllegalArgumentException("Binary file cannot be opened in the text editor."))
        }
        return Result.success(bytes.toString(Charsets.UTF_8))
    }

    suspend fun readTextFile(
        path: String,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<String> = withContext(Dispatchers.IO) {
        val norm = normalizePath(path)
        val file = File(norm)
        if (!useShell && !isRestrictedInternalSubdir(norm) && file.isFile && file.canRead()) {
            val len = file.length()
            if (len > MAX_TEXT_EDITOR_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("File exceeds ${MAX_TEXT_EDITOR_BYTES / 1024} KiB editor limit."))
            }
            val bytes = runCatching { file.readBytes() }.getOrElse {
                if (!hasShell) {
                    return@withContext Result.failure(IllegalStateException("Could not read file: ${it.message}"))
                }
                null
            }
            if (bytes != null) {
                if (bytes.any { it == 0.toByte() }) {
                    return@withContext Result.failure(IllegalArgumentException("Binary file cannot be opened in the text editor."))
                }
                return@withContext Result.success(bytes.toString(Charsets.UTF_8))
            }
        }
        if (!hasShell) {
            return@withContext Result.failure(IllegalStateException("File is not readable directly."))
        }
        val (rc, lines) = runShellStreamingCapture(buildReadTextScript(norm), timeoutSeconds = 20L)
        parseReadTextLines(rc, lines)
    }

    suspend fun writeTextFile(
        context: Context,
        path: String,
        content: String,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val norm = normalizePath(path)
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_TEXT_EDITOR_BYTES) {
            return@withContext Result.failure(IllegalArgumentException("Content exceeds ${MAX_TEXT_EDITOR_BYTES / 1024} KiB editor limit."))
        }
        val directFile = File(norm)
        val canDirectWrite = !useShell &&
            !isRestrictedInternalSubdir(norm) &&
            if (directFile.exists()) directFile.canWrite() else directFile.parentFile?.canWrite() == true
        if (canDirectWrite) {
            val res = runCatching { directFile.writeBytes(bytes) }
            if (res.isSuccess) return@withContext Result.success(Unit)
            if (!hasShell) {
                return@withContext Result.failure(IllegalStateException("Could not save file: ${res.exceptionOrNull()?.message}"))
            }
        }
        if (!hasShell) {
            return@withContext Result.failure(IllegalStateException("File is not writable directly."))
        }
        val stageDir = File(stageBaseDir(context), "editor").apply { mkdirs() }
        val tmp = File.createTempFile("hone_edit_", ".tmp", stageDir)
        try {
            tmp.writeBytes(bytes)
            tmp.setReadable(true, false)
            val qTmp = ShellRunner.shellQuote(tmp.absolutePath)
            val qDst = ShellRunner.shellQuote(norm)
            // Verify readability before '>' truncates target, and keep stderr off the redirected file.
            val script = """
                if [ ! -r $qTmp ]; then echo 'Staged file unreadable.'; exit 1; fi
                cat $qTmp > $qDst
            """.trimIndent()
            val (rc, lines) = ShellRunner.runShellCaptureChecked(script, timeoutSeconds = 15L)
            if (rc == 0) Result.success(Unit)
            else Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Save failed (exit $rc)."))
        } finally {
            tmp.delete()
        }
    }

    fun compressFilesDirect(sourceFiles: List<File>, destZip: File): Result<File> = runCatching {
        require(sourceFiles.isNotEmpty()) { "Select at least one item to compress." }
        if (destZip.exists()) error("Archive '${destZip.name}' already exists.")
        destZip.parentFile?.mkdirs()
        val tmpZip = File(destZip.parentFile, "${destZip.name}.part")
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpZip))).use { zos ->
                fun addRecursive(file: File, entryPath: String) {
                    if (Files.isSymbolicLink(file.toPath())) return
                    if (file.isDirectory) {
                        val dirEntry = if (entryPath.endsWith("/")) entryPath else "$entryPath/"
                        zos.putNextEntry(ZipEntry(dirEntry))
                        zos.closeEntry()
                        file.listFiles()?.forEach { child ->
                            addRecursive(child, "$dirEntry${child.name}")
                        }
                    } else if (file.isFile) {
                        zos.putNextEntry(ZipEntry(entryPath))
                        BufferedInputStream(FileInputStream(file)).use { input ->
                            input.copyTo(zos)
                        }
                        zos.closeEntry()
                    }
                }
                for (src in sourceFiles) {
                    addRecursive(src, src.name)
                }
            }
            if (!tmpZip.renameTo(destZip)) error("Could not finalize archive.")
            destZip
        } catch (t: Throwable) {
            tmpZip.delete()
            throw t
        }
    }

    fun extractZipDirect(zipFile: File, destDir: File): Result<Int> = runCatching {
        require(zipFile.isFile) { "ZIP archive not found." }
        if (Files.isSymbolicLink(destDir.toPath())) error("Refusing to extract through symlink destination.")
        if (destDir.exists() && !destDir.isDirectory) error("Destination exists and is not a folder.")
        destDir.mkdirs()
        val canonicalDest = destDir.canonicalPath + File.separator
        var extracted = 0
        var totalBytes = 0L
        val buffer = ByteArray(8192)
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val outFile = File(destDir, entry.name)
                val canonicalOut = outFile.canonicalPath
                if (canonicalOut != destDir.canonicalPath && !canonicalOut.startsWith(canonicalDest)) {
                    error("Blocked unsafe ZIP entry path: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_ZIP_EXTRACT_BYTES) {
                                error("ZIP extraction exceeded safety size cap.")
                            }
                            bos.write(buffer, 0, read)
                        }
                    }
                }
                zis.closeEntry()
                extracted++
            }
        }
        extracted
    }

    suspend fun compressToZip(
        context: Context,
        sourcePaths: List<String>,
        destDir: String,
        archiveName: String,
        useShell: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = if (archiveName.endsWith(".zip", ignoreCase = true)) archiveName else "$archiveName.zip"
        if (!isValidEntryName(cleanName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid archive name."))
        }
        val destZipPath = childPath(destDir, cleanName)
        val normDestDir = normalizePath(destDir)
        val normSources = sourcePaths.map { normalizePath(it) }.distinct()
        val canDirect = !useShell || (
            !isRestrictedInternalSubdir(normDestDir) &&
                normSources.all { !isRestrictedInternalSubdir(it) && File(it).let { f -> f.isFile && f.canRead() } } &&
                File(normDestDir).canWrite()
            )
        if (canDirect) {
            return@withContext compressFilesDirect(normSources.map { File(it) }, File(destZipPath)).map { destZipPath }
        }
        val stageRoot = File(stageBaseDir(context), "zip_stage_${System.nanoTime()}").apply { mkdirs() }
        try {
            val stageIn = File(stageRoot, "in").apply { mkdirs() }
            val stageZip = File(stageRoot, cleanName)
            val cpScript = buildTransferScript(normSources, stageIn.absolutePath, move = false) +
                "\nchmod -R a+rX ${ShellRunner.shellQuote(stageIn.absolutePath)} 2>/dev/null || true"
            val (cpRc, cpLines) = ShellRunner.runShellCaptureChecked(cpScript, timeoutSeconds = 60L)
            if (cpRc != 0) {
                return@withContext Result.failure(IllegalStateException(cpLines.firstOrNull { it.isNotBlank() } ?: "Could not stage files for compression."))
            }
            val stagedChildren = stageIn.listFiles()?.toList().orEmpty()
            compressFilesDirect(stagedChildren, stageZip).getOrElse { return@withContext Result.failure(it) }
            val qStage = ShellRunner.shellQuote(stageZip.absolutePath)
            val qDst = ShellRunner.shellQuote(destZipPath)
            val (mvRc, mvLines) = ShellRunner.runShellCaptureChecked(
                "if [ -e $qDst ]; then echo 'Archive already exists.'; exit 1; fi; cp -- $qStage $qDst 2>&1",
                timeoutSeconds = 60L,
            )
            if (mvRc == 0) Result.success(destZipPath)
            else Result.failure(IllegalStateException(mvLines.firstOrNull { it.isNotBlank() } ?: "Could not write archive."))
        } finally {
            stageRoot.deleteRecursively()
        }
    }

    suspend fun extractZip(
        context: Context,
        zipPath: String,
        destDir: String,
        useShell: Boolean,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val normZip = normalizePath(zipPath)
        val normDest = normalizePath(destDir)
        val zipFile = File(normZip)
        val destFolder = File(normDest)
        val canDirect = !useShell || (
            !isRestrictedInternalSubdir(normZip) &&
                !isRestrictedInternalSubdir(normDest) &&
                zipFile.canRead() &&
                (destFolder.canWrite() || destFolder.parentFile?.canWrite() == true)
            )
        if (canDirect) {
            return@withContext extractZipDirect(zipFile, destFolder)
        }
        val stageRoot = File(stageBaseDir(context), "unzip_stage_${System.nanoTime()}").apply { mkdirs() }
        try {
            val stagedZip = File(stageRoot, "archive.zip")
            val stageOut = File(stageRoot, "out").apply { mkdirs() }
            val qZip = ShellRunner.shellQuote(normZip)
            val qStage = ShellRunner.shellQuote(stagedZip.absolutePath)
            val (cpRc, cpLines) = ShellRunner.runShellCaptureChecked(
                "cp -- $qZip $qStage 2>&1 || exit 1\nchmod 0644 $qStage 2>/dev/null || true",
                timeoutSeconds = 60L,
            )
            if (cpRc != 0) {
                return@withContext Result.failure(IllegalStateException(cpLines.firstOrNull { it.isNotBlank() } ?: "Could not read ZIP via shell."))
            }
            val count = extractZipDirect(stagedZip, stageOut).getOrElse { return@withContext Result.failure(it) }
            val qOut = ShellRunner.shellQuote(stageOut.absolutePath)
            val qDst = ShellRunner.shellQuote(normDest)
            val (mvRc, mvLines) = ShellRunner.runShellCaptureChecked(
                "mkdir -p $qDst && cp -r -- $qOut/. $qDst/ 2>&1",
                timeoutSeconds = 60L,
            )
            if (mvRc == 0) Result.success(count)
            else Result.failure(IllegalStateException(mvLines.firstOrNull { it.isNotBlank() } ?: "Could not move extracted files."))
        } finally {
            stageRoot.deleteRecursively()
        }
    }

    private fun resolveMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return "*/*"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    private fun pruneShareSlots(shareDir: File) {
        // Keep recent staged shares valid for receiving apps; prune entries older than 1h or beyond latest 5.
        val now = System.currentTimeMillis()
        shareDir.listFiles()?.sortedByDescending { it.lastModified() }?.forEachIndexed { idx, item ->
            if (idx >= 4 || (now - item.lastModified()) > 3_600_000L) {
                runCatching { item.deleteRecursively() }
            }
        }
    }

    private fun launchFileIntent(context: Context, file: File, share: Boolean): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = resolveMimeType(file.name)
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.let {
                Intent.createChooser(it, "Share ${file.name}")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private suspend fun prepareShareableFile(
        context: Context,
        path: String,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<File> =
        withContext(Dispatchers.IO) {
            val norm = normalizePath(path)
            val direct = File(norm)
            if (isUnderInternalStorage(norm) && !isRestrictedInternalSubdir(norm) && direct.isFile && direct.canRead()) {
                val canonical = runCatching { direct.canonicalFile }.getOrDefault(direct)
                return@withContext Result.success(canonical)
            }
            if (!hasShell) {
                return@withContext Result.failure(IllegalStateException("Cannot share file outside internal storage without Root/Shizuku."))
            }
            val shareDir = File(stageBaseDir(context), "shared").apply { mkdirs() }
            pruneShareSlots(shareDir)
            val slotDir = File(shareDir, "s_${System.nanoTime()}").apply { mkdirs() }
            val staged = File(slotDir, direct.name.ifBlank { "file" })
            val qSrc = ShellRunner.shellQuote(norm)
            val qDst = ShellRunner.shellQuote(staged.absolutePath)
            val script = """
                sz="${'$'}(stat -c '%s' $qSrc 2>/dev/null || echo 0)"
                case "${'$'}sz" in ''|*[!0-9]*) sz=0 ;; esac
                if [ "${'$'}sz" -gt $MAX_STAGE_SHARE_BYTES ]; then echo "File exceeds 50 MiB share staging limit."; exit 2; fi
                cp -- $qSrc $qDst 2>&1 || exit 1
                chmod 0644 $qDst 2>/dev/null || true
            """.trimIndent()
            val (rc, lines) = ShellRunner.runShellCaptureChecked(script, timeoutSeconds = 30L)
            if (rc == 0 && staged.isFile) Result.success(staged)
            else {
                slotDir.deleteRecursively()
                Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Could not stage file for sharing."))
            }
        }

    suspend fun prepareReadableZipFile(
        context: Context,
        zipPath: String,
        existingLocalPath: String?,
        existingIsStaged: Boolean,
        useShell: Boolean,
        hasShell: Boolean,
    ): Result<Pair<File, Boolean>> = withContext(Dispatchers.IO) {
        if (!existingLocalPath.isNullOrBlank()) {
            val existing = File(existingLocalPath)
            if (existing.isFile && existing.canRead()) {
                return@withContext Result.success(existing to existingIsStaged)
            }
        }
        val norm = normalizePath(zipPath)
        val direct = File(norm)
        if ((!useShell || !isRestrictedInternalSubdir(norm)) && direct.isFile && direct.canRead()) {
            return@withContext Result.success(direct to false)
        }
        if (!hasShell) {
            return@withContext Result.failure(IllegalStateException("ZIP archive cannot be read directly without Root/Shizuku."))
        }
        val browseDir = File(stageBaseDir(context), "zip_browse").apply { mkdirs() }
        // Keep only latest staged archives to avoid accumulating temp copies.
        browseDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(2)?.forEach {
            runCatching { it.delete() }
        }
        val staged = File(browseDir, "z_${System.nanoTime()}.zip")
        val qSrc = ShellRunner.shellQuote(norm)
        val qDst = ShellRunner.shellQuote(staged.absolutePath)
        val script = """
            sz="${'$'}(stat -c '%s' $qSrc 2>/dev/null || echo 0)"
            case "${'$'}sz" in ''|*[!0-9]*) sz=0 ;; esac
            if [ "${'$'}sz" -gt $MAX_STAGE_ZIP_BROWSE_BYTES ]; then echo "Archive exceeds 100 MiB root browse staging limit. Copy to /sdcard or extract directly."; exit 2; fi
            cp -- $qSrc $qDst 2>&1 || exit 1
            chmod 0644 $qDst 2>/dev/null || true
        """.trimIndent()
        val (rc, lines) = ShellRunner.runShellCaptureChecked(script, timeoutSeconds = 60L)
        if (rc == 0 && staged.isFile) {
            Result.success(staged to true)
        } else {
            staged.delete()
            Result.failure(IllegalStateException(lines.firstOrNull { it.isNotBlank() } ?: "Could not read ZIP archive via shell."))
        }
    }

    suspend fun listZipDirectory(
        context: Context,
        zipPath: String,
        innerPath: String,
        existingLocalPath: String?,
        existingIsStaged: Boolean,
        useShell: Boolean,
        hasShell: Boolean,
    ): Triple<DirectoryListing, String?, Boolean> = withContext(Dispatchers.IO) {
        val prepared = prepareReadableZipFile(
            context = context,
            zipPath = zipPath,
            existingLocalPath = existingLocalPath,
            existingIsStaged = existingIsStaged,
            useShell = useShell,
            hasShell = hasShell,
        )
        prepared.fold(
            onSuccess = { (file, staged) ->
                val listing = listZipDirectoryDirect(file, innerPath)
                Triple(listing, file.absolutePath, staged)
            },
            onFailure = { err ->
                Triple(
                    DirectoryListing(
                        path = sanitizeZipEntryPath(innerPath).orEmpty(),
                        backend = if (useShell) FileAccessBackend.SHELL else FileAccessBackend.DIRECT,
                        loaded = false,
                        error = err.message ?: "Could not open ZIP archive.",
                    ),
                    existingLocalPath,
                    existingIsStaged,
                )
            },
        )
    }

    suspend fun readZipEntryText(
        context: Context,
        zipPath: String,
        entryPath: String,
        existingLocalPath: String?,
        existingIsStaged: Boolean,
        useShell: Boolean,
        hasShell: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        val (localFile, staged) = prepareReadableZipFile(
            context = context,
            zipPath = zipPath,
            existingLocalPath = existingLocalPath,
            existingIsStaged = existingIsStaged,
            useShell = useShell,
            hasShell = hasShell,
        ).getOrElse { return@withContext Result.failure(it) }
        try {
            readZipEntryTextDirect(localFile, entryPath)
        } finally {
            if (staged && existingLocalPath == null) localFile.delete()
        }
    }

    suspend fun extractZipEntries(
        context: Context,
        zipPath: String,
        entryPaths: List<String>,
        destDir: String,
        existingLocalPath: String?,
        existingIsStaged: Boolean,
        useShell: Boolean,
        hasShell: Boolean,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val (localFile, stagedNow) = prepareReadableZipFile(
            context = context,
            zipPath = zipPath,
            existingLocalPath = existingLocalPath,
            existingIsStaged = existingIsStaged,
            useShell = useShell,
            hasShell = hasShell,
        ).getOrElse { return@withContext Result.failure(it) }
        val normDest = normalizePath(destDir)
        val destFolder = File(normDest)
        val canDirectDest = !useShell || (
            !isRestrictedInternalSubdir(normDest) &&
                (destFolder.canWrite() || destFolder.parentFile?.canWrite() == true)
            )
        try {
            if (canDirectDest) {
                return@withContext extractZipEntriesDirect(localFile, entryPaths, destFolder)
            }
            if (!hasShell) {
                return@withContext Result.failure(IllegalStateException("Root or Shizuku is required to extract into $normDest."))
            }
            val stageRoot = File(stageBaseDir(context), "unzip_part_${System.nanoTime()}").apply { mkdirs() }
            try {
                val count = extractZipEntriesDirect(localFile, entryPaths, stageRoot).getOrElse {
                    return@withContext Result.failure(it)
                }
                val qOut = ShellRunner.shellQuote(stageRoot.absolutePath)
                val qDst = ShellRunner.shellQuote(normDest)
                val (mvRc, mvLines) = ShellRunner.runShellCaptureChecked(
                    "mkdir -p $qDst && cp -r -- $qOut/. $qDst/ 2>&1",
                    timeoutSeconds = 60L,
                )
                if (mvRc == 0) Result.success(count)
                else Result.failure(IllegalStateException(mvLines.firstOrNull { it.isNotBlank() } ?: "Could not move extracted files."))
            } finally {
                stageRoot.deleteRecursively()
            }
        } finally {
            if (stagedNow && existingLocalPath == null) localFile.delete()
        }
    }

    suspend fun launchOpenOrShareZipEntry(
        context: Context,
        zipPath: String,
        entryPath: String,
        existingLocalPath: String?,
        existingIsStaged: Boolean,
        share: Boolean,
        useShell: Boolean,
        hasShell: Boolean,
    ): Result<Unit> {
        val stagedFile = withContext(Dispatchers.IO) {
            val cleanEntry = sanitizeZipEntryPath(entryPath)?.takeIf { it.isNotEmpty() }
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid archive entry."))
            val (localZip, stagedNow) = prepareReadableZipFile(
                context = context,
                zipPath = zipPath,
                existingLocalPath = existingLocalPath,
                existingIsStaged = existingIsStaged,
                useShell = useShell,
                hasShell = hasShell,
            ).getOrElse { return@withContext Result.failure(it) }
            try {
                val shareDir = File(stageBaseDir(context), "shared").apply { mkdirs() }
                pruneShareSlots(shareDir)
                val slotDir = File(shareDir, "z_${System.nanoTime()}").apply { mkdirs() }
                val outName = cleanEntry.substringAfterLast('/').ifBlank { "entry" }
                val outFile = File(slotDir, outName)
                runCatching {
                    ZipFile(localZip).use { zip ->
                        val match = findZipEntry(zip, cleanEntry) ?: error("Entry not found inside ZIP.")
                        if (match.isDirectory) error("Cannot open a folder externally.")
                        val buf = ByteArray(8192)
                        var total = 0L
                        zip.getInputStream(match).use { input ->
                            BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    total += n
                                    if (total > MAX_STAGE_SHARE_BYTES) {
                                        error("Archive entry exceeds 50 MiB open/share limit.")
                                    }
                                    bos.write(buf, 0, n)
                                }
                            }
                        }
                    }
                    outFile
                }.onFailure { slotDir.deleteRecursively() }
            } finally {
                if (stagedNow && existingLocalPath == null) localZip.delete()
            }
        }.getOrElse { return Result.failure(it) }

        return launchFileIntent(context, stagedFile, share)
    }

    suspend fun launchOpenOrShare(
        context: Context,
        path: String,
        share: Boolean,
        useShell: Boolean,
        hasShell: Boolean = useShell,
    ): Result<Unit> {
        val file = prepareShareableFile(context, path, useShell, hasShell).getOrElse { return Result.failure(it) }
        return launchFileIntent(context, file, share)
    }
}
