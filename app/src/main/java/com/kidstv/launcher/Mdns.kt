package com.kidstv.launcher

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

/**
 * Answers mDNS queries for [HOST] with the box's LAN address, so phones can keep one
 * bookmark for the admin page even when the router hands the box a new IP.
 */
object Mdns {
    const val HOST = "kidstv.local"

    private const val TAG = "KidsTV"
    private const val PORT = 5353
    private const val TYPE_A = 1
    private const val TYPE_AAAA = 28
    private const val TYPE_NSEC = 47
    private const val TYPE_ANY = 255
    private const val RECHECK_MS = 30_000

    private val group = InetAddress.getByName("224.0.0.251")
    private val hostName = encodeName(HOST)

    @Volatile private var worker: Thread? = null
    @Volatile private var socket: MulticastSocket? = null

    fun start(ctx: Context) {
        if (worker != null) return
        // Without this lock the Wi-Fi chip drops multicast packets while the box is idle.
        val lock = (ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("kidstv-mdns")
        worker = thread(isDaemon = true, name = "mdns") {
            runCatching { lock.acquire() }
            while (worker == Thread.currentThread()) {
                runCatching { serve() }.onFailure { if (worker != null) Log.w(TAG, "mdns: $it") }
                runCatching { Thread.sleep(5000) }
            }
            runCatching { lock.release() }
        }
    }

    fun stop() {
        worker = null
        socket?.close()
    }

    /** Serves until the LAN address changes or the socket fails; the caller then starts over. */
    private fun serve() {
        val (nif, addr) = Apps.lan() ?: return
        MulticastSocket(PORT).use { s ->
            socket = s
            s.networkInterface = nif
            s.joinGroup(InetSocketAddress(group, PORT), nif)
            s.soTimeout = RECHECK_MS
            Log.i(TAG, "mdns: $HOST -> ${addr.hostAddress}")
            s.send(packet(response(0, TYPE_A, false, addr.address), group, PORT))

            val buf = ByteArray(1500)
            var checked = System.currentTimeMillis()
            while (worker != null) {
                val p = DatagramPacket(buf, buf.size)
                try {
                    s.receive(p)
                    val type = askedType(buf, p.length)
                    if (type != null) {
                        // A sender that is not itself an mDNS responder expects a plain DNS reply sent straight back.
                        val legacy = p.port != PORT
                        val out = response(if (legacy) u16(buf, 0) else 0, type, legacy, addr.address)
                        s.send(if (legacy) packet(out, p.address, p.port) else packet(out, group, PORT))
                    }
                } catch (_: SocketTimeoutException) {
                }
                if (System.currentTimeMillis() - checked > RECHECK_MS) {
                    if (Apps.lan()?.second != addr) return
                    checked = System.currentTimeMillis()
                }
            }
        }
    }

    private fun packet(data: ByteArray, to: InetAddress, port: Int) = DatagramPacket(data, data.size, to, port)

    /** The record type a query asks about [HOST], or null when the packet is not a query for it. */
    internal fun askedType(q: ByteArray, len: Int): Int? {
        if (len < 12 || q[2].toInt() and 0x80 != 0) return null
        var pos = 12
        repeat(u16(q, 4)) {
            val (name, next) = readName(q, len, pos) ?: return null
            if (next + 4 > len) return null
            val type = u16(q, next)
            if (name.equals(HOST, ignoreCase = true) && (type == TYPE_A || type == TYPE_AAAA || type == TYPE_ANY)) return type
            pos = next + 4
        }
        return null
    }

    /** Reads a possibly compressed DNS name at [start]; returns it with the offset just past it. */
    private fun readName(b: ByteArray, len: Int, start: Int): Pair<String, Int>? {
        val labels = ArrayList<String>()
        var pos = start
        var end = -1
        var jumps = 0
        while (true) {
            if (pos >= len) return null
            val n = b[pos].toInt() and 0xFF
            when {
                n == 0 -> return labels.joinToString(".") to (if (end >= 0) end else pos + 1)
                n and 0xC0 == 0xC0 -> {
                    if (pos + 1 >= len || ++jumps > 8) return null
                    if (end < 0) end = pos + 2
                    pos = ((n and 0x3F) shl 8) or (b[pos + 1].toInt() and 0xFF)
                }
                else -> {
                    if (n > 63 || pos + 1 + n > len) return null
                    labels += String(b, pos + 1, n, Charsets.UTF_8)
                    pos += 1 + n
                }
            }
        }
    }

    /**
     * Builds the reply. The box has no IPv6 record, so an AAAA question is answered with an
     * NSEC record saying only A exists; that stops phones waiting for an IPv6 answer.
     */
    internal fun response(id: Int, type: Int, legacy: Boolean, ip: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        val v6 = type == TYPE_AAAA
        val cls = if (legacy) 1 else 0x8001 // the cache-flush bit is only valid in multicast replies
        val ttl = if (legacy) 10 else 120

        fun a() {
            out.write(hostName); out.writeShort(TYPE_A); out.writeShort(cls); out.writeInt(ttl)
            out.writeShort(4); out.write(ip)
        }
        fun nsec() {
            out.write(hostName); out.writeShort(TYPE_NSEC); out.writeShort(cls); out.writeInt(ttl)
            out.writeShort(hostName.size + 3); out.write(hostName)
            out.writeByte(0); out.writeByte(1); out.writeByte(0x40) // window 0, one byte, bit 1 = A
        }

        out.writeShort(id); out.writeShort(0x8400)
        out.writeShort(if (legacy) 1 else 0)
        out.writeShort(if (legacy && v6) 0 else 1)
        out.writeShort(0)
        out.writeShort(if (legacy) 0 else 1)
        if (legacy) {
            out.write(hostName); out.writeShort(type); out.writeShort(1)
            if (!v6) a()
        } else if (v6) {
            nsec(); a()
        } else {
            a(); nsec()
        }
        return bytes.toByteArray()
    }

    private fun encodeName(name: String): ByteArray {
        val out = ByteArrayOutputStream()
        for (label in name.split('.')) {
            val bytes = label.toByteArray(Charsets.UTF_8)
            out.write(bytes.size); out.write(bytes)
        }
        out.write(0)
        return out.toByteArray()
    }

    private fun u16(b: ByteArray, at: Int) = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)
}
