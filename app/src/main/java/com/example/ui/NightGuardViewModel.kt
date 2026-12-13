package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NightGuardApp
import com.example.data.SleepSettings
import com.example.dnd.DndController
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionSnapshot
import com.example.scheduler.AlarmScheduler
import com.example.service.SleepMonitorService
import com.example.state.MonitorRuntimeState
import com.example.state.SleepMonitorBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NightGuardUiState(
    val settings: SleepSettings = SleepSettings(),
    val settingsLoaded: Boolean = false,
    val runtime: MonitorRuntimeState = MonitorRuntimeState(),
    val permissions: PermissionSnapshot
)

class NightGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NightGuardApp
    private val repository = app.settingsRepository

    private val permissionSnapshotFlow = MutableStateFlow(PermissionHelper.checkAll(app))

    val uiState: StateFlow<NightGuardUiState> = combine(
        repository.settingsFlow.map { it to true },
        SleepMonitorBus.runtimeState,
        permissionSnapshotFlow
    ) { (settings, loaded), runtime, permissions ->
        NightGuardUiState(
            settings = settings,
            settingsLoaded = loaded,
            runtime = runtime,
            permissions = permissions
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = NightGuardUiState(
            settingsLoaded = false,
            permissions = permissionSnapshotFlow.value
        )
    )

    fun refreshPermissions() {
        permissionSnapshotFlow.value = PermissionHelper.checkAll(app)
    }

    fun setManualMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            val current = uiState.value.settings
            val stoppedUntil = if (enabled) 0L else AlarmScheduler.stopUntilMillis(current)
            // Riaccendere dentro la fascia toglie solo la sospensione: non deve
            // restare «manuale» e proseguire anche di giorno.
            val manual = enabled &&
                !(current.scheduleEnabled && AlarmScheduler.isCurrentlyInsideWindow(current))
            repository.setStoppedUntil(stoppedUntil)
            repository.setManualMonitoringActive(manual)
            val updated = current.copy(
                manualMonitoringActive = manual,
                stoppedUntilMs = stoppedUntil
            )
            if (enabled) {
                SleepMonitorService.start(app, SleepMonitorService.ACTION_START_MONITORING)
            } else {
                AlarmScheduler.syncSchedule(app, updated)
            }
        }
    }

    fun setScheduleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setScheduleEnabled(enabled)
            repository.setStoppedUntil(0L)
            val updated = uiState.value.settings.copy(scheduleEnabled = enabled, stoppedUntilMs = 0L)
            AlarmScheduler.syncSchedule(app, updated)
        }
    }

    fun setStartTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.setStartTime(hour, minute)
            val updated = keepStop(uiState.value.settings.copy(startHour = hour, startMinute = minute))
            AlarmScheduler.syncSchedule(app, updated)
        }
    }

    fun setEndTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.setEndTime(hour, minute)
            val updated = keepStop(uiState.value.settings.copy(endHour = hour, endMinute = minute))
            AlarmScheduler.syncSchedule(app, updated)
        }
    }

    private suspend fun keepStop(updated: SleepSettings): SleepSettings {
        if (updated.stoppedUntilMs <= System.currentTimeMillis()) return updated
        val until = AlarmScheduler.stopUntilMillis(updated)
        repository.setStoppedUntil(until)
        return updated.copy(stoppedUntilMs = until)
    }

    fun setDndEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDndEnabled(enabled)
            DndController.apply(app, uiState.value.settings.copy(dndEnabled = enabled))
        }
    }

    fun setInactivityMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setInactivityMinutes(minutes)
        }
    }

    fun setFadeDurationSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.setFadeDurationSeconds(seconds)
        }
    }

    fun setSnoozeMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setSnoozeMinutes(minutes)
        }
    }

    fun setSilentVideoFallbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSilentVideoFallbackEnabled(enabled)
        }
    }

    fun setPreFadePromptEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPreFadePromptEnabled(enabled)
        }
    }

    fun triggerTestFadeOut10s() {
        SleepMonitorService.start(app, SleepMonitorService.ACTION_TEST_FADE_10S)
    }

    fun snoozeNow() {
        SleepMonitorService.start(app, SleepMonitorService.ACTION_SNOOZE_10M)
    }

    fun notifyManualTouchInsideApp() {
        SleepMonitorBus.notifyUserInteraction(System.currentTimeMillis())
    }

    fun markFirstLaunchOnboardingDone() {
        viewModelScope.launch {
            repository.setFirstLaunchOnboardingDone(true)
        }
    }
}
