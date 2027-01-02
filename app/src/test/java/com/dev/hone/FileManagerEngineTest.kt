package com.dev.hone

import com.dev.hone.data.files.CodeSyntaxHighlighter
import com.dev.hone.data.files.FileBrowserTab
import com.dev.hone.data.files.FileEntry
import com.dev.hone.data.files.FileManagerEngine
import com.dev.hone.data.files.FileSortBy
import com.dev.hone.data.files.FolderBookmark
import com.dev.hone.data.files.SortOrder
import com.dev.hone.data.files.SyntaxLanguage
import com.dev.hone.data.files.SyntaxTokenType
import com.dev.hone.data.files.ZipBrowseContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileManagerEngineTest {

    @Test
    fun pathNormalizationValidationAndGuardsWork() {
        assertEquals("/", FileManagerEngine.normalizePath(""))
        assertEquals("/", FileManagerEngine.normalizePath("///"))
        assertEquals("/storage/emulated/0", FileManagerEngine.normalizePath("/storage//emulated/./0/"))
        assertEquals("/storage", FileManagerEngine.normalizePath("/storage/emulated/.."))
        assertEquals("/", FileManagerEngine.parentPath("/data"))
        assertEquals("/data", FileManagerEngine.parentPath("/data/local"))
        assertEquals("/data/test.txt", FileManagerEngine.childPath("/data", "test.txt"))
        assertEquals("/top", FileManagerEngine.childPath("/", "top"))

        assertTrue(FileManagerEngine.isValidEntryName("notes.txt"))
        assertTrue(FileManagerEngine.isValidEntryName(".nomedia"))
        assertFalse(FileManagerEngine.isValidEntryName(""))
        assertFalse(FileManagerEngine.isValidEntryName("."))
        assertFalse(FileManagerEngine.isValidEntryName(".."))
        assertFalse(FileManagerEngine.isValidEntryName("a/b"))
        assertFalse(FileManagerEngine.isValidEntryName("bad\nname"))

        assertTrue(FileManagerEngine.isProtectedPath("/"))
        assertTrue(FileManagerEngine.isProtectedPath("/system"))
        assertTrue(FileManagerEngine.isProtectedPath("/storage/emulated/0/"))
        assertFalse(FileManagerEngine.isProtectedPath("/storage/emulated/0/Download"))

        assertTrue(FileManagerEngine.isDescendantOrSame("/a/b", "/a/b"))
        assertTrue(FileManagerEngine.isDescendantOrSame("/a/b", "/a/b/c"))
        assertFalse(FileManagerEngine.isDescendantOrSame("/a/b", "/a/bc"))

        assertEquals(
            listOf("/" to "/", "storage" to "/storage", "emulated" to "/storage/emulated", "0" to "/storage/emulated/0"),
            FileManagerEngine.breadcrumbSegments("/storage/emulated/0"),
        )
    }

    @Test
    fun octalAndSymbolicModeHelpersWork() {
        assertEquals(0x1A4, FileManagerEngine.parseOctalMode("644"))
        assertEquals(0x1ED, FileManagerEngine.parseOctalMode("0755"))
        assertNull(FileManagerEngine.parseOctalMode("999"))
        assertNull(FileManagerEngine.parseOctalMode("75"))
        assertEquals("0644", FileManagerEngine.formatOctalMode(0x1A4))
        assertEquals("-rw-r--r--", FileManagerEngine.octalToSymbolic(0x1A4, isDir = false))
        assertEquals("drwxr-xr-x", FileManagerEngine.octalToSymbolic(0x1ED, isDir = true))
    }

    @Test
    fun sortOrdersDirectoriesFirstAndParsesPipeInFilenames() {
        val listing = FileManagerEngine.parseListDirectoryLines(
            parentPath = "/data/local",
            lines = listOf(
                "FM_ITEM|regular file|256|1700000000|644|-rw-r--r--|root|root|/data/local/./a|b.txt",
                "FM_ITEM|directory|4096|1700000100|755|drwxr-xr-x|root|root|/data/local/./sub",
                "FM_ITEM|symbolic link|12|1700000200|777|lrwxrwxrwx|root|root|/data/local/./link",
                "FM_DONE|0",
            ),
        )
        assertTrue(listing.loaded)
        assertEquals(3, listing.entries.size)
        val pipeFile = listing.entries.first { it.name == "a|b.txt" }
        assertEquals("/data/local/a|b.txt", pipeFile.path)
        assertEquals(256L, pipeFile.sizeBytes)
        assertEquals("644", pipeFile.octalMode)
        assertTrue(listing.entries.first { it.name == "sub" }.isDirectory)
        assertTrue(listing.entries.first { it.name == "link" }.isSymlink)

        val sorted = FileManagerEngine.sortEntries(listing.entries, FileSortBy.NAME, SortOrder.ASC)
        assertEquals("sub", sorted[0].name)
        assertEquals("a|b.txt", sorted[1].name)
        assertEquals("link", sorted[2].name)

        val errListing = FileManagerEngine.parseListDirectoryLines("/missing", listOf("FM_ERR|Path does not exist."))
        assertFalse(errListing.loaded)
        assertTrue(errListing.error.contains("does not exist"))
    }

    @Test
    fun generatedShellScriptsPassSyntaxAndRunEndToEnd() {
        val tmpRoot = Files.createTempDirectory("hone-fm-shell").toFile()
        try {
            val subDir = File(tmpRoot, "folder one").apply { mkdirs() }
            val fileA = File(tmpRoot, "hello|world.txt").apply { writeText("hi") }
            val scripts = listOf(
                FileManagerEngine.buildListDirectoryScript(tmpRoot.absolutePath),
                FileManagerEngine.buildCreateScript(File(tmpRoot, "created_dir").absolutePath, isDirectory = true),
                FileManagerEngine.buildCreateScript(File(tmpRoot, "created.txt").absolutePath, isDirectory = false),
                FileManagerEngine.buildRenameScript(fileA.absolutePath, File(tmpRoot, "renamed.txt").absolutePath),
                FileManagerEngine.buildTransferScript(listOf(File(tmpRoot, "renamed.txt").absolutePath), subDir.absolutePath, move = false),
                FileManagerEngine.buildChmodScript(File(tmpRoot, "created.txt").absolutePath, "0640"),
                FileManagerEngine.buildPropertiesScript(tmpRoot.absolutePath),
                FileManagerEngine.buildDeleteScript(listOf(File(tmpRoot, "created.txt").absolutePath)),
            )
            for (s in scripts) {
                val check = ProcessBuilder("sh", "-n", "-c", s).redirectErrorStream(true).start()
                val err = check.inputStream.bufferedReader().readText()
                assertEquals("sh -n failed: $err\nScript:\n$s", 0, check.waitFor())
            }

            // Run list script against real temp directory.
            val listProc = ProcessBuilder("sh", "-c", FileManagerEngine.buildListDirectoryScript(tmpRoot.absolutePath))
                .redirectErrorStream(true)
                .start()
            val listLines = listProc.inputStream.bufferedReader().readLines()
            assertEquals(0, listProc.waitFor())
            val parsed = FileManagerEngine.parseListDirectoryLines(tmpRoot.absolutePath, listLines)
            assertTrue("Expected loaded listing, got: $listLines", parsed.loaded)
            assertEquals(2, parsed.entries.size)
            assertTrue(parsed.entries.any { it.name == "folder one" && it.isDirectory })
            assertTrue(parsed.entries.any { it.name == "hello|world.txt" && !it.isDirectory })

            // Protected paths are stripped from delete script.
            val blocked = FileManagerEngine.buildDeleteScript(listOf("/", "/system", "/storage/emulated/0"))
            assertTrue(blocked.contains("exit 2"))
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun zipCompressExtractAndZipSlipGuardWork() {
        val tmpRoot = Files.createTempDirectory("hone-fm-zip").toFile()
        try {
            val srcDir = File(tmpRoot, "src").apply { mkdirs() }
            File(srcDir, "a.txt").writeText("alpha")
            val nested = File(srcDir, "nested").apply { mkdirs() }
            File(nested, "b.txt").writeText("beta")

            val archive = File(tmpRoot, "bundle.zip")
            val compRes = FileManagerEngine.compressFilesDirect(listOf(srcDir), archive)
            assertTrue("Compress failed: ${compRes.exceptionOrNull()}", compRes.isSuccess)
            assertTrue(archive.isFile)

            val outDir = File(tmpRoot, "out")
            val extRes = FileManagerEngine.extractZipDirect(archive, outDir)
            assertTrue("Extract failed: ${extRes.exceptionOrNull()}", extRes.isSuccess)
            assertEquals("alpha", File(outDir, "src/a.txt").readText())
            assertEquals("beta", File(outDir, "src/nested/b.txt").readText())

            // Craft malicious ZIP containing path traversal entry.
            val evilZip = File(tmpRoot, "evil.zip")
            ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
                zos.putNextEntry(ZipEntry("../escaped.txt"))
                zos.write("pwn".toByteArray())
                zos.closeEntry()
            }
            val evilOut = File(tmpRoot, "safe_out")
            val evilRes = FileManagerEngine.extractZipDirect(evilZip, evilOut)
            assertTrue("Expected ZIP Slip to be blocked", evilRes.isFailure)
            assertFalse(File(tmpRoot, "escaped.txt").exists())
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun transferScriptQuotesShellMetacharactersSafely() {
        val tmpRoot = Files.createTempDirectory("hone-fm-inject").toFile()
        try {
            val marker = File(tmpRoot, "pwned")
            // Relative name has no '/' so it is a valid POSIX filename while still triggering command substitution if unquoted.
            val evilName = "\$(touch pwned).txt"
            val destDir = File(tmpRoot, "dest").apply { mkdirs() }
            val existing = File(destDir, evilName).apply { writeText("old") }
            val srcFile = File(tmpRoot, evilName).apply { writeText("new") }
            assertTrue(existing.isFile)

            val script = FileManagerEngine.buildTransferScript(listOf(srcFile.absolutePath), destDir.absolutePath, move = false)
            val syntax = ProcessBuilder("sh", "-n", "-c", script).redirectErrorStream(true).start()
            val syntaxErr = syntax.inputStream.bufferedReader().readText()
            assertEquals("sh -n failed: $syntaxErr\n$script", 0, syntax.waitFor())

            val proc = ProcessBuilder("sh", "-c", script)
                .directory(tmpRoot)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            assertEquals("Expected rc=1 collision exit, got $out", 1, proc.waitFor())
            assertFalse("Command injection executed!", marker.exists())
            assertTrue("Expected literal filename in output: $out", out.contains("Already exists: $evilName"))
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun parseListDirectoryLinesTreatsFailedEmptyListingAsError() {
        val failedEmpty = FileManagerEngine.parseListDirectoryLines("/data/data", listOf("FM_DONE|1"))
        assertFalse(failedEmpty.loaded)
        assertTrue(failedEmpty.error.contains("Permission denied", ignoreCase = true))

        val partial = FileManagerEngine.parseListDirectoryLines(
            "/data/local",
            listOf(
                "FM_ITEM|regular file|10|1700000000|644|-rw-r--r--|root|root|/data/local/./ok.txt",
                "FM_DONE|1",
            ),
        )
        assertTrue(partial.loaded)
        assertEquals(1, partial.entries.size)
    }

    @Test
    fun readTextFileHandlesBlankLinesRejectsBinaryAndOversize() = runBlocking {
        val tmpRoot = Files.createTempDirectory("hone-fm-read").toFile()
        try {
            val textFile = File(tmpRoot, "sample.txt").apply { writeText("line1\n\nline3\n") }
            val textRes = FileManagerEngine.readTextFile(textFile.absolutePath, useShell = false)
            assertEquals("line1\n\nline3\n", textRes.getOrNull())

            val binFile = File(tmpRoot, "bin.dat").apply { writeBytes(byteArrayOf(0x41, 0x00, 0x42)) }
            val binRes = FileManagerEngine.readTextFile(binFile.absolutePath, useShell = false)
            assertTrue(binRes.isFailure)

            val bigFile = File(tmpRoot, "big.txt").apply {
                writeBytes(ByteArray(FileManagerEngine.MAX_TEXT_EDITOR_BYTES + 1) { 'a'.code.toByte() })
            }
            val bigRes = FileManagerEngine.readTextFile(bigFile.absolutePath, useShell = false)
            assertTrue(bigRes.isFailure)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun extractZipDirectRejectsSymlinkAndNonDirectoryDestination() {
        val tmpRoot = Files.createTempDirectory("hone-fm-zipdest").toFile()
        try {
            val src = File(tmpRoot, "a.txt").apply { writeText("hello") }
            val archive = File(tmpRoot, "ok.zip")
            assertTrue(FileManagerEngine.compressFilesDirect(listOf(src), archive).isSuccess)

            val realTarget = File(tmpRoot, "real").apply { mkdirs() }
            val symDest = File(tmpRoot, "sym_dest")
            Files.createSymbolicLink(symDest.toPath(), realTarget.toPath())
            assertTrue(FileManagerEngine.extractZipDirect(archive, symDest).isFailure)

            val fileDest = File(tmpRoot, "not_a_dir").apply { writeText("file") }
            assertTrue(FileManagerEngine.extractZipDirect(archive, fileDest).isFailure)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun textFileDetectionRecognizesConfigAndCodeFiles() {
        assertTrue(FileManagerEngine.isLikelyTextFile(FileEntry("build.prop", "/system/build.prop", isDirectory = false)))
        assertTrue(FileManagerEngine.isLikelyTextFile(FileEntry("hosts", "/system/etc/hosts", isDirectory = false)))
        assertTrue(FileManagerEngine.isLikelyTextFile(FileEntry("notes.md", "/sdcard/notes.md", isDirectory = false)))
        assertFalse(FileManagerEngine.isLikelyTextFile(FileEntry("photo.jpg", "/sdcard/photo.jpg", isDirectory = false)))
        assertFalse(FileManagerEngine.isLikelyTextFile(FileEntry("folder", "/sdcard/folder", isDirectory = true)))
    }

    @Test
    fun pathsPreserveLeadingAndTrailingSpacesEndToEnd() {
        assertEquals("/storage/emulated/0/001/BACKUP/Keystore ", FileManagerEngine.normalizePath("/storage/emulated/0/001/BACKUP/Keystore "))
        assertEquals("/storage/emulated/0/001/BACKUP/Keystore /hone", FileManagerEngine.childPath("/storage/emulated/0/001/BACKUP/Keystore ", "hone"))
        assertEquals("/storage/emulated/0/001/BACKUP", FileManagerEngine.parentPath("/storage/emulated/0/001/BACKUP/Keystore "))

        val tmpRoot = Files.createTempDirectory("hone-fm-spaces").toFile()
        try {
            val spacedDir = File(tmpRoot, "Keystore ").apply { mkdirs() }
            File(spacedDir, "inside.txt").writeText("ok")
            val symDir = File(tmpRoot, "dir_link")
            Files.createSymbolicLink(symDir.toPath(), spacedDir.toPath())

            val proc = ProcessBuilder("sh", "-c", FileManagerEngine.buildListDirectoryScript(tmpRoot.absolutePath))
                .redirectErrorStream(true)
                .start()
            val lines = proc.inputStream.bufferedReader().readLines()
            assertEquals(0, proc.waitFor())
            val parsed = FileManagerEngine.parseListDirectoryLines(tmpRoot.absolutePath, lines)
            assertTrue(parsed.loaded)
            val ks = parsed.entries.firstOrNull { it.name == "Keystore " }
            assertTrue("Expected 'Keystore ' entry, got ${parsed.entries}", ks != null && ks.isDirectory && ks.path.endsWith("/Keystore "))
            val link = parsed.entries.firstOrNull { it.name == "dir_link" }
            assertTrue("Expected symlink-to-dir to resolve isDirectory=true and target, got $link", link != null && link.isSymlink && link.isDirectory && link.symlinkTarget.endsWith("/Keystore "))

            val innerProc = ProcessBuilder("sh", "-c", FileManagerEngine.buildListDirectoryScript(ks!!.path))
                .redirectErrorStream(true)
                .start()
            val innerLines = innerProc.inputStream.bufferedReader().readLines()
            assertEquals(0, innerProc.waitFor())
            val innerParsed = FileManagerEngine.parseListDirectoryLines(ks.path, innerLines)
            assertTrue("Expected spaced folder to open, got $innerLines", innerParsed.loaded)
            assertTrue(innerParsed.entries.any { it.name == "inside.txt" })
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun restrictedStorageDetectionCoversSdcardAndEmulatedPaths() {
        assertTrue(FileManagerEngine.isAndroidRestrictedStoragePath("/storage/emulated/0/Android/data"))
        assertTrue(FileManagerEngine.isAndroidRestrictedStoragePath("/storage/emulated/0/Android/data/com.example"))
        assertTrue(FileManagerEngine.isAndroidRestrictedStoragePath("/sdcard/Android/data"))
        assertTrue(FileManagerEngine.isAndroidRestrictedStoragePath("/sdcard/Android/data/com.example/files"))
        assertTrue(FileManagerEngine.isAndroidRestrictedStoragePath("/sdcard/Android/obb/com.game"))
        assertFalse(FileManagerEngine.isAndroidRestrictedStoragePath("/storage/emulated/0/Download"))
        assertFalse(FileManagerEngine.isAndroidRestrictedStoragePath("/sdcard/Android/media"))
    }

    @Test
    fun specialOctalBitsTransferFuseFlagsAndReadTextErrorsWork() {
        assertEquals("drwxrws---", FileManagerEngine.octalToSymbolic(0x5F8, isDir = true)) // 2770
        assertEquals("drwxrwx--t", FileManagerEngine.octalToSymbolic(0x3F9, isDir = true)) // 1771
        assertEquals("-rwsr-xr-x", FileManagerEngine.octalToSymbolic(0x9ED, isDir = false)) // 4755
        assertEquals("-rwSr--r--", FileManagerEngine.octalToSymbolic(0x9A4, isDir = false)) // 4644

        val fuseCopy = FileManagerEngine.buildTransferScript(listOf("/data/local/tmp/a.txt"), "/storage/emulated/0/Download", move = false)
        assertTrue("Expected cp -dR for FUSE target: $fuseCopy", fuseCopy.contains("cp -dR --"))
        val linuxCopy = FileManagerEngine.buildTransferScript(listOf("/data/local/tmp/a.txt"), "/data/local/tmp/out", move = false)
        assertTrue("Expected cp -a for Linux fs target: $linuxCopy", linuxCopy.contains("cp -a --"))

        val readScript = FileManagerEngine.buildReadTextScript("/nonexistent/file.txt")
        val syntax = ProcessBuilder("sh", "-n", "-c", readScript).redirectErrorStream(true).start()
        assertEquals(0, syntax.waitFor())
        val failedParse = FileManagerEngine.parseReadTextLines(1, listOf("TXT_BEGIN", "TXT_ERR|Could not read file content."))
        assertTrue(failedParse.isFailure)
        val missingEnd = FileManagerEngine.parseReadTextLines(0, listOf("TXT_BEGIN"))
        assertTrue(missingEnd.isFailure)
    }

    @Test
    fun sortByTypeGroupsExtensionsAndKeepsDirectoriesFirst() {
        val entries = listOf(
            FileEntry("01-notify", "/d/01-notify", isDirectory = false),
            FileEntry("notes.txt", "/d/notes.txt", isDirectory = false),
            FileEntry("config.xml", "/d/config.xml", isDirectory = false),
            FileEntry("archive.zip", "/d/archive.zip", isDirectory = false),
            FileEntry("alpha.xml", "/d/alpha.xml", isDirectory = false),
            FileEntry("ZFolder", "/d/ZFolder", isDirectory = true),
            FileEntry("AFolder", "/d/AFolder", isDirectory = true),
            FileEntry("app.apk", "/d/app.apk", isDirectory = false),
        )
        val asc = FileManagerEngine.sortEntries(entries, FileSortBy.TYPE, SortOrder.ASC)
        assertEquals(
            listOf("AFolder", "ZFolder", "app.apk", "notes.txt", "alpha.xml", "config.xml", "archive.zip", "01-notify"),
            asc.map { it.name },
        )
        val desc = FileManagerEngine.sortEntries(entries, FileSortBy.TYPE, SortOrder.DESC)
        assertEquals(
            listOf("AFolder", "ZFolder", "archive.zip", "alpha.xml", "config.xml", "notes.txt", "app.apk", "01-notify"),
            desc.map { it.name },
        )
    }

    @Test
    fun bookmarksEncodeDecodeRoundtripHandlesSpacesAndDeduplicates() {
        val input = listOf(
            FolderBookmark("HG8145V5", "/storage/emulated/0/001/BACKUP/HG8145V5"),
            FolderBookmark("Keystore ", "/storage/emulated/0/001/BACKUP/Keystore "),
            FolderBookmark("Duplicate", "/storage/emulated/0/001/BACKUP/HG8145V5/"),
        )
        val encoded = FileManagerEngine.encodeBookmarks(input)
        val decoded = FileManagerEngine.decodeBookmarks(encoded)
        assertEquals(2, decoded.size)
        assertEquals("HG8145V5", decoded[0].label)
        assertEquals("/storage/emulated/0/001/BACKUP/HG8145V5", decoded[0].path)
        assertEquals("Keystore", decoded[1].label)
        assertEquals("/storage/emulated/0/001/BACKUP/Keystore ", decoded[1].path)
        assertEquals("Root /", FileManagerEngine.defaultBookmarkLabel("/"))
        assertEquals("HG8145V5", FileManagerEngine.defaultBookmarkLabel("/storage/emulated/0/BACKUP/HG8145V5"))
    }

    @Test
    fun zipBrowsingReadsVirtualFoldersTextAndExtractsSelectedEntries() {
        val tmpRoot = Files.createTempDirectory("hone-fm-zipbrowse").toFile()
        try {
            val zipFile = File(tmpRoot, "NoMount_v2.4.1.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                // No explicit directory entry for META-INF/ or META-INF/com/ to test synthetic folders.
                zos.putNextEntry(ZipEntry("META-INF/com/update-binary"))
                zos.write("#!/system/bin/sh\necho ok\n".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("module.prop"))
                zos.write("id=nomount\nversion=2.4.1\n".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("bin/payload.bin"))
                zos.write(byteArrayOf(0x7F, 0x45, 0x00, 0x46))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("../evil.txt"))
                zos.write("blocked".toByteArray())
                zos.closeEntry()
            }

            assertEquals(
                listOf("NoMount_v2.4.1.zip" to "", "META-INF" to "META-INF", "com" to "META-INF/com"),
                FileManagerEngine.zipBreadcrumbSegments("NoMount_v2.4.1.zip", "META-INF/com"),
            )
            assertNull(FileManagerEngine.sanitizeZipEntryPath("../evil.txt"))

            val rootListing = FileManagerEngine.listZipDirectoryDirect(zipFile, "")
            assertTrue(rootListing.loaded)
            assertEquals(setOf("META-INF", "bin", "module.prop"), rootListing.entries.map { it.name }.toSet())
            assertTrue(rootListing.entries.first { it.name == "META-INF" }.isDirectory)
            assertFalse(rootListing.entries.first { it.name == "module.prop" }.isDirectory)

            val metaListing = FileManagerEngine.listZipDirectoryDirect(zipFile, "META-INF")
            assertTrue(metaListing.loaded)
            assertEquals(listOf("com"), metaListing.entries.map { it.name })
            assertEquals("META-INF/com", metaListing.entries.first().path)

            val propText = FileManagerEngine.readZipEntryTextDirect(zipFile, "module.prop")
            assertEquals("id=nomount\nversion=2.4.1\n", propText.getOrNull())

            val binText = FileManagerEngine.readZipEntryTextDirect(zipFile, "bin/payload.bin")
            assertTrue("Expected binary entry to be rejected", binText.isFailure)

            val extractDir = File(tmpRoot, "extracted")
            val extRes = FileManagerEngine.extractZipEntriesDirect(zipFile, listOf("META-INF"), extractDir)
            assertTrue("Expected selected extract success: ${extRes.exceptionOrNull()}", extRes.isSuccess)
            assertEquals("#!/system/bin/sh\necho ok\n", File(extractDir, "META-INF/com/update-binary").readText())
            assertFalse(File(extractDir, "module.prop").exists())
            assertFalse(File(tmpRoot, "evil.txt").exists())
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun textEditorChunkingIsLosslessForLargeMultilineAndSingleLineXml() {
        assertEquals("", FileManagerEngine.joinEditorChunks(FileManagerEngine.splitTextIntoChunks("")))
        assertEquals("a\nb\n", FileManagerEngine.joinEditorChunks(FileManagerEngine.splitTextIntoChunks("a\nb\n", maxLinesPerChunk = 1)))

        val xmlLines = (1..2500).joinToString("\n") { i ->
            "  <X_HW_Item id=\"$i\" name=\"entry_$i\" enabled=\"true\" />"
        }
        val multiChunks = FileManagerEngine.splitTextIntoChunks(xmlLines)
        assertTrue("Expected chunked layout for 2500-line XML, got ${multiChunks.size}", multiChunks.size > 40)
        assertEquals(xmlLines, FileManagerEngine.joinEditorChunks(multiChunks))
        val hits = FileManagerEngine.findMatchingChunkIndices(multiChunks, "entry_2499")
        assertEquals(1, hits.size)
        assertEquals(multiChunks.lastIndex, hits.first())

        // Minified 200 KiB single-line XML without newlines must split cleanly and join losslessly.
        val minifiedXml = "<root>" + "<item k=\"v\"/>".repeat(15_000) + "</root>"
        val minChunks = FileManagerEngine.splitTextIntoChunks(minifiedXml)
        assertTrue("Expected minified XML to split into chunks, got ${minChunks.size}", minChunks.size > 50)
        assertEquals(minifiedXml, FileManagerEngine.joinEditorChunks(minChunks))
        assertEquals(minifiedXml.length, FileManagerEngine.maxChunkLineLength(minChunks))
        assertEquals("  <X_HW_Item id=\"2500\" name=\"entry_2500\" enabled=\"true\" />".length, FileManagerEngine.maxChunkLineLength(multiChunks))

        // Editing a chunk updates downstream startLine numbers accurately.
        val edited = multiChunks.toMutableList()
        edited[0] = edited[0].copy(text = edited[0].text + "\n<!-- added -->")
        val recomputed = FileManagerEngine.recomputeChunkLines(edited)
        assertEquals(multiChunks[1].startLine + 1, recomputed[1].startLine)
    }

    @Test
    fun syntaxHighlighterTokenizesXmlMarkdownJsonAndShellSafely() {
        assertEquals(SyntaxLanguage.XML, CodeSyntaxHighlighter.detectLanguage("hw_ctree.xml"))
        assertEquals(SyntaxLanguage.MARKDOWN, CodeSyntaxHighlighter.detectLanguage("github-repos-ecosystem.md"))
        assertEquals(SyntaxLanguage.JSON, CodeSyntaxHighlighter.detectLanguage("settings.json"))
        assertEquals(SyntaxLanguage.SHELL, CodeSyntaxHighlighter.detectLanguage("service.sh"))
        assertEquals(SyntaxLanguage.CONFIG, CodeSyntaxHighlighter.detectLanguage("build.prop"))

        val xmlTokens = CodeSyntaxHighlighter.tokenizeLine(
            "  <X_HW_Item id=\"42\" enabled=\"true\" /><!-- note -->",
            SyntaxLanguage.XML,
        )
        assertTrue(xmlTokens.any { it.type == SyntaxTokenType.TAG })
        assertTrue(xmlTokens.any { it.type == SyntaxTokenType.ATTRIBUTE })
        assertTrue(xmlTokens.any { it.type == SyntaxTokenType.STRING })
        assertTrue(xmlTokens.any { it.type == SyntaxTokenType.COMMENT })

        val mdLine = "- Frequently commits to `kernel builder` and `kuro`"
        val mdTokens = CodeSyntaxHighlighter.tokenizeLine(mdLine, SyntaxLanguage.MARKDOWN)
        val inlineCodes = mdTokens.filter { it.type == SyntaxTokenType.INLINE_CODE }
        assertEquals(2, inlineCodes.size)
        assertEquals("`kernel builder`", mdLine.substring(inlineCodes[0].start, inlineCodes[0].end))

        val frontmatterTokens = CodeSyntaxHighlighter.tokenizeLine("description: User repos", SyntaxLanguage.MARKDOWN)
        assertTrue(frontmatterTokens.any { it.type == SyntaxTokenType.ATTRIBUTE })

        val jsonTokens = CodeSyntaxHighlighter.tokenizeLine("  \"enabled\": true, \"count\": 12", SyntaxLanguage.JSON)
        assertTrue(jsonTokens.any { it.type == SyntaxTokenType.ATTRIBUTE })
        assertTrue(jsonTokens.any { it.type == SyntaxTokenType.KEYWORD })
        assertTrue(jsonTokens.any { it.type == SyntaxTokenType.NUMBER })
    }

    @Test
    fun fileBrowserTabLabelsReflectStorageRootFoldersAndArchives() {
        assertEquals("Internal", FileBrowserTab(1L, FileManagerEngine.INTERNAL_STORAGE_PATH).label)
        assertEquals("Download", FileBrowserTab(2L, "/storage/emulated/0/Download").label)
        assertEquals("Root /", FileBrowserTab(3L, "/").label)
        assertEquals(
            "NoMount_v2.4.1.zip",
            FileBrowserTab(
                id = 4L,
                path = "/storage/emulated/0/Download",
                zipContext = ZipBrowseContext("/storage/emulated/0/Download/NoMount_v2.4.1.zip", "NoMount_v2.4.1.zip"),
            ).label,
        )
    }
}
