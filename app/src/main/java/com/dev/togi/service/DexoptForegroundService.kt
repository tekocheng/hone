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
                cancelActiveProcessAsync()
                val stopId = synchronized(taskLock) {
                    if (activeJob?.isActive != true) {
                        latestStartId = startId
                        startId
                    } else {
                        -1
                    }
                }
                if (stopId >= 0) {
                    if (stopSelfResult(stopId)) stopForegroundCompat()
                }
                START_NOT_STICKY
            }
            ACTION_START -> {
                val mode = DexoptMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) }
                    ?: DexoptMode.SPEED_PROFILE
                val target = DexoptTarget.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TARGET) }
                    ?: DexoptTarget.USER_APPS
                val pkgName = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()

                val reservedSeq = synchronized(taskLock) {
                    if (activeJob?.isActive == true || _runtimeState.value.isRunning) {
                        -1L
                    } else {
                        latestStartId = startId
                        cancelledFlag.set(false)
                        serviceJobActive.set(true)
                        _runtimeState.update {
                            DexoptRuntimeState(
                                isRunning = true,
                                activeLabel = mode.label,
                                done = 0,
                                okCount = 0,
                                total = 0,
                                currentPkg = "Preparing...",
                                lines = listOf("Starting ART Dexopt: mode=${mode.cliValue}, target=${target.label}"),
                                wipeSuccessSeq = it.wipeSuccessSeq,
                                wipeSuccessSummary = it.wipeSuccessSummary,
                            )
                        }
                        activeJobSeq += 1L
                        activeJobSeq
                    }
                }
                if (reservedSeq < 0L) {
                    val hasActiveServiceJob = synchronized(taskLock) { activeJob?.isActive == true }
                    if (!hasActiveServiceJob) {
                        stopSelf(startId)
                    }
                    return START_NOT_STICKY
                }
                val startWallMs = System.currentTimeMillis()
                val initial = buildProgressNotification(mode.label, 0, 0, "Preparing...", startWallMs)
                if (!promoteToForeground(initial, startId)) {
                    synchronized(taskLock) {
                        if (activeJobSeq == reservedSeq) {
                            activeJob = null
                            serviceJobActive.set(false)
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
                    return START_NOT_STICKY
                }
                launchDexoptJob(reservedSeq, mode, target, pkgName, startWallMs)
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
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                val reservedSeq = synchronized(taskLock) {
                    if (activeJob?.isActive == true || _runtimeState.value.isRunning) {
                        -1L
                    } else {
                        latestStartId = startId
                        cancelledFlag.set(false)
                        serviceJobActive.set(true)
                        _runtimeState.update {
                            DexoptRuntimeState(
                                isRunning = true,
                                activeLabel = "Clean System Caches",
                                done = 0,
                                total = 0,
                                currentPkg = targetsLabel,
                                lines = (it.lines + "--- Clean System Caches ($targetsLabel) ---").takeLast(200),
                                wipeSuccessSeq = it.wipeSuccessSeq,
                                wipeSuccessSummary = it.wipeSuccessSummary,
                            )
                        }
                        activeJobSeq += 1L
                        activeJobSeq
                    }
                }
                if (reservedSeq < 0L) {
                    val hasActiveServiceJob = synchronized(taskLock) { activeJob?.isActive == true }
                    if (!hasActiveServiceJob) stopSelf(startId)
                    return START_NOT_STICKY
                }
                val startWallMs = System.currentTimeMillis()
                val initial = buildProgressNotification("Clean System Caches", 0, 0, targetsLabel, startWallMs)
                if (!promoteToForeground(initial, startId)) {
                    synchronized(taskLock) {
                        if (activeJobSeq == reservedSeq) {
                            activeJob = null
                            serviceJobActive.set(false)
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
                    return START_NOT_STICKY
                }
                launchWipeJob(reservedSeq, dalvik, resource, pkgCache, targetsLabel)
                START_NOT_STICKY
            }
            else -> {
                stopSelf(startId)
                START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        if (serviceJobActive.get()) {
            cancelActiveProcessAsync()
            serviceJobActive.set(false)
        }
        serviceScope.cancel()
        super.onDestroy()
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
                false
            } else {
                stopSelf(startId)
                false
            }
        } catch (_: Throwable) {
            stopSelf(startId)
            false
        }
    }

    private fun launchDexoptJob(
        seq: Long,
        mode: DexoptMode,
        target: DexoptTarget,
        packageName: String,
        startWallMs: Long,
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val lastNotifMs = AtomicLong(0L)
        val startElapsedMs = SystemClock.elapsedRealtime()
        synchronized(taskLock) {
            activeJob = serviceScope.launch {
                var lastDone = 0
                var lastTotal = 0
                var summaryOk: Int? = null
                var summaryTotal: Int? = null
                try {
                    val rc = if (cancelledFlag.get()) {
                        130
                    } else {
                        DexoptEngine.runDexoptCancellable(
                            mode = mode,
                            target = target,
                            packageName = packageName,
                            activeProcessRef = activeProcessRef,
                            isCancelled = cancelledFlag::get,
                        ) { line ->
                            val summary = DexoptEngine.parseSummaryLine(line)
                            if (summary != null) {
                                summaryOk = summary.first
                                summaryTotal = summary.second
                                _runtimeState.update { it.copy(okCount = summary.first, total = summary.second) }
                            } else if (line.startsWith("DEXOPT_PROGRESS|")) {
                                val parts = line.split('|')
                                val done = parts.getOrNull(1)?.toIntOrNull() ?: 0
                                val total = parts.getOrNull(2)?.toIntOrNull() ?: 0
                                val pkg = parts.getOrNull(3).orEmpty()
                                lastDone = done
                                lastTotal = total
                                _runtimeState.update { it.copy(done = done, total = total, currentPkg = pkg) }
                                val now = SystemClock.elapsedRealtime()
                                if (DexoptNotificationFormatter.shouldEmitThrottledUpdate(lastNotifMs.get(), now, done, total)) {
                                    lastNotifMs.set(now)
                                    runCatching {
                                        nm?.notify(
                                            PROGRESS_NOTIF_ID,
                                            buildProgressNotification(mode.label, done, total, pkg, startWallMs),
                                        )
                                    }
                                }
                            } else {
                                _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
                            }
                        }
                    }
                    val wasCancelled = cancelledFlag.getAndSet(false) || rc == 130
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
                    val footer = if (isWarn) "! $body" else body
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            okCount = okCount,
                            total = totalCount,
                            currentPkg = "",
                            lines = (it.lines + footer).takeLast(200),
                            statusBanner = "$title: $body",
                            isBannerError = isWarn,
                        )
                    }
                    postCompletionNotification(this@DexoptForegroundService, title, body)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val msg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            currentPkg = "",
                            lines = (it.lines + "! Dexopt error: $msg").takeLast(200),
                            statusBanner = "Dexopt failed: $msg",
                            isBannerError = true,
                        )
                    }
                    postCompletionNotification(this@DexoptForegroundService, "Dexopt failed", msg)
                } finally {
                    _runtimeState.update {
                        if (it.isRunning) {
                            it.copy(
                                isRunning = false,
                                currentPkg = "",
                                statusBanner = it.statusBanner ?: "Optimization interrupted.",
                                isBannerError = true,
                            )
                        } else {
                            it
                        }
                    }
                    val stopId = synchronized(taskLock) {
                        if (activeJobSeq == seq) {
                            activeJob = null
                            serviceJobActive.set(false)
                            latestStartId
                        } else {
                            -1
                        }
                    }
                    if (stopId >= 0) {
                        if (stopSelfResult(stopId)) stopForegroundCompat()
                    }
                }
            }
        }
    }

    private fun launchWipeJob(
        seq: Long,
        dalvik: Boolean,
        resource: Boolean,
        pkgCache: Boolean,
        targetsLabel: String,
    ) {
        synchronized(taskLock) {
            activeJob = serviceScope.launch {
                var wipedAny = false
                try {
                    val rc = if (cancelledFlag.get()) {
                        130
                    } else {
                        DexoptEngine.wipeSystemCaches(
                            dalvik = dalvik,
                            resource = resource,
                            packageCache = pkgCache,
                            activeProcessRef = activeProcessRef,
                            isCancelled = cancelledFlag::get,
                        ) { line ->
                            if (line.startsWith("CACHE_WIPED|")) {
                                wipedAny = line.substringAfter('|').trim() == "1"
                            } else {
                                _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
                            }
                        }
                    }
                    val wasCancelled = cancelledFlag.getAndSet(false) || rc == 130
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
                    val isErr = !wasCancelled && rc != 0
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            currentPkg = "",
                            statusBanner = "$title: $body",
                            isBannerError = isErr,
                            wipeSuccessSeq = if (!wasCancelled && rc == 0 && wipedAny) it.wipeSuccessSeq + 1L else it.wipeSuccessSeq,
                            wipeSuccessSummary = if (!wasCancelled && rc == 0 && wipedAny) "Cleared: $targetsLabel." else it.wipeSuccessSummary,
                        )
                    }
                    postCompletionNotification(this@DexoptForegroundService, title, body)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val msg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            currentPkg = "",
                            lines = (it.lines + "! Cache cleanup error: $msg").takeLast(200),
                            statusBanner = "Cache cleanup failed: $msg",
                            isBannerError = true,
                        )
                    }
                    postCompletionNotification(this@DexoptForegroundService, "Cache cleanup failed", msg)
                } finally {
                    _runtimeState.update {
                        if (it.isRunning) {
                            it.copy(
                                isRunning = false,
                                currentPkg = "",
                                statusBanner = it.statusBanner ?: "Cache cleanup interrupted.",
                                isBannerError = true,
                            )
                        } else {
                            it
                        }
                    }
                    val stopId = synchronized(taskLock) {
                        if (activeJobSeq == seq) {
                            activeJob = null
                            serviceJobActive.set(false)
                            latestStartId
                        } else {
                            -1
                        }
                    }
                    if (stopId >= 0) {
                        if (stopSelfResult(stopId)) stopForegroundCompat()
                    }
                }
            }
        }
    }

    private fun buildProgressNotification(
        modeLabel: String,
        done: Int,
        total: Int,
        currentPkg: String,
        startWallMs: Long,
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
            .setSubText("ART Dexopt")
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
        const val ACTION_CANCEL = "com.dev.togi.action.DEXOPT_CANCEL"
        const val EXTRA_MODE = "mode"
        const val EXTRA_TARGET = "target"
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_WIPE_DALVIK = "wipe_dalvik"
        const val EXTRA_WIPE_RESOURCE = "wipe_resource"
        const val EXTRA_WIPE_PACKAGE = "wipe_package"

        private val _runtimeState = MutableStateFlow(DexoptRuntimeState())
        val runtimeState: StateFlow<DexoptRuntimeState> = _runtimeState.asStateFlow()

        private val taskLock = Any()
        private val activeProcessRef = AtomicReference<Process?>(null)
        private val cancelledFlag = AtomicBoolean(false)
        private val serviceJobActive = AtomicBoolean(false)

        fun isCancelled(): Boolean = cancelledFlag.get()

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

        fun cancelActiveProcessAsync() {
            cancelledFlag.set(true)
            Thread {
                runCatching { ShellRunner.cancelActiveShell(activeProcessRef) }
            }.apply {
                isDaemon = true
                start()
            }
        }

        fun cancelDexopt(context: Context) {
            cancelActiveProcessAsync()
            if (serviceJobActive.get()) {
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
