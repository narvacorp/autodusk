package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.scheduler.AlarmScheduler
import com.example.state.MonitorPhase
import com.example.ui.theme.CardStroke
import com.example.ui.theme.CoralMissing
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.EmeraldOkContainer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LunarIndigo
import com.example.ui.theme.LunarIndigoContainer
import com.example.ui.theme.NocturnalAmber
import com.example.ui.theme.NocturnalAmberContainer
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceNight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

private enum class EditingTimeTarget {
    START,
    END
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: NightGuardUiState,
    onToggleManualMonitoring: (Boolean) -> Unit,
    onToggleSchedule: (Boolean) -> Unit,
    onStartTimeSelected: (Int, Int) -> Unit,
    onEndTimeSelected: (Int, Int) -> Unit,
    onInactivityMinutesChange: (Int) -> Unit,
    onFadeDurationSecondsChange: (Int) -> Unit,
    onSnoozeMinutesChange: (Int) -> Unit,
    onToggleSilentFallback: (Boolean) -> Unit,
    onTogglePreFadePrompt: (Boolean) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onTestFadeOut: () -> Unit,
    onSnoozeNow: () -> Unit,
    onCancelActiveFade: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingTimeTarget by remember { mutableStateOf<EditingTimeTarget?>(null) }

    val settings = uiState.settings
    val runtime = uiState.runtime
    val permissions = uiState.permissions
    val missingCount = permissions.totalCount - permissions.grantedCount

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroStatusCard(
                    uiState = uiState,
                    onToggleManualMonitoring = onToggleManualMonitoring,
                    onTestFadeOut = onTestFadeOut,
                    onSnoozeNow = onSnoozeNow,
                    onCancelActiveFade = onCancelActiveFade
                )
            }

            if (missingCount > 0) {
                item {
                    PermissionWarningBanner(
                        missingCount = missingCount,
                        onOpenPermissions = onOpenPermissions
                    )
                }
            }

            item {
                ScheduleWindowCard(
                    scheduleEnabled = settings.scheduleEnabled,
                    startHour = settings.startHour,
                    startMinute = settings.startMinute,
                    endHour = settings.endHour,
                    endMinute = settings.endMinute,
                    insideWindowNow = AlarmScheduler.isCurrentlyInsideWindow(settings),
                    onToggleSchedule = onToggleSchedule,
                    dndEnabled = settings.dndEnabled,
                    onToggleDnd = onToggleDnd,
                    onClickStart = { editingTimeTarget = EditingTimeTarget.START },
                    onClickEnd = { editingTimeTarget = EditingTimeTarget.END }
                )
            }

            item {
                TimersAndBehaviorCard(
                    inactivityMinutes = settings.inactivityMinutes,
                    fadeDurationSeconds = settings.fadeDurationSeconds,
                    snoozeMinutes = settings.snoozeMinutes,
                    silentVideoFallbackEnabled = settings.silentVideoFallbackEnabled,
                    preFadePromptEnabled = settings.preFadePromptEnabled,
                    onInactivityMinutesChange = onInactivityMinutesChange,
                    onFadeDurationSecondsChange = onFadeDurationSecondsChange,
                    onSnoozeMinutesChange = onSnoozeMinutesChange,
                    onToggleSilentFallback = onToggleSilentFallback,
                    onTogglePreFadePrompt = onTogglePreFadePrompt
                )
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val target = editingTimeTarget
    if (target != null) {
        val initialHour = if (target == EditingTimeTarget.START) settings.startHour else settings.endHour
        val initialMinute = if (target == EditingTimeTarget.START) settings.startMinute else settings.endMinute
        val timePickerState = rememberTimePickerState(
            initialHour = initialHour,
            initialMinute = initialMinute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { editingTimeTarget = null },
            containerColor = SurfaceElevated,
            titleContentColor = TextPrimary,
            title = {
                Text(
                    text = if (target == EditingTimeTarget.START) {
                        "Ora di inizio monitoraggio"
                    } else {
                        "Ora di fine monitoraggio"
                    },
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = SurfaceNight,
                            selectorColor = LunarIndigo,
                            containerColor = SurfaceElevated,
                            timeSelectorSelectedContainerColor = LunarIndigoContainer,
                            timeSelectorUnselectedContainerColor = SurfaceNight,
                            timeSelectorSelectedContentColor = LunarIndigo,
                            timeSelectorUnselectedContentColor = TextSecondary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (target == EditingTimeTarget.START) {
                            onStartTimeSelected(timePickerState.hour, timePickerState.minute)
                        } else {
                            onEndTimeSelected(timePickerState.hour, timePickerState.minute)
                        }
                        editingTimeTarget = null
                    },
                    modifier = Modifier.testTag("confirm_time_picker_button")
                ) {
                    Text("Salva orario")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTimeTarget = null }) {
                    Text("Annulla", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun HeroStatusCard(
    uiState: NightGuardUiState,
    onToggleManualMonitoring: (Boolean) -> Unit,
    onTestFadeOut: () -> Unit,
    onSnoozeNow: () -> Unit,
    onCancelActiveFade: () -> Unit
) {
    val runtime = uiState.runtime
    val settings = uiState.settings
    val isFading = runtime.phase == MonitorPhase.FADING_OUT || runtime.phase == MonitorPhase.TESTING_FADE

    val (badgeLabel, badgeColor, badgeBg) = when (runtime.phase) {
        MonitorPhase.STANDBY -> Triple("IN ATTESA", TextSecondary, SurfaceHigh)
        MonitorPhase.ARMED_IDLE -> Triple("ATTIVO • IN GUARDIA", EmeraldOk, EmeraldOkContainer)
        MonitorPhase.COUNTING_DOWN -> Triple("CONTO ALLA ROVESCIA", LunarIndigo, LunarIndigoContainer)
        MonitorPhase.PRE_FADE_PROMPT -> Triple("STAI GUARDANDO?", NocturnalAmber, NocturnalAmberContainer)
        MonitorPhase.FADING_OUT -> Triple("FADE-OUT IN CORSO", NocturnalAmber, NocturnalAmberContainer)
        MonitorPhase.TESTING_FADE -> Triple("TEST FADE-OUT (10s)", NocturnalAmber, NocturnalAmberContainer)
    }

    val animatedBadgeBg by animateColorAsState(targetValue = badgeBg, label = "badgeBg")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, CardStroke),
        colors = CardDefaults.cardColors(containerColor = SurfaceNight)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_nocturnal_hero),
                contentDescription = stringResource(id = R.string.hero_banner_desc),
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(24.dp)),
                contentScale = ContentScale.Crop,
                alpha = 0.55f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x88060911),
                                Color(0xD90A0F1C),
                                Color(0xF50D1322)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = LunarIndigoContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Bedtime,
                                    contentDescription = null,
                                    tint = LunarIndigo,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "NightGuard Sleep",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = if (runtime.serviceRunning) {
                                    "Protezione notturna operativa"
                                } else {
                                    "Prossima finestra ${formatTime(settings.startHour, settings.startMinute)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = animatedBadgeBg
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Live Telemetry readout
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xAA080C16),
                    border = BorderStroke(1.dp, CardStroke)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = when {
                                        isFading -> "Riduzione volume e luminosità"
                                        runtime.phase == MonitorPhase.PRE_FADE_PROMPT -> "Avviso silenzioso attivo sullo schermo"
                                        runtime.remainingSeconds != null -> "Fade-out programmato tra"
                                        runtime.serviceRunning -> "Stato rilevamento"
                                        else -> "Monitoraggio pronto"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Text(
                                    text = when {
                                        runtime.remainingSeconds != null -> formatCountdown(runtime.remainingSeconds)
                                        runtime.serviceRunning && !runtime.isScreenInteractive -> "Schermo spento"
                                        runtime.serviceRunning -> "In attesa"
                                        else -> "Standby"
                                    },
                                    style = MaterialTheme.typography.displaySmall,
                                    color = if (isFading || runtime.phase == MonitorPhase.PRE_FADE_PROMPT) {
                                        NocturnalAmber
                                    } else {
                                        TextPrimary
                                    }
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (runtime.isMediaAudioActive) {
                                            Icons.Rounded.GraphicEq
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = null,
                                        tint = if (runtime.isMediaAudioActive) EmeraldOk else TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (runtime.isMediaAudioActive) "Audio attivo" else "Audio assente",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (runtime.isMediaAudioActive) EmeraldOk else TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (runtime.accessibilityConnected) {
                                        "Scorrimenti rilevati"
                                    } else {
                                        "Accessibilità spenta"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (runtime.accessibilityConnected) TextSecondary else CoralMissing
                                )
                            }
                        }

                        AnimatedVisibility(visible = isFading) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(
                                    progress = { runtime.fadeProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = NocturnalAmber,
                                    trackColor = SurfaceHigh
                                )
                                Text(
                                    text = "Oscuramento overlay ${(runtime.fadeProgress * 92).roundToInt()}% • Tocca per annullare",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NocturnalAmber
                                )
                            }
                        }

                        runtime.lastCompletedActionText?.let { summary ->
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LunarIndigo
                            )
                        }
                    }
                }

                // Manual immediate toggle
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, CardStroke)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Monitoraggio video",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (settings.stoppedUntilMs > System.currentTimeMillis()) {
                                    "Sospeso fino a fine fascia • Non disturbare e sveglia invariati"
                                } else {
                                    "Si accende da solo nella fascia; qui lo avvii o lo fermi"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = runtime.serviceRunning && AlarmScheduler.shouldBeArmed(settings),
                            onCheckedChange = onToggleManualMonitoring,
                            modifier = Modifier.testTag("manual_monitor_toggle"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OledBlack,
                                checkedTrackColor = LunarIndigo,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = SurfaceHigh
                            )
                        )
                    }
                }

                // Action buttons: Test fade-out 10s + Snooze
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = if (isFading) onCancelActiveFade else onTestFadeOut,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("test_fade_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFading) NocturnalAmber else LunarIndigo,
                            contentColor = OledBlack
                        )
                    ) {
                        Icon(
                            imageVector = if (isFading) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFading) "Annulla fade-out" else "Testa fade-out ora (10s)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (runtime.serviceRunning && !isFading) {
                        OutlinedButton(
                            onClick = onSnoozeNow,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("snooze_now_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LunarIndigo.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Snooze,
                                contentDescription = null,
                                tint = LunarIndigo,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "+${settings.snoozeMinutes}m",
                                color = LunarIndigo,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionWarningBanner(
    missingCount: Int,
    onOpenPermissions: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPermissions)
            .testTag("missing_permissions_banner"),
        shape = RoundedCornerShape(18.dp),
        color = NocturnalAmberContainer,
        border = BorderStroke(1.dp, NocturnalAmber.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = NocturnalAmber
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$missingCount autorizzazioni mancanti",
                    style = MaterialTheme.typography.titleMedium,
                    color = NocturnalAmber
                )
                Text(
                    text = "Tocca per aprire la checklist e abilitare overlay, accessibilità e allarmi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary.copy(alpha = 0.85f)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Vai alle autorizzazioni",
                tint = NocturnalAmber
            )
        }
    }
}

