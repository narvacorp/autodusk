package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.nightGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nightguard_sleep_settings"
)

data class SleepSettings(
    val scheduleEnabled: Boolean = true,
    val startHour: Int = 22,
    val startMinute: Int = 0,
    val endHour: Int = 6,
    val endMinute: Int = 0,
    val inactivityMinutes: Int = 10,
    val fadeDurationSeconds: Int = 45,
    val snoozeMinutes: Int = 10,
    val silentVideoFallbackEnabled: Boolean = false,
    val preFadePromptEnabled: Boolean = true,
    val manualMonitoringActive: Boolean = false,
    val firstLaunchOnboardingDone: Boolean = false,
    val dndEnabled: Boolean = true,
    val stoppedUntilMs: Long = 0L
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SCHEDULE_ENABLED = booleanPreferencesKey("schedule_enabled")
        val START_HOUR = intPreferencesKey("start_hour")
        val START_MINUTE = intPreferencesKey("start_minute")
        val END_HOUR = intPreferencesKey("end_hour")
        val END_MINUTE = intPreferencesKey("end_minute")
        val INACTIVITY_MINUTES = intPreferencesKey("inactivity_minutes")
        val FADE_DURATION_SECONDS = intPreferencesKey("fade_duration_seconds")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val SILENT_VIDEO_FALLBACK = booleanPreferencesKey("silent_video_fallback_enabled")
        val PRE_FADE_PROMPT_ENABLED = booleanPreferencesKey("pre_fade_prompt_enabled")
        val MANUAL_MONITORING_ACTIVE = booleanPreferencesKey("manual_monitoring_active")
        val FIRST_LAUNCH_ONBOARDING_DONE = booleanPreferencesKey("first_launch_onboarding_done")
        val DND_ENABLED = booleanPreferencesKey("dnd_enabled")
        val STOPPED_UNTIL = longPreferencesKey("stopped_until_ms")
    }

    val settingsFlow: Flow<SleepSettings> = context.nightGuardDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            SleepSettings(
                scheduleEnabled = prefs[Keys.SCHEDULE_ENABLED] ?: true,
                startHour = (prefs[Keys.START_HOUR] ?: 22).coerceIn(0, 23),
                startMinute = (prefs[Keys.START_MINUTE] ?: 0).coerceIn(0, 59),
                endHour = (prefs[Keys.END_HOUR] ?: 6).coerceIn(0, 23),
                endMinute = (prefs[Keys.END_MINUTE] ?: 0).coerceIn(0, 59),
                inactivityMinutes = (prefs[Keys.INACTIVITY_MINUTES] ?: 10).coerceIn(1, 60),
                fadeDurationSeconds = (prefs[Keys.FADE_DURATION_SECONDS] ?: 45).coerceIn(5, 180),
                snoozeMinutes = (prefs[Keys.SNOOZE_MINUTES] ?: 10).coerceIn(5, 30),
                silentVideoFallbackEnabled = prefs[Keys.SILENT_VIDEO_FALLBACK] ?: false,
                preFadePromptEnabled = prefs[Keys.PRE_FADE_PROMPT_ENABLED] ?: true,
                manualMonitoringActive = prefs[Keys.MANUAL_MONITORING_ACTIVE] ?: false,
                firstLaunchOnboardingDone = prefs[Keys.FIRST_LAUNCH_ONBOARDING_DONE] ?: false,
                dndEnabled = prefs[Keys.DND_ENABLED] ?: true,
                stoppedUntilMs = prefs[Keys.STOPPED_UNTIL] ?: 0L
            )
        }

    suspend fun setScheduleEnabled(enabled: Boolean) {
        context.nightGuardDataStore.edit { it[Keys.SCHEDULE_ENABLED] = enabled }
    }

    suspend fun setStartTime(hour: Int, minute: Int) {
        context.nightGuardDataStore.edit {
            it[Keys.START_HOUR] = hour.coerceIn(0, 23)
            it[Keys.START_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setEndTime(hour: Int, minute: Int) {
        context.nightGuardDataStore.edit {
            it[Keys.END_HOUR] = hour.coerceIn(0, 23)
            it[Keys.END_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setInactivityMinutes(minutes: Int) {
        context.nightGuardDataStore.edit { it[Keys.INACTIVITY_MINUTES] = minutes.coerceIn(1, 60) }
    }

    suspend fun setFadeDurationSeconds(seconds: Int) {
        context.nightGuardDataStore.edit { it[Keys.FADE_DURATION_SECONDS] = seconds.coerceIn(5, 180) }
    }

    suspend fun setSnoozeMinutes(minutes: Int) {
        context.nightGuardDataStore.edit { it[Keys.SNOOZE_MINUTES] = minutes.coerceIn(5, 30) }
    }

    suspend fun setSilentVideoFallbackEnabled(enabled: Boolean) {
        context.nightGuardDataStore.edit { it[Keys.SILENT_VIDEO_FALLBACK] = enabled }
    }

    suspend fun setPreFadePromptEnabled(enabled: Boolean) {
        context.nightGuardDataStore.edit { it[Keys.PRE_FADE_PROMPT_ENABLED] = enabled }
    }

    suspend fun setManualMonitoringActive(active: Boolean) {
        context.nightGuardDataStore.edit { it[Keys.MANUAL_MONITORING_ACTIVE] = active }
    }

    suspend fun setDndEnabled(enabled: Boolean) {
        context.nightGuardDataStore.edit { it[Keys.DND_ENABLED] = enabled }
    }

    suspend fun setStoppedUntil(timeMs: Long) {
        context.nightGuardDataStore.edit { it[Keys.STOPPED_UNTIL] = timeMs }
    }

    suspend fun setFirstLaunchOnboardingDone(done: Boolean) {
        context.nightGuardDataStore.edit { it[Keys.FIRST_LAUNCH_ONBOARDING_DONE] = done }
    }
}
