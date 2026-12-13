package com.example.timer

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerTest {

    @Test
    fun countsDownFromLastActivity() {
        val timer = SleepTimer(startMs = 0L)
        assertEquals(600, timer.remainingSeconds(0L, 600))
        assertEquals(540, timer.remainingSeconds(60_000L, 600))
        assertEquals(0, timer.remainingSeconds(700_000L, 600))
    }

    @Test
    fun snoozeShorterThanInactivityLastsExactlyTheSnooze() {
        val timer = SleepTimer(startMs = 0L)
        timer.snooze(nowMs = 100_000L, minutes = 5)
        // il tocco che ha premuto «Rinvia» non deve allungare il rinvio
        timer.onActivity(101_000L)
        assertEquals(299, timer.remainingSeconds(101_000L, 600))
        assertEquals(0, timer.remainingSeconds(400_000L, 600))
    }

    @Test
    fun laterActivityRestartsInactivityButNeverShortensSnooze() {
        val timer = SleepTimer(startMs = 0L)
        timer.snooze(nowMs = 0L, minutes = 20)
        timer.onActivity(60_000L)
        assertEquals(1140, timer.remainingSeconds(60_000L, 600))
        timer.onActivity(1_100_000L)
        assertEquals(600, timer.remainingSeconds(1_100_000L, 600))
    }

    @Test
    fun resetClearsSnooze() {
        val timer = SleepTimer(startMs = 0L)
        timer.snooze(nowMs = 0L, minutes = 20)
        timer.reset(1_000L)
        assertEquals(600, timer.remainingSeconds(1_000L, 600))
    }
}
