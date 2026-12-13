package com.example.dnd

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.data.SleepSettings
import com.example.scheduler.AlarmScheduler

/**
 * «Non disturbare» nella fascia oraria: chiamano solo i Preferiti, sveglie e media
 * restano udibili. Se l'utente ha già un «Non disturbare» suo, non lo tocchiamo.
 */
object DndController {

    private const val PREFS = "dnd_state"
    private const val KEY_ACTIVE = "active_by_app"

    @Synchronized
    fun apply(context: Context, settings: SleepSettings) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.isNotificationPolicyAccessGranted) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        val wanted = settings.dndEnabled &&
            settings.scheduleEnabled &&
            AlarmScheduler.isCurrentlyInsideWindow(settings)

        try {
            if (wanted && !active) enable(manager, prefs)
            else if (!wanted && active) disable(manager, prefs)
        } catch (_: SecurityException) {
            // permesso revocato tra il controllo e la chiamata
        }
    }

    private fun enable(manager: NotificationManager, prefs: android.content.SharedPreferences) {
        if (Build.VERSION.SDK_INT < 35 &&
            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        ) return

        // Da Android 15 le modifiche creano una regola propria dell'app: non c'è
        // una politica globale da salvare e rimettere.
        if (Build.VERSION.SDK_INT < 35) {
            val old = manager.notificationPolicy
            prefs.edit()
                .putInt("categories", old.priorityCategories)
                .putInt("callers", old.priorityCallSenders)
                .putInt("messages", old.priorityMessageSenders)
                .apply()
        }

        var categories = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            categories = categories or
                NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or
                NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA
        }
        manager.notificationPolicy = NotificationManager.Policy(
            categories,
            NotificationManager.Policy.PRIORITY_SENDERS_STARRED,
            NotificationManager.Policy.PRIORITY_SENDERS_STARRED
        )
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        prefs.edit().putBoolean(KEY_ACTIVE, true).apply()
    }

    private fun disable(manager: NotificationManager, prefs: android.content.SharedPreferences) {
        if (Build.VERSION.SDK_INT < 35 &&
            manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_PRIORITY
        ) {
            prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
            return
        }
        if (Build.VERSION.SDK_INT < 35 && prefs.contains("categories")) {
            manager.notificationPolicy = NotificationManager.Policy(
                prefs.getInt("categories", 0),
                prefs.getInt("callers", NotificationManager.Policy.PRIORITY_SENDERS_ANY),
                prefs.getInt("messages", NotificationManager.Policy.PRIORITY_SENDERS_ANY)
            )
        }
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
    }
}
