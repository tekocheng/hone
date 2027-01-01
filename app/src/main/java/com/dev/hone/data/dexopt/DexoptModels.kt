package com.dev.hone.data.dexopt

import androidx.compose.runtime.Immutable

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class DexoptMode(
    val cliValue: String,
    val label: String,
    val summary: String,
) {
    SPEED_PROFILE("speed-profile", "Speed Profile", "Balanced AOT of hot paths (recommended daily)"),
    SPEED("speed", "Speed (Full AOT)", "Full ahead-of-time compile for app launch speed"),
    EVERYTHING("everything", "Everything", "Compile every method (largest storage usage)"),
    VERIFY("verify", "Verify", "Minimal dex verification to reclaim storage"),
    RESET("reset", "Reset", "Clear compiled ART artifacts back to default"),
    BG_JOB("bg-dexopt-job", "Android BG Job", "Run Android built-in background dexopt job"),
}

enum class DexoptTarget(val label: String) {
    USER_APPS("User Apps"),
    ALL_APPS("All Apps"),
    SINGLE_APP("Single App"),
}

@Immutable
data class CacheDirStats(
    val path: String,
    val exists: Boolean = false,
    val bytes: Long = 0L,
    val files: Long = 0L,
    val readable: Boolean = true,
)

@Immutable
data class SystemCacheStats(
    val dalvik: CacheDirStats = CacheDirStats("/data/dalvik-cache"),
    val resource: CacheDirStats = CacheDirStats("/data/resource-cache"),
    val packageCache: CacheDirStats = CacheDirStats("/data/system/package_cache"),
    val loaded: Boolean = false,
    val error: String = "",
)

enum class AppCacheConfirmMode {
    ALL,
    SELECTED,
}

@Immutable
data class AppCacheEntry(
    val packageName: String,
    val internalCacheBytes: Long = 0L,
    val codeCacheBytes: Long = 0L,
    val externalCacheBytes: Long = 0L,
) {
    val totalBytesAll: Long get() = internalCacheBytes + codeCacheBytes + externalCacheBytes

    fun reclaimableBytes(includeCodeCache: Boolean): Long =
        internalCacheBytes + (if (includeCodeCache) codeCacheBytes else 0L) + externalCacheBytes
}

@Immutable
data class AppCacheScanResult(
    val entries: List<AppCacheEntry> = emptyList(),
    val rootScanned: Boolean = false,
    val loaded: Boolean = false,
    val error: String = "",
) {
    fun reclaimableBytes(includeCodeCache: Boolean, excludedPackages: Set<String>): Long =
        entries.asSequence()
            .filter { it.packageName !in excludedPackages }
            .sumOf { it.reclaimableBytes(includeCodeCache) }

    fun cleanableCount(includeCodeCache: Boolean, excludedPackages: Set<String>): Int =
        entries.count { it.packageName !in excludedPackages && it.reclaimableBytes(includeCodeCache) > 0L }
}

@Immutable
data class DexoptRuntimeState(
    val isRunning: Boolean = false,
    val activeLabel: String = "",
    val done: Int = 0,
    val okCount: Int = 0,
    val total: Int = 0,
    val currentPkg: String = "",
    val lines: List<String> = emptyList(),
    val statusBanner: String? = null,
    val isBannerError: Boolean = false,
    val wipeSuccessSeq: Long = 0L,
    val wipeSuccessSummary: String = "",
    val appCacheCleanSeq: Long = 0L,
)
