package com.dev.hone.data.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dev.hone.BuildConfig
import com.dev.hone.MainActivity
import com.dev.hone.R
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

data class IncomingPushMessage(
    val type: String,
    val title: String,
    val body: String,
    val repo: String = "",
    val tag: String = "",
    val prerelease: Boolean = false,
)

object PushManager {
    const val REPO = "${AppUpdater.REPO_OWNER}/${AppUpdater.REPO_NAME}"
    const val TOPIC_APP_STABLE = "hone_app_stable"
    const val TOPIC_APP_CI = "hone_app_ci"
    const val CHANNEL_ID = "hone_updates"
    const val NOTIF_ID = 4201
    const val EXTRA_OPEN_UPDATE = "com.dev.hone.extra.OPEN_UPDATE"
    private const val REQUEST_CODE_OPEN = 4202

    internal const val PREFS_NAME = "hone_prefs"
    internal const val KEY_SETUP_DONE = "setup_completed"
    internal const val KEY_UPDATE_CHANNEL = "update_channel"
    internal const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
    private const val KEY_SUBSCRIBED_TOPICS = "fcm_subscribed_topics"
    private const val KEY_TOPICS_SYNCED = "fcm_topics_synced"
    private const val KEY_NOTIFIED_TAG = "fcm_notified_update_tag"

    private val syncMutex = Mutex()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readUpdateChannel(prefs: SharedPreferences): UpdateChannel =
        UpdateChannel.entries.firstOrNull { it.name == prefs.getString(KEY_UPDATE_CHANNEL, null) }
            ?: UpdateChannel.STABLE

    private fun readSubscribedTopics(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_SUBSCRIBED_TOPICS, null)?.toSet().orEmpty()

    fun isGmsAvailable(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)

    fun isFirebaseConfigured(context: Context): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    fun fcmAppTopics(channel: UpdateChannel): Set<String> = when (channel) {
        UpdateChannel.STABLE -> setOf(TOPIC_APP_STABLE)
        UpdateChannel.CI -> setOf(TOPIC_APP_STABLE, TOPIC_APP_CI)
    }

