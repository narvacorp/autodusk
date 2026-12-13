package com.example.timer

/**
 * Conto alla rovescia di inattività. I tempi sono in millisecondi di un orologio
 * monotono (SystemClock.elapsedRealtime), così il cambio d'ora non lo altera.
 */
class SleepTimer(startMs: Long) {

    private var lastActivityMs = startMs
    private var snooze: Snooze? = null

    private data class Snooze(val setAtMs: Long, val untilMs: Long)

    @Synchronized
    fun onActivity(nowMs: Long) {
        lastActivityMs = nowMs
    }

    @Synchronized
    fun snooze(nowMs: Long, minutes: Int) {
        snooze = Snooze(nowMs, nowMs + minutes * 60_000L)
    }

    @Synchronized
    fun reset(nowMs: Long) {
        lastActivityMs = nowMs
        snooze = null
    }

    @Synchronized
    fun remainingSeconds(nowMs: Long, targetSeconds: Int): Int {
        val idle = (targetSeconds - (nowMs - lastActivityMs) / 1000L).coerceAtLeast(0L).toInt()
        val active = snooze ?: return idle
        val left = ((active.untilMs - nowMs).coerceAtLeast(0L) + 999L).div(1000L).toInt()
        // I tocchi subito dopo il rinvio sono quelli con cui lo si è chiesto.
        val touchedLater = lastActivityMs > active.setAtMs + SNOOZE_TAP_GRACE_MS
        return if (touchedLater) maxOf(left, idle) else left
    }

    private companion object {
        const val SNOOZE_TAP_GRACE_MS = 5_000L
    }
}
