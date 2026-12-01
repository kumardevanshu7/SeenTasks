package com.arigatolabs.seen1hr

import android.Manifest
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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class TimerNotificationService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()

        val taskTitle = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "1 Hr Focus"
        val endTimeMs = intent?.getLongExtra(EXTRA_END_TIME_MS, 0L) ?: 0L
        val extendedMin = intent?.getIntExtra(EXTRA_EXTENDED_MIN, 0) ?: 0

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val contentPending = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val subtitle = if (extendedMin > 0) {
            "Extended mode · +${extendedMin}m"
        } else {
            "Focus session running"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(taskTitle)
            .setContentText(subtitle)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (endTimeMs > System.currentTimeMillis()) {
            builder
                .setWhen(endTimeMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        val notification: Notification = builder.build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Active Focus Timer",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shows live 1-Hour countdown in your notification shade"
                    setShowBadge(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "seen_1hr_live_timer"
        private const val NOTIFICATION_ID = 1001
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_END_TIME_MS = "extra_end_time_ms"
        private const val EXTRA_EXTENDED_MIN = "extra_extended_min"

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun syncRunningNotification(
            context: Context,
            running: Boolean,
            taskTitle: String,
            endTimeMs: Long?,
            extendedMinutes: Int,
        ) {
            val validEnd = endTimeMs ?: 0L
            if (!running || validEnd <= System.currentTimeMillis() || !hasNotificationPermission(context)) {
                stopNotification(context)
                return
            }
            try {
                val intent = Intent(context, TimerNotificationService::class.java).apply {
                    putExtra(EXTRA_TITLE, taskTitle)
                    putExtra(EXTRA_END_TIME_MS, validEnd)
                    putExtra(EXTRA_EXTENDED_MIN, extendedMinutes)
                }
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Safe guard on background FGS start restrictions on Android 12+
            }
        }

        fun stopNotification(context: Context) {
            try {
                context.stopService(Intent(context, TimerNotificationService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
