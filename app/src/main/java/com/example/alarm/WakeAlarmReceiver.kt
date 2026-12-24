package com.example.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import java.text.DateFormat
import java.util.Date
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.R
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

class WakeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SILENCE_FALLBACK ->
                context.getSystemService(NotificationManager::class.java)?.cancel(FALLBACK_ID)
            ACTION_RING -> if (WakeAlarmScheduler.claimRing(context)) {
                try {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, WakeAlarmService::class.java).setAction(ACTION_RING)
                            .putExtra(EXTRA_DEADLINE, SystemClock.elapsedRealtime() + MAX_RING_MILLIS),
                    )
                } catch (error: IllegalStateException) {
                    Log.e("WakeAlarmReceiver", "Impossibile avviare la sveglia", error)
                    ringWithNotificationOnly(context)
                } catch (error: SecurityException) {
                    Log.e("WakeAlarmReceiver", "Impossibile avviare la sveglia", error)
                    ringWithNotificationOnly(context)
                } finally {
                    WakeAlarmScheduler.reschedule(context)
                }
            }
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED -> {
                WakeAlarmService.restorePendingVolume(context)
                WakeAlarmScheduler.onBoot(context)
            }
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                WakeAlarmService.restorePendingVolume(context)
                WakeAlarmScheduler.reschedule(context)
            }
        }
    }

    internal companion object {
        private const val FALLBACK_CHANNEL = "wake_alarm_fallback"
        private const val MISSED_CHANNEL = "wake_alarm_missed"
        private const val FALLBACK_ID = 339
        private const val MISSED_ID = 340
        private const val ACTION_SILENCE_FALLBACK = "com.example.alarm.SILENCE_FALLBACK"

        /** Ripiego: se il sistema rifiuta il servizio, suona almeno la notifica, in modo insistente. */
        fun ringWithNotificationOnly(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(FALLBACK_CHANNEL, context.getString(R.string.backup_alarm), NotificationManager.IMPORTANCE_HIGH)
                        .apply {
                            setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, wakeAlarmAudioAttributes)
                            enableVibration(true)
                        },
                )
            }
            val notification = NotificationCompat.Builder(context, FALLBACK_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_nightguard)
                .setContentTitle(context.getString(R.string.alarm))
                .setContentText(context.getString(R.string.alarm_time_now))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, AudioManager.STREAM_ALARM)
                .setAutoCancel(true)
                .setTimeoutAfter(MAX_RING_MILLIS)
                .addAction(
                    0,
                    context.getString(R.string.dismiss),
                    PendingIntent.getBroadcast(
                        context,
                        FALLBACK_ID,
                        Intent(context, WakeAlarmReceiver::class.java).setAction(ACTION_SILENCE_FALLBACK),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .build()
            notification.flags = notification.flags or Notification.FLAG_INSISTENT
            try {
                manager.notify(FALLBACK_ID, notification)
            } catch (error: SecurityException) {
                Log.e("WakeAlarmReceiver", "Notifiche non concesse", error)
            }
        }

        /** Telefono spento o riavviato troppo tardi: meglio dirlo che tacere. */
        fun notifyMissed(context: Context, atMillis: Long) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(MISSED_CHANNEL, context.getString(R.string.missed_alarms), NotificationManager.IMPORTANCE_HIGH),
                )
            }
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(atMillis))
            val notification = NotificationCompat.Builder(context, MISSED_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_nightguard)
                .setContentTitle(context.getString(R.string.missed_alarm))
                .setContentText(context.getString(R.string.missed_alarm_text, time))
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(MISSED_ID, notification)
            } catch (error: SecurityException) {
                Log.e("WakeAlarmReceiver", "Notifiche non concesse", error)
            }
        }
    }
}
