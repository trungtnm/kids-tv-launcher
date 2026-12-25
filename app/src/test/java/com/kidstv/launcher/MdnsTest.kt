package com.kidstv.launcher

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MdnsTest {
    private val ip = byteArrayOf(192.toByte(), 168.toByte(), 1, 50)

    private fun name(host: String) =
        host.split('.').fold(ByteArray(0)) { all, label -> all + label.length.toByte() + label.toByteArray() } + 0

    private fun query(host: String, type: Int, flags: Int = 0) =
        byteArrayOf(0x12, 0x34, flags.toByte(), 0, 0, 1, 0, 0, 0, 0, 0, 0) + name(host) + byteArrayOf(0, type.toByte(), 0, 1)

    private fun asked(packet: ByteArray) = Mdns.askedType(packet, packet.size)

    @Test
    fun `answers questions about its own name only`() {
        assertEquals(1, asked(query("kidstv.local", 1)))
        assertEquals(28, asked(query("KidsTV.local", 28)))
        assertNull(asked(query("printer.local", 1)))
        assertNull(asked(query("kidstv.local", 16)))
    }

    @Test
    fun `ignores the answers of other devices`() {
        assertNull(asked(query("kidstv.local", 1, flags = 0x84)))
    }

    @Test
    fun `ignores damaged packets`() {
        val whole = query("kidstv.local", 1)
        for (length in whole.indices) assertNull(Mdns.askedType(whole, length))
        val pointsAtItself = whole.copyOf(12) + byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1)
        assertNull(asked(pointsAtItself))
    }

    @Test
    fun `a plain DNS question gets its id back and the address`() {
        val reply = Mdns.response(id = 0x1234, type = 1, legacy = true, ip = ip)
        assertArrayEquals(byteArrayOf(0x12, 0x34), reply.copyOf(2))
        assertArrayEquals(ip, reply.copyOfRange(reply.size - 4, reply.size))
    }

    @Test
    fun `an IPv6 question is told there is only an IPv4 address`() {
        val reply = Mdns.response(id = 0, type = 28, legacy = false, ip = ip)
        val recordType = 12 + name("kidstv.local").size
        assertArrayEquals(byteArrayOf(0, 47), reply.copyOfRange(recordType, recordType + 2))
    }
}
