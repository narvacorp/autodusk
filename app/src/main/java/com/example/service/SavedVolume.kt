package com.example.service

import android.content.Context
import android.media.AudioManager

/** Volume multimediale da rimettere, salvato su disco perché sopravviva al processo. */
object SavedVolume {

    private const val KEY = "saved_music_volume"

    private fun prefs(context: Context) =
        context.getSharedPreferences("volume_state", Context.MODE_PRIVATE)

    fun get(context: Context): Int? = prefs(context).getInt(KEY, -1).takeIf { it >= 0 }

    fun set(context: Context, value: Int?) {
        val editor = prefs(context).edit()
        if (value == null) editor.remove(KEY) else editor.putInt(KEY, value)
        editor.commit()
    }

    fun isWaiting(context: Context): Boolean =
        get(context) != null &&
            context.getSystemService(AudioManager::class.java)?.isMusicActive == true

    /** Ripristino automatico: mai mentre qualcosa sta ancora suonando. */
    fun restoreIfSilent(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        if (!audio.isMusicActive) restore(context)
    }

    /** Il valore si cancella solo se il sistema ha accettato davvero il volume. */
    fun restore(context: Context) {
        val volume = get(context) ?: return
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        try {
            val target = volume.coerceAtMost(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) >= target) set(context, null)
        } catch (_: SecurityException) {
        }
    }
}
