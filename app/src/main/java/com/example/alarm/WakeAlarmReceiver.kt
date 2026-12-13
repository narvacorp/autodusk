package com.example.alarm

import android.app.AlarmManager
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
                } catch (error: SecurityException) {
                    Log.e("WakeAlarmReceiver", "Impossibile avviare la sveglia", error)
                } finally {
                    WakeAlarmScheduler.reschedule(context)
                }
            }
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                WakeAlarmScheduler.onClockChanged(context)
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                WakeAlarmScheduler.reschedule(context)
        }
    }
}
