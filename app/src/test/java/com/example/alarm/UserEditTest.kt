package com.example.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class UserEditTest {

    private val zone = TimeZone.getTimeZone("Europe/Rome")

    private fun at(hour: Int, minute: Int) = GregorianCalendar(zone).apply {
        clear()
        set(2026, Calendar.DECEMBER, 13, hour, minute, 0)
    }.timeInMillis

    private fun allDays(hour: Int, minute: Int) =
        (Calendar.SUNDAY..Calendar.SATURDAY).associateWith { AlarmDay(AlarmTime(hour, minute)) }

    private val rangThisMorning =
        AlarmConfig(enabled = true, days = allDays(11, 10), lastRegularDate = 2026_12_13)

    @Test
    fun newLaterTimeRingsTheSameDay() {
        val edited = afterUserEdit(rangThisMorning, rangThisMorning.copy(days = allDays(12, 25)))
        assertEquals(at(12, 25), nextWakeAlarm(edited, at(12, 22), zone)?.atMillis)
    }

    @Test
    fun switchingBackOnForgetsTheDayAlreadyRung() {
        val off = rangThisMorning.copy(enabled = false, days = allDays(12, 25))
        val edited = afterUserEdit(off, off.copy(enabled = true))
        assertEquals(at(12, 25), nextWakeAlarm(edited, at(12, 22), zone)?.atMillis)
    }

    @Test
    fun otherSettingsKeepTheDayAlreadyRung() {
        val edited = afterUserEdit(rangThisMorning, rangThisMorning.copy(vibrate = false))
        assertEquals(2026_12_13, edited.lastRegularDate)
    }
}
