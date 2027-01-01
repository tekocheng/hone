package com.dev.hone.data.dexopt

import com.dev.hone.data.shell.ShellRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class AppCacheCleanSummary(
    val cleanedApps: Int,
    val freedBytes: Long,
    val failedDirs: Int,
    val globalTrimRan: Boolean,
)

object AppCacheEngine {
    const val DEFAULT_OWN_PKG = "com.dev.hone"
    const val MIN_REPORT_KB = 16L
    private const val MAX_KB = Long.MAX_VALUE / 1024L
    private const val SENTINEL_DONE = "APPCACHE_DONE"
    private const val PREFIX_SUMMARY = "APPCACHE_SUMMARY|"

    private fun sanitizeOwnPackage(raw: String): String {
        val clean = raw.trim()
        return if (DexoptEngine.isValidPackageName(clean)) clean else DEFAULT_OWN_PKG
    }

    private fun sanitizePackageSet(raw: Collection<String>, ownPkg: String): List<String> =
        raw.asSequence()
            .map { it.trim() }
            .filter { DexoptEngine.isValidPackageName(it) && it != ownPkg }
            .distinct()
            .sorted()
            .toList()

    fun shouldRunGlobalTrim(
        hasRoot: Boolean,
        includeCodeCache: Boolean,
        targetPackages: Set<String>?,
        excludedPackages: Set<String>,
    ): Boolean {
        if (targetPackages != null) return false
        if (excludedPackages.isNotEmpty()) return false
        // Android's pm trim-caches also trims code_cache, so skip it when Root keeps code_cache off.
        return !hasRoot || includeCodeCache
    }

    fun buildScanAppCachesScript(hasRoot: Boolean): String {
        val extScanBlock = """
            if [ -d "${'$'}EXT_ROOT" ] && [ ! -L "${'$'}EXT_ROOT" ]; then
              find "${'$'}EXT_ROOT" -mindepth 2 -maxdepth 2 -type d -name cache -exec du -sk {} + 2>/dev/null || true
            fi
        """.trimIndent()
        return if (hasRoot) {
            """
                EXT_ROOT="/sdcard/Android/data"
                if [ -d /data/media/0/Android/data ] && [ ! -L /data/media/0/Android/data ]; then
                  EXT_ROOT="/data/media/0/Android/data"
                fi
                if [ -d /data/user/0 ] && [ ! -L /data/user/0 ]; then
                  find /data/user/0 -mindepth 2 -maxdepth 2 -type d \( -name cache -o -name code_cache \) -exec du -sk {} + 2>/dev/null || true
                fi
                $extScanBlock
                echo "$SENTINEL_DONE"
            """.trimIndent()
        } else {
            """
                EXT_ROOT="/sdcard/Android/data"
                $extScanBlock
                echo "$SENTINEL_DONE"
            """.trimIndent()
        }
    }

    fun parseAppCacheScanLines(
        lines: List<String>,
        rootScanned: Boolean,
        ownPackageName: String = DEFAULT_OWN_PKG,
    ): AppCacheScanResult {
        if (lines.none { it.trim() == SENTINEL_DONE }) {
            return AppCacheScanResult(
                rootScanned = rootScanned,
                loaded = false,
                error = "App cache scan did not finish. Check shell access and try again.",
            )
        }
        val ownPkg = sanitizeOwnPackage(ownPackageName)
        val merged = linkedMapOf<String, LongArray>()
        for (raw in lines) {
            val tab = raw.indexOf('\t')
            if (tab <= 0 || tab + 1 >= raw.length) continue
            val kb = raw.substring(0, tab).trim().toLongOrNull()?.coerceIn(0L, MAX_KB) ?: continue
            if (kb <= MIN_REPORT_KB) continue
            val path = raw.substring(tab + 1).trim()
            val slot: Int
            val pkg: String
            when {
                path.startsWith("/data/user/0/") -> {
                    val segs = path.removePrefix("/data/user/0/").split('/')
                    if (segs.size != 2) continue
                    pkg = segs[0]
                    slot = when (segs[1]) {
                        "cache" -> 0
                        "code_cache" -> 1
                        else -> continue
                    }
                }
                path.startsWith("/data/media/0/Android/data/") -> {
                    val segs = path.removePrefix("/data/media/0/Android/data/").split('/')
                    if (segs.size != 2 || segs[1] != "cache") continue
                    pkg = segs[0]
                    slot = 2
                }
                path.startsWith("/sdcard/Android/data/") -> {
                    val segs = path.removePrefix("/sdcard/Android/data/").split('/')
                    if (segs.size != 2 || segs[1] != "cache") continue
                    pkg = segs[0]
                    slot = 2
                }
                else -> continue
            }
            if (pkg == ownPkg || !DexoptEngine.isValidPackageName(pkg)) continue
            val acc = merged.getOrPut(pkg) { LongArray(3) }
            acc[slot] = (acc[slot] + kb).coerceAtMost(MAX_KB)
        }
        val entries = merged.entries
            .map { (pkg, kb) ->
                AppCacheEntry(
                    packageName = pkg,
                    internalCacheBytes = kb[0] * 1024L,
                    codeCacheBytes = kb[1] * 1024L,
                    externalCacheBytes = kb[2] * 1024L,
                )
            }
            .sortedWith(compareByDescending<AppCacheEntry> { it.totalBytesAll }.thenBy { it.packageName })
        return AppCacheScanResult(
            entries = entries,
            rootScanned = rootScanned,
            loaded = true,
        )
    }

