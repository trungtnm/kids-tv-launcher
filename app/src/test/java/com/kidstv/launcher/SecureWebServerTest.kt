package com.kidstv.launcher

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.shadows.ShadowLooper
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.time.Instant
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/** The phone's side of the HTTPS page: it downloads the authority over HTTP, trusts it, and checks names and dates for real. */
class SecureWebServerTest : TvTest() {
    private lateinit var server: WebServer
    private lateinit var token: String

    @Before
    fun startServer() {
        // The phone's TLS code reads the computer's real clock, so the box has to run on it as well.
        val offset = Instant.now().toEpochMilli() - Store.clock()
        val stopped = Store.clock
        Store.clock = { stopped() + offset }
        startGuard()
        server = WebServer(app, port = 0, securePort = 0, address = { "127.0.0.1" }).also { it.start() }
        Store.setPin("1234")
        token = Store.newToken()
        Store.currentPkg = VIDEO_APP
    }

    @After
    fun stopServer() = server.stop()

    private fun plain(path: String) = URL("http://127.0.0.1:${server.listeningPort}$path").openConnection() as HttpURLConnection

    private fun downloadedAuthority() =
        CertificateFactory.getInstance("X.509").generateCertificate(plain(WebServer.CA_PATH).inputStream) as X509Certificate

    /** Sends a request to the TV under the name [host], trusting [authority] only, and returns the status and the JSON reply. */
    private fun https(authority: X509Certificate?, request: String, body: ByteArray = ByteArray(0), host: String = Mdns.HOST): Pair<Int, JSONObject> {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            if (authority != null) setCertificateEntry("tv", authority)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(if (authority != null) store else null as KeyStore?) }
        val tls = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
        val phone = tls.socketFactory.createSocket(Socket("127.0.0.1", server.listeningSecurePort!!), host, 443, true) as SSLSocket
        phone.use {
            it.sslParameters = it.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            it.startHandshake()
            it.outputStream.write(
                "$request HTTP/1.1\r\nHost: $host\r\nX-Token: $token\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body,
            )
            val reply = it.inputStream.readBytes().decodeToString()
            return reply.substringAfter(' ').take(3).toInt() to JSONObject(reply.substringAfter("\r\n\r\n"))
        }
    }

    @Test
    fun `the certificate is offered over HTTP without signing in and holds no private key`() {
        val c = plain(WebServer.CA_PATH)
        assertEquals("application/x-x509-ca-cert", c.contentType)
        assertTrue(c.getHeaderField("Content-Disposition").contains("kidstv-ca.crt"))
        val bytes = c.inputStream.readBytes()
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as X509Certificate
        assertEquals(cert.encoded.size, bytes.size)
        assertEquals(0, cert.basicConstraints)
        assertEquals(200, plain("/trust").responseCode)
    }

    @Test
    fun `a phone that trusts the TV gets the same page over HTTPS`() {
        val (code, status) = https(downloadedAuthority(), "GET /api/status")
        assertEquals(200, code)
        assertEquals(server.listeningSecurePort, status.getInt("httpsPort"))
    }

    @Test
    fun `a phone without the certificate, or asking for another name, is not connected`() {
        assertThrows(SSLHandshakeException::class.java) { https(null, "GET /api/status") }
        assertThrows(SSLHandshakeException::class.java) { https(downloadedAuthority(), "GET /api/status", host = "bank.example") }
        assertEquals(200, https(downloadedAuthority(), "GET /api/status").first)
    }

    @Test
    fun `a recording sent over HTTPS plays on the TV`() {
        val (code, _) = https(downloadedAuthority(), "POST /api/voice", RECORDING_MS.toString().toByteArray())
        ShadowLooper.idleMainLooper()
        assertEquals(200, code)
        assertEquals(VoiceTimeline.Stage.PLAYING, VoiceController.stage.value)
        assertEquals(listOf(".VoiceActivity"), startedActivities())
    }

    @Test
    fun `phones that connect and say nothing do not hold up the others`() {
        val ca = downloadedAuthority()
        val silent = List(3) { Socket("127.0.0.1", server.listeningSecurePort!!) }
        try {
            val began = System.nanoTime()
            assertEquals(200, https(ca, "GET /api/status").first)
            val ms = (System.nanoTime() - began) / 1_000_000
            assertTrue("took $ms ms", ms < 3_000)
        } finally {
            silent.forEach { it.close() }
        }
    }

    @Test
    fun `accepting a connection leaves the handshake to the thread that reads from it`() {
        val asked = mutableListOf<String>()
        val tls = object : Socket() {
            override fun getInputStream() = "hi".byteInputStream().also { asked += Thread.currentThread().name }
        }
        val input = HandshakeOnReadSocket(tls).getInputStream()
        assertEquals(emptyList<String>(), asked)
        thread(name = "worker") { assertEquals('h'.code, input.read()) }.join()
        assertEquals(listOf("worker"), asked)
    }

    @Test
    fun `HTTPS needs the same token`() {
        val ca = downloadedAuthority()
        token = "0".repeat(48)
        assertEquals(401, https(ca, "POST /api/voice", RECORDING_MS.toString().toByteArray()).first)
        assertEquals(401, https(ca, "GET /api/state").first)
        assertNull(VoiceController.stage.value)
    }

    @Test
    fun `HTTP is answered with the page itself, not a redirect`() {
        val c = plain("/").apply { instanceFollowRedirects = false }
        assertEquals(200, c.responseCode)
        assertNull(c.getHeaderField("Strict-Transport-Security"))
    }

    @Test
    fun `the HTTP page still works when the HTTPS port is taken`() {
        ServerSocket(0).use { taken ->
            val other = WebServer(app, port = 0, securePort = taken.localPort).also { it.start() }
            try {
                assertNull(other.listeningSecurePort)
                val c = URL("http://127.0.0.1:${other.listeningPort}/api/status").openConnection()
                assertEquals(0, JSONObject(c.getInputStream().readBytes().decodeToString()).getInt("httpsPort"))
            } finally {
                other.stop()
            }
        }
        assertNotNull(server.listeningSecurePort)
    }
}
