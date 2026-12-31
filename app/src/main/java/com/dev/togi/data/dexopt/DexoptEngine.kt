package com.dev.togi.data.dexopt

import com.dev.togi.data.shell.ShellRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

object DexoptEngine {
    val VALID_PKG_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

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

    fun buildScanDalvikCacheScript(): String = """
        p="/data/dalvik-cache"
        if [ -d "${'$'}p" ] && [ ! -L "${'$'}p" ]; then
          set -- ${'$'}(du -sk "${'$'}p" 2>/dev/null)
          kb="${'$'}{1:-0}"
          case "${'$'}kb" in ''|*[!0-9]*) kb=0 ;; esac
          files="${'$'}(find "${'$'}p" -type f 2>/dev/null | wc -l | tr -d '[:space:]')"
          case "${'$'}files" in ''|*[!0-9]*) files=0 ;; esac
          echo "DALVIK|1|${'$'}kb|${'$'}files"
        else
          echo "DALVIK|0|0|0"
        fi
    """.trimIndent()

    fun parseDalvikCacheLines(lines: List<String>): DalvikCacheStats {
        val row = lines.lastOrNull { it.startsWith("DALVIK|") }
            ?: return DalvikCacheStats(
                loaded = false,
                error = "Could not inspect /data/dalvik-cache. Root access is required.",
            )
        val parts = row.split('|')
        if (parts.size < 4) {
            return DalvikCacheStats(loaded = false, error = "Unexpected output reading /data/dalvik-cache.")
        }
        val exists = parts[1].trim() == "1"
        val kb = parts[2].trim().toLongOrNull()?.coerceIn(0L, Long.MAX_VALUE / 1024L) ?: 0L
        val files = parts[3].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        return DalvikCacheStats(
            exists = exists,
            bytes = kb * 1024L,
            files = files,
            loaded = true,
        )
    }

    /**
     * Deletes only regular files inside /data/dalvik-cache at any depth while keeping
     * arch and profile directories intact so Android SELinux labels remain valid.
     */
    fun buildDalvikWipeScript(): String = """
        rc=0
        if [ -d /data/dalvik-cache ] && [ ! -L /data/dalvik-cache ]; then
          find /data/dalvik-cache -type f -exec rm -f {} + 2>&1 || rc=1
          sync
          if [ "${'$'}rc" -eq 0 ]; then
            echo "Cleared /data/dalvik-cache files (arch & profile dirs preserved)."
          else
            echo "! Dalvik cache wipe finished with partial errors."
          fi
        else
          echo "! /data/dalvik-cache not found or symlink blocked."
          rc=2
        fi
        exit "${'$'}rc"
    """.trimIndent()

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

    suspend fun readDalvikCacheStats(): DalvikCacheStats = withContext(Dispatchers.IO) {
        if (!ShellRunner.hasRootNow()) {
            return@withContext DalvikCacheStats(
                loaded = false,
                error = "Root access is required to inspect or clear /data/dalvik-cache.",
            )
        }
        val (rc, lines) = ShellRunner.runRootCaptureChecked(buildScanDalvikCacheScript(), timeoutSeconds = 8L)
        if (rc != 0 && lines.none { it.startsWith("DALVIK|") }) {
            return@withContext DalvikCacheStats(
                loaded = false,
                error = "Failed to inspect /data/dalvik-cache (exit $rc).",
            )
        }
        parseDalvikCacheLines(lines)
    }

    suspend fun wipeDalvikCache(
        activeProcessRef: AtomicReference<Process?>,
        isCancelled: () -> Boolean,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        if (!ShellRunner.hasRootNow()) {
            onLine("! Root access is required to clear /data/dalvik-cache.")
            return@withContext 2
        }
        ShellRunner.runRootStreaming(
            script = buildDalvikWipeScript(),
            onLine = onLine,
            timeoutSeconds = 60L,
            activeProcessRef = activeProcessRef,
            isCancelled = isCancelled,
        )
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
