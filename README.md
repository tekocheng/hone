# Togi (`com.dev.togi`)

Minimal offline Android utility for ART Dexopt/Dexoat compilation and system cache cleanup.

- **Stack:** 100% Kotlin + Jetpack Compose Material 3 (no Rust, no `INTERNET` permission).
- **Theme & icon:** Material You dynamic color on Android 12+ with fallback to a *sumi-jade* palette, System/Light/Dark mode, adaptive Japanese *enso* + whetstone icon with Android 13+ monochrome layer, and a persisted 3-step Setup Wizard (reopenable from the top bar).
- **ART Dexopt / Dexoat:** runs `cmd package compile` (`speed-profile`, `speed`, `everything`, `verify`, `reset`) or `pm bg-dexopt-job` for user apps, all apps, or a single searchable package. Ongoing notification shows elapsed time (chronometer), percentage, and a `Stop` action, with completion/warning alerts on a separate notification channel.
- **System Caches (Root only):** inspects and wipes contents inside `/data/dalvik-cache`, `/data/resource-cache`, and `/data/system/package_cache` (Dalvik selected by default; Resource and Package under Advanced Options). Root folders and Dalvik arch/profile subdirectories stay intact to preserve SELinux labels, and a **Reboot Recommended** dialog (`Reboot Now` / `Reboot Later`) opens after a clean wipe.
- **Privileges:** Root (`su`) or Shizuku v13+. Dexopt works over ADB or Root; system cache inspection, cleanup, and reboot require Root.
- **Build:** release preview APKs are R8-minified and debug-signed via GitHub Actions (`testDebugUnitTest lintDebug assembleRelease`).
