package com.kidstv.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreTest : TvTest() {
    private fun extraLeftMs() = Store.holdExtra().leftMs

    @Test
    fun `ending viewing blocks the app like a pause`() {
        assertEquals(Verdict.Allow, Store.decide(VIDEO_APP))
        Store.endViewing()
        assertEquals("paused", (Store.decide(VIDEO_APP) as Verdict.Block).kind)
    }

    @Test
    fun `ending viewing wins over extra time and parent mode`() {
        Store.grantExtra(60)
        Store.startParent()
        Store.endViewing()
        assertFalse(Store.parentActive())
        assertEquals("paused", Store.timeLock()?.kind)
    }

    @Test
    fun `ending viewing cancels a pending sleep timer`() {
        Store.setSleep(1)
        Store.endViewing()
        passSeconds(120)
        assertFalse(Store.takeDueSleep())
    }

    @Test
    fun `a parent can allow viewing again`() {
        Store.endViewing()
        Store.setPaused(false)
        assertNull(Store.timeLock())
    }

    @Test
    fun `ended viewing survives a restart of the box`() {
        Store.endViewing()
        Store.init(app)
        assertNotNull(Store.timeLock())
    }

    @Test
    fun `the sleep timer is due once`() {
        Store.setSleep(1)
        assertFalse(Store.takeDueSleep())
        passSeconds(61)
        assertTrue(Store.takeDueSleep())
        assertFalse(Store.takeDueSleep())
    }

    @Test
    fun `extra time is given back as it stood`() {
        Store.grantExtra(10)
        val held = Store.holdExtra()
        passSeconds(120)
        Store.giveBackExtra(held)
        assertEquals(10 * 60_000L, extraLeftMs())
    }

    @Test
    fun `extra time that ran out during the message is given back`() {
        Store.grantExtra(1)
        val held = Store.holdExtra()
        passSeconds(150)
        Store.giveBackExtra(held)
        assertEquals(60_000L, extraLeftMs())
    }

    @Test
    fun `a parent's new decision on extra time is kept`() {
        Store.grantExtra(10)
        val held = Store.holdExtra()
        passSeconds(10)
        Store.grantExtra(0)
        Store.giveBackExtra(held)
        assertEquals(0L, extraLeftMs())
    }

    @Test
    fun `no extra time is created out of nothing`() {
        val held = Store.holdExtra()
        passSeconds(60)
        Store.giveBackExtra(held)
        assertEquals(0L, extraLeftMs())
    }
}
