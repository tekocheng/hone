package com.dev.togi.data.dexopt

import com.dev.togi.data.shell.ShellRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

object DexoptEngine {
    private val SAFE_PKG_RE = Regex("[^A-Za-z0-9._]")

    fun buildDexoptScript(
        mode: DexoptMode,
        target: DexoptTarget,
        packageName: String = "",
    ): String {
        val cleanPkg = packageName.trim().replace(SAFE_PKG_RE, "")
        if (mode == DexoptMode.BG_JOB) {
            return """
                echo "DEXOPT_PROGRESS|0|1|bg-dexopt-job"
                echo "Running Android background dexopt job..."
                pm bg-dexopt-job 2>&1
                rc=${'$'}?
                echo "DEXOPT_PROGRESS|1|1|done"
                exit ${'$'}rc
            """.trimIndent()
        }
        val compileCmd = if (mode == DexoptMode.RESET) {
            "cmd package compile --reset"
        } else {
            "cmd package compile -m ${mode.cliValue} -f"
        }
        if (target == DexoptTarget.SINGLE_APP) {
            if (cleanPkg.isEmpty()) return "echo '! No package selected'; exit 2"
            return """
                echo "DEXOPT_PROGRESS|0|1|$cleanPkg"
                echo "Compiling $cleanPkg (${mode.cliValue})..."
                $compileCmd ${ShellRunner.shellQuote(cleanPkg)} 2>&1
                rc=${'$'}?
                echo "DEXOPT_PROGRESS|1|1|$cleanPkg"
                exit ${'$'}rc
            """.trimIndent()
        }
        val listFlag = if (target == DexoptTarget.USER_APPS) "-3" else ""
        return """
            pkgs="${'$'}(pm list packages $listFlag 2>/dev/null | tr -d '\r' | sed 's/^package://' | sort)"
            total="${'$'}(printf '%s\n' "${'$'}pkgs" | grep -c '.')"
            if [ "${'$'}{total:-0}" -le 0 ]; then
              echo "! No packages returned by pm list packages."
              exit 2
            fi
            echo "DEXOPT_PROGRESS|0|${'$'}total|starting"
            done_cnt=0
            ok_cnt=0
            for pkg in ${'$'}pkgs; do
              [ -n "${'$'}pkg" ] || continue
              echo "DEXOPT_PROGRESS|${'$'}done_cnt|${'$'}total|${'$'}pkg"
              if $compileCmd "${'$'}pkg" >/dev/null 2>&1; then
                ok_cnt=${'$'}((ok_cnt + 1))
              else
                echo "! Skipped/failed: ${'$'}pkg"
              fi
              done_cnt=${'$'}((done_cnt + 1))
            done
            echo "DEXOPT_PROGRESS|${'$'}done_cnt|${'$'}total|done"
            echo "Completed: ${'$'}ok_cnt / ${'$'}total packages (${mode.cliValue})."
            [ "${'$'}ok_cnt" -gt 0 ] || exit 1
        """.trimIndent()
    }

    fun buildScanDalvikCacheScript(): String = """
        p="/data/dalvik-cache"
        if [ -d "${'$'}p" ] && [ ! -L "${'$'}p" ]; then
          kb="${'$'}(du -sk "${'$'}p" 2>/dev/null | awk '{print ${'$'}1}')"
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
        val kb = parts[2].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val files = parts[3].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        return DalvikCacheStats(
            exists = exists,
            bytes = kb * 1024L,
            files = files,
            loaded = true,
        )
    }

    /**
     * Deletes only files inside /data/dalvik-cache while keeping arch and profile subdirectories
     * intact so Android SELinux labels remain valid on the next boot.
     */
    fun buildDalvikWipeScript(): String = """
        rc=0
        if [ -d /data/dalvik-cache ] && [ ! -L /data/dalvik-cache ]; then
          find /data/dalvik-cache -mindepth 2 -maxdepth 3 -type f -exec rm -f {} + 2>&1 || rc=1
          find /data/dalvik-cache -mindepth 1 -maxdepth 1 -type f -exec rm -f {} + 2>&1 || rc=1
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

    suspend fun listInstalledUserPackages(): List<String> = withContext(Dispatchers.IO) {
        val lines = ShellRunner.runShellCapture(
            "pm list packages -3 2>/dev/null | tr -d '\\r' | sed 's/^package://' | sort",
            timeoutSeconds = 10L,
        )
        lines.map { it.trim() }.filter { it.isNotEmpty() && !it.contains(' ') }
    }

    suspend fun runDexoptCancellable(
        mode: DexoptMode,
        target: DexoptTarget,
        packageName: String,
        activeProcessRef: AtomicReference<Process?>,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        ShellRunner.runShellStreaming(
            script = buildDexoptScript(mode, target, packageName),
            onLine = onLine,
            timeoutSeconds = 1800L,
            activeProcessRef = activeProcessRef,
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
}
