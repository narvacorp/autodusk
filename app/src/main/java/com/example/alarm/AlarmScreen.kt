package com.example.alarm

import java.time.format.TextStyle
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.DayOfWeek
import android.text.format.DateFormat
import com.example.ui.formatTime
import com.example.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.NightGuardTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

@Composable
fun AlarmScreen() {
    NightGuardTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AlarmSettings()
        }
    }
}

@Composable
private fun AlarmSettings() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val store = remember(context) { WakeAlarmStore(context) }
    var status by remember(store) { mutableStateOf(readAlarmStatus(context, store)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val session by WakeAlarmState.session.collectAsStateWithLifecycle()
    var editedDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var warning by rememberSaveable { mutableStateOf<Int?>(null) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycle, store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            status = readAlarmStatus(context, store)
            now = System.currentTimeMillis()
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                WakeAlarmService.createChannel(context)
                WakeAlarmScheduler.reschedule(context)
                status = readAlarmStatus(context, store)
                now = System.currentTimeMillis()
            }
        }
        store.preferences.registerOnSharedPreferenceChangeListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            store.preferences.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }

    fun change(transform: (AlarmConfig) -> AlarmConfig) {
        WakeAlarmScheduler.update(context, transform)
        status = readAlarmStatus(context, store)
        now = System.currentTimeMillis()
    }

    fun openSettings(action: String, data: Uri? = null, extras: Intent.() -> Unit = {}) {
        val intent = Intent(action, data).apply(extras)
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri())
        warning = if (runCatching { context.startActivity(intent) }.isSuccess ||
            runCatching { context.startActivity(fallback) }.isSuccess
        ) null else R.string.cannot_open_settings
    }

    fun saveSound(save: () -> Unit) {
        importing = true
        warning = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { save() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                warning = R.string.cannot_use_sound
            } finally {
                importing = false
            }
        }
    }

    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) saveSound { store.importSound(context, uri) }
    }

    val config = status.config
    val zone = TimeZone.getDefault()
    val nextRegular = nextRegularAlarm(config, now, zone)
    val tomorrow = alarmCalendar(now, zone).apply { add(Calendar.DAY_OF_MONTH, 1) }
    val tomorrowDate = tomorrow.localDateKey()
    val skipDate = config.skipDate?.takeIf { it >= alarmCalendar(now, zone).localDateKey() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.alarm), style = MaterialTheme.typography.headlineMedium)
        AlarmSwitch(stringResource(R.string.alarm_on), config.enabled) { enabled -> change { it.copy(enabled = enabled) } }

        session?.let { AlarmRingControls(it) }
        if (config.enabled) {
            val armedAt = status.armedAtMillis
            Text(
                when {
                    armedAt != null && status.exactAccess -> stringResource(R.string.next_ring, formatOccurrence(context, armedAt, zone))
                    nextWakeAlarm(config, now, zone) == null -> stringResource(R.string.no_ring)
                    else -> stringResource(R.string.ring_pending)
                },
                style = MaterialTheme.typography.titleMedium,
            )
            if (!status.exactAccess) {
                AlarmNotice(stringResource(R.string.need_exact), stringResource(R.string.open_settings)) {
                    openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri())
                }
            } else if (armedAt == null && nextWakeAlarm(config, now, zone) != null) {
                AlarmNotice(stringResource(R.string.cannot_schedule), stringResource(R.string.retry)) { change { it } }
            }
            if (!status.notifications) {
                AlarmNotice(stringResource(R.string.alarm_notifications_off),
                    stringResource(R.string.notification_settings)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        openSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                    } else {
                        openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri())
                    }
                }
            } else if (!status.channelShowsFullScreen) {
                AlarmNotice(stringResource(R.string.alarm_low_priority),
                    stringResource(R.string.alarm_settings)) {
                    openSettings(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS) {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        putExtra(Settings.EXTRA_CHANNEL_ID, WakeAlarmService.CHANNEL_ID)
                    }
                }
            } else if (!status.fullScreenAccess) {
                AlarmNotice(stringResource(R.string.need_full_screen),
                    stringResource(R.string.open_settings)) {
                    openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, context.packageUri())
                }
            }
            if (skipDate != null) {
                val skippedDay = formatSkipDate(skipDate)
                Text(stringResource(R.string.skipping, skippedDay))
                TextButton(onClick = { change { it.copy(skipDate = null) } }) { Text(stringResource(R.string.undo_skip)) }
            } else {
                val tomorrowEnabled = config.days[tomorrow.get(Calendar.DAY_OF_WEEK)]?.enabled == true
                if (tomorrowEnabled && tomorrowDate != config.lastRegularDate) {
                    TextButton(onClick = { change { it.copy(skipDate = tomorrowDate) } }) { Text(stringResource(R.string.skip_tomorrow)) }
                }
                if (nextRegular != null && (!tomorrowEnabled || nextRegular.regularDate != tomorrowDate)) {
                    TextButton(onClick = {
                        change {
                            val next = nextRegularAlarm(it, System.currentTimeMillis(), TimeZone.getDefault())
                            it.copy(skipDate = next?.regularDate)
                        }
                    }) { Text(stringResource(R.string.skip_next)) }
                }
            }
            if ((config.snoozeAtMillis ?: 0) > now) {
                TextButton(onClick = { change { it.copy(snoozeAtMillis = null) } }) { Text(stringResource(R.string.cancel_snooze)) }
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.weekly_times), style = MaterialTheme.typography.titleLarge)
        for (day in weekdays()) {
            val label = dayName(day)
            val setting = config.days.getValue(day)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f)
                        .toggleable(value = setting.enabled, role = Role.Checkbox) { checked ->
                            change { it.withDay(day) { copy(enabled = checked) } }
                        }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = setting.enabled, onCheckedChange = null)
                    Text(label)
                }
                TextButton(onClick = { editedDay = day }) {
                    Text(formatTime(context, setting.time.hour, setting.time.minute))
                }
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.ringtone), style = MaterialTheme.typography.titleLarge)
        Text(when (val name = status.soundName) {
            null -> stringResource(R.string.system_ringtone)
            "" -> stringResource(R.string.custom_audio)
            else -> name
        })
        TextButton(
            enabled = !importing,
            onClick = {
                if (runCatching { pickSound.launch(arrayOf("audio/*")) }.isFailure) {
                    warning = R.string.cannot_pick_sound
                }
            },
        ) { Text(if (importing) stringResource(R.string.loading_ringtone) else stringResource(R.string.choose_audio)) }
        if (status.soundName != null) {
            TextButton(enabled = !importing, onClick = { saveSound { store.useDefaultSound() } }) {
                Text(stringResource(R.string.use_system_ringtone))
            }
        }
        warning?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        AlarmSwitch(stringResource(R.string.vibration), config.vibrate) { enabled -> change { it.copy(vibrate = enabled) } }
        var minutes by remember(config.snoozeMinutes) { mutableStateOf(config.snoozeMinutes.toFloat()) }
        Text(stringResource(R.string.alarm_snooze_length, minutes.roundToInt()))
        Slider(
            value = minutes,
            onValueChange = { minutes = it },
            onValueChangeFinished = { change { it.copy(snoozeMinutes = minutes.roundToInt()) } },
            valueRange = 1f..30f,
            steps = 28,
        )
    }

    editedDay?.let { day ->
        AlarmTimeDialog(
            label = dayName(day),
            time = config.days.getValue(day).time,
            onDismiss = { editedDay = null },
            onSave = { time ->
                change { it.withDay(day) { copy(time = time) } }
                editedDay = null
            },
        )
    }
}

