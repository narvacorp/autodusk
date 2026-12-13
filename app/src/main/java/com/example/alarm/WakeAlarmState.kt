package com.example.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object WakeAlarmState {
    private val currentRinging = MutableStateFlow(false)
    private val currentSession = MutableStateFlow<WakeAlarmSession?>(null)
    val ringing: StateFlow<Boolean> = currentRinging.asStateFlow()
    internal val session = currentSession.asStateFlow()

    internal fun publish(session: WakeAlarmSession?) {
        currentSession.value = session
        currentRinging.value = session != null
    }
}

internal data class WakeAlarmSession(
    val id: String,
    val snoozeMinutes: Int,
    val message: String? = null,
)
