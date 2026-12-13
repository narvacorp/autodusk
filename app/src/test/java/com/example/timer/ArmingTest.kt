package com.example.timer

import com.example.data.SleepSettings
import com.example.scheduler.AlarmScheduler
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ArmingTest {

    private fun at(hour: Int): Calendar = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 13, hour, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }

    @Test
    fun armedOnlyInsideScheduledWindow() {
        assertTrue(AlarmScheduler.shouldBeArmed(SleepSettings(), at(23)))
        assertFalse(AlarmScheduler.shouldBeArmed(SleepSettings(), at(14)))
        assertFalse(AlarmScheduler.shouldBeArmed(SleepSettings(scheduleEnabled = false), at(23)))
    }

    @Test
    fun manualMonitoringArmsOutsideWindow() {
        assertTrue(AlarmScheduler.shouldBeArmed(SleepSettings(manualMonitoringActive = true), at(14)))
    }

    @Test
    fun stopHoldsUntilItExpires() {
        val stopped = SleepSettings(stoppedUntilMs = at(23).timeInMillis + 3_600_000L)
        assertFalse(AlarmScheduler.shouldBeArmed(stopped, at(23)))
        val expired = SleepSettings(stoppedUntilMs = at(23).timeInMillis - 1L)
        assertTrue(AlarmScheduler.shouldBeArmed(expired, at(23)))
    }
}
