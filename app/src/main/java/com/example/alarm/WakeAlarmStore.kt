package com.example.alarm

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.util.Calendar

internal class WakeAlarmStore(context: Context) {
    private val storage = context.createDeviceProtectedStorageContext()
    val preferences = storage.getSharedPreferences("wake_alarm", Context.MODE_PRIVATE)

    fun read() = AlarmConfig(
        enabled = preferences.getBoolean("enabled", false),
        days = (Calendar.SUNDAY..Calendar.SATURDAY).associateWith { day ->
            val minutes = preferences.getInt("time_$day", 7 * 60)
            AlarmDay(AlarmTime(minutes / 60, minutes % 60), preferences.getBoolean("day_$day", true))
        },
        vibrate = preferences.getBoolean("vibrate", true),
        snoozeMinutes = preferences.getInt("snooze_minutes", 10),
        skipDate = preferences.getInt("skip_date", 0).takeIf { it > 0 },
        snoozeAtMillis = preferences.getLong("snooze_at", 0).takeIf { it > 0 },
        lastRegularDate = preferences.getInt("last_regular_date", 0).takeIf { it > 0 },
    )

    fun write(config: AlarmConfig) {
        preferences.edit().apply {
            putBoolean("enabled", config.enabled)
            config.days.forEach { (day, setting) ->
                putInt("time_$day", setting.time.hour * 60 + setting.time.minute)
                putBoolean("day_$day", setting.enabled)
            }
            putBoolean("vibrate", config.vibrate)
            putInt("snooze_minutes", config.snoozeMinutes)
            putInt("skip_date", config.skipDate ?: 0)
            putLong("snooze_at", config.snoozeAtMillis ?: 0)
            putInt("last_regular_date", config.lastRegularDate ?: 0)
        }.commit()
    }

    /** Volume sveglia da rimettere: su disco, se il processo muore mentre suona. */
    var previousAlarmVolume: Int?
        get() = preferences.getInt("previous_alarm_volume", -1).takeIf { it >= 0 }
        set(value) {
            preferences.edit().putInt("previous_alarm_volume", value ?: -1).commit()
        }

    var armedAtMillis: Long?
        get() = preferences.getLong("armed_at", 0).takeIf { it > 0 }
        set(value) {
            preferences.edit().putLong("armed_at", value ?: 0).commit()
        }

    val soundName: String?
        get() = preferences.getString("sound_name", null)

    val soundFile: File?
        get() = preferences.getString("sound_file", null)?.let { File(storage.filesDir, it) }

    // Called on the IO dispatcher. Only publish the file once it has been copied and opened.
    fun importSound(context: Context, uri: Uri) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?.takeIf { it.isNotBlank() } ?: "Audio personalizzato"
        val file = File.createTempFile("wake-alarm-", ".audio", storage.filesDir)
        try {
            val stream = resolver.openInputStream(uri) ?: throw IOException("Audio non leggibile")
            stream.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
            val probe = MediaPlayer()
            try {
                file.inputStream().use { probe.setDataSource(it.fd) }
                probe.prepare()
            } finally {
                probe.release()
            }
            setSound(file, name)
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun useDefaultSound() = setSound(null, null)

    private fun setSound(file: File?, name: String?) {
        synchronized(soundLock) {
            val previousFile = soundFile
            val previousName = soundName
            if (!preferences.edit().putString("sound_file", file?.name).putString("sound_name", name).commit()) {
                preferences.edit().putString("sound_file", previousFile?.name)
                    .putString("sound_name", previousName).apply()
                throw IOException("Impossibile salvare la suoneria")
            }
            previousFile?.delete()
        }
    }

    private companion object {
        val soundLock = Any()
    }
}
