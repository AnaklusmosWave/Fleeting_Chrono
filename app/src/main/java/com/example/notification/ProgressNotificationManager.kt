package com.example.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.engine.TimeCalendarEngine
import com.example.model.DisplayDensity
import com.example.model.TimePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Manages the optional quiet ongoing progress notification and its lightweight background refresh.
 */
object ProgressNotificationManager {

    const val CHANNEL_ID = "suishi_progress_channel"
    const val NOTIFICATION_ID = 1001
    const val ACTION_REFRESH_PROGRESS = "com.example.action.REFRESH_PROGRESS_NOTIFICATION"

    private const val ALARM_REQUEST_CODE = 1002
    private const val OPEN_APP_REQUEST_CODE = 1003
    private const val PROGRESS_MAX = 1000
    private const val WATCHDOG_INTERVAL_MS = 60_000L

    private val tickerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null

    @Volatile
    private var latestPrefs: TimePreferences? = null

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun sync(context: Context, prefs: TimePreferences, nowMillis: Long = System.currentTimeMillis()) {
        val appContext = context.applicationContext
        latestPrefs = prefs
        if (!prefs.persistentNotificationEnabled) {
            cancel(appContext)
            return
        }
        if (!hasNotificationPermission(appContext)) {
            stopTicker()
            cancelAlarm(appContext)
            return
        }
        ensureChannel(appContext)
        showNotification(appContext, prefs, nowMillis)
        startTickerIfNeeded(appContext)
        scheduleWatchdog(appContext, nowMillis)
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        latestPrefs = null
        stopTicker()
        cancelAlarm(appContext)
        NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
    }

    private fun startTickerIfNeeded(appContext: Context) {
        if (tickerJob?.isActive == true) return
        tickerJob = tickerScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val delayMs = (1000L - (now % 1000L)).coerceIn(200L, 1000L)
                delay(delayMs)

                val prefs = latestPrefs
                if (prefs == null || !prefs.persistentNotificationEnabled) {
                    break
                }
                if (!hasNotificationPermission(appContext)) {
                    cancelAlarm(appContext)
                    break
                }
                showNotification(appContext, prefs, System.currentTimeMillis())
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun showNotification(context: Context, prefs: TimePreferences, nowMillis: Long) {
        val snapshot = TimeCalendarEngine.buildSnapshot(
            nowMillis = nowMillis,
            scope = prefs.scope,
            density = DisplayDensity.CONTINUOUS,
            lifeConfig = prefs.lifeConfig,
            weekStartDay = prefs.weekStartDay,
            customDuration = prefs.customDuration
        )
        val displayedProgress = TimeCalendarEngine.effectivePercentProgress(
            snapshot.overallProgress,
            prefs.percentDisplayMode
        )
        val progressInt = (displayedProgress * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)
        val percentText = TimeCalendarEngine.formatPercentForMode(
            snapshot.overallProgress,
            prefs.percentDisplayMode,
            decimals = prefs.percentDecimals
        )
        val titleText = when {
            snapshot.scopeTitle.startsWith(snapshot.scope.label) -> snapshot.scopeTitle
            else -> "${snapshot.scope.label} · ${snapshot.scopeTitle}"
        }

        val collapsedViews = RemoteViews(context.packageName, R.layout.notification_progress_collapsed).apply {
            setTextViewText(R.id.notif_title, titleText)
            setProgressBar(R.id.notif_progress_bar, PROGRESS_MAX, progressInt, false)
            setTextViewText(R.id.notif_percent, percentText)
        }

        val expandedViews = RemoteViews(context.packageName, R.layout.notification_progress_expanded).apply {
            setTextViewText(R.id.notif_title, titleText)
            setTextViewText(R.id.notif_position, snapshot.currentPositionLabel)
            setProgressBar(R.id.notif_progress_bar, PROGRESS_MAX, progressInt, false)
            setTextViewText(R.id.notif_percent, percentText)
            val detailVis = if (prefs.showElapsedRemaining) View.VISIBLE else View.GONE
            setViewVisibility(R.id.notif_elapsed, detailVis)
            setViewVisibility(R.id.notif_remaining, detailVis)
            setTextViewText(R.id.notif_elapsed, "經過 ${snapshot.elapsedFormatted}")
            setTextViewText(R.id.notif_remaining, "剩餘 ${snapshot.remainingFormatted}")
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            OPEN_APP_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_suishi)
            .setContentTitle(titleText)
            .setContentText(percentText)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and notify call.
        }
    }

    private fun scheduleWatchdog(context: Context, nowMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val nextTrigger = ((nowMillis / WATCHDOG_INTERVAL_MS) + 1L) * WATCHDOG_INTERVAL_MS + 250L
        val pi = refreshPendingIntent(context)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextTrigger, pi)
    }

    private fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ProgressNotificationReceiver::class.java).apply {
            action = ACTION_REFRESH_PROGRESS
        }
        val existing = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun refreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ProgressNotificationReceiver::class.java).apply {
            action = ACTION_REFRESH_PROGRESS
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
