package com.kidstv.launcher

import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import java.io.File
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.concurrent.TimeUnit

const val VIDEO_APP = "com.example.video"

/** Stands in for Android's media decoder: a "recording" is a text file that holds its length in milliseconds. */
@Implements(MediaMetadataRetriever::class)
class RecordingShadow {
    private var ms: Long? = null

    @Implementation
    fun setDataSource(path: String) {
        ms = File(path).readText().toLongOrNull()
    }

    @Implementation
    fun extractMetadata(key: Int): String? = when (key) {
        MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO -> if (ms != null) "yes" else null
        MediaMetadataRetriever.METADATA_KEY_DURATION -> ms?.toString()
        else -> null
    }
}

/** A box with one child who may watch [VIDEO_APP] without a time limit, and the clock under control. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RecordingShadow::class])
abstract class TvTest {
    protected val app get() = RuntimeEnvironment.getApplication()
    private var service: ServiceController<GuardService>? = null

    @Before
    fun prepareStore() {
        // Noon on a fixed day, moving with Robolectric's own clock.
        val noon = GregorianCalendar(2026, Calendar.JANUARY, 15, 12, 0).timeInMillis - SystemClock.uptimeMillis()
        Store.clock = { noon + SystemClock.uptimeMillis() }
        Store.setLang("vi")
        Store.setPaused(false)
        Store.grantExtra(0)
        Store.setSleep(0)
        Store.endParent()
        Store.currentPkg = ""
        VoiceController.stage.value = null
        setProfile(dailyLimitMin = 0)
        ShadowMediaPlayer.setMediaInfoProvider { source ->
            ShadowMediaPlayer.MediaInfo(File(source.toString().substringAfter("DataSource{").trimEnd('}')).recordedMs(), 0)
        }
    }

    @After
    fun stopGuard() {
        service?.destroy()
        service = null
        Store.clock = System::currentTimeMillis
    }

    private fun File.recordedMs(): Int = runCatching { readText().toInt() }.getOrDefault(RECORDING_MS.toInt())

    protected fun setProfile(dailyLimitMin: Int) = Store.updateFromJson(
        JSONObject().put(
            "profiles",
            JSONArray().put(
                JSONObject().put("id", "kid").put("name", "Bé").put("allowed", JSONArray().put(VIDEO_APP))
                    .put("dailyLimitMin", dailyLimitMin),
            ),
        ),
    )

    protected fun startGuard(): GuardService {
        val controller = Robolectric.buildService(GuardService::class.java).create()
        service = controller
        return controller.get().also { it.onServiceConnected() }
    }

    protected fun recording(ms: Long = RECORDING_MS): File =
        File.createTempFile("message", null, app.cacheDir).apply { writeText(ms.toString()) }

    protected fun passSeconds(seconds: Long) = ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS)

    protected fun startedActivities(): List<String> =
        generateSequence { shadowOf(app).nextStartedActivity }.map { it.component?.shortClassName ?: it.`package` ?: "" }.toList()

    protected companion object {
        const val RECORDING_MS = 5_000L
    }
}
