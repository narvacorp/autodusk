package com.example.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioManager
import android.os.Build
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
            ACTION_RING -> if (WakeAlarmScheduler.claimRing(context)) {
                try {
                    ContextCompat.startForegroundService(
                        context, Intent(context, WakeAlarmService::class.java).setAction(ACTION_RING),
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
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                WakeAlarmService.restorePendingVolume(context)
                WakeAlarmScheduler.reschedule(context)
            }
        }
    }

    /** Ripiego: se il sistema rifiuta il servizio, suona almeno la notifica, in modo insistente. */
    private fun ringWithNotificationOnly(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(FALLBACK_CHANNEL, "Sveglia di riserva", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, wakeAlarmAudioAttributes)
                        enableVibration(true)
                    },
            )
        }
        val notification = NotificationCompat.Builder(context, FALLBACK_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle("Sveglia")
            .setContentText("È l’ora della sveglia")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, AudioManager.STREAM_ALARM)
            .setAutoCancel(true)
            .build()
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        try {
            manager.notify(FALLBACK_ID, notification)
        } catch (error: SecurityException) {
            Log.e("WakeAlarmReceiver", "Notifiche non concesse", error)
        }
    }

    private companion object {
        const val FALLBACK_CHANNEL = "wake_alarm_fallback"
        const val FALLBACK_ID = 339
    }
}
