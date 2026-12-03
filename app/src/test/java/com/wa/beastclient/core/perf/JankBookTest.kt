package com.wa.beastclient.core.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JankBookTest {

    private val ms = 1_000_000L
    private val deadline60 = 16_666_666L

    @Test
    fun splitsFramesByScreenBusiestFirst() {
        val book = JankBook()
        repeat(40) { book.record("home", 8 * ms, deadline60) }
        repeat(60) { book.record("chat", 8 * ms, deadline60) }
        repeat(30) { book.record("chat-open", 25 * ms, deadline60) }
        repeat(5) { book.record("contact_info", 8 * ms, deadline60) }

        val lines = book.drainLines(minFrames = 30)
        assertEquals(3, lines.size)
        assertTrue(lines[0], lines[0].startsWith("chat: 60 frames"))
        assertTrue(lines[1], lines[1].startsWith("home: 40 frames"))
        // Every chat-open frame here missed its deadline.
        assertTrue(lines[2], lines[2].startsWith("chat-open: 30 frames, 100.0% slow"))
    }

    @Test
    fun drainStartsOver() {
        val book = JankBook()
        repeat(50) { book.record("home", 8 * ms, deadline60) }
        assertEquals(1, book.drainLines(30).size)
        assertEquals(0, book.drainLines(30).size)
    }

    @Test
    fun openingGetsItsOwnLabel() {
        assertEquals("chat", screenLabel("chat", opening = false))
        assertEquals("chat-open", screenLabel("chat", opening = true))
    }
}
