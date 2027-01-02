<div align="center">

# Hone

**Android utility for ART Dexopt compilation, app and system cache cleanup, and local/root file management.**

`com.dev.hone`

[![Release](https://img.shields.io/github/v/release/tekocheng/hone?style=flat-square&color=1B6660)](https://github.com/tekocheng/hone/releases)
[![Build APK](https://img.shields.io/github/actions/workflow/status/tekocheng/hone/build-android.yml?style=flat-square&label=build)](https://github.com/tekocheng/hone/actions/workflows/build-android.yml)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-1B6660?style=flat-square)](app/build.gradle.kts)
[![Kotlin + Compose](https://img.shields.io/badge/Stack-Kotlin%20%2B%20Compose%20M3-435855?style=flat-square)](app/build.gradle.kts)

</div>

Hone is a standalone Kotlin and Jetpack Compose Material 3 app built with zero native toolchains and no third-party updater or archive libraries. It supports Material You dynamic colors on Android 12+ with a sumi-jade fallback palette, System/Light/Dark themes, and a 3-step initial setup wizard.

---

## Privilege Matrix

| Feature | All Files Access | Shizuku (ADB) | Root (`su` / Shizuku Root) |
| :--- | :---: | :---: | :---: |
| Internal storage file browsing and edits (`/storage/emulated/0`) | Native I/O | Shell fallback | Native I/O + Shell fallback |
| `Android/data` and `Android/obb` browsing (Android 11+) | - | Yes | Yes |
| Root filesystem (`/`, `/data`, `/system`), SELinux context, `chmod` | - | Limited to ADB UID | Full access |
| ART Dexopt (`cmd package compile`, `pm bg-dexopt-job`) | - | Yes | Yes |
| App cache scan and contents-only cleanup | - | External + `pm trim-caches` | Internal + `code_cache` + External |
| System cache wipe (Dalvik/ART, Resource, Package) and reboot prompt | - | - | Yes |

---

## Workspaces

### Optimize (ART Dexopt / Dexoat)

Displays real internal storage usage from `StatFs` and runs ART compilation inside a foreground service with ongoing progress notifications, elapsed time, and a Stop action.

- Compilation modes: `speed-profile`, `speed`, `everything`, `verify`, `reset`, and Android's built-in `pm bg-dexopt-job`.
- Target scopes: User Apps (`--user 0 -3`), All Apps (`--user 0`), or a single searchable package.
- Live output log capped to the last 200 lines in memory, with one-tap copy and clear.

### Caches (App & System)

Dedicated two-pane workspace for reclaiming cache space without touching user data, databases, `shared_prefs`, or logins.

- **App Caches:** batched `find`/`du` scan for caches over 16 KiB, live package search, multi-select cleanup, persisted `Keep` exclusion list, optional `code_cache` toggle on Root, and contents-only deletion that keeps parent cache directories intact.
- **System Caches (Root only):** inspects and clears files inside `/data/dalvik-cache`, `/data/resource-cache`, and `/data/system/package_cache` while keeping root directories and SELinux labels intact, followed by a Reboot Recommended dialog.

### Files (Hybrid File Manager)

Uses single-syscall `BasicFileAttributes` I/O on `/storage/emulated/0` when All Files Access is granted, and automatically switches to Root or Shizuku shell for `/`, `/data`, `/system`, `Android/data`, `Android/obb`, or root-owned entries.

- Navigation: quick shortcuts, a dedicated Bookmarks sheet (add, rename, remove, and jump to saved folders), interactive breadcrumbs, directional slide/fade folder transitions, per-folder scroll restore, live filter, sort by Name/Type/Size/Modified, and hidden dotfile toggle.
- File operations: multi-select, Copy/Move clipboard (FUSE-safe `cp -dR` for `/sdcard` targets and `cp -a` on Linux filesystems), Rename, Delete with critical system path protection, New Folder/File, and Open/Share via `FileProvider`.
- Inspection and archives: Properties dialog with owner, group, symlink target, item count, and SELinux context; interactive `chmod` matrix with `SUID`, `SGID`, and `Sticky` bit support; in-place ZIP archive browsing (view text, open/share, or extract selected/all entries) plus ZIP compress and ZIP-Slip-guarded extraction.
- Built-in virtualized UTF-8 code/text editor: supports files up to 1 MiB directly or via Root/Shizuku, chunked `LazyColumn` rendering with aligned line numbers and Light/Dark syntax highlighting (XML, Markdown, JSON, Shell, Config, Code), pinch-to-zoom and `-`/`+` font scale (`8sp`–`24sp`), Find in file, inline block editing, and a Word Wrap toggle.

---

## In-App Updater

Hone checks GitHub Releases directly over HTTPS with selectable **Stable** and **CI** channels and an optional silent check on launch.

- Enforces HTTPS with host-allowlisted redirects (`api.github.com`, `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`).
- Caps APK downloads at 50 MiB, verifies the streaming SHA-256 checksum against the release `.sha256` asset before staging into `filesDir`, and launches the Android package installer via `FileProvider`.
- Optional zero-config FCM update push (`hone_app_stable` / `hone_app_ci`) automatically activates behind the existing auto-update toggle when `app/google-services.json` (via `HONE_GOOGLE_SERVICES_JSON_BASE64`) and Google Play Services are available; builds without Firebase config still compile cleanly.
- Compatible with [Obtainium](https://github.com/ImranR98/Obtainium) tracking `https://github.com/tekocheng/hone`.

---

## Installation

1. Download the signed release APK from [GitHub Releases](https://github.com/tekocheng/hone/releases).
2. Install on Android 8.0+ (API 26 or newer).
3. Complete the 3-step Setup Wizard to pick your theme, connect Root or Shizuku, and allow progress notifications.
4. Optionally grant All Files Access (`MANAGE_EXTERNAL_STORAGE`) from the Files tab for faster direct `/sdcard` I/O.

---

## Building from Source

Requires JDK 17 and Android SDK (compileSdk 37, targetSdk 35, minSdk 26).

```bash
# Run JVM unit tests and Android Lint
./gradlew testDebugUnitTest lintDebug

# Build a debug APK
./gradlew assembleDebug

# Build a minified release APK
./gradlew assembleRelease
```

To sign a release build locally, provide all four signing environment variables (if omitted, `assembleRelease` falls back to the debug keystore):

```bash
export HONE_KEYSTORE_FILE=/path/to/release.jks
export HONE_KEYSTORE_PASSWORD=...
export HONE_KEY_ALIAS=...
export HONE_KEY_PASSWORD=...
```

CI builds run through [`tekocheng/android-ci@v1`](.github/workflows/build-android.yml) (`testDebugUnitTest`, `lintDebug`, `assembleRelease`) on manual `workflow_dispatch` or `v*` tags.

---

## Project Layout

```text
app/src/
├── main/
│   ├── aidl/com/dev/hone/shizuku/ # IHoneShellService & streaming line callback
│   └── java/com/dev/hone/
│       ├── data/
│       │   ├── dexopt/            # DexoptEngine, AppCacheEngine, models
│       │   ├── files/             # FileManagerEngine (direct + shell), models
│       │   ├── shell/             # ShellRunner, ShizukuBridge, ShizukuShellService
│       │   └── updater/           # GitHub Releases updater with SHA-256 verification
│       ├── service/               # DexoptForegroundService (unified task lifecycle)
│       └── ui/                    # HoneScreen, HoneViewModel, Optimize/Caches/Files tabs, theme
└── test/java/com/dev/hone/        # Unit & POSIX sh E2E tests
```
