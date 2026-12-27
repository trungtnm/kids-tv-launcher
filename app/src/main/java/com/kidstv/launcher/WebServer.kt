package com.kidstv.launcher

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLSocket

/**
 * An accepted TLS connection that shakes hands only when it is first read. Android 12 does it as soon as
 * the input stream is asked for, which NanoHTTPD does on the one thread that accepts connections:
 * a phone that connects and falls silent would keep every other phone waiting.
 */
internal class HandshakeOnReadSocket(private val tls: Socket) : Socket() {
    private val input = object : InputStream() {
        private val source by lazy { tls.getInputStream() }

        override fun read(): Int = source.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = source.read(b, off, len)
        override fun available(): Int = source.available()
        override fun close() = tls.close()
    }

    override fun getInputStream(): InputStream = input
    override fun getOutputStream(): OutputStream = tls.getOutputStream()
    override fun getInetAddress(): InetAddress? = tls.inetAddress
    override fun setSoTimeout(timeout: Int) = tls.setSoTimeout(timeout)
    override fun isClosed(): Boolean = tls.isClosed
    override fun close() = tls.close()
}

/**
 * Parent web admin, served on the home network. Every API call except login needs a token.
 *
 * The same pages are served twice: over HTTP, which any phone can open, and over HTTPS, which
 * browsers require for the microphone and which only phones that trust the box's own certificate
 * authority can open. The page itself moves to HTTPS once it finds that the phone can.
 */
