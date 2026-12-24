package com.example

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.alarm.AlarmScreen
import com.example.alarm.WakeAlarmScheduler
import com.example.alarm.WakeAlarmService
import com.example.state.MonitorPhase
import com.example.state.SleepMonitorBus
import com.example.permissions.PermissionChecklistItem
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionKind
import com.example.scheduler.AlarmScheduler
import com.example.service.SavedVolume
import com.example.ui.DashboardScreen
import com.example.ui.NightGuardViewModel
import com.example.ui.PermissionChecklistScreen
import com.example.ui.theme.CardStroke
import com.example.ui.theme.CoralMissing
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LunarIndigo
import com.example.ui.theme.LunarIndigoContainer
import com.example.ui.theme.NightGuardTheme
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceNight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PERMISSIONS = "permissions"
const val ROUTE_ALARM = "alarm"

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // L'utente è qui: se un fade aveva lasciato il volume a zero, lo rimettiamo.
        // Durante un fade ci pensa il servizio, altrimenti il valore originale andrebbe perso.
        val phase = SleepMonitorBus.runtimeState.value.phase
        if (phase != MonitorPhase.FADING_OUT && phase != MonitorPhase.TESTING_FADE) {
            SavedVolume.restore(this)
        }
        WakeAlarmService.restorePendingVolume(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WakeAlarmScheduler.reschedule(this)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            NightGuardTheme {
                NightGuardRootApp()
            }
        }
    }
}

