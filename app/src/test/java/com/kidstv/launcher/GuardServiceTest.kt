package com.kidstv.launcher

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import com.kidstv.launcher.VoiceTimeline.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

class GuardServiceTest : TvTest() {
    private lateinit var guard: GuardService
    private val audio get() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Before
    fun watchVideo() {
        guard = startGuard()
        inFront(VIDEO_APP)
        startedActivities()
    }

    @Suppress("DEPRECATION")
    private fun inFront(pkg: String, screen: String = "Main") = guard.onAccessibilityEvent(
        AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = pkg
            className = screen
        },
    )

    private fun globalActions() = shadowOf(guard).globalActionsPerformed

    private fun killed(pkg: String) =
        shadowOf(app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).backgroundPackage == pkg

    private fun usedSec() = Store.usedSec("kid")

    // ---- Power off --------------------------------------------------------

    @Test
    fun `the sleep timer ends viewing, stops the app and powers off`() {
        Store.setSleep(1)
        passSeconds(90)
        assertEquals("paused", Store.timeLock()?.kind)
        assertEquals(listOf(GLOBAL_ACTION_HOME, GLOBAL_ACTION_LOCK_SCREEN), globalActions())
        assertTrue(killed(VIDEO_APP))
    }

    @Test
    fun `powering off does not open the lock screen over the trip home`() {
        Store.setSleep(1)
        passSeconds(65)
        assertEquals(listOf(GLOBAL_ACTION_HOME, GLOBAL_ACTION_LOCK_SCREEN), globalActions())
        assertEquals(emptyList<String>(), startedActivities().filter { it == ".LockActivity" })
    }

    @Test
    fun `after a power-off the app is locked when the TV comes back on`() {
        guard.powerOff()
        passSeconds(5)
        inFront(VIDEO_APP)
        assertEquals(listOf(".LockActivity"), startedActivities())
    }

    @Test
    fun `without a timer the TV stays on`() {
        passSeconds(300)
        assertEquals(emptyList<Int>(), globalActions())
        assertNull(Store.timeLock())
    }

    // ---- Voice message ----------------------------------------------------

    private fun playMessage() {
        guard.playVoice(recording())
        ShadowLooper.idleMainLooper()
    }

    /** Plays a message and lets it run until the button is on screen. */
    private fun playUntilButton() {
        playMessage()
        passSeconds(RECORDING_MS / 1000 + 31)
        assertEquals(Stage.CAN_RESUME, VoiceController.stage.value)
    }

    @Test
    fun `a message covers the app and takes the sound`() {
        playMessage()
        assertEquals(listOf(".VoiceActivity"), startedActivities())
        assertEquals(Stage.PLAYING, VoiceController.stage.value)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, shadowOf(audio).lastAudioFocusRequest.audioFocusRequest.focusGain)
    }

    @Test
    fun `the button comes thirty seconds after the message ends`() {
        playMessage()
        passSeconds(RECORDING_MS / 1000 + 1)
        assertEquals(Stage.WAITING, VoiceController.stage.value)
        passSeconds(27)
        assertEquals(Stage.WAITING, VoiceController.stage.value)
        passSeconds(3)
        assertEquals(Stage.CAN_RESUME, VoiceController.stage.value)
    }

    @Test
    fun `pressing the button before it is offered does nothing`() {
        playMessage()
        guard.resumeAfterVoice()
        assertEquals(Stage.PLAYING, VoiceController.stage.value)
    }

    @Test
    fun `continuing keeps viewing allowed and the time left unchanged`() {
        setProfile(dailyLimitMin = 30)
        Store.grantExtra(10)
        val usedBefore = usedSec()
        val extraBefore = Store.holdExtra().leftMs
        playUntilButton()
        guard.resumeAfterVoice()
        assertNull(VoiceController.stage.value)
        assertNull(Store.timeLock())
        assertEquals(usedBefore, usedSec())
        assertEquals(extraBefore, Store.holdExtra().leftMs)
        assertNotNull(shadowOf(audio).lastAbandonedAudioFocusRequest)
        passSeconds(300)
        assertEquals(emptyList<Int>(), globalActions())
    }

    @Test
    fun `three minutes without an answer ends viewing and powers off`() {
        playMessage()
        passSeconds(RECORDING_MS / 1000 + 178)
        assertEquals(emptyList<Int>(), globalActions())
        passSeconds(6)
        assertEquals(listOf(GLOBAL_ACTION_HOME, GLOBAL_ACTION_LOCK_SCREEN), globalActions())
        assertEquals("paused", Store.timeLock()?.kind)
        assertTrue("the interrupted app is closed", killed(VIDEO_APP))
        assertNull(VoiceController.stage.value)
    }

    @Test
    fun `an app coming to the front is covered again and counts no time`() {
        val usedBefore = usedSec()
        playMessage()
        startedActivities()
        inFront(VIDEO_APP)
        assertEquals(listOf(".VoiceActivity"), startedActivities())
        passSeconds(60)
        assertEquals(usedBefore, usedSec())
    }

    @Test
    fun `a second message restarts the wait and still returns to the same app`() {
        playUntilButton()
        playMessage()
        assertEquals(Stage.PLAYING, VoiceController.stage.value)
        passSeconds(RECORDING_MS / 1000 + 182)
        assertTrue(killed(VIDEO_APP))
    }

    @Test
    fun `the sleep timer also ends a message`() {
        Store.setSleep(1)
        playMessage()
        passSeconds(90)
        assertNull(VoiceController.stage.value)
        assertEquals(listOf(GLOBAL_ACTION_HOME, GLOBAL_ACTION_LOCK_SCREEN), globalActions())
        assertTrue(killed(VIDEO_APP))
    }

    @Test
    fun `switching the TV off during a message ends it without ending viewing`() {
        playMessage()
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        passSeconds(3)
        assertNull(VoiceController.stage.value)
        assertTrue(killed(VIDEO_APP))
        assertNull(Store.timeLock())
    }

    @Test
    fun `a parent opening something else ends the message`() {
        playMessage()
        guard.goHome()
        passSeconds(1)
        assertNull(VoiceController.stage.value)
        passSeconds(300)
        assertEquals(listOf(GLOBAL_ACTION_HOME), globalActions())
    }

    @Test
    fun `the recording is deleted once it has been played`() {
        val file = recording()
        guard.playVoice(file)
        passSeconds(RECORDING_MS / 1000 + 1)
        assertFalse(file.exists())
    }

    @Test
    fun `a message is refused while the TV is off or another one plays`() {
        assertNull(guard.voiceObstacle())
        playMessage()
        assertEquals(S.WEB_VOICE_BUSY, guard.voiceObstacle())
        shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(false)
        assertEquals(S.WEB_VOICE_TV_OFF, guard.voiceObstacle())
    }
}
