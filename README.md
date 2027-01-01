# Hone (`com.dev.hone`)

Android utility for ART Dexopt/Dexoat compilation, app & system cache cleanup, and hybrid local/root file management.

- **Stack:** 100% Kotlin + Jetpack Compose Material 3 (no Rust, no third-party updater or archive dependencies).
- **Navigation & theme:** 3-tab Material 3 navigation (`Optimize`, `Caches`, `Files`), Material You dynamic color on Android 12+ with fallback to a *sumi-jade* palette, System/Light/Dark mode, twin-chevron icon (`>>`), and a persisted 3-step Setup Wizard.
- **Optimize (ART Dexopt / Dexoat):** displays real internal storage usage (`StatFs`) and runs `cmd package compile` (`speed-profile`, `speed`, `everything`, `verify`, `reset`) or `pm bg-dexopt-job` for user apps, all apps, or a single searchable package, with ongoing foreground notifications and copyable output log.
- **Caches (App & System):** full-screen tabbed workspace for **App Caches** (Root or Shizuku, batched scan > 16 KiB, search, multi-select, persisted `Keep` exclusions, optional `code_cache` on Root, contents-only wipe) and **System Caches** (Root only: `/data/dalvik-cache`, `/data/resource-cache`, `/data/system/package_cache`, SELinux-safe wipe with **Reboot Recommended** dialog).
- **Files (Hybrid File Manager + Power Tools):**
  - Fast native `java.io.File` I/O on `/storage/emulated/0` via All Files Access (`MANAGE_EXTERNAL_STORAGE` on Android 11+, legacy storage permissions on Android 8–10) with automatic Root/Shizuku shell fallback for `/`, `/data`, `/system`, and `Android/data`.
  - Quick bookmarks, interactive breadcrumbs, live search filter, sort (Name/Size/Modified), hidden dotfiles toggle, multi-select, Copy/Move clipboard, Rename, Delete (with critical system path protection), New Folder/File, Open/Share via `FileProvider`, Properties inspector (owner, permissions, symlink target, SELinux context), interactive `chmod` permission matrix, ZIP compress & ZIP-Slip-guarded extraction, and a built-in UTF-8 text editor (up to 256 KiB, direct or Root/Shizuku).
- **In-app updater:** checks GitHub Releases over HTTPS with Stable and CI channels, optional silent launch check, HTTPS host-allowlisted redirect validation, 50 MiB cap, streaming SHA-256 verification, and `FileProvider` install launch.
- **Build & releases:** release APKs are R8-minified and signed via GitHub Actions (`tekocheng/android-ci@v1`: `testDebugUnitTest lintDebug assembleRelease`), triggered manually (`workflow_dispatch`) or on `v*` tags.
