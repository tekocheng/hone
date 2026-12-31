package com.dev.togi

import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.data.shell.ShellRunner
import com.dev.togi.data.shell.ShizukuBridge
import com.dev.togi.service.DexoptNotificationFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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

        assertEquals("Togi · Speed Profile (50%)" to "5 / 10 · com.example.app", DexoptNotificationFormatter.formatProgress("Speed Profile", 5, 10, "com.example.app"))
        assertTrue(DexoptNotificationFormatter.shouldEmitThrottledUpdate(0L, 100L, 1, 10))
        assertFalse(DexoptNotificationFormatter.shouldEmitThrottledUpdate(100L, 200L, 1, 10))
        assertTrue(DexoptNotificationFormatter.shouldEmitThrottledUpdate(100L, 200L, 10, 10))
        assertEquals("1m 5s", DexoptEngine.formatDuration(65_000L))
    }
}
