package com.example.state

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

enum class MonitorPhase {
    STANDBY,
    ARMED_IDLE,
    COUNTING_DOWN,
    PRE_FADE_PROMPT,
    FADING_OUT,
    TESTING_FADE
}

data class MonitorRuntimeState(
    val serviceRunning: Boolean = false,
    val phase: MonitorPhase = MonitorPhase.STANDBY,
    val isMediaAudioActive: Boolean = false,
    val isScreenInteractive: Boolean = true,
    val remainingSeconds: Int? = null,
    val totalTargetSeconds: Int? = null,
    val fadeProgress: Float = 0f,
    val preFadeRemainingSeconds: Int? = null,
    val lastTouchTimestampMs: Long = 0L,
    val lastCompletedActionText: String? = null,
    val accessibilityConnected: Boolean = false
)

interface LockScreenDelegate {
    fun performLockScreen(): Boolean
}

object SleepMonitorBus {

    private val _runtimeState = MutableStateFlow(MonitorRuntimeState())
    val runtimeState: StateFlow<MonitorRuntimeState> = _runtimeState.asStateFlow()

    private val _userInteractionEvents = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val userInteractionEvents: SharedFlow<Long> = _userInteractionEvents.asSharedFlow()

    @Volatile
    private var lockScreenDelegate: WeakReference<LockScreenDelegate>? = null

    fun registerAccessibilityDelegate(delegate: LockScreenDelegate?) {
        lockScreenDelegate = delegate?.let { WeakReference(it) }
        _runtimeState.update { it.copy(accessibilityConnected = delegate != null) }
    }

    fun requestScreenLock(): Boolean {
        return lockScreenDelegate?.get()?.performLockScreen() ?: false
    }

    fun notifyUserInteraction(timestampMs: Long = System.currentTimeMillis()) {
        _runtimeState.update { it.copy(lastTouchTimestampMs = timestampMs) }
        _userInteractionEvents.tryEmit(timestampMs)
    }

    fun updateState(transform: (MonitorRuntimeState) -> MonitorRuntimeState) {
        _runtimeState.update(transform)
    }
}
