package com.kidstv.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Covers the TV while a parent's voice message plays, then offers the way back to the show. */
class VoiceActivity : ComponentActivity() {
    companion object {
        fun intent(ctx: Context): Intent =
            Intent(ctx, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The screensaver would otherwise hide the button before the child can press it.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { Backdrop(Color(0xFFFF9F0A)) { Screen() } }
    }

    @Composable
    private fun Screen() {
        val stage = VoiceController.stage.value
        LaunchedEffect(stage) { if (stage == null) finish() }
        BackHandler { /* the message ends with the button, a parent, or the power-off */ }

        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (stage) {
                VoiceTimeline.Stage.PLAYING -> Message(S.VOICE_PLAYING.text(), speaking = true)
                VoiceTimeline.Stage.WAITING -> Message(S.VOICE_HEARD.text(), speaking = false)
                VoiceTimeline.Stage.CAN_RESUME -> ResumeButton()
                else -> Unit
            }
        }
    }

    @Composable
    private fun Message(text: String, speaking: Boolean) {
        Box(Modifier.size(340.dp), contentAlignment = Alignment.Center) {
            if (speaking) SoundRings()
            LockArt("paused", 210.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(text, color = TextPrimary, fontSize = 38.sp, fontWeight = FontWeight.SemiBold)
    }

    /** Rings spreading out from the illustration, to show a small child that someone is talking. */
    @Composable
    private fun SoundRings() {
        val progress by rememberInfiniteTransition(label = "rings").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "ring",
        )
        Canvas(Modifier.fillMaxSize()) {
            repeat(3) { i ->
                val p = (progress + i / 3f) % 1f
                drawCircle(
                    Color.White.copy(alpha = 0.45f * (1f - p)),
                    radius = size.minDimension * (0.28f + 0.21f * p),
                    style = Stroke(5.dp.toPx()),
                )
            }
        }
    }

    @Composable
    private fun ResumeButton() {
        val focus = remember { FocusRequester() }
        val label = S.VOICE_RESUME.text()
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        FocusCard(
            onClick = { GuardService.instance?.resumeAfterVoice() ?: finish() },
            modifier = Modifier.size(220.dp).semantics { contentDescription = label },
            shape = CircleShape,
            focusedScale = 1.12f,
            focusRequester = focus,
        ) {
            Box(Modifier.fillMaxSize().background(Color(0xFF34C759)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(100.dp)) {
                    drawPath(
                        Path().apply {
                            // Shifted right of centre, where a triangle looks centred.
                            moveTo(size.width * 0.2f, size.height * 0.05f)
                            lineTo(size.width * 0.98f, size.height * 0.5f)
                            lineTo(size.width * 0.2f, size.height * 0.95f)
                            close()
                        },
                        Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.height(36.dp))
        Text(label, color = TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
    }
}
