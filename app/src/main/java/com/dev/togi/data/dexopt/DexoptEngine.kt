package com.dev.togi.data.dexopt

import com.dev.togi.data.shell.ShellRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

object DexoptEngine {
    val VALID_PKG_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    const val CACHE_PATH_DALVIK = "/data/dalvik-cache"
    const val CACHE_PATH_RESOURCE = "/data/resource-cache"
    const val CACHE_PATH_PACKAGE = "/data/system/package_cache"

    fun isValidPackageName(pkg: String): Boolean = VALID_PKG_RE.matches(pkg.trim())

    fun parseSummaryLine(line: String): Pair<Int, Int>? {
        if (!line.startsWith("DEXOPT_SUMMARY|")) return null
        val p = line.split('|')
        val ok = p.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: return null
        val total = p.getOrNull(2)?.toIntOrNull()?.coerceAtLeast(0) ?: return null
        return ok to total
    }

    fun buildDexoptScript(
        mode: DexoptMode,
        target: DexoptTarget,
        packageName: String = "",
    ): String {
        val cleanPkg = packageName.trim()
        if (mode == DexoptMode.BG_JOB) {
            return """
                echo "DEXOPT_PROGRESS|0|1|bg-dexopt-job"
                echo "Running Android background dexopt job..."
                pm bg-dexopt-job 2>&1
                rc=${'$'}?
                if [ "${'$'}rc" -eq 0 ]; then
                  echo "DEXOPT_PROGRESS|1|1|done"
                  echo "DEXOPT_SUMMARY|1|1"
                else
                  echo "DEXOPT_SUMMARY|0|1"
                fi
                exit ${'$'}rc
            """.trimIndent()
        }
        val compileCmd = if (mode == DexoptMode.RESET) {
            "cmd package compile --reset"
        } else {
            "cmd package compile -m ${mode.cliValue} -f"
        }
        if (target == DexoptTarget.SINGLE_APP) {
            if (!isValidPackageName(cleanPkg)) {
                return "echo '! Invalid or empty package name.'; exit 2"
            }
            val qPkg = ShellRunner.shellQuote(cleanPkg)
            return """
                echo "DEXOPT_PROGRESS|0|1|$cleanPkg"
                echo "Compiling $cleanPkg (${mode.cliValue})..."
                $compileCmd $qPkg 2>&1
                rc=${'$'}?
                if [ "${'$'}rc" -eq 0 ]; then
                  echo "DEXOPT_PROGRESS|1|1|$cleanPkg"
                  echo "DEXOPT_SUMMARY|1|1"
                else
                  echo "DEXOPT_SUMMARY|0|1"
                fi
                exit ${'$'}rc
            """.trimIndent()
        }
        val listFlag = if (target == DexoptTarget.USER_APPS) "-3" else ""
        return """
            raw_pkgs="${'$'}(pm list packages $listFlag 2>&1)"
            pm_rc=${'$'}?
            if [ "${'$'}pm_rc" -ne 0 ]; then
              echo "! pm list packages failed (exit ${'$'}pm_rc): ${'$'}(printf '%s\n' "${'$'}raw_pkgs" | head -n1)"
              exit 2
            fi
            pkgs="${'$'}(printf '%s\n' "${'$'}raw_pkgs" | tr -d '\r' | sed -n 's/^package://p' | grep -E '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$' | sort -u)"
            total="${'$'}(printf '%s\n' "${'$'}pkgs" | grep -c '.')"
            if [ "${'$'}{total:-0}" -le 0 ]; then
              echo "! No valid packages returned by pm list packages."
              exit 2
            fi
            echo "DEXOPT_PROGRESS|0|${'$'}total|starting"
            done_cnt=0
            ok_cnt=0
            for pkg in ${'$'}pkgs; do
              [ -n "${'$'}pkg" ] || continue
              echo "DEXOPT_PROGRESS|${'$'}done_cnt|${'$'}total|${'$'}pkg"
              _out="${'$'}($compileCmd "${'$'}pkg" 2>&1)"
              if [ ${'$'}? -eq 0 ]; then
                ok_cnt=${'$'}((ok_cnt + 1))
              else
                _reason="${'$'}(printf '%s\n' "${'$'}_out" | head -n1 | tr '\r\n' '  ')"
                echo "! Failed: ${'$'}pkg (${'$'}{_reason:-compile error})"
              fi
              done_cnt=${'$'}((done_cnt + 1))
            done
            echo "DEXOPT_PROGRESS|${'$'}done_cnt|${'$'}total|done"
            echo "DEXOPT_SUMMARY|${'$'}ok_cnt|${'$'}total"
            echo "Completed: ${'$'}ok_cnt / ${'$'}total packages (${mode.cliValue})."
            [ "${'$'}ok_cnt" -gt 0 ] || exit 1
        """.trimIndent()
    }

