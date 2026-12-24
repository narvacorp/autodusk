package com.example.alarm

import android.Manifest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.util.Log
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.R
import java.util.UUID

class WakeAlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrating: Vibrator? = null
    private var audio: WakeAlarmAudio? = null
    private var active: WakeAlarmSession? = null
    private val timeout = Runnable { stopRinging() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RING) {
            if (active == null) {
                val now = SystemClock.elapsedRealtime()
                val deadline = intent.getLongExtra(EXTRA_DEADLINE, now + MAX_RING_MILLIS)
                startRinging((deadline - now).coerceIn(0L, MAX_RING_MILLIS))
            }
        } else {
            val session = active
            if (session == null) {
                stopSelf(startId)
            } else if (intent != null && intent.data?.fragment == session.id) {
                when (intent.action) {
                    ACTION_DISMISS -> stopRinging()
                    ACTION_SNOOZE -> if (WakeAlarmScheduler.snooze(this, session.snoozeMinutes)) {
                        stopRinging()
                    } else {
                        showWarning(getString(R.string.cannot_snooze))
                    }
                }
            }
        }
        // Se il processo muore mentre suona, Android ricrea il servizio e ripete lo squillo.
        return if (intent?.action == ACTION_RING) START_REDELIVER_INTENT else START_NOT_STICKY
    }

    private fun startRinging(remainingMillis: Long) {
        val config = WakeAlarmStore(this).read()
        val session = WakeAlarmSession(UUID.randomUUID().toString(), config.snoozeMinutes)
        createChannel(this)
        // Android vuole startForeground anche quando usciamo subito.
        try {
            startForeground(NOTIFICATION_ID, notification(session, launchFullScreen = config.enabled && remainingMillis > 0))
        } catch (error: RuntimeException) {
            Log.e("WakeAlarmService", "Servizio in primo piano rifiutato", error)
            WakeAlarmReceiver.ringWithNotificationOnly(this)
            stopSelf()
            return
        }
        if (!config.enabled || remainingMillis <= 0) {
            stopRinging()
            return
        }
        raiseAlarmVolume()
        active = session
        WakeAlarmState.publish(session)
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:WakeAlarm")
            ?.apply { acquire(remainingMillis) }
        handler.postDelayed(timeout, remainingMillis)
        if (config.vibrate) startVibration()
        audio = WakeAlarmAudio(this, handler) {
            showWarning(getString(R.string.cannot_play))
        }.also { it.start() }
    }

    /** Con il volume sveglia quasi a zero non si sentirebbe nulla: lo alziamo finché suona. */
    private fun raiseAlarmVolume() {
        val manager = getSystemService(AudioManager::class.java) ?: return
        val current = manager.getStreamVolume(AudioManager.STREAM_ALARM)
        val minimum = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM) / 2
        if (current >= minimum) return
        val store = WakeAlarmStore(this)
        if (store.previousAlarmVolume == null) store.previousAlarmVolume = current
        try {
            manager.setStreamVolume(AudioManager.STREAM_ALARM, minimum, 0)
        } catch (error: SecurityException) {
            Log.w("WakeAlarmService", "Volume sveglia non modificabile", error)
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0, 600, 900)
        vibrating = vibrator
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> vibrator.vibrate(
                VibrationEffect.createWaveform(pattern, 0),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> vibrator.vibrate(
                VibrationEffect.createWaveform(pattern, 0), wakeAlarmAudioAttributes,
            )
            else -> vibrator.vibrate(pattern, 0, wakeAlarmAudioAttributes)
        }
    }

    private fun showWarning(message: String) {
        val updated = active?.copy(message = message) ?: return
        active = updated
        WakeAlarmState.publish(updated)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, notification(updated, launchFullScreen = false))
        }
    }

    private fun notification(session: WakeAlarmSession, launchFullScreen: Boolean): Notification {
        val show = PendingIntent.getActivity(
            this, 0, WakeAlarmActivity.ringIntent(this, session.id), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle(getString(R.string.alarm))
            .setContentText(session.message ?: getString(R.string.alarm_ringing))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(show)
            .apply { if (launchFullScreen) setFullScreenIntent(show, true) }
            .addAction(0, getString(R.string.alarm_snooze), actionPendingIntent(ACTION_SNOOZE, session.id))
            .addAction(0, getString(R.string.dismiss), actionPendingIntent(ACTION_DISMISS, session.id))
            .build()
    }

    private fun actionPendingIntent(action: String, sessionId: String): PendingIntent =
        PendingIntent.getService(this, 0, commandIntent(this, action, sessionId), PendingIntent.FLAG_IMMUTABLE)

    private fun stopRinging() {
        releaseAlarm()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseAlarm() {
        handler.removeCallbacks(timeout)
        audio?.release()
        audio = null
        restoreVolume(this)
        vibrating?.cancel()
        vibrating = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        if (active != null) WakeAlarmState.publish(null)
        active = null
    }

    override fun onDestroy() {
        releaseAlarm()
        super.onDestroy()
    }

    internal companion object {
        const val CHANNEL_ID = "wake_alarm_ringing"
        private const val NOTIFICATION_ID = 338
        private const val ACTION_DISMISS = "com.example.alarm.DISMISS"
        private const val ACTION_SNOOZE = "com.example.alarm.SNOOZE"

        /** Recupero dopo una morte del processo: solo se la sveglia non sta suonando. */
        fun restorePendingVolume(context: Context) {
            if (!WakeAlarmState.ringing.value) restoreVolume(context)
        }

        private fun restoreVolume(context: Context) {
            val store = WakeAlarmStore(context)
            val previous = store.previousAlarmVolume ?: return
            val manager = context.getSystemService(AudioManager::class.java) ?: return
            try {
                manager.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
                if (manager.getStreamVolume(AudioManager.STREAM_ALARM) == previous) {
                    store.previousAlarmVolume = null
                }
            } catch (error: SecurityException) {
                Log.w("WakeAlarmService", "Volume sveglia non ripristinato", error)
            }
        }

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.alarm), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.alarm_channel_text)
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }

        fun control(context: Context, snooze: Boolean, sessionId: String) {
            context.startService(commandIntent(context, if (snooze) ACTION_SNOOZE else ACTION_DISMISS, sessionId))
        }

        private fun commandIntent(context: Context, action: String, sessionId: String): Intent =
            Intent(context, WakeAlarmService::class.java)
                .setAction(action)
                .setData(Uri.fromParts("wake-alarm", "command", sessionId))
    }
}
