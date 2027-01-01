package com.dev.hone

import com.dev.hone.data.dexopt.DexoptEngine
import com.dev.hone.data.dexopt.DexoptMode
import com.dev.hone.data.dexopt.DexoptTarget
import com.dev.hone.data.shell.ShellRunner
import com.dev.hone.data.shell.ShizukuBridge
import com.dev.hone.data.updater.AppUpdater
import com.dev.hone.data.updater.GitHubReleaseInfo
import com.dev.hone.data.updater.ReleaseAsset
import com.dev.hone.data.updater.UpdateChannel
import com.dev.hone.service.DexoptNotificationFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DexoptEngineTest {

    @Test
    fun buildDexoptScript_handlesModesTargetsAndRejectsBadPackageNames() {
        val userSpeed = DexoptEngine.buildDexoptScript(DexoptMode.SPEED_PROFILE, DexoptTarget.USER_APPS)
        assertTrue(userSpeed.contains("pm list packages --user 0 -3"))
        assertTrue(userSpeed.contains("sed -n 's/^package://p'"))
        assertTrue(userSpeed.contains("DEXOPT_SUMMARY|"))
        assertTrue(userSpeed.contains("cmd package compile -m speed-profile -f"))

        val single = DexoptEngine.buildDexoptScript(DexoptMode.EVERYTHING, DexoptTarget.SINGLE_APP, "com.example.app")
        assertTrue(single.contains("cmd package compile -m everything -f 'com.example.app'"))

        val bad = DexoptEngine.buildDexoptScript(DexoptMode.SPEED, DexoptTarget.SINGLE_APP, "com.example.app;rm")
        assertTrue(bad.contains("exit 2"))
        assertFalse(bad.contains("cmd package compile"))

        val dashed = DexoptEngine.buildDexoptScript(DexoptMode.SPEED, DexoptTarget.SINGLE_APP, "---")
        assertTrue(dashed.contains("exit 2"))

        val bg = DexoptEngine.buildDexoptScript(DexoptMode.BG_JOB, DexoptTarget.ALL_APPS)
        assertTrue(bg.contains("pm bg-dexopt-job"))
        assertTrue(bg.contains("DEXOPT_SUMMARY|1|1"))
    }

    @Test
    fun systemCacheStatsParserAndWipeScriptPreserveRootDirectories() {
        val stats = DexoptEngine.parseSystemCacheLines(
            listOf(
                "CACHE|dalvik|1|2048|17",
                "CACHE|resource|1|512|4",
                "CACHE|package|0|0|0",
            ),
        )
        assertTrue(stats.loaded)
        assertTrue(stats.dalvik.exists)
        assertEquals(2048L * 1024L, stats.dalvik.bytes)
        assertEquals(17L, stats.dalvik.files)
        assertTrue(stats.resource.exists)
        assertEquals(512L * 1024L, stats.resource.bytes)
        assertFalse(stats.packageCache.exists)

        val overflowSafe = DexoptEngine.parseSystemCacheLines(listOf("CACHE|dalvik|1|999999999999999999|1"))
        assertTrue(overflowSafe.dalvik.bytes >= 0L)
        assertTrue(overflowSafe.dalvik.readable)

        val unreadable = DexoptEngine.parseSystemCacheLines(listOf("CACHE|dalvik|1|-1|5"))
        assertTrue(unreadable.loaded)
        assertFalse(unreadable.dalvik.readable)
        assertEquals(5L, unreadable.dalvik.files)

        val missing = DexoptEngine.parseSystemCacheLines(emptyList())
        assertFalse(missing.loaded)
        assertTrue(missing.error.isNotBlank())

        val none = DexoptEngine.buildSystemCachesWipeScript(dalvik = false, resource = false, packageCache = false)
        assertTrue(none.contains("exit 2"))

        val dalvikOnly = DexoptEngine.buildSystemCachesWipeScript(dalvik = true, resource = false, packageCache = false)
        assertTrue(dalvikOnly.contains("'${DexoptEngine.CACHE_PATH_DALVIK}' 1"))
        assertFalse(dalvikOnly.contains(DexoptEngine.CACHE_PATH_RESOURCE))
        assertFalse(dalvikOnly.contains(DexoptEngine.CACHE_PATH_PACKAGE))

        val all = DexoptEngine.buildSystemCachesWipeScript(dalvik = true, resource = true, packageCache = true)
        assertTrue(all.indexOf("if [ -L \"\$dir\" ]") < all.indexOf("if [ ! -e \"\$dir\" ]"))
        assertTrue(all.contains("-depth -mindepth 1"))
        assertTrue(all.contains("CACHE_WIPED|\$wiped"))
        assertTrue(all.contains("'${DexoptEngine.CACHE_PATH_RESOURCE}' 0"))
        assertTrue(all.contains("'${DexoptEngine.CACHE_PATH_PACKAGE}' 0"))
        assertFalse(all.contains("rm -rf"))
    }

    @Test
    fun dexoptAndSystemCacheScriptsPassSyntaxAndWipeTempDirs() {
        val scripts = listOf(
            DexoptEngine.buildDexoptScript(DexoptMode.SPEED_PROFILE, DexoptTarget.USER_APPS),
            DexoptEngine.buildDexoptScript(DexoptMode.SPEED, DexoptTarget.ALL_APPS),
            DexoptEngine.buildDexoptScript(DexoptMode.EVERYTHING, DexoptTarget.SINGLE_APP, "com.example.app"),
            DexoptEngine.buildDexoptScript(DexoptMode.BG_JOB, DexoptTarget.ALL_APPS),
            DexoptEngine.buildScanSystemCachesScript(),
            DexoptEngine.buildSystemCachesWipeScript(dalvik = true, resource = true, packageCache = true),
        )
        for (s in scripts) {
            val syntax = ProcessBuilder("sh", "-n", "-c", s).redirectErrorStream(true).start()
            val err = syntax.inputStream.bufferedReader().readText()
            assertEquals("sh -n failed: $err", 0, syntax.waitFor())
        }

        val tmpRoot = Files.createTempDirectory("hone-syscache-test").toFile()
        try {
            val dalvikDir = File(tmpRoot, "dalvik").apply { mkdirs() }
            val dalvikArch = File(dalvikDir, "arm64").apply { mkdirs() }
            val dalvikFile = File(dalvikArch, "boot.art").apply { writeText("art") }
            val resourceDir = File(tmpRoot, "resource").apply { mkdirs() }
            val resourceSub = File(resourceDir, "sub").apply { mkdirs() }
            File(resourceSub, "overlay.frro").writeText("rro")
            val outsideTarget = File(tmpRoot, "outside").apply { mkdirs() }
            val outsideFile = File(outsideTarget, "keep.txt").apply { writeText("keep") }
            val pkgLink = File(tmpRoot, "pkg_link").toPath()
            Files.createSymbolicLink(pkgLink, outsideTarget.toPath())
            Files.createSymbolicLink(File(dalvikArch, "bad.link").toPath(), outsideFile.toPath())

            val testScript = DexoptEngine.buildSystemCachesWipeScript(dalvik = true, resource = true, packageCache = true)
                .replace(DexoptEngine.CACHE_PATH_DALVIK, dalvikDir.absolutePath)
                .replace(DexoptEngine.CACHE_PATH_RESOURCE, resourceDir.absolutePath)
                .replace(DexoptEngine.CACHE_PATH_PACKAGE, pkgLink.toFile().absolutePath)
                .replace("sync\n", "")
            val proc = ProcessBuilder("sh", "-c", testScript).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            assertEquals("Expected rc=1 due to blocked symlink, got output:\n$out", 1, proc.waitFor())
            assertTrue("Expected CACHE_WIPED|1 in:\n$out", out.contains("CACHE_WIPED|1"))
            assertTrue("Expected dalvik arch subdir preserved", dalvikArch.isDirectory)
            assertFalse(dalvikFile.exists())
            assertTrue("Expected resource root preserved", resourceDir.isDirectory)
            assertFalse("Expected resource subdir removed (keep_subdirs=0)", resourceSub.exists())
            assertTrue(outsideFile.isFile)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun summaryCompletionAndShellParsersHandleEdgeCases() {
        assertEquals(7 to 10, DexoptEngine.parseSummaryLine("DEXOPT_SUMMARY|7|10"))
        assertNull(DexoptEngine.parseSummaryLine("bad"))

        val partial = DexoptNotificationFormatter.formatCompletion(
            mode = DexoptMode.SPEED_PROFILE,
            okCount = 9,
            total = 10,
            exitCode = 0,
            cancelled = false,
            elapsedLabel = "1m 12s",
        )
        assertTrue(partial.third)
        assertTrue(partial.second.contains("9 / 10"))

        val bgDone = DexoptNotificationFormatter.formatCompletion(
            mode = DexoptMode.BG_JOB,
            okCount = 1,
            total = 1,
            exitCode = 0,
            cancelled = false,
            elapsedLabel = "45s",
        )
        assertFalse(bgDone.third)
        assertTrue(bgDone.first.contains("BG Job"))

        val badEnvelope = ShizukuBridge.parseCommandEnvelope("123\nhello")
        assertEquals(1, badEnvelope.exitCode)
        val okEnvelope = ShizukuBridge.parseCommandEnvelope("RC:0\na\nb")
        assertEquals(0, okEnvelope.exitCode)
        assertEquals(listOf("a", "b"), okEnvelope.lines)

        // Field 3 (state) is index 0, field 4 (ppid) is index 1, field 22 (starttime) is index 19.
        val fields = ShellRunner.parseProcStatTailFields("1234 (my (weird) proc) S 42 1 1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 987654")
        assertEquals("42", fields?.getOrNull(1))
        assertEquals("987654", fields?.getOrNull(19))

        assertEquals("Hone · Speed Profile (50%)" to "5 / 10 · com.example.app", DexoptNotificationFormatter.formatProgress("Speed Profile", 5, 10, "com.example.app"))
        assertTrue(DexoptNotificationFormatter.shouldEmitThrottledUpdate(0L, 100L, 1, 10))
        assertFalse(DexoptNotificationFormatter.shouldEmitThrottledUpdate(100L, 200L, 1, 10))
        assertTrue(DexoptNotificationFormatter.shouldEmitThrottledUpdate(100L, 200L, 10, 10))
        assertEquals("1m 5s", DexoptEngine.formatDuration(65_000L))
    }

    @Test
    fun updaterParsesVersionsAndOrdersCiBelowStable() {
        val v101 = AppUpdater.parseVersion("v1.0.1")!!
        val ci1 = AppUpdater.parseVersion("1.0.2-ci.1.abc1234")!!
        val ci2 = AppUpdater.parseVersion("v1.0.2-ci.2.def5678")!!
        val v102 = AppUpdater.parseVersion("1.0.2")!!
        assertTrue(v101 < ci1)
        assertTrue(ci1 < ci2)
        assertTrue(ci2 < v102)
        assertNull(AppUpdater.parseVersion("1.0.2-debug"))
        assertNull(AppUpdater.parseVersion("invalid"))
    }

    @Test
    fun updaterSelectsBestReleaseAndValidatesUrlsAndSha() {
        val sha = "B".repeat(64)
        assertEquals("b".repeat(64), AppUpdater.parseSha256Hex("$sha  hone-release.apk\n"))
        assertNull(AppUpdater.parseSha256Hex("not-a-sha256"))

        assertTrue(AppUpdater.isAllowedUrl("https://api.github.com/repos/tekocheng/hone/releases?per_page=15", isApi = true))
        assertFalse(AppUpdater.isAllowedUrl("https://api.github.com/repos/other/hone/releases", isApi = true))
        assertTrue(AppUpdater.isAllowedUrl("https://github.com/tekocheng/hone/releases/download/v1.0.2/hone.apk", isApi = false, initialHop = true))
        assertFalse(AppUpdater.isAllowedUrl("https://objects.githubusercontent.com/blob", isApi = false, initialHop = true))
        assertTrue(AppUpdater.isAllowedUrl("https://objects.githubusercontent.com/blob", isApi = false, initialHop = false))
        assertFalse(AppUpdater.isAllowedUrl("http://github.com/tekocheng/hone/releases/download/v1.0.2/hone.apk", isApi = false, initialHop = true))
        assertFalse(AppUpdater.isAllowedUrl("https://github.com:8443/tekocheng/hone/releases/download/v1.0.2/hone.apk", isApi = false, initialHop = true))
        assertFalse(AppUpdater.isAllowedUrl("https://user@github.com/tekocheng/hone/releases/download/v1.0.2/hone.apk", isApi = false, initialHop = true))
        assertFalse(AppUpdater.isAllowedUrl("https://evil.example/hone.apk", isApi = false, initialHop = false))
        assertFalse(AppUpdater.isAllowedUrl("https://github.com/tekocheng/hone/releases/download/../../other/repo/releases/download/v1/evil.apk", isApi = false, initialHop = true))
        assertFalse(AppUpdater.isAllowedUrl("https://github.com/tekocheng/hone/releases/download/%2e%2e/other/repo/x.apk", isApi = false, initialHop = true))
        assertFalse(AppUpdater.isAllowedUrl("https://api.github.com/repos/tekocheng/hone/../../other/repo/releases", isApi = true))
        assertFalse(AppUpdater.isAllowedUrl("https://github.com/tekocheng/hone/releases/download/v1%2f..%2fevil.apk", isApi = false, initialHop = true))
        assertTrue(AppUpdater.isAllowedUrl(AppUpdater.LATEST_RELEASE_API_URL, isApi = true))

        fun rel(tag: String, prerelease: Boolean, draft: Boolean = false, withSha: Boolean = true, host: String = "github.com/tekocheng/hone/releases/download"): GitHubReleaseInfo {
            val apkName = "hone-$tag-release.apk"
            val assets = mutableListOf(ReleaseAsset(apkName, "https://$host/$tag/$apkName", 1024L))
            if (withSha) assets += ReleaseAsset("$apkName.sha256", "https://$host/$tag/$apkName.sha256", 80L)
            return GitHubReleaseInfo(tag, "Hone $tag", "notes", prerelease, draft, assets)
        }

        val onlyCi = listOf(
            rel("v1.0.2-ci.1.abc1234", prerelease = true),
            rel("v1.0.2-ci.2.def5678", prerelease = true),
            rel("v1.0.3", prerelease = false, draft = true),
            rel("v1.0.4", prerelease = false, withSha = false),
            rel("v1.0.5", prerelease = false, host = "evil.example/dl"),
        )
        assertNull(AppUpdater.selectBestUpdate(onlyCi, UpdateChannel.STABLE, "1.0.1"))
        assertEquals("v1.0.2-ci.2.def5678", AppUpdater.selectBestUpdate(onlyCi, UpdateChannel.CI, "1.0.1")?.tagName)

        val withStable = onlyCi + rel("v1.0.2", prerelease = false)
        assertEquals("v1.0.2", AppUpdater.selectBestUpdate(withStable, UpdateChannel.STABLE, "1.0.1")?.tagName)
        assertEquals("v1.0.2", AppUpdater.selectBestUpdate(withStable, UpdateChannel.CI, "1.0.2-ci.1.abc1234")?.tagName)
    }
}
