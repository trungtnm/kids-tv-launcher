package com.kidstv.launcher

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.mutableStateOf
import java.io.File

/**
 * Plays a parent's voice message over whatever the child is watching. Owned by the guard
 * service, so it survives the voice screen being covered or recreated. Main thread only,
 * except [stage] and [checkFile].
 */
class VoiceController(
    private val ctx: Context,
    private val handler: Handler,
    private val onTimeout: () -> Unit,
) {
    companion object {
        private const val TAG = "KidsTV"
        private const val STEP_MS = 250L
        private const val RETURN_CHECK_MS = 1500L

        /** Step of the message now on the TV, or null. Compose state, so the voice screen follows it. */
        val stage = mutableStateOf<VoiceTimeline.Stage?>(null)

        /** Why [file] cannot be used as a message, or null when it can. A phone may send a video; only its sound is played. */
        fun checkFile(file: File): S? {
            val info = MediaMetadataRetriever()
            return try {
                info.setDataSource(file.path)
                val hasAudio = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                // Some recorders write no duration; playback is cut off at the limit in any case.
                val ms = info.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                when {
                    !hasAudio -> S.WEB_VOICE_UNREADABLE
                    // Recorders stop a moment late, so a "60 second" file runs slightly over.
                    ms > VoiceTimeline.MAX_VOICE_MS + 1_000 -> S.WEB_VOICE_TOO_LONG
                    else -> null
                }
            } catch (e: RuntimeException) {
                S.WEB_VOICE_UNREADABLE
            } finally {
                runCatching { info.release() }
            }
        }
    }

    /** What the message interrupted, to return to it afterwards. */
    private class Interrupted(val pkg: String, val wasPlaying: Boolean, val extra: Store.HeldExtra)

    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Undoes what a message cut short by a crash or a power cut has left behind.
    private val volume = VoiceVolume(ctx, audio).also { it.restore() }

    private var timeline: VoiceTimeline? = null
    private var interrupted: Interrupted? = null
    private var player: MediaPlayer? = null
    private var file: File? = null
    private var focus: AudioFocusRequest? = null

    val active: Boolean get() = timeline != null

    private val step = object : Runnable {
        override fun run() {
            val now = timeline?.stage(SystemClock.elapsedRealtime()) ?: return
            if (now == VoiceTimeline.Stage.POWER_OFF) {
                Log.i(TAG, "voice message unanswered, powering off")
                onTimeout()
                return
            }
            if (now != VoiceTimeline.Stage.PLAYING) stopPlayer()
            stage.value = now
            handler.postDelayed(this, STEP_MS)
        }
    }

    /** Pauses what is playing and plays [message]; a second message keeps the first one's place to return to. */
    fun start(message: File) {
        stopPlayer()
        if (interrupted == null) {
            val playing = audio.isMusicActive
            interrupted = Interrupted(Store.currentPkg, playing, Store.holdExtra())
            if (playing) mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        }
        // From here the message is in front, so its time never counts as watching.
        Store.currentPkg = ctx.packageName
        requestFocus()

        val current = VoiceTimeline(SystemClock.elapsedRealtime())
        timeline = current
        stage.value = VoiceTimeline.Stage.PLAYING
        show()
        file = message
        val finished = {
            current.finish(SystemClock.elapsedRealtime())
            volume.restore()
        }
        player = MediaPlayer().apply {
            setAudioAttributes(attributes)
            setOnPreparedListener {
                // Not earlier: the interrupted app needs a moment to fall silent.
                volume.raise()
                it.start()
            }
            setOnCompletionListener { finished() }
            setOnErrorListener { _, what, extra ->
                Log.w(TAG, "voice playback failed: $what/$extra")
                finished()
                true
            }
            runCatching {
                setDataSource(message.path)
                prepareAsync()
            }.onFailure {
                Log.w(TAG, "voice playback failed", it)
                finished()
            }
        }
        handler.removeCallbacks(step)
        handler.postDelayed(step, STEP_MS)
    }

    /** Puts the voice screen in front, also when the child has left it with the Home button. */
    fun show() = ctx.startActivity(VoiceActivity.intent(ctx))

    /** The child pressed "continue": back to the interrupted app with the same time left. */
    fun resume() {
        if (stage.value != VoiceTimeline.Stage.CAN_RESUME) return
        val before = interrupted ?: return
        Store.giveBackExtra(before.extra)
        end()
        releaseFocus()
        if (before.pkg.isEmpty() || before.pkg == ctx.packageName) return
        // Closing the voice screen normally reveals the app. After a press of Home it reveals the
        // home screen instead, so the app is then brought back by launching it.
        handler.postDelayed({
            if (active || Store.decide(before.pkg) is Verdict.Block) return@postDelayed
            when (Store.currentPkg) {
                ctx.packageName -> Apps.launch(ctx, before.pkg)
                before.pkg -> if (before.wasPlaying) mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            }
        }, RETURN_CHECK_MS)
    }

    /**
     * Takes the message off the TV. Returns the app it had interrupted, or null when there was no
     * message. Other apps stay silenced until [releaseFocus].
     */
    fun end(): String? {
        handler.removeCallbacks(step)
        stopPlayer()
        val pkg = interrupted?.pkg
        timeline = null
        interrupted = null
        stage.value = null
        return pkg
    }

    /** Lets other apps play again. Before a power-off, call it only once the interrupted app is closed. */
    fun releaseFocus() {
        if (active) return
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun requestFocus() {
        if (focus != null) return
        // Transient, so players treat it as a pause they may come back from.
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ }, handler)
            .build()
            .also { audio.requestAudioFocus(it) }
    }

    private fun mediaKey(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun stopPlayer() {
        player?.release()
        player = null
        volume.restore()
        file?.delete()
        file = null
    }
}
