package com.kidstv.launcher

import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
import android.content.Context
import android.os.PowerManager
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL

/** Requests go through a real socket, as they do from the phone. */
class WebServerTest : TvTest() {
    private lateinit var server: WebServer
    private lateinit var guard: GuardService
    private lateinit var token: String

    private class Reply(val status: Int, val body: JSONObject)

    @Before
    fun startServer() {
        guard = startGuard()
        server = WebServer(app, port = 0, securePort = 0).also { it.start() }
        Store.setPin("1234")
        token = Store.newToken()
        Store.currentPkg = VIDEO_APP
    }

    @After
    fun stopServer() = server.stop()

    private fun post(path: String, body: ByteArray, token: String?): Reply {
        val c = URL("http://127.0.0.1:${server.listeningPort}$path").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        if (token != null) c.setRequestProperty("X-Token", token)
        c.outputStream.use { it.write(body) }
        val text = (if (c.responseCode < 400) c.inputStream else c.errorStream).use { it.readBytes().decodeToString() }
        return Reply(c.responseCode, JSONObject(text))
    }

    private fun sendVoice(token: String?, body: String = RECORDING_MS.toString()) =
        post("/api/voice", body.toByteArray(), token).also { ShadowLooper.idleMainLooper() }

    private fun turnOff(token: String?) =
        post("/api/action", """{"type":"off"}""".toByteArray(), token).also { passSeconds(3) }

    private fun storedUploads() = File(app.cacheDir, "voice").list().orEmpty().toList()

    private fun assertTvUntouched() {
        assertNull(VoiceController.stage.value)
        assertEquals(emptyList<String>(), startedActivities())
        assertEquals(emptyList<Int>(), shadowOf(guard).globalActionsPerformed)
        assertEquals(emptyList<String>(), storedUploads())
        assertNull(Store.timeLock())
    }

    @Test
    fun `a voice message needs a token`() {
        for (bad in listOf(null, "", "0".repeat(48))) assertEquals(401, sendVoice(bad).status)
        assertTvUntouched()
    }

    @Test
    fun `turning off needs a token`() {
        for (bad in listOf(null, "0".repeat(48))) assertEquals(401, turnOff(bad).status)
        assertTvUntouched()
    }

    @Test
    fun `a changed PIN revokes the right to send messages`() {
        Store.setPin("5678")
        assertEquals(401, sendVoice(token).status)
        assertTvUntouched()
    }

    @Test
    fun `a large refused upload still gets its answer`() {
        assertEquals(401, sendVoice(null, "x".repeat(3_000_000)).status)
    }

    @Test
    fun `a signed-in parent can play a message`() {
        val reply = sendVoice(token)
        assertEquals(200, reply.status)
        assertEquals(VoiceTimeline.Stage.PLAYING, VoiceController.stage.value)
        assertEquals(listOf(".VoiceActivity"), startedActivities())
    }

    @Test
    fun `turning off ends viewing and powers off`() {
        val reply = turnOff(token)
        assertEquals(200, reply.status)
        assertTrue(reply.body.getBoolean("paused"))
        assertEquals("paused", Store.timeLock()?.kind)
        assertEquals(GLOBAL_ACTION_LOCK_SCREEN, shadowOf(guard).globalActionsPerformed.last())
    }

    @Test
    fun `an unreadable, empty or overlong file does not interrupt the TV`() {
        assertEquals(S.WEB_VOICE_UNREADABLE.text(), sendVoice(token, "not a recording").body.getString("error"))
        assertEquals(S.WEB_VOICE_UNREADABLE.text(), sendVoice(token, "").body.getString("error"))
        assertEquals(S.WEB_VOICE_TOO_LONG.text(), sendVoice(token, "75000").body.getString("error"))
        assertTvUntouched()
    }

    @Test
    fun `a file over the size limit is refused before it is read`() {
        Socket("127.0.0.1", server.listeningPort).use { phone ->
            val length = (WebServer.MAX_VOICE_MB + 1) * 1024L * 1024
            phone.getOutputStream().write(
                "POST /api/voice HTTP/1.1\r\nHost: tv\r\nX-Token: $token\r\nContent-Length: $length\r\n\r\n".toByteArray(),
            )
            assertTrue(phone.getInputStream().bufferedReader().readLine().contains(" 413 "))
        }
        assertTvUntouched()
    }

    @Test
    fun `a message to a sleeping TV is refused with the reason`() {
        shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(false)
        val reply = sendVoice(token)
        assertEquals(400, reply.status)
        assertEquals(S.WEB_VOICE_TV_OFF.text(), reply.body.getString("error"))
        assertTvUntouched()
    }
}