@Composable
private fun AlarmSwitch(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = null)
    }
}

@Composable
private fun AlarmNotice(message: String, action: String, onClick: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onClick) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmTimeDialog(label: String, time: AlarmTime, onDismiss: () -> Unit, onSave: (AlarmTime) -> Unit) {
    val clock = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wake_time_for, label)) },
        text = { TimePicker(state = clock) },
        confirmButton = {
            TextButton(onClick = { onSave(AlarmTime(clock.hour, clock.minute)) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private data class AlarmStatus(
    val config: AlarmConfig,
    val armedAtMillis: Long?,
    val soundName: String?,
    val exactAccess: Boolean,
    val notifications: Boolean,
    val channelShowsFullScreen: Boolean,
    val fullScreenAccess: Boolean,
)

private fun readAlarmStatus(context: Context, store: WakeAlarmStore): AlarmStatus {
    val notifications = NotificationManagerCompat.from(context)
    val importance = notifications.getNotificationChannelCompat(WakeAlarmService.CHANNEL_ID)?.importance
    return AlarmStatus(
        config = store.read(),
        armedAtMillis = store.armedAtMillis,
        soundName = store.soundName,
        exactAccess = WakeAlarmScheduler.hasExactAccess(context),
        notifications = notifications.areNotificationsEnabled() && importance != NotificationManagerCompat.IMPORTANCE_NONE,
        channelShowsFullScreen = importance == null || importance >= NotificationManagerCompat.IMPORTANCE_HIGH,
        fullScreenAccess = notifications.canUseFullScreenIntent(),
    )
}

private fun AlarmConfig.withDay(day: Int, update: AlarmDay.() -> AlarmDay): AlarmConfig =
    copy(days = days + (day to days.getValue(day).update()))

private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)

private fun formatOccurrence(context: Context, millis: Long, zone: TimeZone): String {
    val locale = Locale.getDefault()
    val skeleton = if (DateFormat.is24HourFormat(context)) "EEEEdMMMMHHmm" else "EEEEdMMMMhmm"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .apply { timeZone = zone }.format(Date(millis))
}

private fun formatSkipDate(date: Int): String =
    LocalDate.of(date / 10_000, date / 100 % 100, date % 100)
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** Giorni di [Calendar], dal primo della settimana secondo la lingua del telefono. */
private fun weekdays(): List<Int> {
    val first = Calendar.getInstance().firstDayOfWeek
    return List(7) { (first - 1 + it) % 7 + 1 }
}

private fun dayName(day: Int): String {
    val locale = Locale.getDefault()
    return DayOfWeek.of(if (day == Calendar.SUNDAY) 7 else day - 1)
        .getDisplayName(TextStyle.FULL_STANDALONE, locale)
        .replaceFirstChar { it.titlecase(locale) }
}
