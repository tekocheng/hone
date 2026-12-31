# Togi (`com.dev.togi`)

Minimal offline Android utility for ART Dexopt/Dexoat compilation and `/data/dalvik-cache` cleanup.

- Pure Kotlin + Jetpack Compose Material 3 (no Rust, no `INTERNET` permission).
- Supports Root (`su`) and Shizuku v13+ (Dexopt works on ADB or Root; Dalvik cache inspection/wipe requires Root).
- Release preview builds are R8-minified and debug-signed via GitHub Actions artifacts.