@Composable
private fun ScheduleWindowCard(
    scheduleEnabled: Boolean,
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int,
    insideWindowNow: Boolean,
    onToggleSchedule: (Boolean) -> Unit,
    dndEnabled: Boolean,
    onToggleDnd: (Boolean) -> Unit,
    onClickStart: () -> Unit,
    onClickEnd: () -> Unit
) {
    val crossesMidnight = (startHour * 60 + startMinute) > (endHour * 60 + endMinute)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardStroke),
        colors = CardDefaults.cardColors(containerColor = SurfaceNight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = LunarIndigo
                    )
                    Column {
                        Text(
                            text = "Fascia oraria notturna",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                !scheduleEnabled -> "Programmazione disattivata • Tocca gli orari per modificare"
                                insideWindowNow -> "Attiva ora • Tocca inizio o fine per personalizzare"
                                crossesMidnight -> "Attraversa la mezzanotte • Tocca gli orari per modificare"
                                else -> "Programmata • Tocca gli orari per modificare"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (scheduleEnabled && insideWindowNow) EmeraldOk else TextSecondary
                        )
                    }
                }
                Switch(
                    checked = scheduleEnabled,
                    onCheckedChange = onToggleSchedule,
                    modifier = Modifier.testTag("schedule_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledBlack,
                        checkedTrackColor = LunarIndigo,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceHigh
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimePillSelector(
                    label = "Inizio",
                    timeText = formatTime(startHour, startMinute),
                    enabled = scheduleEnabled,
                    onClick = onClickStart,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("start_time_button")
                )
                TimePillSelector(
                    label = "Fine",
                    timeText = formatTime(endHour, endMinute),
                    enabled = scheduleEnabled,
                    onClick = onClickEnd,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("end_time_button")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Non disturbare nella fascia",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Chiamano solo i contatti Preferiti",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = dndEnabled,
                    enabled = scheduleEnabled,
                    onCheckedChange = onToggleDnd,
                    modifier = Modifier.testTag("dnd_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledBlack,
                        checkedTrackColor = LunarIndigo,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceHigh
                    )
                )
            }
        }
    }
}

