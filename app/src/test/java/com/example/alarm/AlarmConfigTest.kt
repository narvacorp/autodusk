package com.example.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class AlarmConfigTest {
    private val rome = TimeZone.getTimeZone("Europe/Rome")
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun usesDifferentTimesForDifferentDaysAndRequiresAStartedAlarm() {
        val config = config(
            Calendar.MONDAY to AlarmTime(6, 30),
            Calendar.TUESDAY to AlarmTime(8, 15),
        )
        val now = at(2026, 12, 14, 6, 0)
        assertNull(nextWakeAlarm(config.copy(enabled = false), now, rome))
        assertEquals(AlarmOccurrence(at(2026, 12, 14, 6, 30), 20261214), nextWakeAlarm(config, now, rome))
        assertEquals(
            AlarmOccurrence(at(2026, 12, 15, 8, 15), 20261215),
            nextWakeAlarm(config, at(2026, 12, 14, 6, 30), rome),
        )
    }

    @Test
    fun skipsOneDateAndFindsTheFollowingWeek() {
        val config = config(Calendar.MONDAY to AlarmTime()).copy(skipDate = 20261221)
        assertEquals(
            AlarmOccurrence(at(2026, 12, 28, 7, 0), 20261228),
            nextWakeAlarm(config, at(2026, 12, 14, 8, 0), rome),
        )
    }

    @Test
    fun skippingTomorrowStillAllowsTodaysAlarm() {
        val config = AlarmConfig(enabled = true, skipDate = 20261215)
        assertEquals(
            AlarmOccurrence(at(2026, 12, 14, 7, 0), 20261214),
            nextWakeAlarm(config, at(2026, 12, 14, 6, 0), rome),
        )
        assertEquals(
            AlarmOccurrence(at(2026, 12, 16, 7, 0), 20261216),
            nextWakeAlarm(config, at(2026, 12, 14, 8, 0), rome),
        )
    }

    @Test
    fun noDaysSelectedAndExpiredSnoozeHaveNoOccurrence() {
        val now = at(2026, 12, 14, 7, 0)
        val config = AlarmConfig(
            enabled = true,
            days = mapOf(Calendar.MONDAY to AlarmDay(enabled = false)),
            snoozeAtMillis = now,
        )
        assertNull(nextWakeAlarm(config, now, rome))
    }

    @Test
    fun snoozeCompetesWithTheRegularAlarmAndDoesNotRingWhenDisabled() {
        val now = at(2026, 12, 14, 6, 55)
        val regular = AlarmOccurrence(at(2026, 12, 14, 7, 0), 20261214)
        val config = AlarmConfig(enabled = true, snoozeAtMillis = now + 60_000)
        assertEquals(AlarmOccurrence(now + 60_000, null), nextWakeAlarm(config, now, rome))
        assertEquals(regular, nextWakeAlarm(config.copy(snoozeAtMillis = now + 600_000), now, rome))
        assertEquals(regular, nextWakeAlarm(config.copy(snoozeAtMillis = regular.atMillis), now, rome))
        assertNull(nextWakeAlarm(config.copy(enabled = false), now, rome))
    }

    @Test
    fun springGapMovesTheAlarmForwardByOneHour() {
        val config = config(Calendar.SUNDAY to AlarmTime(2, 30))
        assertEquals(
            AlarmOccurrence(at(2026, 3, 29, 1, 30, utc), 20260329),
            nextWakeAlarm(config, at(2026, 3, 29, 0, 0), rome),
        )
    }

    @Test
    fun autumnOverlapSelectsTheStandardTimeOccurrenceOnly() {
        val config = config(Calendar.SUNDAY to AlarmTime(2, 30))
        val standardTime = at(2026, 10, 25, 1, 30, utc)
        assertEquals(
            AlarmOccurrence(standardTime, 20261025),
            nextWakeAlarm(config, at(2026, 10, 25, 0, 45, utc), rome),
        )
        assertEquals(
            AlarmOccurrence(at(2026, 11, 1, 2, 30), 20261101),
            nextWakeAlarm(config, standardTime, rome),
        )
    }

    @Test
    fun changingTimeZoneKeepsTheWallTimeAndAClockResetDoesNotRepeatTheDay() {
        val london = TimeZone.getTimeZone("Europe/London")
        val now = at(2026, 12, 14, 5, 0, utc)
        val config = config(Calendar.MONDAY to AlarmTime())
        assertEquals(AlarmOccurrence(at(2026, 12, 14, 6, 0, utc), 20261214), nextWakeAlarm(config, now, rome))
        assertEquals(AlarmOccurrence(at(2026, 12, 14, 7, 0, utc), 20261214), nextWakeAlarm(config, now, london))
        assertEquals(
            AlarmOccurrence(at(2026, 12, 21, 7, 0, utc), 20261221),
            nextWakeAlarm(config.copy(lastRegularDate = 20261214), now, london),
        )
    }

    private fun config(vararg days: Pair<Int, AlarmTime>) = AlarmConfig(
        enabled = true,
        days = days.associate { (day, time) -> day to AlarmDay(time) },
    )

    private fun at(
        year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: TimeZone = rome,
    ): Long = GregorianCalendar(zone).apply {
        clear()
        set(year, month - 1, day, hour, minute)
    }.timeInMillis
}
