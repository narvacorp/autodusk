package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object WakeAlarmScheduler {
    private const val REQUEST_RING = 1
    private const val REQUEST_SETTINGS = 2
    private val deliveryGraceMillis = TimeUnit.MINUTES.toMillis(10)

    /** Dopo un riavvio: se l'orario è passato da troppo, lo diciamo prima di riprogrammare. */
    @Synchronized
    internal fun onBoot(context: Context) {
        val store = WakeAlarmStore(context)
        val config = store.read()
        store.armedAtMillis
            ?.takeIf {
                System.currentTimeMillis() - it > deliveryGraceMillis &&
                    occurrenceAt(config, it, TimeZone.getDefault()) != null
            }
            ?.let { WakeAlarmReceiver.notifyMissed(context, it) }
        schedule(context)
    }

    @Synchronized
    fun reschedule(context: Context) {
        schedule(context)
    }

    @Synchronized
    internal fun update(context: Context, transform: (AlarmConfig) -> AlarmConfig) {
        val store = WakeAlarmStore(context)
        val previous = store.read()
        val updated = afterUserEdit(previous, transform(previous))
        store.write(if (updated.enabled) updated else updated.copy(snoozeAtMillis = null))
        schedule(context)
        if (!updated.enabled) context.stopService(Intent(context, WakeAlarmService::class.java))
    }

    @Synchronized
    internal fun claimRing(context: Context): Boolean {
        val store = WakeAlarmStore(context)
        val armed = store.armedAtMillis ?: return false
        if (armed > System.currentTimeMillis()) return false
        val config = store.read()
        val occurrence = occurrenceAt(config, armed, TimeZone.getDefault())
        if (occurrence == null) {
            schedule(context, keepDue = false)
            return false
        }

        store.armedAtMillis = null
        store.write(
            config.copy(
                lastRegularDate = occurrence.regularDate ?: config.lastRegularDate,
                snoozeAtMillis = config.snoozeAtMillis?.takeIf { it > armed },
            ),
        )
        return true
    }

    @Synchronized
    internal fun snooze(context: Context, minutes: Int): Boolean {
        val store = WakeAlarmStore(context)
        val previous = store.read()
        if (!previous.enabled || !hasExactAccess(context)) return false
        store.write(previous.copy(snoozeAtMillis = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(minutes.toLong())))
        if (schedule(context)) return true
        store.write(previous)
        schedule(context)
        return false
    }

    internal fun hasExactAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    private fun schedule(context: Context, keepDue: Boolean = true): Boolean {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        val store = WakeAlarmStore(context)
        val config = store.read()
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        // An ordinary refresh must not replace an occurrence Android is about to deliver.
        val due = store.armedAtMillis
            ?.takeIf { keepDue && now - it in 0..deliveryGraceMillis }
            ?.let { occurrenceAt(config, it, zone) }
        val occurrence = due ?: nextWakeAlarm(config, now, zone)
        val ringIntent = Intent(context, WakeAlarmReceiver::class.java).setAction(ACTION_RING)

        if (occurrence != null && hasExactAccess(context)) {
            val operation = PendingIntent.getBroadcast(context, REQUEST_RING, ringIntent, PendingIntent.FLAG_IMMUTABLE)
            val settingsIntent = PendingIntent.getActivity(
                context, REQUEST_SETTINGS, WakeAlarmActivity.settingsIntent(context), PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                // A fixed PendingIntent identity replaces the previous exact alarm without adding a duplicate.
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(occurrence.atMillis, settingsIntent), operation)
                store.armedAtMillis = occurrence.atMillis
                return true
            } catch (error: SecurityException) {
                Log.w("WakeAlarmScheduler", "Accesso agli allarmi esatti negato", error)
            }
        }

        PendingIntent.getBroadcast(
            context, REQUEST_RING, ringIntent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )?.let { manager.cancel(it) }
        store.armedAtMillis = null
        return occurrence == null
    }

    private fun occurrenceAt(config: AlarmConfig, millis: Long, zone: TimeZone): AlarmOccurrence? =
        nextWakeAlarm(config, millis - 1, zone)?.takeIf { it.atMillis == millis }
}

internal const val ACTION_RING = "com.example.alarm.RING"
internal const val EXTRA_DEADLINE = "com.example.alarm.DEADLINE"
internal const val MAX_RING_MILLIS = 10 * 60_000L
