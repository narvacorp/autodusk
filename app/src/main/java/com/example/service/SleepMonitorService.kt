package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.NightGuardApp
import com.example.R
import com.example.data.SleepSettings
import com.example.overlay.OverlayController
import com.example.permissions.PermissionHelper
import com.example.scheduler.AlarmScheduler
import com.example.state.MonitorPhase
import com.example.state.SleepMonitorBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class SleepMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var audioManager: AudioManager
    private lateinit var powerManager: PowerManager
    private lateinit var overlayController: OverlayController
    private var notificationManager: NotificationManager? = null

    @Volatile
    private var currentSettings = SleepSettings()

    @Volatile
    private var isScreenInteractive = true

    @Volatile
    private var isMediaAudioActive = false

    @Volatile
    private var lastActivityTimestampMs = System.currentTimeMillis()

    @Volatile
    private var snoozedUntilTimestampMs = 0L

    @Volatile
    private var savedMusicVolume: Int? = null

    private var fadeJob: Job? = null
    private var monitorLoopJob: Job? = null
    private var audioCallback: AudioManager.AudioPlaybackCallback? = null
    private var screenReceiverRegistered = false
    private var isTestRunning = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    cancelFadeAndRestore(reason = "Schermo spento")
                }

                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    lastActivityTimestampMs = System.currentTimeMillis()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        overlayController = OverlayController(applicationContext)

        isScreenInteractive = powerManager.isInteractive
        lastActivityTimestampMs = System.currentTimeMillis()

        startAsForeground(buildMonitorNotification("Monitoraggio attivo", "In attesa di inattività..."))
        registerScreenReceiver()
        registerAudioMonitoring()
        observeSettingsAndInteractions()
        startMonitorTicker()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING, null -> {
                lastActivityTimestampMs = System.currentTimeMillis()
                SleepMonitorBus.updateState { it.copy(serviceRunning = true) }
            }

            ACTION_SNOOZE_10M -> {
                handleSnooze()
            }

            ACTION_STILL_WATCHING -> {
                handleUserStillWatching()
            }

            ACTION_STOP_SERVICE -> {
                serviceScope.launch {
                    val app = applicationContext as? NightGuardApp
                    app?.settingsRepository?.setManualMonitoringActive(false)
                    cancelFadeAndRestore("Monitoraggio fermato")
                    stopSelf()
                }
            }

            ACTION_TEST_FADE_10S -> {
                startTestFadeOut()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        monitorLoopJob?.cancel()
        fadeJob?.cancel()
        restoreVolumeIfSaved()
        overlayController.removeAllOverlays()
        dismissPreFadeNotification()
        unregisterAudioMonitoring()
        unregisterScreenReceiver()
        SleepMonitorBus.updateState {
            it.copy(
                serviceRunning = false,
                phase = MonitorPhase.STANDBY,
                remainingSeconds = null,
                totalTargetSeconds = null,
                fadeProgress = 0f,
                preFadeRemainingSeconds = null
            )
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                startForeground(
                    NOTIFICATION_ID_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } catch (_: Throwable) {
                try {
                    startForeground(
                        NOTIFICATION_ID_MONITOR,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } catch (_: Throwable) {
                    stopSelf()
                }
            }
        } else {
            try {
                startForeground(NOTIFICATION_ID_MONITOR, notification)
            } catch (_: Throwable) {
                stopSelf()
            }
        }
    }

    private fun observeSettingsAndInteractions() {
        val app = applicationContext as? NightGuardApp ?: return

        serviceScope.launch {
            app.settingsRepository.settingsFlow.collect { settings ->
                currentSettings = settings
            }
        }

        serviceScope.launch {
            SleepMonitorBus.userInteractionEvents.collect { timestamp ->
                lastActivityTimestampMs = timestamp
                snoozedUntilTimestampMs = 0L
                if (fadeJob?.isActive == true) {
                    cancelFadeAndRestore("Tocco rilevato")
                } else {
                    overlayController.removePreFadeBanner()
                    dismissPreFadeNotification()
                }
            }
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        screenReceiverRegistered = false
    }

    private fun registerAudioMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val callback = object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    updateMediaAudioState(configs.orEmpty())
                }
            }
            audioCallback = callback
            audioManager.registerAudioPlaybackCallback(callback, null)
            updateMediaAudioState(audioManager.activePlaybackConfigurations)
        } else {
            isMediaAudioActive = audioManager.isMusicActive
        }
    }

    private fun unregisterAudioMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioCallback?.let { audioManager.unregisterAudioPlaybackCallback(it) }
        }
        audioCallback = null
    }

    private fun updateMediaAudioState(configs: List<AudioPlaybackConfiguration>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            isMediaAudioActive = audioManager.isMusicActive
            return
        }
        val mediaActive = configs.any { config ->
            val usage = config.audioAttributes.usage
            usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_UNKNOWN
        }
        isMediaAudioActive = mediaActive || audioManager.isMusicActive
    }

    private fun startMonitorTicker() {
        monitorLoopJob?.cancel()
        monitorLoopJob = serviceScope.launch {
            while (isActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    updateMediaAudioState(audioManager.activePlaybackConfigurations)
                } else {
                    isMediaAudioActive = audioManager.isMusicActive
                }
                isScreenInteractive = powerManager.isInteractive

                if (fadeJob?.isActive != true) {
                    evaluateIdleCountdown()
                }
                delay(1000L)
            }
        }
    }

    private fun evaluateIdleCountdown() {
        val settings = currentSettings
        if (!isScreenInteractive) {
            overlayController.removePreFadeBanner()
            dismissPreFadeNotification()
            SleepMonitorBus.updateState {
                it.copy(
                    serviceRunning = true,
                    phase = MonitorPhase.ARMED_IDLE,
                    isMediaAudioActive = isMediaAudioActive,
                    isScreenInteractive = false,
                    remainingSeconds = null,
                    totalTargetSeconds = null,
                    fadeProgress = 0f,
                    preFadeRemainingSeconds = null
                )
            }
            updateMonitorNotification(
                title = "NightGuard in guardia",
                text = "Schermo spento • Resta attivo fino a fine fascia"
            )
            return
        }

        val targetSeconds: Int? = when {
            isMediaAudioActive -> settings.inactivityMinutes * 60
            settings.silentVideoFallbackEnabled -> (settings.inactivityMinutes + SILENT_FALLBACK_EXTRA_MINUTES) * 60
            else -> null
        }

        if (targetSeconds == null) {
            overlayController.removePreFadeBanner()
            dismissPreFadeNotification()
            SleepMonitorBus.updateState {
                it.copy(
                    serviceRunning = true,
                    phase = MonitorPhase.ARMED_IDLE,
                    isMediaAudioActive = false,
                    isScreenInteractive = true,
                    remainingSeconds = null,
                    totalTargetSeconds = null,
                    fadeProgress = 0f,
                    preFadeRemainingSeconds = null
                )
            }
            updateMonitorNotification(
                title = "NightGuard in attesa",
                text = "Nessuna riproduzione audio rilevata"
            )
            return
        }

        val now = System.currentTimeMillis()
        val elapsedSinceActivitySec = ((now - lastActivityTimestampMs) / 1000L).coerceAtLeast(0L).toInt()
        val baseRemaining = (targetSeconds - elapsedSinceActivitySec).coerceAtLeast(0)
        val snoozeRemaining = ((snoozedUntilTimestampMs - now) / 1000L).coerceAtLeast(0L).toInt()
        val remainingSeconds = maxOf(baseRemaining, snoozeRemaining)

        if (remainingSeconds <= 0) {
            overlayController.removePreFadeBanner()
            dismissPreFadeNotification()
            startFadeOutSequence(
                durationSeconds = settings.fadeDurationSeconds,
                isTest = false
            )
            return
        }

        val preFadeWindow = PRE_FADE_PROMPT_SECONDS.coerceAtMost((targetSeconds / 3).coerceAtLeast(5))
        if (settings.preFadePromptEnabled && remainingSeconds <= preFadeWindow) {
            SleepMonitorBus.updateState {
                it.copy(
                    serviceRunning = true,
                    phase = MonitorPhase.PRE_FADE_PROMPT,
                    isMediaAudioActive = isMediaAudioActive,
                    isScreenInteractive = true,
                    remainingSeconds = remainingSeconds,
                    totalTargetSeconds = targetSeconds,
                    fadeProgress = 0f,
                    preFadeRemainingSeconds = remainingSeconds
                )
            }
            overlayController.showOrUpdatePreFadeBanner(
                remainingSeconds = remainingSeconds,
                snoozeMinutes = settings.snoozeMinutes,
                onUserStillWatching = { handleSnooze() }
            )
            showSilentPreFadeNotification(remainingSeconds, settings.snoozeMinutes)
            updateMonitorNotification(
                title = "Stai ancora guardando?",
                text = "Fade-out tra ${remainingSeconds}s • Tocca per continuare"
            )
        } else {
            overlayController.removePreFadeBanner()
            dismissPreFadeNotification()
            SleepMonitorBus.updateState {
                it.copy(
                    serviceRunning = true,
                    phase = MonitorPhase.COUNTING_DOWN,
                    isMediaAudioActive = isMediaAudioActive,
                    isScreenInteractive = true,
                    remainingSeconds = remainingSeconds,
                    totalTargetSeconds = targetSeconds,
                    fadeProgress = 0f,
                    preFadeRemainingSeconds = null
                )
            }
            val modeLabel = if (isMediaAudioActive) "Media attivi" else "Fallback video muti"
            updateMonitorNotification(
                title = "$modeLabel • Fade-out tra ${formatDuration(remainingSeconds)}",
                text = "Tocca lo schermo per azzerare il timer"
            )
        }
    }

    private fun startTestFadeOut() {
        if (fadeJob?.isActive == true) {
            cancelFadeAndRestore("Test precedente annullato")
        }
        startFadeOutSequence(durationSeconds = TEST_FADE_DURATION_SECONDS, isTest = true)
    }

    private fun startFadeOutSequence(durationSeconds: Int, isTest: Boolean) {
        if (fadeJob?.isActive == true) return
        isTestRunning = isTest
        overlayController.removePreFadeBanner()
        dismissPreFadeNotification()

        fadeJob = serviceScope.launch {
            val wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "NightGuardSleep::FadeOutWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire((durationSeconds * 1000L) + 10_000L)
            }

            val originalVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            savedMusicVolume = originalVolume

            val steps = (durationSeconds * 4).coerceAtLeast(10)
            val stepDelayMs = (durationSeconds * 1000L) / steps
            var completedNormally = false

            try {
                for (step in 1..steps) {
                    val progress = step.toFloat() / steps.toFloat()
                    val targetVolume = (originalVolume * (1f - progress)).roundToInt().coerceAtLeast(0)

                    setMusicVolumeSafely(targetVolume)
                    overlayController.updateFadeProgress(progress)

                    val remainingSec = (((steps - step) * stepDelayMs) / 1000f).roundToInt()
                    SleepMonitorBus.updateState {
                        it.copy(
                            serviceRunning = true,
                            phase = if (isTest) MonitorPhase.TESTING_FADE else MonitorPhase.FADING_OUT,
                            isMediaAudioActive = isMediaAudioActive,
                            isScreenInteractive = isScreenInteractive,
                            remainingSeconds = remainingSec,
                            totalTargetSeconds = durationSeconds,
                            fadeProgress = progress,
                            preFadeRemainingSeconds = null
                        )
                    }
                    updateMonitorNotification(
                        title = if (isTest) "Test fade-out in corso (${remainingSec}s)" else "Fade-out notturno (${remainingSec}s)",
                        text = "Tocca lo schermo o premi Rinvia ${currentSettings.snoozeMinutes}m per annullare"
                    )
                    delay(stepDelayMs)
                }

                completedNormally = true
                executePauseAndLockSequence(originalVolume, isTest)
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (!completedNormally) {
                    restoreVolumeIfSaved()
                    overlayController.removeDimmerOverlay()
                    restoreAdaptiveBrightnessSafely()
                }
                if (wakeLock.isHeld) {
                    runCatching { wakeLock.release() }
                }
                isTestRunning = false
            }
        }
    }

    private suspend fun executePauseAndLockSequence(originalVolume: Int, isTest: Boolean) {
        pauseActiveMediaSessions()
        dispatchMediaPauseKeyEvent()
        requestAndReleaseTransientAudioFocus()

        // Lock screen while dark veil is still active to avoid any bright flash
        val locked = SleepMonitorBus.requestScreenLock()
        delay(350L)

        // Restore original volume, remove overlay, and re-enable adaptive brightness
        setMusicVolumeSafely(originalVolume)
        savedMusicVolume = null
        overlayController.removeDimmerOverlay()
        restoreAdaptiveBrightnessSafely()

        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val statusSummary = buildString {
            append(if (isTest) "Test completato alle $timeText" else "Blocco notturno eseguito alle $timeText")
            if (!locked) append(" (Accessibilità non attiva per il blocco schermo)")
        }

        lastActivityTimestampMs = System.currentTimeMillis()
        snoozedUntilTimestampMs = 0L

        SleepMonitorBus.updateState {
            it.copy(
                phase = MonitorPhase.ARMED_IDLE,
                remainingSeconds = null,
                totalTargetSeconds = null,
                fadeProgress = 0f,
                preFadeRemainingSeconds = null,
                lastCompletedActionText = statusSummary
            )
        }

        val settings = currentSettings
        val shouldKeepRunning = settings.manualMonitoringActive ||
            (settings.scheduleEnabled && AlarmScheduler.isCurrentlyInsideWindow(settings))

        if (isTest && !shouldKeepRunning) {
            stopSelf()
        } else {
            updateMonitorNotification(
                title = "Riproduzione in pausa • Schermo bloccato",
                text = "Resto attivo fino a fine fascia oraria"
            )
        }
    }

    private fun pauseActiveMediaSessions() {
        if (!PermissionHelper.isNotificationListenerGranted(this)) return
        try {
            val sessionManager = getSystemService(MediaSessionManager::class.java) ?: return
            val controllers = sessionManager.getActiveSessions(
                MediaNotificationListener.getComponentName(this)
            )
            controllers.forEach { controller ->
                try {
                    controller.transportControls.pause()
                } catch (_: Exception) {
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private fun dispatchMediaPauseKeyEvent() {
        try {
            val eventTime = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            )
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            )
        } catch (_: Exception) {
        }
    }

    private suspend fun requestAndReleaseTransientAudioFocus() {
        val listener = AudioManager.OnAudioFocusChangeListener { }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(listener)
                .build()
            try {
                audioManager.requestAudioFocus(request)
                delay(350L)
            } finally {
                audioManager.abandonAudioFocusRequest(request)
            }
        } else {
            @Suppress("DEPRECATION")
            try {
                audioManager.requestAudioFocus(
                    listener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
                delay(350L)
            } finally {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(listener)
            }
        }
    }

    private fun handleSnooze() {
        val snoozeMins = currentSettings.snoozeMinutes
        val now = System.currentTimeMillis()
        lastActivityTimestampMs = now
        snoozedUntilTimestampMs = now + snoozeMins * 60_000L
        cancelFadeAndRestore("Rinviato di $snoozeMins minuti")
    }

    private fun handleUserStillWatching() {
        lastActivityTimestampMs = System.currentTimeMillis()
        snoozedUntilTimestampMs = 0L
        cancelFadeAndRestore("Utente ancora attivo")
    }

    private fun cancelFadeAndRestore(reason: String) {
        fadeJob?.cancel()
        fadeJob = null
        restoreVolumeIfSaved()
        overlayController.removeAllOverlays()
        dismissPreFadeNotification()

        val wasTest = isTestRunning
        isTestRunning = false
        val settings = currentSettings
        val shouldKeepRunning = settings.manualMonitoringActive ||
            (settings.scheduleEnabled && AlarmScheduler.isCurrentlyInsideWindow(settings))

        if (wasTest && !shouldKeepRunning) {
            stopSelf()
            return
        }

        SleepMonitorBus.updateState {
            it.copy(
                phase = MonitorPhase.ARMED_IDLE,
                fadeProgress = 0f,
                preFadeRemainingSeconds = null
            )
        }
        updateMonitorNotification(
            title = "Monitoraggio attivo",
            text = "$reason • Timer azzerato"
        )
    }

    private fun restoreVolumeIfSaved() {
        val vol = savedMusicVolume ?: return
        savedMusicVolume = null
        setMusicVolumeSafely(vol)
    }

    private fun setMusicVolumeSafely(volume: Int) {
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                volume.coerceIn(0, max),
                0
            )
        } catch (_: Exception) {
        }
    }

    private fun restoreAdaptiveBrightnessSafely() {
        try {
            if (Settings.System.canWrite(this)) {
                Settings.System.putInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun updateMonitorNotification(title: String, text: String) {
        notificationManager?.notify(
            NOTIFICATION_ID_MONITOR,
            buildMonitorNotification(title, text)
        )
    }

    private fun buildMonitorNotification(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, SleepMonitorService::class.java).apply { action = ACTION_SNOOZE_10M },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, SleepMonitorService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeLabel = "Rinvia ${currentSettings.snoozeMinutes}m"
        return NotificationCompat.Builder(this, NightGuardApp.CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, snoozeLabel, snoozeIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    private fun showSilentPreFadeNotification(remainingSeconds: Int, snoozeMinutes: Int) {
        val stillWatchingIntent = PendingIntent.getService(
            this,
            103,
            Intent(this, SleepMonitorService::class.java).apply { action = ACTION_STILL_WATCHING },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getService(
            this,
            104,
            Intent(this, SleepMonitorService::class.java).apply { action = ACTION_SNOOZE_10M },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, NightGuardApp.CHANNEL_PRE_FADE_ID)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle("Stai ancora guardando?")
            .setContentText("Fade-out silenzioso tra ${remainingSeconds}s. Tocca per continuare.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(stillWatchingIntent)
            .addAction(0, "Sì, continuo", stillWatchingIntent)
            .addAction(0, "Rinvia ${snoozeMinutes}m", snoozeIntent)
            .build()

        notificationManager?.notify(NOTIFICATION_ID_PRE_FADE, notification)
    }

    private fun dismissPreFadeNotification() {
        notificationManager?.cancel(NOTIFICATION_ID_PRE_FADE)
    }

    private fun formatDuration(totalSeconds: Int): String {
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return if (minutes > 0) {
            String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
        } else {
            "${seconds}s"
        }
    }

    companion object {
        const val ACTION_START_MONITORING = "com.example.service.ACTION_START_MONITORING"
        const val ACTION_SNOOZE_10M = "com.example.service.ACTION_SNOOZE_10M"
        const val ACTION_STILL_WATCHING = "com.example.service.ACTION_STILL_WATCHING"
        const val ACTION_STOP_SERVICE = "com.example.service.ACTION_STOP_SERVICE"
        const val ACTION_TEST_FADE_10S = "com.example.service.ACTION_TEST_FADE_10S"

        private const val NOTIFICATION_ID_MONITOR = 2001
        private const val NOTIFICATION_ID_PRE_FADE = 2002
        private const val MAX_OVERLAY_ALPHA = 0.92f
        private const val SILENT_FALLBACK_EXTRA_MINUTES = 5
        private const val PRE_FADE_PROMPT_SECONDS = 15
        private const val TEST_FADE_DURATION_SECONDS = 10
        private const val SNOOZE_DURATION_MS = 10 * 60 * 1000L

        fun start(context: Context, action: String = ACTION_START_MONITORING) {
            val intent = Intent(context, SleepMonitorService::class.java).apply {
                this.action = action
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SleepMonitorService::class.java))
        }
    }
}
