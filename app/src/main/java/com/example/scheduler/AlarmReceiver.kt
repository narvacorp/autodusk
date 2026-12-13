package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NightGuardApp
import com.example.dnd.DndController
import com.example.service.SavedVolume
import com.example.service.SleepMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        val app = context.applicationContext as? NightGuardApp

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app?.settingsRepository?.settingsFlow?.first()
                if (settings == null || app == null) return@launch
                DndController.apply(context, settings)
                when (action) {
                    AlarmScheduler.ACTION_START_WINDOW -> {
                        if (AlarmScheduler.shouldBeArmed(settings) &&
                            !SleepMonitorService.start(context, SleepMonitorService.ACTION_START_MONITORING)
                        ) {
                            app.notifyStartFailed()
                        }
                    }

                    // Uno stop in ritardo non deve spegnere una fascia già ripartita.
                    AlarmScheduler.ACTION_STOP_WINDOW -> {
                        // Con il volume ancora a zero e il player attivo, il servizio
                        // resta acceso e si chiude da solo appena può rimetterlo.
                        if (!AlarmScheduler.shouldBeArmed(settings) && !SavedVolume.isWaiting(context)) {
                            SleepMonitorService.stop(context)
                            SavedVolume.restoreIfSilent(context)
                        }
                    }
                }
                AlarmScheduler.rescheduleNextOccurrenceOnly(context, settings)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