class WebServer(
    private val ctx: Context,
    port: Int = PORT,
    private val securePort: Int = SECURE_PORT,
    address: () -> String? = Apps::lanAddress,
) : NanoHTTPD(port) {
    companion object {
        const val PORT = 8765
        const val SECURE_PORT = 8766
        const val CA_PATH = "/kidstv-ca.crt"
        private const val MAX_BODY_BYTES = 256 * 1024
        // A minute of plain audio needs a few MB, but iPhones without a web audio recorder send a short video instead.
        const val MAX_VOICE_MB = 64
        private const val MAX_VOICE_BYTES = MAX_VOICE_MB * 1024 * 1024L

        private fun uploadDir(ctx: Context) = File(ctx.cacheDir, "voice")

        /** Removes messages left behind when the app was stopped in the middle of one. */
        fun deleteOldUploads(ctx: Context) {
            uploadDir(ctx).deleteRecursively()
        }
    }

    private val iconCache = ConcurrentHashMap<String, ByteArray>()
    private val identity = TlsIdentity(
        File(ctx.filesDir, "https-ca.json"),
        notBefore = ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime,
        address,
    )
    @Volatile private var secure: SecureListener? = null

    /** The HTTPS port, or null while HTTPS is not available. */
    val listeningSecurePort: Int? get() = secure?.takeIf { it.wasStarted() }?.listeningPort

    private inner class SecureListener : NanoHTTPD(securePort) {
        private val sockets = identity.sslContext().socketFactory

        init {
            setServerSocketFactory {
                object : ServerSocket() {
                    override fun accept(): Socket = HandshakeOnReadSocket(secure(super.accept()))
                }
            }
        }

        private fun secure(phone: Socket): SSLSocket =
            (sockets.createSocket(phone, phone.inetAddress.hostAddress, phone.port, true) as SSLSocket).apply {
                useClientMode = false
                // Android 9 has no TLS 1.3, and its defaults still include versions that browsers have dropped.
                enabledProtocols = supportedProtocols.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
            }

        override fun serve(session: IHTTPSession): Response = this@WebServer.serve(session)
    }

    override fun start(timeout: Int, daemon: Boolean) {
        super.start(timeout, daemon)
        // The HTTP page can do everything but record directly, so it must not depend on HTTPS.
        secure = runCatching { SecureListener().also { it.start(timeout, daemon) } }
            .onFailure { Log.w("KidsTV", "https is off: $it") }.getOrNull()
    }

    override fun stop() {
        secure?.stop()
        secure = null
        super.stop()
    }

    override fun serve(session: IHTTPSession): Response = try {
        route(session)
    } catch (e: Exception) {
        json(Response.Status.INTERNAL_ERROR, JSONObject().put("error", e.message ?: "error"))
    }

    private fun route(s: IHTTPSession): Response {
        val uri = s.uri
        if (s.method == Method.GET && (uri == "/" || uri == "/index.html")) return asset("web/index.html", "text/html; charset=utf-8")
        if (s.method == Method.GET && uri == "/trust") return asset("web/trust.html", "text/html; charset=utf-8")
        if (s.method == Method.GET && uri == CA_PATH) return caCertificate()
        if (s.method == Method.GET && uri == "/manifest.json") return asset("web/manifest.json", "application/manifest+json")
        if (s.method == Method.GET && uri == "/app-icon.png") return png(appIcon())
        if (!uri.startsWith("/api/")) return json(Response.Status.NOT_FOUND, JSONObject().put("error", "not found"))

        if (uri == "/api/status") {
            return ok(JSONObject().put("hasPin", Store.hasPin()).put("lockoutSec", Store.pinLockoutSec()).put("lang", Store.lang.value)
                .put("host", Mdns.HOST).put("httpsPort", listeningSecurePort ?: 0))
        }
        if (uri == "/api/login" && s.method == Method.POST) {
            val pin = body(s).optString("pin")
            return if (Store.checkPin(pin)) ok(JSONObject().put("token", Store.newToken()))
            else json(Response.Status.UNAUTHORIZED, JSONObject().put("error", "wrong pin").put("lockoutSec", Store.pinLockoutSec()))
        }

        // Icons are loaded by <img> tags, which cannot send headers, so the token may come as a query parameter.
        val token = s.headers["x-token"] ?: s.parameters["token"]?.firstOrNull()
        if (!Store.validToken(token)) {
            discardBody(s)
            return json(Response.Status.UNAUTHORIZED, JSONObject().put("error", "unauthorized"))
        }

        return when {
            uri == "/api/state" && s.method == Method.GET -> ok(state())
            uri == "/api/icon" && s.method == Method.GET -> icon(s.parameters["pkg"]?.firstOrNull() ?: "")
            uri == "/api/policy" && s.method == Method.POST -> {
                Store.updateFromJson(body(s))
                ok(state())
            }
            uri == "/api/action" && s.method == Method.POST -> action(body(s))
            uri == "/api/voice" && s.method == Method.POST -> voice(s)
            else -> json(Response.Status.NOT_FOUND, JSONObject().put("error", "not found"))
        }
    }

    private fun action(b: JSONObject): Response {
        Log.i("KidsTV", "web action ${b.optString("type")}")
        when (b.optString("type")) {
            "pause" -> Store.setPaused(true)
            "resume" -> Store.setPaused(false)
            "lock" -> Store.endParent()
            "wake" -> GuardService.instance?.wake() ?: return bad(S.WEB_GUARD_OFF.text())
            "close" -> GuardService.instance?.closeFront() ?: return bad(S.WEB_GUARD_OFF.text())
            "off" -> {
                val guard = GuardService.instance ?: return bad(S.WEB_GUARD_OFF.text())
                guard.powerOff()
                // No recheck: it could put the lock screen in a race with the trip home.
                return ok(state())
            }
            "home" -> if (GuardService.instance?.goHome() != true) return bad(S.WEB_GUARD_OFF.text())
            "sleep" -> Store.setSleep(b.optInt("minutes").coerceIn(0, 480))
            "youtube" -> {
                val id = youtubeId(b.optString("url")) ?: return bad(S.WEB_BAD_YOUTUBE.text())
                val verdict = Store.decide(GuardService.YOUTUBE_PKG)
                if (verdict is Verdict.Block) return bad(S.WEB_YOUTUBE_LOCKED.text(verdict.reason))
                if (GuardService.instance?.openYoutubeVideo(id) != true) return bad(S.WEB_YOUTUBE_FAILED.text())
            }
            "launch" -> {
                val pkg = b.optString("pkg")
                val verdict = Store.decide(pkg)
                if (verdict is Verdict.Block) return bad(S.WEB_APP_LOCKED.text(verdict.reason))
                if (GuardService.instance?.open(pkg) != true) return bad(S.WEB_APP_FAILED.text())
            }
            "extra" -> Store.grantExtra(b.optInt("minutes").coerceIn(0, 240))
            "lang" -> if (!Store.setLang(b.optString("lang"))) return bad("unknown language")
            "profile" -> if (!Store.setActive(b.optString("id"))) return bad("unknown profile")
            "pin" -> {
                // A phone left logged in must not be enough to take over the PIN.
                if (!Store.checkPin(b.optString("current"))) {
                    val wait = Store.pinLockoutSec()
                    val msg = if (wait > 0) S.PIN_LOCKOUT.text(wait) else S.WEB_PIN_CURRENT_WRONG.text()
                    return json(Response.Status.FORBIDDEN, JSONObject().put("error", msg))
                }
                if (!Store.setPin(b.optString("pin"))) return bad(S.WEB_PIN_FORMAT.text())
            }
            else -> return bad("unknown action")
        }
        // Pause, profile and time changes must hit the app on screen now, not at the next tick.
        GuardService.instance?.recheck()
        // A pin change revokes every token, including the caller's; hand back a fresh one.
        val result = state()
        if (b.optString("type") == "pin") result.put("token", Store.newToken())
        return ok(result)
    }

    /** Takes a recording as the raw request body and plays it on the TV. The TV is only interrupted by a playable file. */
    private fun voice(s: IHTTPSession): Response {
        val length = s.headers["content-length"]?.toLongOrNull() ?: 0
        if (length > MAX_VOICE_BYTES) {
            return json(Response.Status.PAYLOAD_TOO_LARGE, JSONObject().put("error", S.WEB_VOICE_TOO_BIG.text(MAX_VOICE_MB)))
                .apply { closeConnection(true) }
        }
        val guard = GuardService.instance
        val obstacle = if (guard == null) S.WEB_GUARD_OFF else guard.voiceObstacle()
        if (guard == null || obstacle != null) {
            discardBody(s)
            return bad((obstacle ?: S.WEB_GUARD_OFF).text())
        }
        val dir = uploadDir(ctx).apply { mkdirs() }
        val file = File.createTempFile("message", null, dir)
        var handedOver = false
        try {
            val received = file.outputStream().use { copyBody(s, length, it) }
            val problem = if (received == 0L || received < length) S.WEB_VOICE_UNREADABLE
            else VoiceController.checkFile(file) ?: guard.voiceObstacle()
            if (problem != null) return bad(problem.text())
            guard.playVoice(file)
            handedOver = true
        } finally {
            if (!handedOver) file.delete()
        }
        return ok(state())
    }

    /** Copies up to [length] bytes of the request body and returns how many arrived. */
    private fun copyBody(s: IHTTPSession, length: Long, out: OutputStream): Long {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (total < length) {
            val n = s.inputStream.read(buffer, 0, minOf(buffer.size.toLong(), length - total).toInt())
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return total
    }

    /** Reads past a refused body: left unread it would be taken for the next request, or the phone would see a broken connection instead of the error. */
    private fun discardBody(s: IHTTPSession) {
        val length = (s.headers["content-length"]?.toLongOrNull() ?: 0).coerceIn(0, MAX_VOICE_BYTES)
        copyBody(s, length, object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        })
    }

    /** Extracts the 11-character video id from a pasted link, so only a rebuilt YouTube URL ever reaches the TV. */
    private fun youtubeId(input: String): String? {
        val text = input.trim()
        if (Regex("^[A-Za-z0-9_-]{11}$").matches(text)) return text
        if (!Regex("^(https?://)?([a-z]+\\.)?(youtube\\.com|youtu\\.be)/", RegexOption.IGNORE_CASE).containsMatchIn(text)) return null
        return Regex("(?:[?&]v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])").find(text)?.groupValues?.get(1)
    }

    private fun state(): JSONObject {
        val apps = JSONArray()
        Apps.launchable(ctx).forEach { apps.put(JSONObject().put("pkg", it.pkg).put("label", it.label)) }
        return Store.stateJson().put("apps", apps)
    }

    /**
     * Reads the JSON request body as UTF-8. NanoHTTPD's own parseBody decodes it as
     * US-ASCII unless the client names a charset, which corrupts Vietnamese text.
     */
    private fun body(s: IHTTPSession): JSONObject {
        val length = (s.headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, MAX_BODY_BYTES)
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = s.inputStream.read(bytes, read, length - read)
            if (n < 0) break
            read += n
        }
        return runCatching { JSONObject(String(bytes, 0, read, Charsets.UTF_8)) }.getOrDefault(JSONObject())
    }

    private fun icon(pkg: String): Response {
        val bytes = iconCache.getOrPut(pkg) {
            val bmp = Apps.icon(ctx, pkg, 96) ?: return json(Response.Status.NOT_FOUND, JSONObject().put("error", "no icon"))
            toPng(bmp)
        }
        return png(bytes)
    }

    private fun appIcon(): ByteArray = iconCache.getOrPut("@self") {
        toPng(Apps.icon(ctx, ctx.packageName, 192) ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
    }

    private fun toPng(bmp: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun png(bytes: ByteArray): Response =
        newFixedLengthResponse(Response.Status.OK, "image/png", ByteArrayInputStream(bytes), bytes.size.toLong())
            .apply { addHeader("Cache-Control", "max-age=86400") }

    /** The type makes Safari offer it as a profile; the attachment makes Chrome on Android save the file that its Settings app asks for. */
    private fun caCertificate(): Response {
        val bytes = identity.caCertificate().encoded
        return newFixedLengthResponse(Response.Status.OK, "application/x-x509-ca-cert", ByteArrayInputStream(bytes), bytes.size.toLong())
            .apply {
                addHeader("Content-Disposition", "attachment; filename=\"${CA_PATH.drop(1)}\"")
                addHeader("Cache-Control", "no-store")
            }
    }

    private fun asset(path: String, mime: String): Response {
        val bytes = ctx.assets.open(path).use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, mime, ByteArrayInputStream(bytes), bytes.size.toLong())
    }

    private fun ok(o: JSONObject) = json(Response.Status.OK, o)
    private fun bad(msg: String) = json(Response.Status.BAD_REQUEST, JSONObject().put("error", msg))

    private fun json(status: Response.Status, o: JSONObject): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString())
            .apply { addHeader("Cache-Control", "no-store") }
}