    fun buildScanSystemCachesScript(): String = """
        scan_cache() {
          key="${'$'}1"
          p="${'$'}2"
          if [ -d "${'$'}p" ] && [ ! -L "${'$'}p" ]; then
            set -- ${'$'}(du -sk "${'$'}p" 2>/dev/null)
            kb="${'$'}{1:-0}"
            case "${'$'}kb" in ''|*[!0-9]*) kb=0 ;; esac
            files="${'$'}(find "${'$'}p" -type f 2>/dev/null | wc -l | tr -d '[:space:]')"
            case "${'$'}files" in ''|*[!0-9]*) files=0 ;; esac
            echo "CACHE|${'$'}key|1|${'$'}kb|${'$'}files"
          else
            echo "CACHE|${'$'}key|0|0|0"
          fi
        }
        scan_cache dalvik "$CACHE_PATH_DALVIK"
        scan_cache resource "$CACHE_PATH_RESOURCE"
        scan_cache package "$CACHE_PATH_PACKAGE"
    """.trimIndent()

    fun parseSystemCacheLines(lines: List<String>): SystemCacheStats {
        fun parseEntry(key: String, path: String): CacheDirStats? {
            val row = lines.lastOrNull { it.startsWith("CACHE|$key|") } ?: return null
            val parts = row.split('|')
            if (parts.size < 5) return null
            val exists = parts[2].trim() == "1"
            val kb = parts[3].trim().toLongOrNull()?.coerceIn(0L, Long.MAX_VALUE / 1024L) ?: 0L
            val files = parts[4].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            return CacheDirStats(path = path, exists = exists, bytes = kb * 1024L, files = files)
        }
        val dalvik = parseEntry("dalvik", CACHE_PATH_DALVIK)
        val resource = parseEntry("resource", CACHE_PATH_RESOURCE)
        val pkg = parseEntry("package", CACHE_PATH_PACKAGE)
        if (dalvik == null && resource == null && pkg == null) {
            return SystemCacheStats(
                loaded = false,
                error = "Could not inspect system cache directories. Root access is required.",
            )
        }
        return SystemCacheStats(
            dalvik = dalvik ?: CacheDirStats(CACHE_PATH_DALVIK),
            resource = resource ?: CacheDirStats(CACHE_PATH_RESOURCE),
            packageCache = pkg ?: CacheDirStats(CACHE_PATH_PACKAGE),
            loaded = true,
        )
    }

    /**
     * Deletes only entries inside selected cache directories while keeping root folders
     * (and Dalvik arch/profile subdirs) intact so SELinux labels remain valid.
     */
    fun buildSystemCachesWipeScript(
        dalvik: Boolean,
        resource: Boolean,
        packageCache: Boolean,
    ): String {
        if (!dalvik && !resource && !packageCache) {
            return "echo '! No cache targets selected.'; exit 2"
        }
        return buildString {
            appendLine("rc=0")
            appendLine("wipe_cache_dir() {")
            appendLine("  label=\"\$1\"; dir=\"\$2\"; keep_subdirs=\"\$3\"")
            appendLine("  if [ ! -e \"\$dir\" ]; then echo \"- \$label (\$dir): not present, skipped\"; return 0; fi")
            appendLine("  if [ ! -d \"\$dir\" ] || [ -L \"\$dir\" ]; then echo \"! \$label (\$dir): symlink or non-directory blocked\"; rc=1; return 0; fi")
            appendLine("  find \"\$dir\" -mindepth 1 -depth -type f -exec rm -f {} + 2>&1 || rc=1")
            appendLine("  find \"\$dir\" -mindepth 1 -depth -type l -exec rm -f {} + 2>&1 || rc=1")
            appendLine("  if [ \"\$keep_subdirs\" = \"0\" ]; then")
            appendLine("    find \"\$dir\" -mindepth 1 -depth -type d -exec rmdir {} + 2>/dev/null || true")
            appendLine("  fi")
            appendLine("  echo \"- Cleared \$label (\$dir/*; root dir & SELinux preserved)\"")
            appendLine("}")
            if (dalvik) appendLine("wipe_cache_dir 'Dalvik/ART Cache' '$CACHE_PATH_DALVIK' 1")
            if (resource) appendLine("wipe_cache_dir 'Resource Cache' '$CACHE_PATH_RESOURCE' 0")
            if (packageCache) appendLine("wipe_cache_dir 'Package Cache' '$CACHE_PATH_PACKAGE' 0")
            appendLine("sync")
            appendLine("exit \"\$rc\"")
        }.trimEnd()
    }

