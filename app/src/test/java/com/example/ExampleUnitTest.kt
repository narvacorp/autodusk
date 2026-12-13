package com.example

import com.example.data.SleepSettings
import com.example.scheduler.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun midnightCrossoverScheduleDetectsActiveWindow() {
        val settings = SleepSettings(
            startHour = 22,
            startMinute = 0,
            endHour = 6,
            endMinute = 0
        )

        val at2330 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
        }
        val at0215 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 15)
        }
        val at1400 = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
        }

        assertTrue(AlarmScheduler.isCurrentlyInsideWindow(settings, at2330))
        assertTrue(AlarmScheduler.isCurrentlyInsideWindow(settings, at0215))
        assertFalse(AlarmScheduler.isCurrentlyInsideWindow(settings, at1400))
    }

    @Test
    fun computeNextTriggerMillisRollsToNextDayWhenPassed() {
        val now = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 13)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 15)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val nextStart = AlarmScheduler.computeNextTriggerMillis(22, 0, now)
        val resultCal = Calendar.getInstance().apply { timeInMillis = nextStart }

        assertEquals(14, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(22, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, resultCal.get(Calendar.MINUTE))
    }
}
