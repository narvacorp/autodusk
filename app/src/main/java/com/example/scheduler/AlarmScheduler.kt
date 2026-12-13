package com.example.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.NightGuardApp
import com.example.data.SleepSettings
import com.example.dnd.DndController
import com.example.service.SleepMonitorService
import java.util.Calendar

object AlarmScheduler {

    const val ACTION_START_WINDOW = "com.example.action.START_SLEEP_WINDOW"
    const val ACTION_STOP_WINDOW = "com.example.action.STOP_SLEEP_WINDOW"

    private const val REQUEST_CODE_START = 1001
    private const val REQUEST_CODE_STOP = 1002
    private const val REQUEST_CODE_STOP_BACKUP = 1003
    private const val STOP_BACKUP_DELAY_MS = 60_000L

    fun isCurrentlyInsideWindow(
        settings: SleepSettings,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        val currentMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val startMinutes = settings.startHour * 60 + settings.startMinute
        val endMinutes = settings.endHour * 60 + settings.endMinute

        return when {
            startMinutes == endMinutes -> true
            startMinutes < endMinutes -> currentMinutes in startMinutes until endMinutes
            else -> currentMinutes >= startMinutes || currentMinutes < endMinutes
        }
    }

    fun shouldBeArmed(settings: SleepSettings, now: Calendar = Calendar.getInstance()): Boolean {
        if (settings.manualMonitoringActive) return true
        return settings.scheduleEnabled &&
            isCurrentlyInsideWindow(settings, now) &&
            now.timeInMillis >= settings.stoppedUntilMs
    }

    /** Scadenza da salvare quando l'utente ferma tutto: la fine della fascia in corso. */
    fun stopUntilMillis(settings: SleepSettings, now: Calendar = Calendar.getInstance()): Long {
        if (!settings.scheduleEnabled || !isCurrentlyInsideWindow(settings, now)) return 0L
        return computeNextTriggerMillis(settings.endHour, settings.endMinute, now)
    }

    fun computeNextTriggerMillis(
        targetHour: Int,
        targetMinute: Int,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val candidate = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (candidate.timeInMillis <= now.timeInMillis) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return candidate.timeInMillis
    }

    fun syncSchedule(context: Context, settings: SleepSettings) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        rescheduleNextOccurrenceOnly(context, settings)
        DndController.apply(context, settings)

        if (shouldBeArmed(settings)) {
            if (!SleepMonitorService.start(context, SleepMonitorService.ACTION_START_MONITORING)) {
                (context.applicationContext as? NightGuardApp)?.notifyStartFailed()
            }
        } else {
            SleepMonitorService.stop(context)
        }
    }

    fun rescheduleNextOccurrenceOnly(context: Context, settings: SleepSettings) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelAlarms(context, alarmManager)
        if (!settings.scheduleEnabled) return

        val now = Calendar.getInstance()
        val nextStart = computeNextTriggerMillis(settings.startHour, settings.startMinute, now)
        val nextStop = computeNextTriggerMillis(settings.endHour, settings.endMinute, now)

        scheduleExactOrFallback(
            alarmManager,
            nextStart,
            buildAlarmPendingIntent(context, ACTION_START_WINDOW, REQUEST_CODE_START)
        )
        if (settings.startHour == settings.endHour && settings.startMinute == settings.endMinute) return

        scheduleExactOrFallback(
            alarmManager,
            nextStop,
            buildAlarmPendingIntent(context, ACTION_STOP_WINDOW, REQUEST_CODE_STOP)
        )
        // Sopravvive alla revoca degli allarmi esatti: Non disturbare non resta acceso.
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextStop + STOP_BACKUP_DELAY_MS,
            buildAlarmPendingIntent(context, ACTION_STOP_WINDOW, REQUEST_CODE_STOP_BACKUP)
        )
    }

    private fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancelAlarms(context: Context, alarmManager: AlarmManager) {
        alarmManager.cancel(buildAlarmPendingIntent(context, ACTION_START_WINDOW, REQUEST_CODE_START))
        alarmManager.cancel(buildAlarmPendingIntent(context, ACTION_STOP_WINDOW, REQUEST_CODE_STOP))
        alarmManager.cancel(buildAlarmPendingIntent(context, ACTION_STOP_WINDOW, REQUEST_CODE_STOP_BACKUP))
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