    suspend fun listInstalledUserPackagesChecked(): Result<List<String>> = withContext(Dispatchers.IO) {
        val script = """
            raw="${'$'}(pm list packages -3 2>&1)"
            rc=${'$'}?
            if [ "${'$'}rc" -ne 0 ]; then
              printf '%s\n' "${'$'}raw" | head -n1
              exit "${'$'}rc"
            fi
            printf '%s\n' "${'$'}raw" | tr -d '\r' | sed -n 's/^package://p' | grep -E '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$' | sort -u
        """.trimIndent()
        val (rc, lines) = ShellRunner.runShellCaptureChecked(script, timeoutSeconds = 12L)
        if (rc != 0) {
            val detail = lines.firstOrNull { it.isNotBlank() }.orEmpty().ifBlank { "exit $rc" }
            return@withContext Result.failure(IllegalStateException("Package list failed ($detail)"))
        }
        Result.success(lines.map { it.trim() }.filter { isValidPackageName(it) })
    }

    suspend fun runDexoptCancellable(
        mode: DexoptMode,
        target: DexoptTarget,
        packageName: String,
        activeProcessRef: AtomicReference<Process?>,
        isCancelled: () -> Boolean,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        ShellRunner.runShellStreaming(
            script = buildDexoptScript(mode, target, packageName),
            onLine = onLine,
            timeoutSeconds = 1800L,
            activeProcessRef = activeProcessRef,
            isCancelled = isCancelled,
        )
    }

    suspend fun readSystemCacheStats(): SystemCacheStats = withContext(Dispatchers.IO) {
        if (!ShellRunner.hasRootNow()) {
            return@withContext SystemCacheStats(
                loaded = false,
                error = "Root access is required to inspect or clear system caches.",
            )
        }
        val (rc, lines) = ShellRunner.runRootCaptureChecked(buildScanSystemCachesScript(), timeoutSeconds = 10L)
        if (rc != 0 && lines.none { it.startsWith("CACHE|") }) {
            return@withContext SystemCacheStats(
                loaded = false,
                error = "Failed to inspect system caches (exit $rc).",
            )
        }
        parseSystemCacheLines(lines)
    }

    suspend fun wipeSystemCaches(
        dalvik: Boolean,
        resource: Boolean,
        packageCache: Boolean,
        activeProcessRef: AtomicReference<Process?>,
        isCancelled: () -> Boolean,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        if (!ShellRunner.hasRootNow()) {
            onLine("! Root access is required to clear system caches.")
            return@withContext 2
        }
        ShellRunner.runRootStreaming(
            script = buildSystemCachesWipeScript(dalvik, resource, packageCache),
            onLine = onLine,
            timeoutSeconds = 60L,
            activeProcessRef = activeProcessRef,
            isCancelled = isCancelled,
        )
    }

    suspend fun rebootSystem(): Result<Unit> = withContext(Dispatchers.IO) {
        if (!ShellRunner.hasRootNow()) {
            return@withContext Result.failure(IllegalStateException("Root access is required to reboot."))
        }
        val out = mutableListOf<String>()
        val rc = ShellRunner.runRootStreaming("svc power reboot || reboot", { out += it }, timeoutSeconds = 10L)
        if (rc == 0) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException(out.lastOrNull { it.isNotBlank() } ?: "Reboot command failed (exit $rc)."))
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GiB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MiB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.0f KiB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun formatDuration(elapsedMs: Long): String {
        val totalSec = (elapsedMs.coerceAtLeast(0L)) / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return if (mins > 0L) "${mins}m ${secs}s" else "${secs}s"
    }
}
