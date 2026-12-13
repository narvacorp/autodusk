package com.example.alarm

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

data class AlarmTime(val hour: Int = 7, val minute: Int = 0)

data class AlarmDay(val time: AlarmTime = AlarmTime(), val enabled: Boolean = true)

data class AlarmConfig(
    val enabled: Boolean = false,
    val days: Map<Int, AlarmDay> = (Calendar.SUNDAY..Calendar.SATURDAY).associateWith { AlarmDay() },
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 10,
    val skipDate: Int? = null,
    val snoozeAtMillis: Long? = null,
    val lastRegularDate: Int? = null,
)

data class AlarmOccurrence(val atMillis: Long, val regularDate: Int?)

/** Returns the first occurrence strictly after now. A null regularDate identifies a snooze. */
fun nextWakeAlarm(
    config: AlarmConfig,
    nowMillis: Long,
    timeZone: TimeZone,
): AlarmOccurrence? {
    val regular = nextRegularAlarm(config, nowMillis, timeZone)
    val snooze = config.snoozeAtMillis
    return if (config.enabled && snooze != null && snooze > nowMillis &&
        (regular == null || snooze < regular.atMillis)
    ) {
        AlarmOccurrence(snooze, regularDate = null)
    } else {
        regular
    }
}

internal fun nextRegularAlarm(
    config: AlarmConfig,
    nowMillis: Long,
    timeZone: TimeZone,
): AlarmOccurrence? {
    if (!config.enabled || config.days.values.none { it.enabled }) return null

    val day = alarmCalendar(nowMillis, timeZone).apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val clock = GregorianCalendar(timeZone)
    // Two weekly occurrences may be excluded by skipDate and lastRegularDate.
    repeat(22) {
        val date = day.localDateKey()
        val setting = config.days[day.get(Calendar.DAY_OF_WEEK)]
        if (setting?.enabled == true && date != config.skipDate && date != config.lastRegularDate) {
            clock.clear()
            clock.set(
                day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH),
                setting.time.hour, setting.time.minute, 0,
            )
            // GregorianCalendar moves a missing wall time forward by the gap and
            // chooses the standard-time occurrence of an ambiguous wall time.
            val candidate = clock.timeInMillis
            if (candidate > nowMillis) return AlarmOccurrence(candidate, regularDate = date)
        }
        day.add(Calendar.DAY_OF_MONTH, 1)
    }
    return null
}

internal fun alarmCalendar(millis: Long, zone: TimeZone) =
    GregorianCalendar(zone).apply { timeInMillis = millis }

internal fun Calendar.localDateKey(): Int =
    get(Calendar.YEAR) * 10_000 + (get(Calendar.MONTH) + 1) * 100 + get(Calendar.DAY_OF_MONTH)

/**
 * Un orario nuovo o la sveglia riaccesa valgono da subito: oggi non è più «già suonata».
 * Il resto delle modifiche conserva il ricordo, che evita doppi squilli ai cambi d'ora.
 */
fun afterUserEdit(previous: AlarmConfig, updated: AlarmConfig): AlarmConfig {
    val rescheduled = updated.days != previous.days || (updated.enabled && !previous.enabled)
    return if (rescheduled) updated.copy(lastRegularDate = null) else updated
}
