package com.kidstv.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.kidstv.launcher.VoiceTimeline.Stage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@Config(qualifiers = "w960dp-h540dp-land-television")
class VoiceActivityTest : TvTest() {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun show(stage: Stage?): VoiceActivity {
        VoiceController.stage.value = stage
        return Robolectric.buildActivity(VoiceActivity::class.java).setup().get()
    }

    @Test
    fun `while waiting there is a message and no button`() {
        show(Stage.WAITING)
        compose.onNodeWithText(S.VOICE_HEARD.text()).assertIsDisplayed()
        compose.onNodeWithContentDescription(S.VOICE_RESUME.text()).assertDoesNotExist()
    }

    @Test
    fun `the button is shown ready for the remote's OK key`() {
        show(Stage.CAN_RESUME)
        compose.onNodeWithText(S.VOICE_RESUME.text()).assertIsDisplayed()
        compose.onNodeWithContentDescription(S.VOICE_RESUME.text()).assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun `the screen closes when the message has ended`() {
        val activity = show(null)
        compose.waitForIdle()
        assertTrue(activity.isFinishing)
    }
}
