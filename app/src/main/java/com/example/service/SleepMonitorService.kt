package com.example.service

import android.text.format.DateFormat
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
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.NightGuardApp
import com.example.R
import com.example.alarm.WakeAlarmState
import com.example.data.SleepSettings
import com.example.overlay.OverlayController
import com.example.permissions.PermissionHelper
import com.example.scheduler.AlarmScheduler
import com.example.state.MonitorPhase
import com.example.state.SleepMonitorBus
import com.example.timer.SleepTimer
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
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

class SleepMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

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

    private val timer = SleepTimer(SystemClock.elapsedRealtime())
    private var settingsLoaded = false
    private var ignoreScreenOffUntilMs = 0L
    private var mediaSilentSinceMs = 0L
    private var heldFocus: AudioFocusRequest? = null
    private var postedNotificationKey: String? = null
    private var postedDeadlineMs = 0L
    // All'avvio vale true: un avviso lasciato da un processo morto va tolto.
    private var preFadeNotificationShown = true
    private val focusListener = AudioManager.OnAudioFocusChangeListener { }

    /** Salvato su disco: se il processo muore a volume abbassato, al riavvio lo rimettiamo. */
    private var savedMusicVolume: Int?
        get() = SavedVolume.get(this)
        set(value) = SavedVolume.set(this, value)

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
                    overlayController.removeAllOverlays()
                    dismissPreFadeNotification()
                    // Lo spegnimento provocato dal nostro blocco non conta come attività.
                    if (SystemClock.elapsedRealtime() >= ignoreScreenOffUntilMs) {
                        timer.onActivity(SystemClock.elapsedRealtime())
                        if (fadeJob?.isActive == true) cancelFadeAndRestore(getString(R.string.screen_off))
                    }
                }

                // Lo schermo si accende anche da solo (notifiche, chiamate): non è una
                // prova che qualcuno sia sveglio, quindi il volume non risale mentre suona.
                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    timer.onActivity(SystemClock.elapsedRealtime())
                    if (fadeJob?.isActive != true) SavedVolume.restoreIfSilent(context)
                }

                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    handleUserActivity(getString(R.string.phone_unlocked))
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

        if (!startAsForeground(buildMonitorNotification(getString(R.string.monitoring_on), getString(R.string.waiting_inactivity)))) {
            (applicationContext as? NightGuardApp)?.notifyStartFailed()
            stopSelf()
            return
        }
        SavedVolume.restoreIfSilent(this)
        registerScreenReceiver()
        registerAudioMonitoring()
        observeSettingsAndInteractions()
        startMonitorTicker()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING, null -> {
                timer.onActivity(SystemClock.elapsedRealtime())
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
                    app?.settingsRepository?.let { repository ->
                        val settings = repository.settingsFlow.first()
                        val until = AlarmScheduler.stopUntilMillis(settings)
                        repository.setStoppedUntil(until)
                        if (until > 0L) app.notifyStopped(until, settings.dndEnabled)
                        repository.setManualMonitoringActive(false)
                    }
                    cancelFadeAndRestore(getString(R.string.monitoring_stopped))
                    stopSelfResult(startId)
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
        SavedVolume.restoreIfSilent(this)
        overlayController.removeAllOverlays()
        overlayController.removeTouchSentinel()
        releaseAudioFocus()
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

    private fun startAsForeground(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_MONITOR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID_MONITOR, notification)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun observeSettingsAndInteractions() {
        val app = applicationContext as? NightGuardApp ?: return

        // La sveglia che suona ha la precedenza: via il velo, volume com'era.
        serviceScope.launch {
            WakeAlarmState.ringing.collect { ringing ->
                if (ringing) handleUserActivity(getString(R.string.alarm))
            }
        }

        serviceScope.launch {
            app.settingsRepository.settingsFlow.collect { settings ->
                currentSettings = settings
                settingsLoaded = true
            }
        }

        serviceScope.launch {
            SleepMonitorBus.userInteractionEvents.collect {
                handleUserActivity(getString(R.string.touch_detected))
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
            setMediaActive(audioManager.isMusicActive)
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
            setMediaActive(audioManager.isMusicActive)
            return
        }
        val mediaActive = configs.any { config ->
            val usage = config.audioAttributes.usage
            usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_UNKNOWN
        }
        setMediaActive(mediaActive || audioManager.isMusicActive)
    }

    /** Audio che riparte dopo un silenzio lungo: il conto ricomincia da capo. */
    private fun setMediaActive(active: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (active && !isMediaAudioActive && now - mediaSilentSinceMs > NEW_PLAYBACK_GAP_MS) {
            timer.onActivity(now)
        }
        if (!active && isMediaAudioActive) mediaSilentSinceMs = now
        isMediaAudioActive = active
    }

    private fun startMonitorTicker() {
        monitorLoopJob?.cancel()
        monitorLoopJob = serviceScope.launch {
            while (isActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    updateMediaAudioState(audioManager.activePlaybackConfigurations)
                } else {
                    setMediaActive(audioManager.isMusicActive)
                }
                isScreenInteractive = powerManager.isInteractive

                if (isScreenInteractive) {
                    overlayController.ensureTouchSentinel { SleepMonitorBus.notifyUserInteraction() }
                }

                if (fadeJob?.isActive != true) {
                    evaluateIdleCountdown()
                } else if (isInCall() && !isPhoneRinging()) {
                    cancelFadeAndRestore(getString(R.string.in_call))
                }
                delay(if (!isScreenInteractive && !isMediaAudioActive) IDLE_TICK_MS else 1000L)
            }
        }
    }

    private fun isInCall(): Boolean = audioManager.mode != AudioManager.MODE_NORMAL

    private fun isPhoneRinging(): Boolean = audioManager.mode == AudioManager.MODE_RINGTONE

    /** Durante uno squillo il fade aspetta: velo via, per leggere chi chiama. */
    private suspend fun waitWhilePhoneRings() {
        while (isPhoneRinging()) {
            overlayController.removeDimmerOverlay()
            delay(500L)
        }
    }

    private fun showIdle(title: String, text: String) {
        overlayController.removePreFadeBanner()
        dismissPreFadeNotification()
        SleepMonitorBus.updateState {
            it.copy(
                serviceRunning = true,
                phase = MonitorPhase.ARMED_IDLE,
                isMediaAudioActive = isMediaAudioActive,
                isScreenInteractive = isScreenInteractive,
                remainingSeconds = null,
                totalTargetSeconds = null,
                fadeProgress = 0f,
                preFadeRemainingSeconds = null
            )
        }
        updateMonitorNotification(title = title, text = text)
    }

    private fun evaluateIdleCountdown() {
        if (!settingsLoaded) return
        val settings = currentSettings
        if (!AlarmScheduler.shouldBeArmed(settings)) {
            if (SavedVolume.isWaiting(this)) {
                showIdle(getString(R.string.volume_zero), getString(R.string.volume_zero_text))
                return
            }
            SavedVolume.restoreIfSilent(this)
            stopSelf()
            return
        }
        val now = SystemClock.elapsedRealtime()

        if (WakeAlarmState.ringing.value) {
            timer.onActivity(now)
            showIdle(getString(R.string.alarm), getString(R.string.timer_after_alarm))
            return
        }

        if (isInCall()) {
            if (!isPhoneRinging()) timer.onActivity(now)
            showIdle(getString(R.string.in_call), getString(R.string.timer_after_call))
            return
        }

        val targetSeconds: Int? = when {
            isMediaAudioActive -> settings.inactivityMinutes * 60
            isScreenInteractive && settings.silentVideoFallbackEnabled ->
                (settings.inactivityMinutes + SILENT_FALLBACK_EXTRA_MINUTES) * 60
            else -> null
        }

        if (targetSeconds == null) {
            showIdle(getString(R.string.app_waiting), getString(R.string.no_playback))
            return
        }

        val remainingSeconds = timer.remainingSeconds(now, targetSeconds)

        if (remainingSeconds <= 0) {
            startFadeOutSequence(durationSeconds = settings.fadeDurationSeconds, isTest = false)
            return
        }

        val preFadeWindow = PRE_FADE_PROMPT_SECONDS.coerceAtMost((targetSeconds / 3).coerceAtLeast(5))
        if (settings.preFadePromptEnabled && isScreenInteractive && remainingSeconds <= preFadeWindow) {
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
                title = getString(R.string.still_watching),
                text = getString(R.string.fade_in_tap, remainingSeconds)
            )
        } else {
            overlayController.removePreFadeBanner()
            dismissPreFadeNotification()
            SleepMonitorBus.updateState {
                it.copy(
                    serviceRunning = true,
                    phase = MonitorPhase.COUNTING_DOWN,
                    isMediaAudioActive = isMediaAudioActive,
                    isScreenInteractive = isScreenInteractive,
                    remainingSeconds = remainingSeconds,
                    totalTargetSeconds = targetSeconds,
                    fadeProgress = 0f,
                    preFadeRemainingSeconds = null
                )
            }
            updateMonitorNotification(
                title = getString(if (isMediaAudioActive) R.string.countdown_media else R.string.countdown_silent),
                text = getString(R.string.tap_to_reset),
                countDownToMs = System.currentTimeMillis() + remainingSeconds * 1000L
            )
        }
    }

    private fun startTestFadeOut() {
        if (fadeJob?.isActive == true) return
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
                acquire((durationSeconds * 1000L) + 90_000L)
            }

            val startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            // Se un fade precedente ha lasciato il volume a zero, il valore da rimettere è quello salvato.
            if (savedMusicVolume == null) savedMusicVolume = startVolume

            val steps = (durationSeconds * 4).coerceAtLeast(10)
            val stepDelayMs = (durationSeconds * 1000L) / steps
            var completedNormally = false

            try {
                for (step in 1..steps) {
                    waitWhilePhoneRings()
                    if (isInCall()) {
                        cancelFadeAndRestore(getString(R.string.in_call))
                        return@launch
                    }
                    val progress = step.toFloat() / steps.toFloat()
                    val targetVolume = (startVolume * (1f - progress)).roundToInt().coerceAtLeast(0)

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
                        title = if (isTest) getString(R.string.testing_fade, remainingSec) else getString(R.string.night_fade, remainingSec),
                        text = getString(R.string.tap_or_snooze)
                    )
                    delay(stepDelayMs)
                }

                waitWhilePhoneRings()
                if (isInCall()) {
                    cancelFadeAndRestore(getString(R.string.in_call))
                    return@launch
                }
                completedNormally = true
                executePauseAndLockSequence(isTest)
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (!completedNormally) {
                    restoreVolumeIfSaved()
                    overlayController.removeDimmerOverlay()
                }
                if (wakeLock.isHeld) {
                    runCatching { wakeLock.release() }
                }
                isTestRunning = false
            }
        }
    }

    private suspend fun executePauseAndLockSequence(isTest: Boolean) {
        var stillPlaying = false
        var locked = false
        var lockAttempted = false

        // L'anteprima mostra solo volume e velo: niente pausa, niente blocco.
        if (!isTest && (isInCall() || WakeAlarmState.ringing.value)) {
            cancelFadeAndRestore(getString(R.string.call_or_alarm))
            return
        }

        if (!isTest) {
            pauseActiveMediaSessions()
            dispatchMediaPauseKeyEvent()
            holdAudioFocus()
            delay(PAUSE_CHECK_MS)
            // Alcuni telefoni segnalano l'audio come attivo per qualche secondo dopo la pausa:
            // diamo tempo prima di concludere che il player l'ha ignorata.
            stillPlaying = isStillPlaying()
            var waitedMs = 0L
            while (stillPlaying && waitedMs < PAUSE_GRACE_MS && !isInCall()) {
                delay(PAUSE_POLL_MS)
                waitedMs += PAUSE_POLL_MS
                stillPlaying = isStillPlaying()
            }

            if (isInCall() || WakeAlarmState.ringing.value) {
                cancelFadeAndRestore(getString(R.string.call_or_alarm))
                return
            }

            if (powerManager.isInteractive) {
                lockAttempted = true
                ignoreScreenOffUntilMs = SystemClock.elapsedRealtime() + OWN_LOCK_IGNORE_MS
                locked = SleepMonitorBus.requestScreenLock()
                delay(350L)
            }
        }

        // Se il player ha ignorato la pausa il volume resta a zero finché non torni.
        if (!stillPlaying) restoreVolumeIfSaved()
        overlayController.removeDimmerOverlay()

        val timeText = DateFormat.getTimeFormat(this).format(Date())
        val statusSummary = if (isTest) {
            getString(R.string.preview_done, timeText)
        } else {
            listOfNotNull(
                getString(if (stillPlaying) R.string.player_ignored_pause else R.string.playback_paused, timeText),
                if (lockAttempted) getString(if (locked) R.string.screen_locked else R.string.lock_failed) else null
            ).joinToString(" • ")
        }

        if (!isTest) timer.reset(SystemClock.elapsedRealtime())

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

        if (isTest && !AlarmScheduler.shouldBeArmed(currentSettings)) {
            stopSelf()
        } else {
            updateMonitorNotification(title = statusSummary, text = getString(R.string.on_until_end))
        }
    }

    /** Nel dubbio consideriamo che suoni ancora: un volume a zero è meglio di un audio che torna forte. */
    private fun isStillPlaying(): Boolean {
        if (PermissionHelper.isNotificationListenerGranted(this)) {
            try {
                val controllers = getSystemService(MediaSessionManager::class.java)
                    ?.getActiveSessions(MediaNotificationListener.getComponentName(this))
                    .orEmpty()
                if (controllers.any { it.playbackState?.state == PlaybackState.STATE_PLAYING }) return true
            } catch (_: SecurityException) {
            }
        }
        return audioManager.isMusicActive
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

    /** Tenuto finché l'utente non torna: così il player non riparte da solo. */
    private fun holdAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusListener)
                    .build()
                audioManager.requestAudioFocus(request)
                heldFocus = request
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    focusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                heldFocus?.let { audioManager.abandonAudioFocusRequest(it) }
                heldFocus = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusListener)
            }
        } catch (_: Exception) {
        }
    }

    private fun handleUserActivity(reason: String) {
        timer.onActivity(SystemClock.elapsedRealtime())
        releaseAudioFocus()
        if (fadeJob?.isActive == true) {
            cancelFadeAndRestore(reason)
        } else {
            restoreVolumeIfSaved()
            overlayController.removePreFadeBanner()
            dismissPreFadeNotification()
        }
    }

    private fun handleSnooze() {
        val snoozeMins = currentSettings.snoozeMinutes
        timer.snooze(SystemClock.elapsedRealtime(), snoozeMins)
        releaseAudioFocus()
        cancelFadeAndRestore(resources.getQuantityString(R.plurals.snoozed_by, snoozeMins, snoozeMins))
    }

    private fun handleUserStillWatching() {
        timer.reset(SystemClock.elapsedRealtime())
        releaseAudioFocus()
        cancelFadeAndRestore(getString(R.string.still_awake))
    }

    private fun cancelFadeAndRestore(reason: String) {
        fadeJob?.cancel()
        fadeJob = null
        releaseAudioFocus()
        restoreVolumeIfSaved()
        overlayController.removeAllOverlays()
        dismissPreFadeNotification()

        val wasTest = isTestRunning
        isTestRunning = false

        if (wasTest && !AlarmScheduler.shouldBeArmed(currentSettings)) {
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
            title = getString(R.string.monitoring_on),
            text = getString(R.string.timer_reset, reason)
        )
    }

    private fun restoreVolumeIfSaved() {
        SavedVolume.restore(this)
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

    /**
     * Riscrivere la notifica ogni secondo sveglia anche l'interfaccia di sistema: la ripubblichiamo
     * solo quando cambia. Il conto alla rovescia lo disegna il sistema da solo ([countDownToMs]).
     */
    private fun updateMonitorNotification(title: String, text: String, countDownToMs: Long? = null) {
        val key = "$title|$text|${currentSettings.snoozeMinutes}|${countDownToMs != null}"
        val sameDeadline = countDownToMs == null || abs(countDownToMs - postedDeadlineMs) < 1_000L
        if (key == postedNotificationKey && sameDeadline) return
        postedNotificationKey = key
        postedDeadlineMs = countDownToMs ?: 0L
        notificationManager?.notify(
            NOTIFICATION_ID_MONITOR,
            buildMonitorNotification(title, text, countDownToMs)
        )
    }

    private fun buildMonitorNotification(
        title: String,
        text: String,
        countDownToMs: Long? = null
    ): Notification {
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

        val snoozeLabel = getString(R.string.snooze_for, currentSettings.snoozeMinutes)
        return NotificationCompat.Builder(this, NightGuardApp.CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_stat_nightguard)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .apply {
                if (countDownToMs != null) {
                    setWhen(countDownToMs)
                    setShowWhen(true)
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                }
            }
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
            .setContentTitle(getString(R.string.still_watching))
            .setContentText(getString(R.string.fade_in_tap, remainingSeconds))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(stillWatchingIntent)
            .addAction(0, getString(R.string.yes_continue), stillWatchingIntent)
            .addAction(0, getString(R.string.snooze_for, snoozeMinutes), snoozeIntent)
            .build()

        preFadeNotificationShown = true
        notificationManager?.notify(NOTIFICATION_ID_PRE_FADE, notification)
    }

    private fun dismissPreFadeNotification() {
        if (!preFadeNotificationShown) return
        preFadeNotificationShown = false
        notificationManager?.cancel(NOTIFICATION_ID_PRE_FADE)
    }

    companion object {
        const val ACTION_START_MONITORING = "com.example.service.ACTION_START_MONITORING"
        const val ACTION_SNOOZE_10M = "com.example.service.ACTION_SNOOZE_10M"
        const val ACTION_STILL_WATCHING = "com.example.service.ACTION_STILL_WATCHING"
        const val ACTION_STOP_SERVICE = "com.example.service.ACTION_STOP_SERVICE"
        const val ACTION_TEST_FADE_10S = "com.example.service.ACTION_TEST_FADE_10S"

        private const val NOTIFICATION_ID_MONITOR = 2001
        private const val NOTIFICATION_ID_PRE_FADE = 2002
        private const val NEW_PLAYBACK_GAP_MS = 60_000L
        private const val PAUSE_CHECK_MS = 1_500L
        private const val PAUSE_GRACE_MS = 6_000L
        private const val PAUSE_POLL_MS = 500L
        private const val IDLE_TICK_MS = 5_000L
        private const val OWN_LOCK_IGNORE_MS = 5_000L
        private const val SILENT_FALLBACK_EXTRA_MINUTES = 5
        private const val PRE_FADE_PROMPT_SECONDS = 15
        private const val TEST_FADE_DURATION_SECONDS = 10

        fun start(context: Context, action: String = ACTION_START_MONITORING): Boolean {
            val intent = Intent(context, SleepMonitorService::class.java).apply {
                this.action = action
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SleepMonitorService::class.java))
        }
    }
}
