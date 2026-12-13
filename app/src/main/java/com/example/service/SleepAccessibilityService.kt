package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.NightGuardApp
import com.example.scheduler.AlarmScheduler
import com.example.state.LockScreenDelegate
import com.example.state.SleepMonitorBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SleepAccessibilityService : AccessibilityService(), LockScreenDelegate {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onServiceConnected() {
        super.onServiceConnected()
        SleepMonitorBus.registerAccessibilityDelegate(this)

        serviceScope.launch {
            val app = applicationContext as? NightGuardApp ?: return@launch
            val settings = app.settingsRepository.settingsFlow.first()
            AlarmScheduler.syncSchedule(applicationContext, settings)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        // I tocchi semplici li rileva l'overlay: qui arrivano solo gli scorrimenti.
        // Con l'overlay concesso ogni tocco vero arriva già dalla sentinella, e gli
        // scorrimenti automatici delle app non devono azzerare il timer.
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED && !Settings.canDrawOverlays(this)) {
            SleepMonitorBus.notifyUserInteraction(System.currentTimeMillis())
        }
    }

    override fun onInterrupt() {
        // No persistent speech or feedback state to clear.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        SleepMonitorBus.registerAccessibilityDelegate(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        SleepMonitorBus.registerAccessibilityDelegate(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun performLockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }
}