@Composable
fun NightGuardRootApp(
    viewModel: NightGuardViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val missingPermissions = uiState.permissions.totalCount - uiState.permissions.grantedCount

    var skippedKinds by remember { mutableStateOf(setOf<PermissionKind>()) }
    var notificationPromptedOnce by remember { mutableStateOf(false) }

    val nextMissingItem: PermissionChecklistItem? = remember(uiState.permissions, skippedKinds) {
        uiState.permissions.items.firstOrNull { !it.granted && it.kind !in skippedKinds }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    // Refresh permissions whenever returning from Settings and sync active window safely in foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                val snapshot = PermissionHelper.checkAll(context)
                if (snapshot.allGranted && !uiState.settings.firstLaunchOnboardingDone) {
                    viewModel.markFirstLaunchOnboardingDone()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Once settings are loaded in foreground, sync schedule safely and auto-prompt POST_NOTIFICATIONS once
    LaunchedEffect(uiState.settingsLoaded) {
        if (uiState.settingsLoaded) {
            AlarmScheduler.syncSchedule(context, uiState.settings)
            if (
                !uiState.settings.firstLaunchOnboardingDone &&
                !notificationPromptedOnce &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !PermissionHelper.isPostNotificationsGranted(context)
            ) {
                notificationPromptedOnce = true
                delay(350L)
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = OledBlack,
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceNight,
                contentColor = TextPrimary,
                windowInsets = WindowInsets.navigationBars
            ) {
                val dashboardSelected = currentDestination?.hierarchy?.any {
                    it.route == ROUTE_DASHBOARD
                } == true

                val permissionsSelected = currentDestination?.hierarchy?.any {
                    it.route == ROUTE_PERMISSIONS
                } == true

                NavigationBarItem(
                    selected = dashboardSelected,
                    onClick = {
                        navController.navigate(ROUTE_DASHBOARD) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.testTag("nav_dashboard"),
                    icon = {
                        Icon(
                            imageVector = if (dashboardSelected) Icons.Rounded.Bedtime else Icons.Outlined.Bedtime,
                            contentDescription = stringResource(id = R.string.nav_dashboard)
                        )
                    },
                    label = { Text(stringResource(id = R.string.nav_dashboard)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LunarIndigo,
                        selectedTextColor = LunarIndigo,
                        indicatorColor = LunarIndigoContainer,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )

                val alarmSelected = currentDestination?.hierarchy?.any {
                    it.route == ROUTE_ALARM
                } == true

                NavigationBarItem(
                    selected = alarmSelected,
                    onClick = {
                        navController.navigate(ROUTE_ALARM) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.testTag("nav_alarm"),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = stringResource(R.string.alarm)
                        )
                    },
                    label = { Text(stringResource(R.string.alarm)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LunarIndigo,
                        selectedTextColor = LunarIndigo,
                        indicatorColor = LunarIndigoContainer,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )

                NavigationBarItem(
                    selected = permissionsSelected,
                    onClick = {
                        navController.navigate(ROUTE_PERMISSIONS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.testTag("nav_permissions"),
                    icon = {
                        BadgedBox(
                            badge = {
                                if (missingPermissions > 0) {
                                    Badge(containerColor = CoralMissing) {
                                        Text(
                                            text = missingPermissions.toString(),
                                            color = OledBlack
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (permissionsSelected) {
                                    Icons.Rounded.VerifiedUser
                                } else {
                                    Icons.Outlined.VerifiedUser
                                },
                                contentDescription = stringResource(id = R.string.nav_permissions)
                            )
                        }
                    },
                    label = { Text(stringResource(id = R.string.nav_permissions)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LunarIndigo,
                        selectedTextColor = LunarIndigo,
                        indicatorColor = LunarIndigoContainer,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_DASHBOARD,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(ROUTE_DASHBOARD) {
                DashboardScreen(
                    uiState = uiState,
                    onToggleManualMonitoring = viewModel::setManualMonitoring,
                    onToggleSchedule = viewModel::setScheduleEnabled,
                    onStartTimeSelected = viewModel::setStartTime,
                    onEndTimeSelected = viewModel::setEndTime,
                    onInactivityMinutesChange = viewModel::setInactivityMinutes,
                    onFadeDurationSecondsChange = viewModel::setFadeDurationSeconds,
                    onSnoozeMinutesChange = viewModel::setSnoozeMinutes,
                    onToggleSilentFallback = viewModel::setSilentVideoFallbackEnabled,
                    onTogglePreFadePrompt = viewModel::setPreFadePromptEnabled,
                    onToggleDnd = viewModel::setDndEnabled,
                    onTestFadeOut = viewModel::triggerTestFadeOut10s,
                    onSnoozeNow = viewModel::snoozeNow,
                    onCancelActiveFade = viewModel::notifyManualTouchInsideApp,
                    onOpenPermissions = {
                        navController.navigate(ROUTE_PERMISSIONS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(ROUTE_ALARM) {
                AlarmScreen()
            }
            composable(ROUTE_PERMISSIONS) {
                PermissionChecklistScreen(
                    permissions = uiState.permissions,
                    onRefreshPermissions = viewModel::refreshPermissions
                )
            }
        }
    }

    if (
        uiState.settingsLoaded &&
        !uiState.settings.firstLaunchOnboardingDone &&
        nextMissingItem != null
    ) {
        FirstLaunchPermissionDialog(
            grantedCount = uiState.permissions.grantedCount,
            totalCount = uiState.permissions.totalCount,
            currentItem = nextMissingItem,
            onGrantCurrent = {
                if (
                    nextMissingItem.kind == PermissionKind.POST_NOTIFICATIONS &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    runCatching {
                        context.startActivity(
                            PermissionHelper.buildSettingsIntent(context, nextMissingItem.kind)
                        )
                    }
                }
            },
            onSkipCurrent = {
                val updatedSkipped = skippedKinds + nextMissingItem.kind
                skippedKinds = updatedSkipped
                val next = uiState.permissions.items.firstOrNull {
                    !it.granted && it.kind !in updatedSkipped
                }
                if (next == null) {
                    viewModel.markFirstLaunchOnboardingDone()
                }
            },
            onDismissLater = {
                viewModel.markFirstLaunchOnboardingDone()
            }
        )
    }
}

@Composable
private fun FirstLaunchPermissionDialog(
    grantedCount: Int,
    totalCount: Int,
    currentItem: PermissionChecklistItem,
    onGrantCurrent: () -> Unit,
    onSkipCurrent: () -> Unit,
    onDismissLater: () -> Unit
) {
    val progress = grantedCount.toFloat() / totalCount.coerceAtLeast(1).toFloat()

    AlertDialog(
        onDismissRequest = onDismissLater,
        containerColor = SurfaceElevated,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatterySaver,
                            contentDescription = null,
                            tint = LunarIndigo
                        )
                        Text(
                            text = stringResource(R.string.setup_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "$grantedCount/$totalCount",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFamily,
                        color = EmeraldOk
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = LunarIndigo,
                    trackColor = SurfaceHigh
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.setup_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceNight,
                    border = BorderStroke(1.dp, CardStroke)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(currentItem.title),
                            style = MaterialTheme.typography.titleMedium,
                            color = LunarIndigo
                        )
                        Text(
                            text = stringResource(currentItem.description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGrantCurrent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("onboarding_grant_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LunarIndigo,
                    contentColor = OledBlack
                )
            ) {
                Text(stringResource(currentItem.buttonLabel))
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onDismissLater,
                    modifier = Modifier.testTag("onboarding_later_button")
                ) {
                    Text(stringResource(R.string.later), color = TextSecondary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                OutlinedButton(
                    onClick = onSkipCurrent,
                    modifier = Modifier.testTag("onboarding_skip_step_button"),
                    border = BorderStroke(1.dp, CardStroke)
                ) {
                    Text(stringResource(R.string.skip), color = TextPrimary)
                }
            }
        }
    )
}
