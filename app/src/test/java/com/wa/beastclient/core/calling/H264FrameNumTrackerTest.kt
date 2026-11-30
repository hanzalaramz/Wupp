package com.wa.beastclient.core.calling

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class H264FrameNumTrackerTest {

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private val sc = b(0, 0, 0, 1)

    // Baseline SPS: profile 0x42, level 0x1E, sps_id=0 ('1'), log2_max_frame_num_minus4=0 ('1'),
    // poc_type=2 ('011'), max_num_ref_frames=1 ('010') => 0xDA, then gaps_in_frame_num=0 (0x02...).
    // MaxFrameNum = 16.
    private val sps = sc + b(0x67, 0x42, 0x80, 0x1E, 0xDA, 0x02, 0x80, 0xF6)

    // Slice headers: first_mb=0 ('1'), slice_type=0 ('1'), pps_id=0 ('1'), frame_num (4 bits).
    private fun slice(nalHeader: Int, frameNum: Int): ByteArray {
        val bitsStr = "111" + frameNum.toString(2).padStart(4, '0') + "0"
        return sc + b(nalHeader, Integer.parseInt(bitsStr, 2), 0x88)
    }
    private fun idr() = sc + b(0x65, 0xE0, 0x88)
    private fun pRef(n: Int) = slice(0x41, n)
    private fun pNonRef(n: Int) = slice(0x01, n)

    @Test
    fun splitsNalsAndTrimsTrailingZeros() {
        val au = sc + b(0x67, 1, 2, 0) + b(0, 0, 1) + b(0x68, 3)
        val nals = splitAnnexBNals(au)
        assertEquals(2, nals.size)
        assertEquals(0x67, au[nals[0].first].toInt())
        assertEquals(0x68, au[nals[1].first].toInt())
        assertEquals(nals[0].first + 3, nals[0].last + 1) // 67 01 02, zero trimmed
    }

    @Test
    fun unescapeRemovesEmulationPrevention() {
        val out = h264Unescape(b(0, 0, 3, 1, 0, 0, 3, 0), 0, 8)
        assertArrayEquals(b(0, 0, 1, 0, 0, 0), out)
    }

    @Test
    fun expGolombDecoding() {
        // '1' -> 0, '010' -> 1, '011' -> 2, '00100' -> 3 ; bits: 1 010 011 00100 + pad
        val r = H264BitReader(b(0b1010_0110, 0b0100_0000))
        assertEquals(0, r.ue())
        assertEquals(1, r.ue())
        assertEquals(2, r.ue())
        assertEquals(3, r.ue())
    }

    @Test
    fun continuousStreamHasNoLoss() {
        val t = H264FrameNumTracker()
        assertFalse(t.inspect(sps + idr()))
        for (n in 1..40) assertFalse("frame $n", t.inspect(pRef(n % 16)))
    }

    @Test
    fun missingReferenceFrameIsDetected() {
        val t = H264FrameNumTracker()
        t.inspect(sps + idr())
        assertFalse(t.inspect(pRef(1)))
        assertTrue(t.inspect(pRef(3))) // frame_num 2 lost
        assertFalse(t.inspect(pRef(4))) // resynced after reporting once
    }

    @Test
    fun nonReferenceFramesDoNotAdvanceCounter() {
        val t = H264FrameNumTrackerForTest()
        t.inspect(sps + idr())
        assertFalse(t.inspect(pNonRef(1)))
        assertFalse(t.inspect(pNonRef(1)))
        assertFalse(t.inspect(pRef(1)))
        assertFalse(t.inspect(pRef(2)))
    }

    @Test
    fun lostNonReferenceFrameAfterRefIsStillConsistent() {
        val t = H264FrameNumTracker()
        t.inspect(sps + idr())
        t.inspect(pRef(1))
        // frame_num 2 never arrives, next picture says 3 => hole
        assertTrue(t.inspect(pNonRef(3)))
    }

    @Test
    fun idrResetsCounterAndWrapAroundWorks() {
        val t = H264FrameNumTracker()
        t.inspect(sps + idr())
        for (n in 1..15) t.inspect(pRef(n))
        assertFalse(t.inspect(pRef(0))) // wraps 15 -> 0
        assertFalse(t.inspect(idr()))
        assertFalse(t.inspect(pRef(1)))
    }

    @Test
    fun noDetectionWithoutSps() {
        val t = H264FrameNumTracker()
        assertFalse(t.inspect(idr()))
        assertFalse(t.inspect(pRef(5)))
    }

    @Test
    fun gapsAllowedDisablesDetection() {
        // Same SPS but gaps_in_frame_num_allowed=1: bits after 0xDA are '1...' => 0x82
        val spsGaps = sc + b(0x67, 0x42, 0x80, 0x1E, 0xDA, 0x82, 0x80, 0xF6)
        val t = H264FrameNumTracker()
        t.inspect(spsGaps + idr())
        assertFalse(t.inspect(pRef(5)))
    }

    @Test
    fun parameterSetOnlyAccessUnitIsNotAnIdr() {
        assertFalse(annexBContainsNalType(sps, 5))
        assertTrue(annexBContainsNalType(sps + idr(), 5))
    }

    private fun H264FrameNumTrackerForTest() = H264FrameNumTracker()
}
