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
    const val MIN_UPDATE_INTERVAL_MS = 400L

    fun progressPercent(done: Int, total: Int): Int? {
        if (total <= 0) return null
        return ((done.coerceAtLeast(0) * 100L) / total.toLong()).toInt().coerceIn(0, 100)
    }

    fun formatProgress(modeLabel: String, done: Int, total: Int, currentPkg: String): Pair<String, String> {
        val pct = progressPercent(done, total)
        val cleanMode = modeLabel.ifBlank { "Dexopt" }
        val title = if (pct != null) "Togi Dexopt ($cleanMode) $pct%" else "Togi Dexopt ($cleanMode)"
        val cleanPkg = currentPkg.trim()
        val body = when {
            total > 0 && cleanPkg.isNotBlank() -> "$done / $total: $cleanPkg"
            total > 0 -> "$done / $total packages"
            cleanPkg.isNotBlank() -> cleanPkg
            else -> "Compiling Android apps..."
        }
        return title to body
    }

    fun formatCompletion(modeLabel: String, done: Int, total: Int, exitCode: Int, cancelled: Boolean): Pair<String, String> {
        val cleanMode = modeLabel.ifBlank { "Dexopt" }
        return when {
            cancelled -> "Dexopt Cancelled" to if (total > 0) "Stopped at $done / $total packages ($cleanMode)." else "Cancelled ($cleanMode)."
            exitCode == 0 -> "Dexopt Completed" to if (total > 0) "Optimized $done / $total packages ($cleanMode)." else "Completed $cleanMode."
            else -> "Dexopt Finished with Warning" to if (total > 0) "Stopped at $done / $total packages (exit $exitCode)." else "Exited with code $exitCode ($cleanMode)."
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
    @Volatile private var latestStartId: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        ensureChannel(this)
        return when (intent?.action) {
            ACTION_CANCEL -> {
                cancelActiveProcess()
                val idle = synchronized(taskLock) { activeJob?.isActive != true }
                if (idle) stopSelf(startId)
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
                        cancelledFlag.set(false)
                        _runtimeState.update {
                            DexoptRuntimeState(
                                isRunning = true,
                                activeLabel = mode.label,
                                done = 0,
                                total = 0,
                                currentPkg = "Preparing...",
                                lines = listOf("Starting ART Dexopt: mode=${mode.cliValue}, target=${target.label}"),
                                bannerSeq = it.bannerSeq,
                            )
                        }
                        activeJobSeq += 1L
                        activeJobSeq
                    }
                }
                if (reservedSeq < 0L) {
                    val cur = _runtimeState.value
                    val hasActiveServiceJob = synchronized(taskLock) { activeJob?.isActive == true }
                    val promoted = promoteToForeground(
                        buildProgressNotification(cur.activeLabel.ifBlank { mode.label }, cur.done, cur.total, cur.currentPkg),
                        startId,
                    )
                    if (!hasActiveServiceJob) {
                        if (promoted) stopForegroundCompat()
                        stopSelf(startId)
                    }
                    return START_NOT_STICKY
                }
                val initial = buildProgressNotification(mode.label, 0, 0, "Preparing...")
                if (!promoteToForeground(initial, startId)) {
                    synchronized(taskLock) { if (activeJobSeq == reservedSeq) activeJob = null }
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            currentPkg = "",
                            statusBanner = "Could not start foreground service.",
                            isBannerError = true,
                            bannerSeq = it.bannerSeq + 1L,
                        )
                    }
                    return START_NOT_STICKY
                }
                launchDexoptJob(reservedSeq, mode, target, pkgName)
                START_NOT_STICKY
            }
            else -> {
                stopSelf()
                START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        cancelActiveProcess()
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
                throw e
            }
        }
    }

    private fun launchDexoptJob(seq: Long, mode: DexoptMode, target: DexoptTarget, packageName: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val lastNotifMs = AtomicLong(0L)
        synchronized(taskLock) {
            activeJob = serviceScope.launch {
                var lastDone = 0
                var lastTotal = 0
                try {
                    val rc = if (cancelledFlag.get()) {
                        130
                    } else {
                        DexoptEngine.runDexoptCancellable(mode, target, packageName, activeProcessRef) { line ->
                            if (line.startsWith("DEXOPT_PROGRESS|")) {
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
                                    runCatching { nm?.notify(PROGRESS_NOTIF_ID, buildProgressNotification(mode.label, done, total, pkg)) }
                                }
                            } else {
                                _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
                            }
                        }
                    }
                    val wasCancelled = cancelledFlag.getAndSet(false)
                    val footer = when {
                        wasCancelled -> "! Optimization cancelled by user."
                        rc == 0 -> "ART Dexopt finished cleanly (exit 0)."
                        else -> "! ART Dexopt exited with code $rc."
                    }
                    val banner = when {
                        wasCancelled -> "Dexopt cancelled."
                        rc == 0 -> "ART Dexopt (${mode.label}) completed."
                        else -> "Dexopt exited with code $rc."
                    }
                    _runtimeState.update {
                        it.copy(
                            isRunning = false,
                            currentPkg = "",
                            lines = (it.lines + footer).takeLast(200),
                            statusBanner = banner,
                            isBannerError = !wasCancelled && rc != 0,
                            bannerSeq = it.bannerSeq + 1L,
                        )
                    }
                    postCompletionNotification(mode.label, lastDone, lastTotal, rc, wasCancelled)
                } finally {
                    _runtimeState.update {
                        if (it.isRunning) {
                            it.copy(
                                isRunning = false,
                                currentPkg = "",
                                statusBanner = it.statusBanner ?: "Optimization interrupted.",
                                isBannerError = true,
                                bannerSeq = it.bannerSeq + 1L,
                            )
                        } else {
                            it
                        }
                    }
                    val stillCurrent = synchronized(taskLock) {
                        if (activeJobSeq == seq) {
                            activeJob = null
                            true
                        } else {
                            false
                        }
                    }
                    if (stillCurrent) {
                        stopForegroundCompat()
                        stopSelf(latestStartId)
                    }
                }
            }
        }
    }

    private fun buildOpenIntent(): PendingIntent {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(this, 1001, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildProgressNotification(modeLabel: String, done: Int, total: Int, currentPkg: String): Notification {
        val (title, body) = DexoptNotificationFormatter.formatProgress(modeLabel, done, total, currentPkg)
        val cancelPi = PendingIntent.getService(
            this,
            1002,
            Intent(this, DexoptForegroundService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setProgress(total.coerceAtLeast(0), done.coerceAtLeast(0), total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(buildOpenIntent())
            .addAction(0, "Cancel", cancelPi)
            .build()
    }

    private fun postCompletionNotification(modeLabel: String, done: Int, total: Int, exitCode: Int, cancelled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        val (title, body) = DexoptNotificationFormatter.formatCompletion(modeLabel, done, total, exitCode, cancelled)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(buildOpenIntent())
            .build()
        runCatching { nm.notify(RESULT_NOTIF_ID, notif) }
    }

    companion object {
        const val CHANNEL_ID = "togi_dexopt"
        private const val PROGRESS_NOTIF_ID = 2101
        private const val RESULT_NOTIF_ID = 2102
        const val ACTION_START = "com.dev.togi.action.DEXOPT_START"
        const val ACTION_CANCEL = "com.dev.togi.action.DEXOPT_CANCEL"
        const val EXTRA_MODE = "mode"
        const val EXTRA_TARGET = "target"
        const val EXTRA_PACKAGE = "package"

        private val _runtimeState = MutableStateFlow(DexoptRuntimeState())
        val runtimeState: StateFlow<DexoptRuntimeState> = _runtimeState.asStateFlow()

        private val taskLock = Any()
        private val activeProcessRef = AtomicReference<Process?>(null)
        private val cancelledFlag = AtomicBoolean(false)

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "ART Dexopt Progress", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Shows progress while Togi compiles Android packages."
                        setShowBadge(false)
                    },
                )
            }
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

        fun activeProcessRef(): AtomicReference<Process?> = activeProcessRef

        fun cancelActiveProcess() {
            cancelledFlag.set(true)
            ShellRunner.cancelActiveShell(activeProcessRef)
        }

        fun cancelDexopt(context: Context) {
            cancelActiveProcess()
            runCatching { context.startService(Intent(context, DexoptForegroundService::class.java).setAction(ACTION_CANCEL)) }
        }

        fun clearLog() {
            if (_runtimeState.value.isRunning) return
            _runtimeState.update { it.copy(done = 0, total = 0, currentPkg = "", lines = emptyList(), statusBanner = null) }
        }

        fun beginMaintenance(label: String): Boolean = synchronized(taskLock) {
            if (_runtimeState.value.isRunning) return false
            cancelledFlag.set(false)
            _runtimeState.update {
                it.copy(
                    isRunning = true,
                    activeLabel = label,
                    done = 0,
                    total = 0,
                    currentPkg = label,
                    lines = (it.lines + "--- $label ---").takeLast(200),
                )
            }
            true
        }

        fun appendLine(line: String) {
            _runtimeState.update { it.copy(lines = (it.lines + line).takeLast(200)) }
        }

        fun finishMaintenance(banner: String, isError: Boolean) {
            _runtimeState.update {
                it.copy(
                    isRunning = false,
                    currentPkg = "",
                    statusBanner = banner,
                    isBannerError = isError,
                    bannerSeq = it.bannerSeq + 1L,
                )
            }
        }
    }
}
