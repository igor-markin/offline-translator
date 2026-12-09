package com.markin.tirgum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueTest {
    private var clock = 0L
    private fun queue() = Queue<String> { clock }

    @Test fun shortestFirst() {
        val q = queue()
        assertTrue(q.add("long", 500, "long"))
        assertTrue(q.add("short", 60, "short"))
        assertTrue(q.add("middle", 200, "middle"))
        assertEquals(listOf("short", "middle", "long"), List(3) { q.take()!!.first })
        assertNull(q.take())
    }

    @Test fun equalLengthsInArrivalOrder() {
        val q = queue()
        q.add("a", 100, "a"); q.add("b", 100, "b")
        assertEquals("a", q.take()!!.first)
    }

    @Test fun askedAgainGoesFirstAndTheLatestOfThem() {
        val q = queue()
        q.add("a", 100, "a1"); q.add("b", 400, "b1"); q.add("c", 300, "c1")
        clock = 1; assertFalse(q.add("c", 300, "c2"))
        clock = 2; assertFalse(q.add("b", 400, "b2"))
        assertEquals("b", q.take()!!.first)
        assertEquals("c", q.take()!!.first)
        assertEquals("a", q.take()!!.first)
    }

    @Test fun joinsTheOneInTheEngine() {
        val q = queue()
        q.add("a", 100, "a1")
        assertEquals("a" to "a1", q.take())
        assertFalse(q.add("a", 100, "a2"))
        assertEquals(0, q.size)
        assertEquals(listOf("a1", "a2"), q.done("a"))
        // done: the same text again is new
        assertTrue(q.add("a", 100, "a3"))
    }
}
