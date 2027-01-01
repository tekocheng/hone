package com.dev.togi

import com.dev.togi.data.dexopt.AppCacheEngine
import com.dev.togi.data.dexopt.AppCacheEntry
import com.dev.togi.data.dexopt.AppCacheScanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AppCacheEngineTest {

    @Test
    fun scanScriptUsesBatchedFindAndSymlinkSafeDepthLimit() {
        val rootScript = AppCacheEngine.buildScanAppCachesScript(hasRoot = true)
        assertTrue(rootScript.contains("find /data/user/0 -mindepth 2 -maxdepth 2 -type d"))
        assertTrue(rootScript.contains("-exec du -sk {} +"))
        assertTrue(rootScript.contains("APPCACHE_DONE"))

        val adbScript = AppCacheEngine.buildScanAppCachesScript(hasRoot = false)
        assertFalse(adbScript.contains("/data/user/0"))
        assertTrue(adbScript.contains("/sdcard/Android/data"))
        assertTrue(adbScript.contains("APPCACHE_DONE"))
    }

    @Test
    fun scanParserMergesSortsClampsSkipsOwnPackageAndRequiresSentinel() {
        val missing = AppCacheEngine.parseAppCacheScanLines(emptyList(), rootScanned = true)
        assertFalse(missing.loaded)
        assertTrue(missing.error.isNotBlank())

        val emptyOk = AppCacheEngine.parseAppCacheScanLines(listOf("APPCACHE_DONE"), rootScanned = true)
        assertTrue(emptyOk.loaded)
        assertTrue(emptyOk.entries.isEmpty())

        val parsed = AppCacheEngine.parseAppCacheScanLines(
            lines = listOf(
                "100\t/data/user/0/com.alpha.app/cache",
                "20\t/data/user/0/com.alpha.app/code_cache",
                "30\t/data/media/0/Android/data/com.alpha.app/cache",
                "500\t/data/user/0/com.big.app/cache",
                "100\t/data/user/0/com.big.app/code_cache",
                "50\t/sdcard/Android/data/com.big.app/cache",
                "999\t/data/user/0/com.dev.togi.debug/cache",
                "42\t/data/user/0/com.google.android.as-pcc/cache",
                "12\t/data/user/0/com.tiny.app/cache",
                "999999999999999999\t/data/user/0/com.huge.app/cache",
                "APPCACHE_DONE",
            ),
            rootScanned = true,
            ownPackageName = "com.dev.togi.debug",
        )
        assertTrue(parsed.loaded)
        assertEquals(3, parsed.entries.size)
        assertEquals("com.huge.app", parsed.entries[0].packageName)
        assertTrue(parsed.entries[0].internalCacheBytes >= 0L)
        assertEquals("com.big.app", parsed.entries[1].packageName)
        assertEquals("com.alpha.app", parsed.entries[2].packageName)
        assertEquals(100L * 1024L, parsed.entries[2].internalCacheBytes)
        assertEquals(20L * 1024L, parsed.entries[2].codeCacheBytes)
        assertEquals(30L * 1024L, parsed.entries[2].externalCacheBytes)
    }

    @Test
    fun clearScriptIsContentsOnlyAndSkipsGlobalTrimWhenNeeded() {
        assertTrue(AppCacheEngine.shouldRunGlobalTrim(hasRoot = true, includeCodeCache = true, targetPackages = null, excludedPackages = emptySet()))
        assertFalse(AppCacheEngine.shouldRunGlobalTrim(hasRoot = true, includeCodeCache = false, targetPackages = null, excludedPackages = emptySet()))
        assertFalse(AppCacheEngine.shouldRunGlobalTrim(hasRoot = true, includeCodeCache = true, targetPackages = null, excludedPackages = setOf("com.keep.me")))
        assertFalse(AppCacheEngine.shouldRunGlobalTrim(hasRoot = false, includeCodeCache = false, targetPackages = emptySet(), excludedPackages = emptySet()))
        assertFalse(AppCacheEngine.shouldRunGlobalTrim(hasRoot = false, includeCodeCache = false, targetPackages = setOf("com.one.app"), excludedPackages = emptySet()))
        assertTrue(AppCacheEngine.shouldRunGlobalTrim(hasRoot = false, includeCodeCache = false, targetPackages = null, excludedPackages = emptySet()))

        val rootNoCode = AppCacheEngine.buildClearAppCachesScript(
            hasRoot = true,
            ownPackageName = "com.dev.togi",
            includeCodeCache = false,
            targetPackages = null,
            excludedPackages = emptySet(),
        )
        assertFalse(rootNoCode.contains("pm trim-caches 999999999999 internal"))
        assertTrue(rootNoCode.contains("Skipping global pm trim-caches (code_cache preserved)."))
        assertFalse(rootNoCode.contains("for sub in cache code_cache"))
        assertFalse(rootNoCode.contains("rm -rf"))
        assertFalse(rootNoCode.contains("pm clear"))
        assertTrue(rootNoCode.contains("grep -E '^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$'"))
        assertTrue(rootNoCode.contains("-depth -mindepth 1 \\( -type f -o -type l \\)"))

        val rootWithCodeAndExcl = AppCacheEngine.buildClearAppCachesScript(
            hasRoot = true,
            ownPackageName = "com.dev.togi",
            includeCodeCache = true,
            targetPackages = null,
            excludedPackages = setOf("com.keep.me"),
        )
        assertFalse(rootWithCodeAndExcl.contains("pm trim-caches 999999999999 internal"))
        assertTrue(rootWithCodeAndExcl.contains("for sub in cache code_cache"))
        assertTrue(rootWithCodeAndExcl.contains("|com.keep.me|"))

        val selectedOnly = AppCacheEngine.buildClearAppCachesScript(
            hasRoot = true,
            ownPackageName = "com.dev.togi",
            includeCodeCache = true,
            targetPackages = setOf("com.dev.togi", "com.keep.me", "com.target.app"),
            excludedPackages = setOf("com.keep.me"),
        )
        assertTrue(selectedOnly.contains("TARGETS=\"com.target.app\""))
        assertFalse(selectedOnly.contains("pm trim-caches 999999999999 internal"))

        val emptySelected = AppCacheEngine.buildClearAppCachesScript(
            hasRoot = true,
            ownPackageName = "com.dev.togi",
            targetPackages = setOf("com.dev.togi"),
        )
        assertTrue(emptySelected.contains("exit 2"))
    }

    @Test
    fun wipeDirShellBehaviorRemovesContentsAndBlocksSymlinks() {
        val tmpRoot = Files.createTempDirectory("togi-wipe-test").toFile()
        try {
            val realDir = File(tmpRoot, "cache").apply { mkdirs() }
            val nestedDir = File(realDir, "sub").apply { mkdirs() }
            File(nestedDir, "a.tmp").writeText("data")
            val outsideFile = File(tmpRoot, "keep.txt").apply { writeText("secret") }
            val linkInside = File(realDir, "link.txt").toPath()
            Files.createSymbolicLink(linkInside, outsideFile.toPath())
            val symlinkDir = File(tmpRoot, "symlink_cache").toPath()
            Files.createSymbolicLink(symlinkDir, File(tmpRoot, "target_dir").apply { mkdirs() }.toPath())
            val targetFile = File(tmpRoot, "target_dir/untouched.txt").apply { writeText("keep") }

            val generated = AppCacheEngine.buildClearAppCachesScript(hasRoot = true)
            val fnStart = generated.indexOf("wipe_dir() {")
            val retIdx = generated.indexOf("return \"\$_ok\"", fnStart)
            assertTrue("wipe_dir() not found in generated script", fnStart >= 0 && retIdx > fnStart)
            val fnEnd = generated.indexOf("}", retIdx) + 1
            val wipeFn = generated.substring(fnStart, fnEnd)
            val cmd = """
                $wipeFn
                wipe_dir '${realDir.absolutePath}'
                r1=${'$'}?
                wipe_dir '${symlinkDir.toFile().absolutePath}'
                r2=${'$'}?
                echo "R=${'$'}r1,${'$'}r2"
            """.trimIndent()
            val proc = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            assertEquals(0, proc.waitFor())
            assertTrue("Expected R=0,1 but got: $out", out.contains("R=0,1"))
            assertTrue(realDir.isDirectory)
            assertTrue(realDir.listFiles().isNullOrEmpty())
            assertTrue(outsideFile.isFile)
            assertTrue(targetFile.isFile)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun clearScriptPassesSyntaxAndRunsEndToEndAgainstTempDirs() {
        val scripts = listOf(
            AppCacheEngine.buildScanAppCachesScript(hasRoot = true),
            AppCacheEngine.buildScanAppCachesScript(hasRoot = false),
            AppCacheEngine.buildClearAppCachesScript(hasRoot = true, includeCodeCache = false),
            AppCacheEngine.buildClearAppCachesScript(hasRoot = true, includeCodeCache = true),
            AppCacheEngine.buildClearAppCachesScript(hasRoot = true, includeCodeCache = true, excludedPackages = setOf("com.keep.me")),
            AppCacheEngine.buildClearAppCachesScript(hasRoot = true, targetPackages = setOf("com.target.app")),
            AppCacheEngine.buildClearAppCachesScript(hasRoot = false),
        )
        for (s in scripts) {
            val syntax = ProcessBuilder("sh", "-n", "-c", s).redirectErrorStream(true).start()
            val err = syntax.inputStream.bufferedReader().readText()
            assertEquals("sh -n failed: $err", 0, syntax.waitFor())
        }

        val tmpRoot = Files.createTempDirectory("togi-cache-e2e").toFile()
        try {
            val dataRoot = File(tmpRoot, "data_user_0").apply { mkdirs() }
            val extRoot = File(tmpRoot, "ext_data").apply { mkdirs() }
            val binDir = File(tmpRoot, "bin").apply { mkdirs() }
            val outsideTarget = File(tmpRoot, "outside").apply { mkdirs() }
            val untouched = File(outsideTarget, "keep.txt").apply { writeText("secret") }

            File(dataRoot, "com.empty.app/cache").mkdirs()
            File(dataRoot, "com.full.app/cache").apply { mkdirs() }
                .let { File(it, "blob.bin").writeBytes(ByteArray(16 * 1024) { 1 }) }
            File(dataRoot, "com.full.app/code_cache").apply { mkdirs() }
                .let { File(it, "shader.bin").writeBytes(ByteArray(8 * 1024) { 2 }) }
            File(extRoot, "com.full.app/cache").apply { mkdirs() }
                .let { File(it, "ext.bin").writeBytes(ByteArray(8 * 1024) { 3 }) }
            val keptFile = File(dataRoot, "com.keep.me/cache").apply { mkdirs() }
                .let { File(it, "stay.bin").apply { writeBytes(ByteArray(8 * 1024) { 4 }) } }
            val ownFile = File(dataRoot, "com.dev.togi/cache").apply { mkdirs() }
                .let { File(it, "own.bin").apply { writeBytes(ByteArray(8 * 1024) { 5 }) } }
            val symPkg = File(dataRoot, "com.sym.app").apply { mkdirs() }
            Files.createSymbolicLink(File(symPkg, "cache").toPath(), outsideTarget.toPath())
            Files.createSymbolicLink(File(symPkg, "code_cache").toPath(), File(tmpRoot, "missing-target").toPath())

            // Stub pm trim-caches to wipe internal cache before the loop, proving PRE_RAW tracks pre-trim hits.
            val pmStub = File(binDir, "pm").apply {
                writeText(
                    """
                        #!/bin/sh
                        find "${dataRoot.absolutePath}/com.full.app" -type f -exec rm -f {} +
                        exit 0
                    """.trimIndent() + "\n",
                )
                setExecutable(true)
            }
            assertTrue(pmStub.canExecute())

            val rawScript = AppCacheEngine.buildClearAppCachesScript(
                hasRoot = true,
                ownPackageName = "com.dev.togi",
                includeCodeCache = true,
                excludedPackages = setOf("com.keep.me"),
            )
            val testScript = rawScript
                .replace("DATA_ROOT=\"/data/user/0\"", "DATA_ROOT=\"${dataRoot.absolutePath}\"")
                .replace("EXT_ROOT=\"/sdcard/Android/data\"", "EXT_ROOT=\"${extRoot.absolutePath}\"")
                .replace("if [ -d /data/media/0/Android/data ] && [ ! -L /data/media/0/Android/data ]; then", "if false; then")
                .replace("sync\n", "")
            val pb = ProcessBuilder("sh", "-c", "export PATH=\"${binDir.absolutePath}:\$PATH\"\n$testScript")
                .redirectErrorStream(true)
            val proc = pb.start()
            val out = proc.inputStream.bufferedReader().readText()
            assertEquals("Root E2E failed: $out", 0, proc.waitFor())
            val summaryLine = out.lineSequence().firstOrNull { it.startsWith("APPCACHE_SUMMARY|") }
            val summary = summaryLine?.let { AppCacheEngine.parseAppCacheSummaryLine(it) }
            assertEquals("Unexpected summary in output:\n$out", 1, summary?.cleanedApps)
            assertTrue("Expected freedBytes > 0 in $summaryLine", (summary?.freedBytes ?: 0L) > 0L)
            assertEquals("Expected 2 blocked symlinks in $summaryLine", 2, summary?.failedDirs)
            assertEquals(false, summary?.globalTrimRan)
            assertTrue(File(dataRoot, "com.full.app/cache").listFiles().isNullOrEmpty())
            assertTrue(File(extRoot, "com.full.app/cache").listFiles().isNullOrEmpty())
            assertTrue(keptFile.isFile)
            assertTrue(ownFile.isFile)
            assertTrue(untouched.isFile)

            // Verify ADB mode ignores DATA_ROOT and does not count empty ext dirs.
            File(extRoot, "com.emptyext.app/cache").mkdirs()
            val adbRaw = AppCacheEngine.buildClearAppCachesScript(hasRoot = false, ownPackageName = "com.dev.togi")
            val adbScript = adbRaw
                .replace("DATA_ROOT=\"/data/user/0\"", "DATA_ROOT=\"${dataRoot.absolutePath}\"")
                .replace("EXT_ROOT=\"/sdcard/Android/data\"", "EXT_ROOT=\"${extRoot.absolutePath}\"")
                .replace("sync\n", "")
            File(extRoot, "com.adb.app/cache").apply { mkdirs() }
                .let { File(it, "ext.bin").writeBytes(ByteArray(8 * 1024) { 7 }) }
            val adbProc = ProcessBuilder("sh", "-c", "export PATH=\"${binDir.absolutePath}:\$PATH\"\n$adbScript")
                .redirectErrorStream(true)
                .start()
            val adbOut = adbProc.inputStream.bufferedReader().readText()
            assertEquals("ADB E2E failed: $adbOut", 0, adbProc.waitFor())
            val adbSummary = adbOut.lineSequence()
                .firstOrNull { it.startsWith("APPCACHE_SUMMARY|") }
                ?.let { AppCacheEngine.parseAppCacheSummaryLine(it) }
            assertEquals("Unexpected ADB summary:\n$adbOut", 1, adbSummary?.cleanedApps)
            assertTrue(keptFile.isFile)
            assertTrue(ownFile.isFile)

            // Re-populate com.full.app and run global trim mode (no exclusions) to prove pre-trim hits stay accurate.
            File(dataRoot, "com.full.app/cache/blob.bin").writeBytes(ByteArray(16 * 1024) { 1 })
            File(dataRoot, "com.full.app/code_cache/shader.bin").writeBytes(ByteArray(8 * 1024) { 2 })
            File(extRoot, "com.full.app/cache/ext.bin").writeBytes(ByteArray(8 * 1024) { 3 })
            val globalRaw = AppCacheEngine.buildClearAppCachesScript(
                hasRoot = true,
                ownPackageName = "com.dev.togi",
                includeCodeCache = true,
            )
            val globalScript = globalRaw
                .replace("DATA_ROOT=\"/data/user/0\"", "DATA_ROOT=\"${dataRoot.absolutePath}\"")
                .replace("EXT_ROOT=\"/sdcard/Android/data\"", "EXT_ROOT=\"${extRoot.absolutePath}\"")
                .replace("if [ -d /data/media/0/Android/data ] && [ ! -L /data/media/0/Android/data ]; then", "if false; then")
                .replace("sync\n", "")
            val globalProc = ProcessBuilder("sh", "-c", "export PATH=\"${binDir.absolutePath}:\$PATH\"\n$globalScript")
                .redirectErrorStream(true)
                .start()
            val globalOut = globalProc.inputStream.bufferedReader().readText()
            assertEquals("Global trim E2E failed: $globalOut", 0, globalProc.waitFor())
            val globalSummary = globalOut.lineSequence()
                .firstOrNull { it.startsWith("APPCACHE_SUMMARY|") }
                ?.let { AppCacheEngine.parseAppCacheSummaryLine(it) }
            assertEquals("Unexpected global summary:\n$globalOut", 2, globalSummary?.cleanedApps)
            assertEquals(2, globalSummary?.failedDirs)
            assertEquals(true, globalSummary?.globalTrimRan)
            assertTrue(ownFile.isFile)
            assertTrue(untouched.isFile)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun summaryParserAndReclaimableBytesWork() {
        val summary = AppCacheEngine.parseAppCacheSummaryLine("APPCACHE_SUMMARY|12|2048|1|0")
        assertEquals(12, summary?.cleanedApps)
        assertEquals(2048L * 1024L, summary?.freedBytes)
        assertEquals(1, summary?.failedDirs)
        assertEquals(false, summary?.globalTrimRan)
        assertNull(AppCacheEngine.parseAppCacheSummaryLine("bad"))

        val scan = AppCacheScanResult(
            entries = listOf(
                AppCacheEntry("com.a.app", internalCacheBytes = 100L, codeCacheBytes = 50L, externalCacheBytes = 25L),
                AppCacheEntry("com.keep.me", internalCacheBytes = 500L, codeCacheBytes = 100L, externalCacheBytes = 0L),
            ),
            rootScanned = true,
            loaded = true,
        )
        assertEquals(125L, scan.reclaimableBytes(includeCodeCache = false, excludedPackages = setOf("com.keep.me")))
        assertEquals(175L, scan.reclaimableBytes(includeCodeCache = true, excludedPackages = setOf("com.keep.me")))
    }
}
