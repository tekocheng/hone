package com.dev.hone.data.updater

import androidx.compose.runtime.Immutable

@Immutable
data class ChangelogRelease(
    val version: String,
    val date: String,
    val changes: List<String>,
)

object AppChangelog {
    val releases: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            version = "1.0.4",
            date = "2027-01-02",
            changes = listOf(
                "Added zero-config automatic FCM push update notifications (hone_app_stable and hone_app_ci) following the existing release channel and auto-update switch.",
                "Added tap-to-open Update dialog handling from push notifications (cold start and singleTop resume) with version/channel filtering and duplicate-tag deduplication.",
                "Kept FOSS/local builds working cleanly when google-services.json is absent.",
            ),
        ),
        ChangelogRelease(
            version = "1.0.3",
            date = "2027-01-02",
            changes = listOf(
                "Redesigned into a 3-tab shell (Optimize, Caches, Files) with HorizontalPager swipe navigation and instant bottom-bar indicator sync.",
                "Added hybrid File Manager (direct /storage/emulated/0 + Root/Shizuku shell fallback) with full-bleed rows, pull-to-refresh, onResume auto-sync, bottom multi-folder tab bar (up to 8 tabs), and Places & Bookmarks sheet.",
                "Added in-place ZIP archive browsing (text preview, open/share, full or selective extraction with ZIP-Slip guard), ZIP compression, and Sort by Type.",
                "Built virtualized chunked UTF-8 code/text editor (up to 1 MiB) with Light/Dark syntax highlighting (XML, Markdown, JSON, Shell, Config, Code), aligned line numbers, pinch & -/+ font scale (8sp-24sp), Find in file, and inline block editing.",
                "Collapsed top bar actions into Refresh + overflow menu, added offline in-app Changelog dialog, and eliminated pager swipe and file list recomposition jank.",
            ),
        ),
        ChangelogRelease(
            version = "1.0.2",
            date = "2027-01-01",
            changes = listOf(
                "Renamed app from Togi to Hone (com.dev.hone) with updated adaptive launcher and notification icons.",
                "Added in-app GitHub Releases updater (Stable and CI channels) with HTTPS host allowlist and streaming SHA-256 verification.",
                "Added App Cache Cleaner with batched find/du scanning (>16 KiB), Keep exclusions, optional Root code_cache cleanup, and contents-only deletion.",
                "Switched CI builds to tekocheng/android-ci@v1 with automatic pruning of older CI prereleases.",
            ),
        ),
        ChangelogRelease(
            version = "1.0.1",
            date = "2026-12-31",
            changes = listOf(
                "Initial standalone release for ART Dexopt compilation (speed-profile, speed, everything, verify, reset, bg-dexopt-job) with cancellable foreground progress notification.",
                "Added System Cache Cleaner (/data/dalvik-cache, /data/resource-cache, /data/system/package_cache) preserving root folders and SELinux labels, plus Reboot Recommended dialog.",
                "Added Material You dynamic color with sumi-jade fallback palette, System/Light/Dark themes, and 3-step Setup Wizard.",
            ),
        ),
    )
}
