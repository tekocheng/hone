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
        assertTrue(userSpeed.contains("pm list packages -3"))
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
    fun dalvikStatsParserAndWipeScriptPreserveDirectoryStructure() {
        val stats = DexoptEngine.parseDalvikCacheLines(listOf("DALVIK|1|2048|17"))
        assertTrue(stats.loaded)
        assertTrue(stats.exists)
        assertEquals(2048L * 1024L, stats.bytes)
        assertEquals(17L, stats.files)

        val overflowSafe = DexoptEngine.parseDalvikCacheLines(listOf("DALVIK|1|999999999999999999|1"))
        assertTrue(overflowSafe.bytes >= 0L)

        val missing = DexoptEngine.parseDalvikCacheLines(emptyList())
        assertFalse(missing.loaded)
        assertTrue(missing.error.isNotBlank())

        val wipe = DexoptEngine.buildDalvikWipeScript()
        assertTrue(wipe.contains("[ ! -L /data/dalvik-cache ]"))
        assertTrue(wipe.contains("find /data/dalvik-cache -type f -exec rm -f {} +"))
        assertFalse(wipe.contains("rm -rf /data/dalvik-cache"))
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
    }
}
