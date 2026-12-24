package com.example

import android.content.res.Configuration
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.os.Build
import android.os.UserManager
import com.example.data.SettingsRepository
import com.example.dnd.DndController
import com.example.scheduler.AlarmScheduler
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NightGuardApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        createNotificationChannels()

        // Il processo può partire prima dello sblocco (sveglia): le impostazioni
        // del monitoraggio non sono ancora leggibili.
        if (getSystemService(UserManager::class.java)?.isUserUnlocked == false) return

        appScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            DndController.apply(applicationContext, settings)
            AlarmScheduler.rescheduleNextOccurrenceOnly(applicationContext, settings)
        }
    }

    /** Dopo «Ferma» il servizio sparisce: diciamo che cosa resta attivo. */
    fun notifyStopped(untilMillis: Long, dndEnabled: Boolean) {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(untilMillis))
        val dnd = dndEnabled &&
            getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        val text = listOfNotNull(
            getString(R.string.stopped_until, time),
            if (dnd) getString(R.string.stopped_dnd) else null,
            getString(R.string.stopped_alarm)
        ).joinToString(" ")
        val notification = NotificationCompat.Builder(this, CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle(getString(R.string.monitoring_paused))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setTimeoutAfter((untilMillis - System.currentTimeMillis()).coerceAtLeast(1_000L))
            .build()
        try {
            NotificationManagerCompat.from(this).notify(STOPPED_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun notifyStartFailed() {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_PRE_FADE_ID)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle(getString(R.string.monitoring_not_started))
            .setContentText(getString(R.string.monitoring_not_started_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(START_FAILED_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    /** Cambiando lingua anche i nomi dei canali vanno riscritti. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }

        val preFadeChannel = NotificationChannel(
            CHANNEL_PRE_FADE_ID,
            getString(R.string.prompt_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.prompt_channel_text)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }

        manager.createNotificationChannel(monitorChannel)
        manager.createNotificationChannel(preFadeChannel)
    }

    companion object {
        private const val START_FAILED_ID = 2003
        private const val STOPPED_ID = 2004
        const val CHANNEL_MONITOR_ID = "nightguard_monitor_channel"
        const val CHANNEL_PRE_FADE_ID = "nightguard_pre_fade_silent_channel"
    }
}