    fun needsSync(context: Context): Boolean {
        val appContext = context.applicationContext
        val p = prefs(appContext)
        val enabled = p.getBoolean(KEY_SETUP_DONE, false) && p.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        val subscribed = readSubscribedTopics(p)
        val synced = p.getBoolean(KEY_TOPICS_SYNCED, false)
        if (!enabled) return subscribed.isNotEmpty()
        if (!isGmsAvailable(appContext) || !isFirebaseConfigured(appContext)) return false
        return !synced || subscribed != fcmAppTopics(readUpdateChannel(p))
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "App updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifications when a new Hone release is available."
        }
        nm.createNotificationChannel(channel)
    }

    fun cancelUpdateNotification(context: Context) {
        context.applicationContext.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
    }

    fun clearNotifiedTag(context: Context) {
        prefs(context).edit().remove(KEY_NOTIFIED_TAG).apply()
    }

    private suspend fun updateFcmTopicSubscription(topic: String, subscribe: Boolean): Boolean =
        suspendCancellableCoroutine { cont ->
            runCatching {
                val fm = FirebaseMessaging.getInstance()
                val task = if (subscribe) fm.subscribeToTopic(topic) else fm.unsubscribeFromTopic(topic)
                task.addOnCompleteListener { done ->
                    if (cont.isActive) cont.resume(done.isSuccessful)
                }
            }.onFailure {
                if (cont.isActive) cont.resume(false)
            }
        }

    private suspend fun clearFcmTopics(context: Context, p: SharedPreferences): Boolean {
        val existing = readSubscribedTopics(p)
        if (existing.isEmpty()) {
            p.edit().putBoolean(KEY_TOPICS_SYNCED, false).apply()
            return true
        }
        if (!isGmsAvailable(context) || !isFirebaseConfigured(context)) {
            p.edit()
                .putStringSet(KEY_SUBSCRIBED_TOPICS, emptySet())
                .putBoolean(KEY_TOPICS_SYNCED, false)
                .apply()
            return true
        }
        val remaining = existing.filterNot { topic -> updateFcmTopicSubscription(topic, subscribe = false) }.toSet()
        p.edit()
            .putStringSet(KEY_SUBSCRIBED_TOPICS, remaining)
            .putBoolean(KEY_TOPICS_SYNCED, false)
            .apply()
        return remaining.isEmpty()
    }

    suspend fun syncRegistration(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val appContext = context.applicationContext
            val p = prefs(appContext)
            val enabled = p.getBoolean(KEY_SETUP_DONE, false) && p.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
            val canUseFcm = isGmsAvailable(appContext) && isFirebaseConfigured(appContext)
            if (!enabled || !canUseFcm) {
                return@withLock clearFcmTopics(appContext, p)
            }

            val desired = fcmAppTopics(readUpdateChannel(p))
            val currentSubscribed = readSubscribedTopics(p)
            if (!force && p.getBoolean(KEY_TOPICS_SYNCED, false) && currentSubscribed == desired) {
                return@withLock true
            }
            val failedSub = desired.filterNot { topic -> updateFcmTopicSubscription(topic, subscribe = true) }
            if (failedSub.isNotEmpty()) {
                val succeeded = desired - failedSub.toSet()
                p.edit()
                    .putStringSet(KEY_SUBSCRIBED_TOPICS, currentSubscribed + succeeded)
                    .putBoolean(KEY_TOPICS_SYNCED, false)
                    .apply()
                return@withLock false
            }
            val stale = currentSubscribed - desired
            val failedUnsub = stale.filterNot { topic -> updateFcmTopicSubscription(topic, subscribe = false) }.toSet()
            p.edit()
                .putStringSet(KEY_SUBSCRIBED_TOPICS, desired + failedUnsub)
                .putBoolean(KEY_TOPICS_SYNCED, failedUnsub.isEmpty())
                .apply()
            failedUnsub.isEmpty()
        }
    }

    fun parsePushPayloadMap(data: Map<String, String>): IncomingPushMessage? {
        val type = data["type"].orEmpty().trim().lowercase()
        val tag = data["tag"].orEmpty().trim()
        val title = data["title"].orEmpty().trim()
        val body = data["body"].orEmpty().trim()
        if (type.isEmpty() || (tag.isEmpty() && title.isEmpty() && body.isEmpty())) return null
        val prerelease = data["prerelease"].orEmpty().trim().equals("true", ignoreCase = true) ||
            (AppUpdater.parseVersion(tag)?.ciBuild != null)
        return IncomingPushMessage(
            type = type,
            title = title,
            body = body,
            repo = data["repo"].orEmpty().trim(),
            tag = tag,
            prerelease = prerelease,
        )
    }

    fun shouldDeliverPush(
        type: String,
        setupCompleted: Boolean,
        autoCheckUpdates: Boolean,
        channel: UpdateChannel,
        currentVersion: String,
        tag: String,
        isPrerelease: Boolean,
        notifiedTag: String?,
        repo: String = REPO,
    ): Boolean {
        if (type != "app_update" || !setupCompleted || !autoCheckUpdates) return false
        if (repo.isNotBlank() && !repo.equals(REPO, ignoreCase = true)) return false
        val current = AppUpdater.parseVersion(currentVersion) ?: return false
        val target = AppUpdater.parseVersion(tag) ?: return false
        val effectivePre = isPrerelease || target.ciBuild != null
        if (channel == UpdateChannel.STABLE && effectivePre) return false
        if (target <= current) return false
        return tag != notifiedTag
    }

    internal fun postUpdateNotification(
        context: Context,
        tagName: String,
        isPrerelease: Boolean,
        title: String? = null,
        body: String? = null,
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val kind = if (isPrerelease) "CI pre-release" else "Stable"
        val resolvedTitle = title?.trim().orEmpty().ifBlank { "Hone update: $tagName ($kind)" }
        val resolvedBody = body?.trim().orEmpty().ifBlank {
            "Tap to download and install $tagName."
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(resolvedTitle)
            .setContentText(resolvedBody)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        return runCatching { nm.notify(NOTIF_ID, notif) }.isSuccess
    }

    fun handleIncomingPushMap(context: Context, data: Map<String, String>) {
        val msg = parsePushPayloadMap(data) ?: return
        val appContext = context.applicationContext
        val p = prefs(appContext)
        if (!shouldDeliverPush(
                type = msg.type,
                setupCompleted = p.getBoolean(KEY_SETUP_DONE, false),
                autoCheckUpdates = p.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
                channel = readUpdateChannel(p),
                currentVersion = BuildConfig.VERSION_NAME,
                tag = msg.tag,
                isPrerelease = msg.prerelease,
                notifiedTag = p.getString(KEY_NOTIFIED_TAG, null),
                repo = msg.repo,
            )
        ) {
            return
        }
        val posted = postUpdateNotification(
            context = appContext,
            tagName = msg.tag,
            isPrerelease = msg.prerelease,
            title = msg.title,
            body = msg.body,
        )
        if (posted) {
            p.edit().putString(KEY_NOTIFIED_TAG, msg.tag).apply()
        }
    }
}
