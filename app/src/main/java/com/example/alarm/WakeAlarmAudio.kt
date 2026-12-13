package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Handler
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

internal val wakeAlarmAudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ALARM)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

internal class WakeAlarmAudio(
    private val context: Context,
    private val handler: Handler,
    private val onFailure: () -> Unit,
) {
    private var player: MediaPlayer? = null
    private var startedAt = 0L
    private val sources = buildList<(MediaPlayer) -> Unit> {
        WakeAlarmStore(context).soundFile?.let { file ->
            add { player -> file.inputStream().use { player.setDataSource(it.fd) } }
        }
        add { it.setDataSource(context, Settings.System.DEFAULT_ALARM_ALERT_URI) }
        add { it.setDataSource(builtInAlarm()) }
    }.iterator()

    private val ramp = object : Runnable {
        override fun run() {
            val current = player ?: return
            val progress = ((SystemClock.elapsedRealtime() - startedAt) / RAMP_MILLIS).coerceIn(0f, 1f)
            val gain = INITIAL_GAIN + (1f - INITIAL_GAIN) * progress * progress
            current.setVolume(gain, gain)
            if (progress < 1f) handler.postDelayed(this, 250L)
        }
    }

    fun start() {
        release()
        while (sources.hasNext()) {
            val setSource = sources.next()
            val current = MediaPlayer()
            player = current
            try {
                current.setAudioAttributes(wakeAlarmAudioAttributes)
                setSource(current)
                current.setOnErrorListener { failed, _, _ ->
                    if (player === failed) handler.post { if (player === failed) start() }
                    true
                }
                current.setOnPreparedListener { prepared ->
                    if (player === prepared) {
                        try {
                            prepared.isLooping = true
                            prepared.setVolume(INITIAL_GAIN, INITIAL_GAIN)
                            prepared.start()
                            startedAt = SystemClock.elapsedRealtime()
                            handler.post(ramp)
                        } catch (error: IllegalStateException) {
                            Log.w("WakeAlarmAudio", "Avvio della suoneria non riuscito", error)
                            start()
                        }
                    }
                }
                current.prepareAsync()
                return
            } catch (error: Exception) {
                Log.w("WakeAlarmAudio", "Suoneria non disponibile", error)
                release()
            }
        }
        onFailure()
    }

    fun release() {
        handler.removeCallbacks(ramp)
        val current = player
        player = null
        current?.release()
    }

    private companion object {
        const val INITIAL_GAIN = 0.1f
        const val RAMP_MILLIS = 30_000f
    }
}

// A local fallback for devices whose ringtone provider is unavailable during Direct Boot.
private fun builtInAlarm(): MediaDataSource {
    val rate = 16_000
    val samples = rate * 2
    val bytes = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(capacity() - 8)
        put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        putInt(16)
        putShort(1) // PCM
        putShort(1) // Mono
        putInt(rate)
        putInt(rate * 2)
        putShort(2)
        putShort(16)
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(samples * 2)
        repeat(samples) { index ->
            val time = index.toDouble() / rate
            val pulseTime = if (time < 0.5) time else time - 0.5
            val envelope = (min(pulseTime, 0.35 - pulseTime) / 0.025).coerceIn(0.0, 1.0)
            val frequency = if (time < 0.5) 660 else 880
            putShort((12_000 * envelope * sin(2 * PI * frequency * pulseTime)).toInt().toShort())
        }
    }.array()
    return object : MediaDataSource() {
        override fun getSize(): Long = bytes.size.toLong()

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (position >= bytes.size) return -1
            val count = min(size, bytes.size - position.toInt())
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }

        override fun close() = Unit
    }
}
