package com.example.permissions

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.service.SleepAccessibilityService

enum class PermissionKind {
    POST_NOTIFICATIONS,
    EXACT_ALARM,
    BATTERY_OPTIMIZATION,
    SYSTEM_OVERLAY,
    DO_NOT_DISTURB,
    FULL_SCREEN,
    NOTIFICATION_LISTENER,
    ACCESSIBILITY_SERVICE
}

data class PermissionChecklistItem(
    val kind: PermissionKind,
    val title: String,
    val description: String,
    val granted: Boolean,
    val buttonLabel: String
)

data class PermissionSnapshot(
    val items: List<PermissionChecklistItem>,
    val grantedCount: Int,
    val totalCount: Int,
    val accessibilityGranted: Boolean,
    val overlayGranted: Boolean,
    val notificationsGranted: Boolean
) {
    val allGranted: Boolean get() = grantedCount == totalCount
}

object PermissionHelper {

    fun checkAll(context: Context): PermissionSnapshot {
        val notifications = isPostNotificationsGranted(context)
        val exactAlarm = isExactAlarmGranted(context)
        val battery = isBatteryOptimizationIgnored(context)
        val overlay = isOverlayGranted(context)
        val doNotDisturb = isDoNotDisturbGranted(context)
        val fullScreen = NotificationManagerCompat.from(context).canUseFullScreenIntent()
        val notificationListener = isNotificationListenerGranted(context)
        val accessibility = isAccessibilityServiceEnabled(context)

        val items = listOf(
            PermissionChecklistItem(
                kind = PermissionKind.POST_NOTIFICATIONS,
                title = "Notifiche di servizio e avviso silenzioso",
                description = "Mostra la notifica persistente (Rinvia/Ferma) e l'avviso silenzioso prima del fade-out.",
                granted = notifications,
                buttonLabel = if (notifications) "Configurato" else "Consenti notifiche"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.BATTERY_OPTIMIZATION,
                title = "Esenzione risparmio energetico (App Salute)",
                description = "Evita che Android sospenda il monitoraggio notturno del sonno in background. Su Samsung/Xiaomi verifica anche 'Nessuna restrizione' in Info App.",
                granted = battery,
                buttonLabel = if (battery) "Esentata" else "Disattiva risparmio energetico"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.EXACT_ALARM,
                title = "Allarmi esatti e avvio automatico",
                description = "Avvia e arresta NightGuard Sleep esattamente agli orari impostati e dopo ogni accensione del telefono.",
                granted = exactAlarm,
                buttonLabel = if (exactAlarm) "Configurato" else "Abilita allarmi esatti"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.SYSTEM_OVERLAY,
                title = "Visualizzazione sopra altre app",
                description = "Mostra il velo nero di fade-out (fino al 92%) sopra Netflix/Prime Video e il banner silenzioso sullo schermo.",
                granted = overlay,
                buttonLabel = if (overlay) "Attivo" else "Concedi overlay"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.DO_NOT_DISTURB,
                title = "Non disturbare nella fascia oraria",
                description = "Di notte squillano solo i contatti Preferiti; sveglie e media restano udibili.",
                granted = doNotDisturb,
                buttonLabel = if (doNotDisturb) "Attivo" else "Consenti Non disturbare"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.FULL_SCREEN,
                title = "Sveglia a schermo intero",
                description = "Mostra Rimanda e Spegni sopra la schermata di blocco quando la sveglia suona.",
                granted = fullScreen,
                buttonLabel = if (fullScreen) "Attivo" else "Consenti schermo intero"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.NOTIFICATION_LISTENER,
                title = "Accesso alle notifiche (MediaSession)",
                description = "Consente di mettere in pausa le sessioni multimediali attive al termine del fade-out.",
                granted = notificationListener,
                buttonLabel = if (notificationListener) "Attivo" else "Apri accesso notifiche"
            ),
            PermissionChecklistItem(
                kind = PermissionKind.ACCESSIBILITY_SERVICE,
                title = "Servizio di Accessibilità (Tocco e Blocco)",
                description = "Rileva tocchi e scorrimenti senza leggere i contenuti e blocca lo schermo quando ti addormenti.",
                granted = accessibility,
                buttonLabel = if (accessibility) "Attivo" else "Abilita accessibilità"
            )
        )

        val grantedCount = items.count { it.granted }
        return PermissionSnapshot(
            items = items,
            grantedCount = grantedCount,
            totalCount = items.size,
            accessibilityGranted = accessibility,
            overlayGranted = overlay,
            notificationsGranted = notifications
        )
    }

    fun isPostNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isExactAlarmGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            alarmManager?.canScheduleExactAlarms() ?: false
        } else {
            true
        }
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val powerManager = context.getSystemService(PowerManager::class.java)
        return powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    fun isOverlayGranted(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isDoNotDisturbGranted(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    fun isNotificationListenerGranted(context: Context): Boolean {
        if (NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)) {
            return true
        }
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return flat.split(':').any { entry ->
            ComponentName.unflattenFromString(entry)?.packageName == context.packageName
        }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, SleepAccessibilityService::class.java)
        val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)
        val enabledServices = accessibilityManager?.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        ).orEmpty()

        val foundInManager = enabledServices.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo
            serviceInfo?.packageName == expectedComponent.packageName &&
                serviceInfo.name == expectedComponent.className
        }
        if (foundInManager) return true

        val enabledSetting = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledSetting.split(':').any {
            ComponentName.unflattenFromString(it) == expectedComponent
        }
    }

    fun buildSettingsIntent(context: Context, kind: PermissionKind): Intent {
        return when (kind) {
            PermissionKind.POST_NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    openAppInfoIntent(context)
                }
            }

            PermissionKind.EXACT_ALARM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                } else {
                    openAppInfoIntent(context)
                }
            }

            PermissionKind.BATTERY_OPTIMIZATION -> {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }

            PermissionKind.SYSTEM_OVERLAY -> {
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }

            PermissionKind.FULL_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                } else {
                    openAppInfoIntent(context)
                }
            }

            PermissionKind.DO_NOT_DISTURB -> {
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }

            PermissionKind.NOTIFICATION_LISTENER -> {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }

            PermissionKind.ACCESSIBILITY_SERVICE -> {
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openAppInfoIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
