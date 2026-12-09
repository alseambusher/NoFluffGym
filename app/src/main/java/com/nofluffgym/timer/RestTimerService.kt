package com.nofluffgym.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nofluffgym.MainActivity
import com.nofluffgym.NoFluffGymApp

class RestTimerService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels()
        when (intent?.action) {
            ACTION_START -> {
                val exName = intent.getStringExtra(EXTRA_EXERCISE_NAME).orEmpty()
                val endWallMs = intent.getLongExtra(EXTRA_END_WALL_MS, System.currentTimeMillis())
                val notification = buildOngoingNotification(exName, endWallMs, pausedRemainingSec = null)
                startForegroundCompat(notification)
            }
            ACTION_PAUSED -> {
                val exName = intent.getStringExtra(EXTRA_EXERCISE_NAME).orEmpty()
                val remainSec = intent.getIntExtra(EXTRA_REMAINING_SEC, 0)
                val notification = buildOngoingNotification(exName, 0L, pausedRemainingSec = remainSec)
                startForegroundCompat(notification)
            }
            ACTION_SKIP -> {
                (application as? NoFluffGymApp)?.container?.restTimerManager?.cancel()
                stopSelfSafely()
            }
            ACTION_CANCEL -> {
                stopSelfSafely()
            }
            ACTION_FINISHED -> {
                val exName = intent.getStringExtra(EXTRA_EXERCISE_NAME).orEmpty()
                stopForeground(STOP_FOREGROUND_REMOVE)
                showFinishedNotification(exName)
                vibrateDone()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(ONGOING_NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            // Gracefully degrade to in-app countdown if foreground/notification permission is denied.
            stopSelf()
        }
    }

    private fun stopSelfSafely() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            "Rest Timer Countdown",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows the active workout rest countdown"
            setShowBadge(false)
        }
        val doneChannel = NotificationChannel(
            CHANNEL_DONE,
            "Rest Timer Complete",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when your rest timer reaches zero"
            enableVibration(true)
        }
        manager.createNotificationChannel(ongoingChannel)
        manager.createNotificationChannel(doneChannel)
    }

    private fun buildOngoingNotification(
        exerciseName: String,
        endWallMs: Long,
        pausedRemainingSec: Int?
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val skipIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RestTimerService::class.java).apply { action = ACTION_SKIP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (exerciseName.isNotBlank()) "Rest · $exerciseName" else "Rest Timer"
        val builder = NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Skip", skipIntent)

        if (pausedRemainingSec != null) {
            val mins = pausedRemainingSec / 60
            val secs = pausedRemainingSec % 60
            builder.setContentText("Paused · %02d:%02d remaining".format(mins, secs))
        } else {
            builder
                .setWhen(endWallMs)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setContentText("Resting before your next set")
        }
        return builder.build()
    }

    private fun showFinishedNotification(exerciseName: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (exerciseName.isNotBlank()) {
            "Time for your next set of $exerciseName!"
        } else {
            "Rest complete — time for your next set!"
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Rest Finished")
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .build()
        try {
            manager.notify(FINISHED_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission denied; haptic feedback still triggers.
        }
    }

    private fun vibrateDone() {
        try {
            val pattern = longArrayOf(0, 220, 120, 260)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Vibrator::class.java)
                v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        } catch (_: Exception) {
            // Ignore vibration failures on devices without a vibrator.
        }
    }

    companion object {
        private const val CHANNEL_ONGOING = "rest_timer_ongoing"
        private const val CHANNEL_DONE = "rest_timer_done"
        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val FINISHED_NOTIFICATION_ID = 4102

        private const val ACTION_START = "com.nofluffgym.timer.START"
        private const val ACTION_PAUSED = "com.nofluffgym.timer.PAUSED"
        private const val ACTION_SKIP = "com.nofluffgym.timer.SKIP"
        private const val ACTION_CANCEL = "com.nofluffgym.timer.CANCEL"
        private const val ACTION_FINISHED = "com.nofluffgym.timer.FINISHED"

        private const val EXTRA_EXERCISE_NAME = "exercise_name"
        private const val EXTRA_END_WALL_MS = "end_wall_ms"
        private const val EXTRA_REMAINING_SEC = "remaining_sec"

        fun createBridge(context: Context): TimerNotificationBridge = object : TimerNotificationBridge {
            private val appCtx = context.applicationContext

            override fun onTimerStarted(exerciseName: String, durationSeconds: Int, endWallTimeMs: Long) {
                val intent = Intent(appCtx, RestTimerService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_EXERCISE_NAME, exerciseName)
                    putExtra(EXTRA_END_WALL_MS, endWallTimeMs)
                }
                runCatching { ContextCompat.startForegroundService(appCtx, intent) }
            }

            override fun onTimerPaused(exerciseName: String, remainingSeconds: Int) {
                val intent = Intent(appCtx, RestTimerService::class.java).apply {
                    action = ACTION_PAUSED
                    putExtra(EXTRA_EXERCISE_NAME, exerciseName)
                    putExtra(EXTRA_REMAINING_SEC, remainingSeconds)
                }
                runCatching { ContextCompat.startForegroundService(appCtx, intent) }
            }

            override fun onTimerCancelled() {
                val intent = Intent(appCtx, RestTimerService::class.java).apply {
                    action = ACTION_CANCEL
                }
                runCatching { appCtx.startService(intent) }
            }

            override fun onTimerFinished(exerciseName: String) {
                val intent = Intent(appCtx, RestTimerService::class.java).apply {
                    action = ACTION_FINISHED
                    putExtra(EXTRA_EXERCISE_NAME, exerciseName)
                }
                runCatching { appCtx.startService(intent) }
            }
        }
    }
}
