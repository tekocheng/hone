package com.dev.togi.service

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dev.togi.MainActivity
import com.dev.togi.R
import com.dev.togi.data.dexopt.AppCacheCleanSummary
import com.dev.togi.data.dexopt.AppCacheEngine
import com.dev.togi.data.dexopt.DexoptEngine
import com.dev.togi.data.dexopt.DexoptMode
import com.dev.togi.data.dexopt.DexoptRuntimeState
import com.dev.togi.data.dexopt.DexoptTarget
import com.dev.togi.data.shell.ShellRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

object DexoptNotificationFormatter {
    const val MIN_UPDATE_INTERVAL_MS = 300L

    fun progressPercent(done: Int, total: Int): Int? {
        if (total <= 0) return null
        return ((done.coerceAtLeast(0) * 100L) / total.toLong()).toInt().coerceIn(0, 100)
    }

    fun formatProgress(
        modeLabel: String,
        done: Int,
        total: Int,
        currentPkg: String,
    ): Pair<String, String> {
        val pct = progressPercent(done, total)
        val cleanMode = modeLabel.ifBlank { "Dexopt" }
        val title = if (pct != null) "Togi · $cleanMode ($pct%)" else "Togi · $cleanMode"
        val cleanPkg = currentPkg.trim()
        val body = when {
            total > 0 && cleanPkg.isNotBlank() -> "$done / $total · $cleanPkg"
            total > 0 -> "$done / $total packages"
            cleanPkg.isNotBlank() -> cleanPkg
            else -> "Compiling Android packages..."
        }
        return title to body
    }

    fun formatCompletion(
        mode: DexoptMode,
        okCount: Int,
        total: Int,
        exitCode: Int,
        cancelled: Boolean,
        elapsedLabel: String = "",
    ): Triple<String, String, Boolean> {
        val suffix = if (elapsedLabel.isNotBlank()) " ($elapsedLabel)" else ""
        return when {
            cancelled -> Triple(
                "Dexopt cancelled",
                if (total > 0) "Stopped after $okCount / $total succeeded$suffix." else "Cancelled by user$suffix.",
                false,
            )
            mode == DexoptMode.BG_JOB -> if (exitCode == 0) {
                Triple("Android BG Job completed", "Finished background dexopt job$suffix.", false)
            } else {
                Triple("Android BG Job failed", "Exited with code $exitCode$suffix.", true)
            }
            exitCode == 0 && total > 0 && okCount < total -> Triple(
                "Dexopt finished with warnings",
                "Compiled $okCount / $total packages (${mode.label})$suffix.",
                true,
            )
            exitCode == 0 -> Triple(
                "Dexopt completed",
                if (total > 0) "Compiled $okCount / $total packages (${mode.label})$suffix." else "Completed ${mode.label}$suffix.",
                false,
            )
            else -> Triple(
                "Dexopt failed",
                if (total > 0) "Compiled $okCount / $total packages (exit $exitCode)$suffix." else "Exited with code $exitCode$suffix.",
                true,
            )
        }
    }

    fun shouldEmitThrottledUpdate(
        lastEmitMs: Long,
        nowMs: Long,
        done: Int,
        total: Int,
        minIntervalMs: Long = MIN_UPDATE_INTERVAL_MS,
    ): Boolean {
        if (lastEmitMs <= 0L) return true
        if (total > 0 && done >= total) return true
        return (nowMs - lastEmitMs) >= minIntervalMs
    }
}

private class ActiveTaskHandle(
    val seq: Long,
    val processRef: AtomicReference<Process?> = AtomicReference(null),
    val cancelFlag: AtomicBoolean = AtomicBoolean(false),
)

class DexoptForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var activeJobSeq: Long = 0L
    private var latestStartId: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        return when (intent?.action) {
            ACTION_CANCEL -> {
                val stopId = synchronized(taskLock) {
                    if (activeJob?.isActive == true) {
                        // Advance latestStartId so stopSelfResult in finally releases the foreground notification.
                        latestStartId = startId
                        currentTaskRef.get()?.let(::cancelTaskAsync)
                        -1
                    } else {
                        currentTaskRef.get()?.let(::cancelTaskAsync)
                        latestStartId = startId
                        startId
                    }
                }
                if (stopId >= 0 && stopSelfResult(stopId)) stopForegroundCompat()
                START_NOT_STICKY
            }
            ACTION_START -> {
                val mode = DexoptMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) }
                    ?: DexoptMode.SPEED_PROFILE
                val target = DexoptTarget.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TARGET) }
                    ?: DexoptTarget.USER_APPS
                val pkgName = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
                runServiceTask(
                    startId = startId,
                    label = mode.label,
                    subText = "ART Dexopt",
                    initialTotal = 0,
                    initialPkg = "Preparing...",
                    initialLines = listOf("Starting ART Dexopt: mode=${mode.cliValue}, target=${target.label}"),
                    resetLines = true,
                    errorPrefix = "Dexopt",
                ) { task, startWallMs ->
                    executeDexopt(task, mode, target, pkgName, startWallMs)
                }
                START_NOT_STICKY
            }
            ACTION_WIPE_CACHES -> {
                val dalvik = intent.getBooleanExtra(EXTRA_WIPE_DALVIK, false)
                val resource = intent.getBooleanExtra(EXTRA_WIPE_RESOURCE, false)
                val pkgCache = intent.getBooleanExtra(EXTRA_WIPE_PACKAGE, false)
                val targetsLabel = listOfNotNull(
                    if (dalvik) "Dalvik/ART" else null,
                    if (resource) "Resource" else null,
                    if (pkgCache) "Package" else null,
                ).joinToString(", ")
                if (targetsLabel.isEmpty()) {
                    stopIdleStart(startId)
                    return START_NOT_STICKY
                }
                runServiceTask(
                    startId = startId,
                    label = "Clean System Caches",
                    subText = "System Caches",
                    initialTotal = 0,
                    initialPkg = targetsLabel,
                    initialLines = listOf("--- Clean System Caches ($targetsLabel) ---"),
                    resetLines = false,
                    errorPrefix = "Cache cleanup",
                ) { task, _ ->
                    executeSystemCacheWipe(task, dalvik, resource, pkgCache, targetsLabel)
                }
                START_NOT_STICKY
            }
            ACTION_CLEAN_APP_CACHES -> {
                val hasRoot = intent.getBooleanExtra(EXTRA_APP_HAS_ROOT, false)
                val includeCodeCache = intent.getBooleanExtra(EXTRA_APP_INCLUDE_CODE_CACHE, false)
                val targetsExtra = intent.getStringArrayListExtra(EXTRA_APP_TARGETS)
                val targets = targetsExtra?.toSet()
                val excluded = intent.getStringArrayListExtra(EXTRA_APP_EXCLUDED)?.toSet().orEmpty()
                val ownPkg = intent.getStringExtra(EXTRA_APP_OWN_PKG).orEmpty().ifBlank { packageName }
                val label = if (targets.isNullOrEmpty()) "Clean App Caches" else "Clean Selected Caches"
                if (targetsExtra != null && targetsExtra.isEmpty()) {
                    stopIdleStart(startId)
                    return START_NOT_STICKY
                }
                runServiceTask(
                    startId = startId,
                    label = label,
                    subText = "App Caches",
                    initialTotal = targets?.size ?: 0,
                    initialPkg = "Preparing...",
                    initialLines = listOf("--- $label ---"),
                    resetLines = false,
                    errorPrefix = "App cache cleanup",
                ) { task, startWallMs ->
                    executeAppCacheClean(task, label, hasRoot, ownPkg, includeCodeCache, targets, excluded, startWallMs)
                }
                START_NOT_STICKY
            }
            else -> {
                stopIdleStart(startId)
                START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        synchronized(taskLock) {
            currentTaskRef.get()?.let(::cancelTaskAsync)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopIdleStart(startId: Int) {
        val stopNow = synchronized(taskLock) {
            if (activeJob?.isActive == true) {
                latestStartId = startId
                false
            } else {
                true
            }
        }
        if (stopNow) stopSelf(startId)
    }

    private fun runServiceTask(
        startId: Int,
        label: String,
        subText: String,
        initialTotal: Int,
        initialPkg: String,
        initialLines: List<String>,
        resetLines: Boolean,
        errorPrefix: String,
        block: suspend (task: ActiveTaskHandle, startWallMs: Long) -> Unit,
    ) {
        val task = synchronized(taskLock) {
            if (activeJob?.isActive == true || _runtimeState.value.isRunning) {
                if (activeJob?.isActive == true) latestStartId = startId
                null
            } else {
                latestStartId = startId
                activeJobSeq += 1L
                val handle = ActiveTaskHandle(seq = activeJobSeq)
                currentTaskRef.set(handle)
                _runtimeState.update {
                    DexoptRuntimeState(
                        isRunning = true,
                        activeLabel = label,
                        done = 0,
                        okCount = 0,
                        total = initialTotal,
                        currentPkg = initialPkg,
                        lines = if (resetLines) initialLines else (it.lines + initialLines).takeLast(200),
                        wipeSuccessSeq = it.wipeSuccessSeq,
                        wipeSuccessSummary = it.wipeSuccessSummary,
                        appCacheCleanSeq = it.appCacheCleanSeq,
                    )
                }
                handle
            }
        }
        if (task == null) {
            val active = synchronized(taskLock) { activeJob?.isActive == true }
            if (!active) stopSelf(startId)
            return
        }
        val startWallMs = System.currentTimeMillis()
        val initial = buildProgressNotification(label, 0, initialTotal, initialPkg, startWallMs, subText = subText)
        if (!promoteToForeground(initial, startId)) {
            synchronized(taskLock) {
                if (activeJobSeq == task.seq) {
                    activeJob = null
                    currentTaskRef.compareAndSet(task, null)
                }
            }
            _runtimeState.update {
                it.copy(
                    isRunning = false,
                    currentPkg = "",
                    statusBanner = "Could not start foreground notification service.",
                    isBannerError = true,
                )
            }
            return
        }
        synchronized(taskLock) {
            activeJob = serviceScope.launch {
                try {
                    block(task, startWallMs)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val msg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            currentPkg = "",
                            lines = (it.lines + "! $errorPrefix error: $msg").takeLast(200),
                            statusBanner = "$errorPrefix failed: $msg",
                            isBannerError = true,
                        )
                    }
                    postCompletionNotification(this@DexoptForegroundService, "$errorPrefix failed", msg)
                } finally {
                    _runtimeState.update {
                        if (it.isRunning) {
                            it.copy(
                                isRunning = false,
                                currentPkg = "",
                                statusBanner = it.statusBanner ?: "$errorPrefix interrupted.",
                                isBannerError = true,
                            )
                        } else {
                            it
                        }
                    }
                    val stopId = synchronized(taskLock) {
                        if (activeJobSeq == task.seq) {
                            activeJob = null
                            currentTaskRef.compareAndSet(task, null)
                            latestStartId
                        } else {
                            -1
                        }
                    }
                    if (stopId >= 0 && stopSelfResult(stopId)) stopForegroundCompat()
                }
            }
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    private fun promoteToForeground(notification: Notification, startId: Int): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(PROGRESS_NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(PROGRESS_NOTIF_ID, notification)
            }
            true
        } catch (_: SecurityException) {
            stopSelf(startId)
            false
        } catch (e: IllegalStateException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                stopSelf(startId)
            } else {
                stopSelf(startId)
            }
            false
        } catch (_: Throwable) {
            stopSelf(startId)
            false
        }
    }

    private fun emitProgressLine(
        line: String,
        label: String,
        subText: String,
        startWallMs: Long,
        nm: NotificationManager?,
        lastNotifMs: AtomicLong,
    ): Pair<Int, Int>? {
        if (!line.startsWith("DEXOPT_PROGRESS|")) return null
        val parts = line.split('|')
        val done = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val total = parts.getOrNull(2)?.toIntOrNull() ?: 0
        val pkg = parts.getOrNull(3).orEmpty()
        _runtimeState.update { it.copy(done = done, total = total, currentPkg = pkg) }
        val now = SystemClock.elapsedRealtime()
        if (DexoptNotificationFormatter.shouldEmitThrottledUpdate(lastNotifMs.get(), now, done, total)) {
            lastNotifMs.set(now)
            runCatching {
                nm?.notify(
                    PROGRESS_NOTIF_ID,
                    buildProgressNotification(label, done, total, pkg, startWallMs, subText = subText),
                )
            }
        }
        return done to total
    }

    private suspend fun executeDexopt(
        task: ActiveTaskHandle,
        mode: DexoptMode,
        target: DexoptTarget,
        packageName: String,
        startWallMs: Long,
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val lastNotifMs = AtomicLong(0L)
        val startElapsedMs = SystemClock.elapsedRealtime()
        var lastDone = 0
        var lastTotal = 0
        var summaryOk: Int? = null
        var summaryTotal: Int? = null
        val rc = if (task.cancelFlag.get()) {
            130
        } else {
            DexoptEngine.runDexoptCancellable(
                mode = mode,
                target = target,
                packageName = packageName,
                activeProcessRef = task.processRef,
                isCancelled = task.cancelFlag::get,
            ) { line ->
                val summary = DexoptEngine.parseSummaryLine(line)
                if (summary != null) {
                    summaryOk = summary.first
                    summaryTotal = summary.second
                    _runtimeState.update { it.copy(okCount = summary.first, total = summary.second) }
                } else {
                    val prog = emitProgressLine(line, mode.label, "ART Dexopt", startWallMs, nm, lastNotifMs)
                    if (prog != null) {
                        lastDone = prog.first
                        lastTotal = prog.second
                    } else {
                        _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
                    }
                }
            }
        }
        val wasCancelled = task.cancelFlag.get() || rc == 130
        val okCount = summaryOk ?: if (rc == 0 && !wasCancelled) lastDone else 0
        val totalCount = summaryTotal ?: lastTotal
        val elapsedLabel = DexoptEngine.formatDuration(SystemClock.elapsedRealtime() - startElapsedMs)
        val (title, body, isWarn) = DexoptNotificationFormatter.formatCompletion(
            mode = mode,
            okCount = okCount,
            total = totalCount,
            exitCode = rc,
            cancelled = wasCancelled,
            elapsedLabel = elapsedLabel,
        )
        _runtimeState.update {
            it.copy(
                isRunning = false,
                okCount = okCount,
                total = totalCount,
                currentPkg = "",
                lines = (it.lines + (if (isWarn) "! $body" else body)).takeLast(200),
                statusBanner = "$title: $body",
                isBannerError = isWarn,
            )
        }
        postCompletionNotification(this, title, body)
    }

    private suspend fun executeSystemCacheWipe(
        task: ActiveTaskHandle,
        dalvik: Boolean,
        resource: Boolean,
        pkgCache: Boolean,
        targetsLabel: String,
    ) {
        var wipedAny = false
        val rc = if (task.cancelFlag.get()) {
            130
        } else {
            DexoptEngine.wipeSystemCaches(
                dalvik = dalvik,
                resource = resource,
                packageCache = pkgCache,
                activeProcessRef = task.processRef,
                isCancelled = task.cancelFlag::get,
            ) { line ->
                if (line.startsWith("CACHE_WIPED|")) {
                    wipedAny = line.substringAfter('|').trim() == "1"
                } else {
                    _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
                }
            }
        }
        val wasCancelled = task.cancelFlag.get() || rc == 130
        val title = when {
            wasCancelled -> "Cache cleanup cancelled"
            rc == 0 && !wipedAny -> "No cache files removed"
            rc == 0 -> "System caches cleared"
            else -> "Cache cleanup finished with warning"
        }
        val body = when {
            wasCancelled -> "Cancelled by user."
            rc == 0 && !wipedAny -> "Selected directories were not present on this device."
            rc == 0 -> "Cleared: $targetsLabel. Reboot to rebuild cleanly."
            else -> "Exited with code $rc ($targetsLabel)."
        }
        _runtimeState.update {
            it.copy(
                isRunning = false,
                currentPkg = "",
                statusBanner = "$title: $body",
                isBannerError = !wasCancelled && rc != 0,
                wipeSuccessSeq = if (!wasCancelled && rc == 0 && wipedAny) it.wipeSuccessSeq + 1L else it.wipeSuccessSeq,
                wipeSuccessSummary = if (!wasCancelled && rc == 0 && wipedAny) "Cleared: $targetsLabel." else it.wipeSuccessSummary,
            )
        }
        postCompletionNotification(this, title, body)
    }

    private suspend fun executeAppCacheClean(
        task: ActiveTaskHandle,
        label: String,
        hasRoot: Boolean,
        ownPkg: String,
        includeCodeCache: Boolean,
        targetPackages: Set<String>?,
        excludedPackages: Set<String>,
        startWallMs: Long,
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val lastNotifMs = AtomicLong(0L)
        val startElapsedMs = SystemClock.elapsedRealtime()
        var summary: AppCacheCleanSummary? = null
        val rc = if (task.cancelFlag.get()) {
            130
        } else {
            AppCacheEngine.clearAppCaches(
                hasRoot = hasRoot,
                ownPackageName = ownPkg,
                includeCodeCache = includeCodeCache,
                targetPackages = targetPackages,
                excludedPackages = excludedPackages,
                activeProcessRef = task.processRef,
                cancelFlag = task.cancelFlag,
            ) { line ->
                val parsedSummary = AppCacheEngine.parseAppCacheSummaryLine(line)
                if (parsedSummary != null) {
                    summary = parsedSummary
                } else if (emitProgressLine(line, label, "App Caches", startWallMs, nm, lastNotifMs) == null) {
                    _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
                }
            }
        }
        val wasCancelled = task.cancelFlag.get() || rc == 130
        val elapsedLabel = DexoptEngine.formatDuration(SystemClock.elapsedRealtime() - startElapsedMs)
        val s = summary
        val (title, body, isErr) = when {
            wasCancelled -> Triple("App cache cleanup cancelled", "Cancelled by user ($elapsedLabel).", false)
            rc != 0 -> Triple(
                "App cache cleanup failed",
                if (s != null) "Cleaned ${s.cleanedApps} app(s), ${s.failedDirs} error(s) ($elapsedLabel)." else "Exited with code $rc ($elapsedLabel).",
                true,
            )
            s == null -> Triple("App cache cleanup finished", "Completed ($elapsedLabel).", false)
            else -> {
                val freedText = DexoptEngine.formatBytes(s.freedBytes)
                val scopeSuffix = when {
                    !hasRoot && s.globalTrimRan -> " External freed: $freedText; pm trim-caches also ran."
                    !hasRoot -> " External freed: $freedText (internal requires Root)."
                    else -> " Approx. freed: $freedText."
                }
                val warnSuffix = if (s.failedDirs > 0) " (${s.failedDirs} path error(s))." else ""
                Triple(
                    if (s.failedDirs > 0) "App caches cleared with warnings" else "App caches cleared",
                    "Cleaned ${s.cleanedApps} app(s).$scopeSuffix$warnSuffix ($elapsedLabel).",
                    s.failedDirs > 0,
                )
            }
        }
        _runtimeState.update {
            it.copy(
                isRunning = false,
                currentPkg = "",
                lines = (it.lines + (if (isErr) "! $body" else body)).takeLast(200),
                statusBanner = "$title: $body",
                isBannerError = isErr,
                appCacheCleanSeq = if (!wasCancelled) it.appCacheCleanSeq + 1L else it.appCacheCleanSeq,
            )
        }
        postCompletionNotification(this, title, body)
    }

    private fun buildProgressNotification(
        modeLabel: String,
        done: Int,
        total: Int,
        currentPkg: String,
        startWallMs: Long,
        subText: String = "ART Dexopt",
    ): Notification {
        val (title, body) = DexoptNotificationFormatter.formatProgress(modeLabel, done, total, currentPkg)
        val cancelPi = PendingIntent.getService(
            this,
            1002,
            Intent(this, DexoptForegroundService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setSubText(subText)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setProgress(total.coerceAtLeast(0), done.coerceAtLeast(0), total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(startWallMs)
            .setUsesChronometer(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(buildOpenIntent(this))
            .addAction(0, "Stop", cancelPi)
            .build()
    }

    companion object {
        const val CHANNEL_PROGRESS = "togi_dexopt_progress"
        const val CHANNEL_RESULT = "togi_dexopt_result"
        private const val PROGRESS_NOTIF_ID = 2101
        private const val RESULT_NOTIF_ID = 2102
        const val ACTION_START = "com.dev.togi.action.DEXOPT_START"
        const val ACTION_WIPE_CACHES = "com.dev.togi.action.WIPE_CACHES"
        const val ACTION_CLEAN_APP_CACHES = "com.dev.togi.action.CLEAN_APP_CACHES"
        const val ACTION_CANCEL = "com.dev.togi.action.DEXOPT_CANCEL"
        const val EXTRA_MODE = "mode"
        const val EXTRA_TARGET = "target"
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_WIPE_DALVIK = "wipe_dalvik"
        const val EXTRA_WIPE_RESOURCE = "wipe_resource"
        const val EXTRA_WIPE_PACKAGE = "wipe_package"
        const val EXTRA_APP_HAS_ROOT = "app_has_root"
        const val EXTRA_APP_INCLUDE_CODE_CACHE = "app_include_code_cache"
        const val EXTRA_APP_TARGETS = "app_targets"
        const val EXTRA_APP_EXCLUDED = "app_excluded"
        const val EXTRA_APP_OWN_PKG = "app_own_pkg"

        private val _runtimeState = MutableStateFlow(DexoptRuntimeState())
        val runtimeState: StateFlow<DexoptRuntimeState> = _runtimeState.asStateFlow()

        private val taskLock = Any()
        private val currentTaskRef = AtomicReference<ActiveTaskHandle?>(null)

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_PROGRESS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_PROGRESS, "Dexopt Progress", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Ongoing status bar progress while Togi compiles apps."
                        setShowBadge(false)
                    },
                )
            }
            if (nm.getNotificationChannel(CHANNEL_RESULT) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_RESULT, "Dexopt Results", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Completion and warning alerts after ART Dexopt or Dalvik wipe finishes."
                    },
                )
            }
        }

        private fun buildOpenIntent(context: Context): PendingIntent {
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(context, 1001, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun postCompletionNotification(context: Context, title: String, body: String) {
            ensureChannels(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notif = NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(buildOpenIntent(context))
                .build()
            runCatching { nm.notify(RESULT_NOTIF_ID, notif) }
        }

        fun startDexopt(context: Context, mode: DexoptMode, target: DexoptTarget, packageName: String): Result<Unit> {
            val intent = Intent(context, DexoptForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_TARGET, target.name)
                putExtra(EXTRA_PACKAGE, packageName)
            }
            return runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun startWipeCaches(context: Context, dalvik: Boolean, resource: Boolean, packageCache: Boolean): Result<Unit> {
            val intent = Intent(context, DexoptForegroundService::class.java).apply {
                action = ACTION_WIPE_CACHES
                putExtra(EXTRA_WIPE_DALVIK, dalvik)
                putExtra(EXTRA_WIPE_RESOURCE, resource)
                putExtra(EXTRA_WIPE_PACKAGE, packageCache)
            }
            return runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun startCleanAppCaches(
            context: Context,
            hasRoot: Boolean,
            includeCodeCache: Boolean,
            targetPackages: Set<String>?,
            excludedPackages: Set<String>,
        ): Result<Unit> {
            val intent = Intent(context, DexoptForegroundService::class.java).apply {
                action = ACTION_CLEAN_APP_CACHES
                putExtra(EXTRA_APP_HAS_ROOT, hasRoot)
                putExtra(EXTRA_APP_INCLUDE_CODE_CACHE, includeCodeCache)
                putExtra(EXTRA_APP_OWN_PKG, context.packageName)
                if (targetPackages != null) {
                    putStringArrayListExtra(EXTRA_APP_TARGETS, ArrayList(targetPackages.sorted()))
                }
                putStringArrayListExtra(EXTRA_APP_EXCLUDED, ArrayList(excludedPackages.sorted()))
            }
            return runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        private fun cancelTaskAsync(task: ActiveTaskHandle) {
            if (!task.cancelFlag.compareAndSet(false, true)) return
            Thread {
                runCatching { ShellRunner.cancelActiveShell(task.processRef) }
            }.apply {
                isDaemon = true
                start()
            }
        }

        fun cancelDexopt(context: Context) {
            val task = synchronized(taskLock) { currentTaskRef.get() }
            if (task != null) {
                cancelTaskAsync(task)
                runCatching { context.startService(Intent(context, DexoptForegroundService::class.java).setAction(ACTION_CANCEL)) }
            }
        }

        fun clearLog() {
            if (_runtimeState.value.isRunning) return
            _runtimeState.update {
                it.copy(
                    done = 0,
                    okCount = 0,
                    total = 0,
                    currentPkg = "",
                    lines = emptyList(),
                    statusBanner = null,
                )
            }
        }
    }
}
