package com.kidstv.launcher

import android.content.Context
import android.media.AudioManager
import android.media.AudioManager.STREAM_MUSIC
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioManager
import org.robolectric.util.ReflectionHelpers

/** Adds what Android does and Robolectric leaves out: a muted stream reports 0, and setting a level changes the mute. */
@Implements(AudioManager::class)
class MutingAudioShadow : ShadowAudioManager() {
    @Implementation
    override fun getStreamVolume(stream: Int) = if (isStreamMute(stream)) 0 else super.getStreamVolume(stream)

    @Implementation
    override fun setStreamVolume(stream: Int, index: Int, flags: Int) {
        super.setStreamVolume(stream, index, flags)
        setIsStreamMute(stream, index == 0)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [MutingAudioShadow::class])
class VoiceVolumeTest {
    private val app = RuntimeEnvironment.getApplication()
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val volume = VoiceVolume(app, audio)
    private val level get() = audio.getStreamVolume(STREAM_MUSIC)

    @Before
    fun fifteenSteps() = assertEquals(15, audio.getStreamMaxVolume(STREAM_MUSIC))

    private fun setLevel(level: Int) = audio.setStreamVolume(STREAM_MUSIC, level, 0)

    @Test
    fun `any lower volume is raised to the maximum and put back`() {
        for (before in listOf(4, 12, 14)) {
            setLevel(before)
            volume.raise()
            assertEquals(15, level)
            volume.restore()
            assertEquals(before, level)
        }
    }

    @Test
    fun `a TV already at the maximum is left alone`() {
        setLevel(15)
        volume.raise()
        assertEquals(15, level)
        setLevel(9)
        volume.restore()
        assertEquals("nothing was raised, so nothing is put back", 9, level)
    }

    @Test
    fun `a TV turned down to zero goes back to zero`() {
        setLevel(0)
        volume.raise()
        assertEquals(15, level)
        volume.restore()
        assertEquals(0, level)
    }

    @Test
    fun `a muted TV speaks the message and is muted again at its old level`() {
        for (before in listOf(6, 15)) {
            setLevel(before)
            audio.adjustStreamVolume(STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            volume.raise()
            assertFalse(audio.isStreamMute(STREAM_MUSIC))
            assertEquals(15, level)
            volume.restore()
            assertTrue(audio.isStreamMute(STREAM_MUSIC))
            audio.adjustStreamVolume(STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            assertEquals(before, level)
        }
    }

    @Test
    fun `raising twice still goes back to the first level`() {
        setLevel(4)
        volume.raise()
        volume.raise()
        volume.restore()
        assertEquals(4, level)
    }

    @Test
    fun `restoring twice does not undo a later change`() {
        setLevel(4)
        volume.raise()
        volume.restore()
        setLevel(9)
        volume.restore()
        assertEquals(9, level)
    }

    @Test
    fun `the old level survives a restart of the app`() {
        setLevel(4)
        volume.raise()
        VoiceVolume(app, audio).restore()
        assertEquals(4, level)
    }

    @Test
    fun `an output with a fixed volume is left alone`() {
        ReflectionHelpers.setField(audio, "mUseFixedVolume", true)
        setLevel(4)
        volume.raise()
        volume.restore()
        assertEquals(4, level)
    }
}
