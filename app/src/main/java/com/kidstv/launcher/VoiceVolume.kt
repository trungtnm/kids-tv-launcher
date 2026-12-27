package com.kidstv.launcher

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlin.math.roundToInt

/**
 * Makes a voice message loud enough to be heard, then puts the TV's volume back as it was.
 * The old volume is kept on disk, because Android itself remembers the raised one: after a
 * crash or a power cut during a message the TV would otherwise stay loud.
 */
class VoiceVolume(ctx: Context, private val audio: AudioManager) {
    companion object {
        private const val TAG = "KidsTV"
        private const val STREAM = AudioManager.STREAM_MUSIC
        private const val LOUD = 0.8f
        private const val LEVEL = "level"
        private const val MUTED = "muted"
    }

    private val saved = ctx.getSharedPreferences("voice_volume", Context.MODE_PRIVATE)

    /** Raises the volume to [LOUD] of the maximum; one that is already louder is left alone. */
    fun raise() {
        if (saved.contains(LEVEL)) return
        if (audio.isVolumeFixed) {
            Log.i(TAG, "voice volume: this output has a fixed volume")
            return
        }
        attempt {
            val muted = audio.isStreamMute(STREAM)
            // A muted stream reports 0, which would hide the level to go back to.
            if (muted) audio.adjustStreamVolume(STREAM, AudioManager.ADJUST_UNMUTE, 0)
            val before = audio.getStreamVolume(STREAM)
            val max = audio.getStreamMaxVolume(STREAM)
            val loud = (max * LOUD).roundToInt()
            if (!muted && before >= loud) return@attempt
            saved.edit().putInt(LEVEL, before).putBoolean(MUTED, muted).apply()
            if (before < loud) audio.setStreamVolume(STREAM, loud, 0)
            Log.i(TAG, "voice volume: $before (muted $muted) -> ${audio.getStreamVolume(STREAM)} of $max")
        }
    }

    /** Undoes [raise]. Does nothing when the volume was not changed, so every way out may call it. */
    fun restore() {
        if (!saved.contains(LEVEL)) return
        val before = saved.getInt(LEVEL, 0)
        val muted = saved.getBoolean(MUTED, false)
        saved.edit().clear().apply()
        attempt {
            audio.setStreamVolume(STREAM, before, 0)
            // Last, because setting a level above 0 unmutes.
            if (muted) audio.adjustStreamVolume(STREAM, AudioManager.ADJUST_MUTE, 0)
            Log.i(TAG, "voice volume: back to $before (muted $muted)")
        }
    }

    /** Firmware may refuse a volume change; the message must play all the same. */
    private fun attempt(change: () -> Unit) {
        runCatching(change).onFailure { Log.w(TAG, "voice volume not changed", it) }
    }
}