    fun parseAppCacheSummaryLine(line: String): AppCacheCleanSummary? {
        if (!line.startsWith(PREFIX_SUMMARY)) return null
        val parts = line.split('|')
        if (parts.size < 5) return null
        val cleaned = parts[1].trim().toIntOrNull()?.coerceAtLeast(0) ?: return null
        val freedKb = parts[2].trim().toLongOrNull()?.coerceIn(0L, MAX_KB) ?: return null
        val failed = parts[3].trim().toIntOrNull()?.coerceAtLeast(0) ?: return null
        val globalTrim = parts[4].trim() == "1"
        return AppCacheCleanSummary(
            cleanedApps = cleaned,
            freedBytes = freedKb * 1024L,
            failedDirs = failed,
            globalTrimRan = globalTrim,
        )
    }

    /**
     * Contents-only app cache cleanup: never deletes parent cache/code_cache dirs,
     * never touches databases/shared_prefs/files, and never runs pm clear.
     */
    fun buildClearAppCachesScript(
        hasRoot: Boolean,
        ownPackageName: String = DEFAULT_OWN_PKG,
        includeCodeCache: Boolean = false,
        targetPackages: Set<String>? = null,
        excludedPackages: Set<String> = emptySet(),
    ): String {
        val ownPkg = sanitizeOwnPackage(ownPackageName)
        val safeExcluded = sanitizePackageSet(excludedPackages, ownPkg)
        val safeTargets = if (targetPackages != null) {
            sanitizePackageSet(targetPackages, ownPkg).filter { it !in safeExcluded }
        } else {
            null
        }
        if (safeTargets != null && safeTargets.isEmpty()) {
            return "echo '! No eligible target apps selected.'; exit 2"
        }
        val exclPipe = if (safeExcluded.isEmpty()) "|" else "|${safeExcluded.joinToString("|")}|"
        val qOwn = ShellRunner.shellQuote(ownPkg)
        val qExcl = ShellRunner.shellQuote(exclPipe)
        val runGlobalTrim = shouldRunGlobalTrim(
            hasRoot = hasRoot,
            includeCodeCache = includeCodeCache,
            targetPackages = targetPackages,
            excludedPackages = safeExcluded.toSet(),
        )
        val validPkgGrep = DexoptEngine.VALID_PKG_RE.pattern
        val extRootInit = if (hasRoot) {
            """
                DATA_ROOT="/data/user/0"
                EXT_ROOT="/sdcard/Android/data"
                if [ -d /data/media/0/Android/data ] && [ ! -L /data/media/0/Android/data ]; then
                  EXT_ROOT="/data/media/0/Android/data"
                fi
            """.trimIndent()
        } else {
            """
                DATA_ROOT="/data/user/0"
                EXT_ROOT="/sdcard/Android/data"
            """.trimIndent()
        }
        val extTargetScan = """
            if [ -d "${'$'}EXT_ROOT" ] && [ ! -L "${'$'}EXT_ROOT" ]; then
              for d in "${'$'}EXT_ROOT"/*/cache; do
                [ -d "${'$'}d" ] && [ ! -L "${'$'}d" ] || continue
                pdir="${'$'}{d%/cache}"
                [ -d "${'$'}pdir" ] && [ ! -L "${'$'}pdir" ] || continue
                printf '%s\n' "${'$'}{pdir##*/}"
              done
            fi
        """.trimIndent()
        val targetBuildBlock = if (safeTargets != null) {
            "TARGETS=\"${safeTargets.joinToString(" ")}\""
        } else {
            val rootTargetScan = if (hasRoot) {
                """
                    if [ -d "${'$'}DATA_ROOT" ] && [ ! -L "${'$'}DATA_ROOT" ]; then
                      for pkgdir in "${'$'}DATA_ROOT"/*; do
                        [ -d "${'$'}pkgdir" ] && [ ! -L "${'$'}pkgdir" ] || continue
                        printf '%s\n' "${'$'}{pkgdir##*/}"
                      done
                    fi
                """.trimIndent()
            } else {
                ""
            }
            """
                TARGETS="$(
                  {
                    $rootTargetScan
                    $extTargetScan
                  } | grep -E '$validPkgGrep' | sort -u
                )"
            """.trimIndent()
        }
        val subDirs = if (hasRoot && includeCodeCache) "cache code_cache" else "cache"
        val findSubFilter = if (hasRoot && includeCodeCache) """\( -name cache -o -name code_cache \)""" else "-name cache"
        val measureBlock = if (safeTargets != null) {
            val rootMeasure = if (hasRoot) {
                """
                    if [ -d "${'$'}DATA_ROOT/${'$'}_mp" ] && [ ! -L "${'$'}DATA_ROOT/${'$'}_mp" ]; then
                      for _ms in $subDirs; do
                        _md="${'$'}DATA_ROOT/${'$'}_mp/${'$'}_ms"
                        if [ -d "${'$'}_md" ] && [ ! -L "${'$'}_md" ]; then
                          du -sk "${'$'}_md" 2>/dev/null || true
                        fi
                      done
                    fi
                """.trimIndent()
            } else {
                ""
            }
            """
                measure_cache_dirs() {
                  for _mp in ${'$'}TARGETS; do
                    is_excluded "${'$'}_mp" && continue
                    $rootMeasure
                    _me="${'$'}EXT_ROOT/${'$'}_mp/cache"
                    if [ -d "${'$'}EXT_ROOT/${'$'}_mp" ] && [ ! -L "${'$'}EXT_ROOT/${'$'}_mp" ] && [ -d "${'$'}_me" ] && [ ! -L "${'$'}_me" ]; then
                      du -sk "${'$'}_me" 2>/dev/null || true
                    fi
                  done
                }
            """.trimIndent()
        } else {
            val rootMeasure = if (hasRoot) {
                """
                    if [ -d "${'$'}DATA_ROOT" ] && [ ! -L "${'$'}DATA_ROOT" ]; then
                      find "${'$'}DATA_ROOT" -mindepth 2 -maxdepth 2 -type d $findSubFilter -exec du -sk {} + 2>/dev/null || true
                    fi
                """.trimIndent()
            } else {
                ""
            }
            """
                measure_cache_dirs() {
                  $rootMeasure
                  if [ -d "${'$'}EXT_ROOT" ] && [ ! -L "${'$'}EXT_ROOT" ]; then
                    find "${'$'}EXT_ROOT" -mindepth 2 -maxdepth 2 -type d -name cache -exec du -sk {} + 2>/dev/null || true
                  fi
                }
            """.trimIndent()
        }
        val globalTrimBlock = if (runGlobalTrim) {
            """
                echo "Running Android pm trim-caches..."
                if pm trim-caches 999999999999 internal 2>/dev/null; then
                  GLOBAL_TRIM=1
                else
                  echo "! pm trim-caches returned non-zero; continuing with direct cache cleanup."
                fi
            """.trimIndent()
        } else {
            val reason = when {
                safeTargets != null -> "selected apps mode"
                safeExcluded.isNotEmpty() -> "${safeExcluded.size} excluded app(s)"
                else -> "code_cache preserved"
            }
            """echo "Skipping global pm trim-caches ($reason).""""
        }
        val cleanBody = if (hasRoot) {
            """
                pkgdir="${'$'}DATA_ROOT/${'$'}pkg"
                if [ -d "${'$'}pkgdir" ] && [ ! -L "${'$'}pkgdir" ]; then
                  for sub in $subDirs; do
                    clean_one_dir "${'$'}pkgdir/${'$'}sub"
                  done
                fi
                if [ ! -L "${'$'}EXT_ROOT/${'$'}pkg" ]; then
                  clean_one_dir "${'$'}EXT_ROOT/${'$'}pkg/cache"
                fi
            """.trimIndent()
        } else {
            """
                if [ ! -L "${'$'}EXT_ROOT/${'$'}pkg" ]; then
                  clean_one_dir "${'$'}EXT_ROOT/${'$'}pkg/cache"
                fi
            """.trimIndent()
        }
        return """
            OWN=$qOwn
            EXCL=$qExcl
            NL="${'$'}(printf '\nx')"
            NL="${'$'}{NL%x}"
            is_excluded() {
              [ "${'$'}1" = "${'$'}OWN" ] && return 0
              case "${'$'}EXCL" in *"|${'$'}1|"*) return 0 ;; esac
              return 1
            }
            wipe_dir() {
              _d="${'$'}1"
              if [ -L "${'$'}_d" ]; then
                echo "! Blocked symlink: ${'$'}_d"
                return 1
              fi
              [ -d "${'$'}_d" ] || return 2
              _ok=0
              if ! find "${'$'}_d" -depth -mindepth 1 \( -type f -o -type l \) -exec rm -f {} + 2>/dev/null; then _ok=1; fi
              find "${'$'}_d" -depth -mindepth 1 -type d -exec rmdir {} + 2>/dev/null || true
              return "${'$'}_ok"
            }
            clean_one_dir() {
              _cd="${'$'}1"
              [ -e "${'$'}_cd" ] || [ -L "${'$'}_cd" ] || return 0
              wipe_dir "${'$'}_cd"
              _wrc=${'$'}?
              if [ "${'$'}_wrc" -eq 0 ]; then
                case "${'$'}NONEMPTY_LIST" in *"${'$'}{NL}${'$'}{_cd}${'$'}{NL}"*) app_hit=1 ;; esac
              elif [ "${'$'}_wrc" -eq 1 ]; then
                FAIL="${'$'}((FAIL + 1))"
              fi
            }
            $extRootInit
            $targetBuildBlock
            $measureBlock
            analyze_du() {
              {
                for _tp in ${'$'}TARGETS; do printf 'T:%s\n' "${'$'}_tp"; done
                [ -n "${'$'}1" ] && printf '%s\n' "${'$'}1"
              } | awk -v own="${'$'}OWN" -v excl="${'$'}EXCL" -v droot="${'$'}DATA_ROOT/" -v eroot="${'$'}EXT_ROOT/" '
                /^T:/ { ok[substr(${'$'}0, 3)] = 1; next }
                {
                  tab = index(${'$'}0, "\t")
                  if (tab <= 0) next
                  kb = substr(${'$'}0, 1, tab - 1)
                  if (kb !~ /^[0-9]+$/) next
                  path = substr(${'$'}0, tab + 1)
                  if (index(path, droot) == 1) rest = substr(path, length(droot) + 1)
                  else if (index(path, eroot) == 1) rest = substr(path, length(eroot) + 1)
                  else next
                  slash = index(rest, "/")
                  if (slash <= 0) next
                  pkg = substr(rest, 1, slash - 1)
                  if (pkg == own || !(pkg in ok) || index(excl, "|" pkg "|") > 0) next
                  sum += kb
                  if (kb + 0 > 4) print path
                }
                END { printf "SUM:%.0f\n", sum + 0 }
              '
            }
            total=0
            for pkg in ${'$'}TARGETS; do
              is_excluded "${'$'}pkg" && continue
              total="${'$'}((total + 1))"
            done
            CLEANED=0
            FAIL=0
            GLOBAL_TRIM=0
            PRE_RAW="${'$'}(measure_cache_dirs)"
            PRE_OUT="${'$'}(analyze_du "${'$'}PRE_RAW")"
            BEFORE_KB="${'$'}(printf '%s\n' "${'$'}PRE_OUT" | sed -n 's/^SUM://p' | tail -n1)"
            case "${'$'}BEFORE_KB" in ''|*[!0-9]*) BEFORE_KB=0 ;; esac
            NONEMPTY_LIST="${'$'}{NL}${'$'}{PRE_OUT}${'$'}{NL}"
            $globalTrimBlock
            done_cnt=0
            echo "DEXOPT_PROGRESS|0|${'$'}total|starting"
            for pkg in ${'$'}TARGETS; do
              is_excluded "${'$'}pkg" && continue
              echo "DEXOPT_PROGRESS|${'$'}done_cnt|${'$'}total|${'$'}pkg"
              app_hit=0
              $cleanBody
              if [ "${'$'}app_hit" -eq 1 ]; then CLEANED="${'$'}((CLEANED + 1))"; fi
              done_cnt="${'$'}((done_cnt + 1))"
            done
            sync
            POST_RAW="${'$'}(measure_cache_dirs)"
            AFTER_KB="${'$'}(analyze_du "${'$'}POST_RAW" | sed -n 's/^SUM://p' | tail -n1)"
            case "${'$'}AFTER_KB" in ''|*[!0-9]*) AFTER_KB=0 ;; esac
            FREED_KB="${'$'}((BEFORE_KB - AFTER_KB))"
            [ "${'$'}FREED_KB" -lt 0 ] && FREED_KB=0
            echo "DEXOPT_PROGRESS|${'$'}done_cnt|${'$'}total|done"
            echo "${PREFIX_SUMMARY}${'$'}CLEANED|${'$'}FREED_KB|${'$'}FAIL|${'$'}GLOBAL_TRIM"
            if [ "${'$'}CLEANED" -eq 0 ] && [ "${'$'}FAIL" -gt 0 ]; then exit 1; fi
            exit 0
        """.trimIndent()
    }

