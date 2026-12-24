package com.example.permissions

import com.example.R
import androidx.annotation.StringRes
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
    @StringRes val title: Int,
    @StringRes val description: Int,
    val granted: Boolean,
    @StringRes val buttonLabel: Int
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
                title = R.string.perm_notifications,
                description = R.string.perm_notifications_text,
                granted = notifications,
                buttonLabel = if (notifications) R.string.configured else R.string.allow_notifications
            ),
            PermissionChecklistItem(
                kind = PermissionKind.BATTERY_OPTIMIZATION,
                title = R.string.perm_battery,
                description = R.string.perm_battery_text,
                granted = battery,
                buttonLabel = if (battery) R.string.exempt else R.string.turn_off_battery_saving
            ),
            PermissionChecklistItem(
                kind = PermissionKind.EXACT_ALARM,
                title = R.string.perm_exact,
                description = R.string.perm_exact_text,
                granted = exactAlarm,
                buttonLabel = if (exactAlarm) R.string.configured else R.string.allow_exact
            ),
            PermissionChecklistItem(
                kind = PermissionKind.SYSTEM_OVERLAY,
                title = R.string.perm_overlay,
                description = R.string.perm_overlay_text,
                granted = overlay,
                buttonLabel = if (overlay) R.string.on else R.string.allow_overlay
            ),
            PermissionChecklistItem(
                kind = PermissionKind.DO_NOT_DISTURB,
                title = R.string.dnd_in_window,
                description = R.string.perm_dnd_text,
                granted = doNotDisturb,
                buttonLabel = if (doNotDisturb) R.string.on else R.string.allow_dnd
            ),
            PermissionChecklistItem(
                kind = PermissionKind.FULL_SCREEN,
                title = R.string.perm_full_screen,
                description = R.string.perm_full_screen_text,
                granted = fullScreen,
                buttonLabel = if (fullScreen) R.string.on else R.string.allow_full_screen
            ),
            PermissionChecklistItem(
                kind = PermissionKind.NOTIFICATION_LISTENER,
                title = R.string.perm_listener,
                description = R.string.perm_listener_text,
                granted = notificationListener,
                buttonLabel = if (notificationListener) R.string.on else R.string.open_listener
            ),
            PermissionChecklistItem(
                kind = PermissionKind.ACCESSIBILITY_SERVICE,
                title = R.string.perm_accessibility,
                description = R.string.perm_accessibility_text,
                granted = accessibility,
                buttonLabel = if (accessibility) R.string.on else R.string.allow_accessibility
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
