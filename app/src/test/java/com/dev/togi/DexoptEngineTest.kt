package com.dev.togi

import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.service.DexoptNotificationFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DexoptEngineTest {

    @Test
    fun buildDexoptScript_handlesModesTargetsAndSanitizesPackageName() {
        val userSpeed = DexoptEngine.buildDexoptScript(DexoptMode.SPEED_PROFILE, DexoptTarget.USER_APPS)
        assertTrue(userSpeed.contains("pm list packages -3"))
        assertTrue(userSpeed.contains("cmd package compile -m speed-profile -f"))
        assertTrue(userSpeed.contains("DEXOPT_PROGRESS|"))

        val single = DexoptEngine.buildDexoptScript(DexoptMode.EVERYTHING, DexoptTarget.SINGLE_APP, "com.example.app;rm")
        assertTrue(single.contains("cmd package compile -m everything -f 'com.example.apprm'"))

        val emptySingle = DexoptEngine.buildDexoptScript(DexoptMode.SPEED, DexoptTarget.SINGLE_APP, "   ")
        assertTrue(emptySingle.contains("exit 2"))

        val bg = DexoptEngine.buildDexoptScript(DexoptMode.BG_JOB, DexoptTarget.ALL_APPS)
        assertTrue(bg.contains("pm bg-dexopt-job"))

        val reset = DexoptEngine.buildDexoptScript(DexoptMode.RESET, DexoptTarget.ALL_APPS)
        assertTrue(reset.contains("cmd package compile --reset"))
    }

    @Test
    fun dalvikStatsParserAndWipeScriptPreserveDirectoryStructure() {
        val stats = DexoptEngine.parseDalvikCacheLines(listOf("DALVIK|1|2048|17"))
        assertTrue(stats.loaded)
        assertTrue(stats.exists)
        assertEquals(2048L * 1024L, stats.bytes)
        assertEquals(17L, stats.files)

        val missing = DexoptEngine.parseDalvikCacheLines(emptyList())
        assertFalse(missing.loaded)
        assertTrue(missing.error.isNotBlank())

        val wipe = DexoptEngine.buildDalvikWipeScript()
        assertTrue(wipe.contains("[ ! -L /data/dalvik-cache ]"))
        assertTrue(wipe.contains("-type f -exec rm -f {} +"))
        assertFalse(wipe.contains("rm -rf /data/dalvik-cache"))
    }

    @Test
    fun formatterAndByteFormattingBehaveCleanly() {
        assertEquals(50, DexoptNotificationFormatter.progressPercent(5, 10))
        assertEquals(null, DexoptNotificationFormatter.progressPercent(0, 0))
        assertTrue(DexoptNotificationFormatter.shouldEmitThrottledUpdate(0L, 100L, 1, 10))
        assertFalse(DexoptNotificationFormatter.shouldEmitThrottledUpdate(1000L, 1200L, 2, 10))
        assertTrue(DexoptNotificationFormatter.shouldEmitThrottledUpdate(1000L, 1500L, 2, 10))
        assertEquals("2.0 MiB", DexoptEngine.formatBytes(2L * 1024L * 1024L))
    }
}
