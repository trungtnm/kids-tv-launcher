package com.kidstv.launcher

import com.kidstv.launcher.VoiceTimeline.Stage
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTimelineTest {
    private val start = 1_000_000L
    private val timeline = VoiceTimeline(start)

    @Test
    fun `plays until the voice has finished`() {
        assertEquals(Stage.PLAYING, timeline.stage(start))
        assertEquals(Stage.PLAYING, timeline.stage(start + 59_000))
    }

    @Test
    fun `the button appears thirty seconds after the voice, not after the start`() {
        val end = start + 40_000
        timeline.finish(end)
        assertEquals(Stage.WAITING, timeline.stage(end))
        assertEquals(Stage.WAITING, timeline.stage(end + 29_999))
        assertEquals(Stage.CAN_RESUME, timeline.stage(end + 30_000))
    }

    @Test
    fun `powers off three minutes after the voice`() {
        val end = start + 5_000
        timeline.finish(end)
        assertEquals(Stage.CAN_RESUME, timeline.stage(end + 179_999))
        assertEquals(Stage.POWER_OFF, timeline.stage(end + 180_000))
    }

    @Test
    fun `finishing twice keeps the first time`() {
        timeline.finish(start + 5_000)
        timeline.finish(start + 20_000)
        assertEquals(Stage.CAN_RESUME, timeline.stage(start + 35_000))
    }

    @Test
    fun `a stalled player is cut off and the screen still moves on`() {
        val cutoff = start + VoiceTimeline.PLAY_CUTOFF_MS
        assertEquals(Stage.PLAYING, timeline.stage(cutoff - 1))
        assertEquals(Stage.WAITING, timeline.stage(cutoff))
        assertEquals(Stage.CAN_RESUME, timeline.stage(cutoff + 30_000))
        assertEquals(Stage.POWER_OFF, timeline.stage(cutoff + 180_000))
    }
}