@Composable
private fun TimePillSelector(
    label: String,
    timeText: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) SurfaceElevated else SurfaceNight,
        border = BorderStroke(1.dp, if (enabled) CardStroke else CardStroke.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = if (enabled) TextPrimary else TextMuted
                )
            }
            Icon(
                imageVector = Icons.Rounded.AccessTime,
                contentDescription = "Modifica orario $label",
                tint = if (enabled) LunarIndigo else TextMuted
            )
        }
    }
}

@Composable
private fun TimersAndBehaviorCard(
    inactivityMinutes: Int,
    fadeDurationSeconds: Int,
    snoozeMinutes: Int,
    silentVideoFallbackEnabled: Boolean,
    preFadePromptEnabled: Boolean,
    onInactivityMinutesChange: (Int) -> Unit,
    onFadeDurationSecondsChange: (Int) -> Unit,
    onSnoozeMinutesChange: (Int) -> Unit,
    onToggleSilentFallback: (Boolean) -> Unit,
    onTogglePreFadePrompt: (Boolean) -> Unit
) {
    val snoozeOptions = listOf(5, 10, 15, 20)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardStroke),
        colors = CardDefaults.cardColors(containerColor = SurfaceNight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Tempi e comportamento",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )

            // Inactivity slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Inattività prima del fade-out",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "$inactivityMinutes min",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFamily,
                        color = LunarIndigo
                    )
                }
                Slider(
                    value = inactivityMinutes.toFloat(),
                    onValueChange = { onInactivityMinutesChange(it.roundToInt()) },
                    valueRange = 1f..60f,
                    modifier = Modifier.testTag("inactivity_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = LunarIndigo,
                        activeTrackColor = LunarIndigo,
                        inactiveTrackColor = SurfaceHigh
                    )
                )
                Text(
                    text = "Ogni tocco o scorrimento sullo schermo azzera questo timer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            HorizontalDivider(color = CardStroke)

            // Fade duration slider + presets
            val fadePresets = listOf(15, 30, 45, 60, 90)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Durata fade-out graduale",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "$fadeDurationSeconds sec",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFamily,
                        color = NocturnalAmber
                    )
                }
                Slider(
                    value = fadeDurationSeconds.toFloat(),
                    onValueChange = { onFadeDurationSecondsChange((it / 5f).roundToInt() * 5) },
                    valueRange = 5f..180f,
                    modifier = Modifier.testTag("fade_duration_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = NocturnalAmber,
                        activeTrackColor = NocturnalAmber,
                        inactiveTrackColor = SurfaceHigh
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fadePresets.forEach { seconds ->
                        val selected = fadeDurationSeconds == seconds
                        FilterChip(
                            selected = selected,
                            onClick = { onFadeDurationSecondsChange(seconds) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fade_preset_$seconds"),
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${seconds}s",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NocturnalAmberContainer,
                                selectedLabelColor = NocturnalAmber,
                                containerColor = SurfaceElevated,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CardStroke,
                                selectedBorderColor = NocturnalAmber
                            )
                        )
                    }
                }
                Text(
                    text = "Abbassa il volume e stende un velo scuro; dopo la pausa rimette il volume. Il test è solo un'anteprima: non mette in pausa e non blocca.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            HorizontalDivider(color = CardStroke)

            // Configurable Snooze duration
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Durata rinvio (Snooze)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "+$snoozeMinutes min",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFamily,
                        color = LunarIndigo
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snoozeOptions.forEach { minutes ->
                        val selected = snoozeMinutes == minutes
                        FilterChip(
                            selected = selected,
                            onClick = { onSnoozeMinutesChange(minutes) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("snooze_option_$minutes"),
                            label = {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${minutes}m",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LunarIndigoContainer,
                                selectedLabelColor = LunarIndigo,
                                containerColor = SurfaceElevated,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = CardStroke,
                                selectedBorderColor = LunarIndigo
                            )
                        )
                    }
                }
                Text(
                    text = "Usato dal pulsante Rinvia nella notifica e nell'avviso silenzioso sullo schermo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            HorizontalDivider(color = CardStroke)

            // Silent pre-fade prompt toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = LunarIndigo
                    )
                    Column {
                        Text(
                            text = "Avviso silenzioso \"Stai guardando?\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Mostra un banner silenzioso 15s prima di iniziare il fade-out",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = preFadePromptEnabled,
                    onCheckedChange = onTogglePreFadePrompt,
                    modifier = Modifier.testTag("pre_fade_prompt_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledBlack,
                        checkedTrackColor = LunarIndigo,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceHigh
                    )
                )
            }

            HorizontalDivider(color = CardStroke)

            // Silent video fallback toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = NocturnalAmber
                    )
                    Column {
                        Text(
                            text = "Fallback video muti (+5 min)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Avvia il fade-out dopo ${inactivityMinutes + 5} min se lo schermo resta acceso senza audio",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = silentVideoFallbackEnabled,
                    onCheckedChange = onToggleSilentFallback,
                    modifier = Modifier.testTag("silent_fallback_toggle"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OledBlack,
                        checkedTrackColor = NocturnalAmber,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceHigh
                    )
                )
            }
        }
    }
}

private fun formatTime(hour: Int, minute: Int): String {
    return String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
}

private fun formatCountdown(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
}
