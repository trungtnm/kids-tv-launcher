package com.kidstv.launcher

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import java.io.File

/**
 * Watches which app is in front. Anything the active profile may not use right
 * now is sent home and covered by the lock screen. Also counts viewing time and
 * hosts the web admin, because the system keeps this service alive.
 */
class GuardService : AccessibilityService() {
    companion object {
        private const val TICK_SEC = 15
        private const val TAG = "KidsTV"
        const val YOUTUBE_PKG = "com.google.android.youtube.tv"
        // Boot-time placeholder home inside the Settings package; never user-initiated.
        private const val FALLBACK_HOME = "com.android.tv.settings.system.FallbackHome"

        @Volatile var running = false
            private set

        /** The live service, for actions the web admin triggers on the TV. */
        @Volatile var instance: GuardService? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private var web: WebServer? = null
    private lateinit var voice: VoiceController

    private val tick = object : Runnable {
        override fun run() {
            val poweringOff = Store.takeDueSleep()
            if (poweringOff) powerOff()
            val pkg = Store.currentPkg
            // Opening the lock screen now would race with the trip home that powering off starts with.
            if (!poweringOff && isAwake() && pkg.isNotEmpty() && pkg != packageName && !Store.parentActive()) {
                Store.addUsage(pkg, TICK_SEC)
                enforce(pkg)
            }
            handler.postDelayed(this, TICK_SEC * 1000L)
        }
    }

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Store.endParent()
            Store.flushUsage()
            // Without this the interrupted app could start playing again behind a dark screen.
            if (voice.active) closeFront()
        }
    }

    public override fun onServiceConnected() {
        voice = VoiceController(this, handler, onTimeout = ::powerOff)
        WebServer.deleteOldUploads(this)
        running = true
        instance = this
        web = WebServer(applicationContext).also { runCatching { it.start() } }
        Mdns.start(applicationContext)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        handler.postDelayed(tick, TICK_SEC * 1000L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (Store.isSystemSurface(pkg) || event.className?.toString() == FALLBACK_HOME) return
        if (voice.active) {
            if (pkg != packageName) voice.show()
            return
        }
        Store.currentPkg = pkg
        enforce(pkg)
    }

    private fun enforce(pkg: String) {
        val verdict = Store.decide(pkg)
        if (verdict !is Verdict.Block) return
        Log.i(TAG, "blocking $pkg: ${verdict.kind}")
        startActivity(LockActivity.intent(this, verdict.kind, verdict.reason))
        // A time lock ends the session: stop playback and free memory once the app is covered.
        // An app that merely needs a parent stays alive so the parent lands in it after the PIN.
        if (verdict.kind != "app") {
            handler.postDelayed({
                runCatching { (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkg) }
            }, 1500)
        }
    }

    private fun isAwake(): Boolean = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    fun goHome(): Boolean {
        dismissVoice()
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun open(pkg: String): Boolean {
        dismissVoice()
        return Apps.launch(this, pkg)
    }

    /** Why a voice message cannot be played right now, or null when it can. */
    fun voiceObstacle(): S? = when {
        !isAwake() -> S.WEB_VOICE_TV_OFF
        VoiceController.stage.value == VoiceTimeline.Stage.PLAYING -> S.WEB_VOICE_BUSY
        else -> null
    }

    /** Plays a checked voice message over whatever is on, and deletes [file] afterwards. */
    fun playVoice(file: File) {
        Log.i(TAG, "voice message, ${file.length()} bytes")
        handler.post { voice.start(file) }
    }

    fun resumeAfterVoice() = voice.resume()

    /** A parent opening something else from the phone replaces the message on the TV. */
    private fun dismissVoice() {
        handler.post {
            if (voice.end() != null) voice.releaseFocus()
        }
    }

    /** Plays one video in the YouTube app. The id is validated by the caller. */
    fun openYoutubeVideo(videoId: String): Boolean = runCatching {
        dismissVoice()
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId"))
                .setPackage(YOUTUBE_PKG)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess

    /**
     * Wakes the box from sleep. The wake lock alone is ignored by this firmware, so the
     * home screen is also started with a request to turn the screen on, which the system honours.
     */
    fun wake() {
        Log.i(TAG, "wake requested")
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        runCatching {
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "kidstv:wake",
            ).acquire(3000)
        }
        startActivity(
            Intent(this, LauncherActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(LauncherActivity.EXTRA_WAKE, true)
        )
    }

    /** Applies the current policy to the app in front right now, without waiting for the next tick. */
    fun recheck() {
        val pkg = Store.currentPkg
        if (pkg.isNotEmpty() && pkg != packageName) enforce(pkg)
    }

    /**
     * Sends the TV home and stops the app that was in front, so playback ends and memory is freed.
     * [then] runs once the app has been stopped.
     */
    fun closeFront(then: () -> Unit = {}) {
        handler.post {
            val pkg = voice.end() ?: Store.currentPkg
            performGlobalAction(GLOBAL_ACTION_HOME)
            handler.postDelayed({
                if (pkg.isNotEmpty() && pkg != packageName) {
                    runCatching { (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkg) }
                }
                voice.releaseFocus()
                then()
            }, 1500)
        }
    }

    /** Ends the permission to watch and whatever is playing, then puts the box to sleep. */
    fun powerOff() {
        Log.i(TAG, "powering off")
        Store.endViewing()
        closeFront { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        instance = null
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenOff) }
        if (::voice.isInitialized) {
            voice.end()
            voice.releaseFocus()
        }
        web?.stop()
        Mdns.stop()
        Store.flushUsage()
        super.onDestroy()
    }
}
