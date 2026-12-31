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
