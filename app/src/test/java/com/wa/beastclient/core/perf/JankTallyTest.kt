package com.wa.beastclient.core.perf

import org.junit.Assert.assertEquals
import org.junit.Test

class JankTallyTest {

    private val ms = 1_000_000L
    private val deadline60 = 16_666_666L

    @Test
    fun countsSlowAndFrozenFrames() {
        val tally = JankTally()
        repeat(90) { tally.record(8 * ms, deadline60) }
        repeat(9) { tally.record(25 * ms, deadline60) }
        tally.record(800 * ms, deadline60)

        val s = tally.drain()
        assertEquals(100, s.frames)
        assertEquals(10, s.janky)
        assertEquals(1, s.frozen)
        assertEquals(10.0, s.jankyPercent, 0.0001)
        assertEquals(8.0, s.p50Ms, 0.0001)
        // 90 of 100 frames took 8 ms, so the 90th-percentile frame is still an 8 ms one;
        // the slow ones only show from p91 up.
        assertEquals(8.0, s.p90Ms, 0.0001)
        assertEquals(25.0, s.p99Ms, 0.0001)
    }

    @Test
    fun drainStartsOver() {
        val tally = JankTally()
        repeat(10) { tally.record(30 * ms, deadline60) }
        tally.drain()

        val s = tally.drain()
        assertEquals(0, s.frames)
        assertEquals(0.0, s.jankyPercent, 0.0)
        assertEquals(0.0, s.p99Ms, 0.0)
    }

    @Test
    fun usesEachFramesOwnDeadline() {
        // 10 ms is fine at 60 Hz but late at 120 Hz.
        val tally = JankTally()
        tally.record(10 * ms, deadline60)
        tally.record(10 * ms, 8_333_333L)
        assertEquals(1, tally.drain().janky)
    }

    @Test
    fun keepsCountingPastCapacity() {
        val tally = JankTally(capacity = 4)
        repeat(10) { tally.record(20 * ms, deadline60) }
        val s = tally.drain()
        assertEquals(10, s.frames)
        assertEquals(10, s.janky)
        assertEquals(20.0, s.p50Ms, 0.0001)
    }

    @Test
    fun logLineIsReadable() {
        val line = JankSummary(frames = 600, janky = 12, frozen = 0, p50Ms = 7.04, p90Ms = 11.5, p99Ms = 31.26).toLogLine()
        assertEquals("600 frames, 2.0% slow, 0 frozen, p50 7.0 ms, p90 11.5 ms, p99 31.3 ms", line)
    }
}