    suspend fun scanAppCaches(
        hasRoot: Boolean,
        hasShell: Boolean,
        ownPackageName: String,
    ): AppCacheScanResult = withContext(Dispatchers.IO) {
        if (!hasRoot && !hasShell) {
            return@withContext AppCacheScanResult(
                loaded = false,
                error = "Root or Shizuku is required to scan app caches.",
            )
        }
        val script = buildScanAppCachesScript(hasRoot = hasRoot)
        val (rc, lines) = if (hasRoot) {
            ShellRunner.runRootCaptureChecked(script, timeoutSeconds = 20L)
        } else {
            ShellRunner.runShellCaptureChecked(script, timeoutSeconds = 20L)
        }
        if (rc != 0 && lines.none { it.trim() == SENTINEL_DONE }) {
            return@withContext AppCacheScanResult(
                rootScanned = hasRoot,
                loaded = false,
                error = "App cache scan failed (exit $rc).",
            )
        }
        parseAppCacheScanLines(lines, rootScanned = hasRoot, ownPackageName = ownPackageName)
    }

    suspend fun clearAppCaches(
        hasRoot: Boolean,
        ownPackageName: String,
        includeCodeCache: Boolean,
        targetPackages: Set<String>?,
        excludedPackages: Set<String>,
        activeProcessRef: AtomicReference<Process?>,
        cancelFlag: AtomicBoolean,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val script = buildClearAppCachesScript(
            hasRoot = hasRoot,
            ownPackageName = ownPackageName,
            includeCodeCache = includeCodeCache,
            targetPackages = targetPackages,
            excludedPackages = excludedPackages,
        )
        if (hasRoot) {
            ShellRunner.runRootStreaming(
                script = script,
                onLine = onLine,
                timeoutSeconds = 180L,
                activeProcessRef = activeProcessRef,
                isCancelled = cancelFlag::get,
            )
        } else {
            ShellRunner.runShellStreaming(
                script = script,
                onLine = onLine,
                timeoutSeconds = 180L,
                activeProcessRef = activeProcessRef,
                isCancelled = cancelFlag::get,
            )
        }
    }
}
