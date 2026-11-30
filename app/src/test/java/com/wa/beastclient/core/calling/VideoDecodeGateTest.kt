package com.wa.beastclient.core.calling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDecodeGateTest {

    @Test
    fun normalSpacingIsNotAGap() {
        val d = VideoDecodeGapDetector()
        assertFalse(d.observe(1_000L, true))
        assertFalse(d.observe(4_000L, false))
        assertFalse(d.observe(7_000L, false))
    }

    @Test
    fun longGapOrBackwardsJumpOnDeltaFrameIsAGap() {
        val d = VideoDecodeGapDetector()
        d.observe(1_000L, true)
        assertTrue(d.observe(1_000L + 300_000L, false))
        assertTrue(d.observe(10_000L, false))
    }

    @Test
    fun keyframeAfterGapIsNeverAGap() {
        val d = VideoDecodeGapDetector()
        d.observe(1_000L, true)
        assertFalse(d.observe(500_000L, true))
    }

    @Test
    fun timestampWrapAroundIsHandled() {
        val d = VideoDecodeGapDetector()
        d.observe(0xFFFF_FF00L, true)
        assertFalse(d.observe(0x0000_0100L, false))
    }

    @Test
    fun gateDropsDeltasUntilIdrThenFeeds() {
        val g = VideoDecodeGate()
        assertEquals(VideoDecodeGate.Decision(false, true), g.onFrame(1_000L, false))
        assertEquals(VideoDecodeGate.Decision(true, false), g.onFrame(4_000L, true))
        assertEquals(VideoDecodeGate.Decision(true, false), g.onFrame(7_000L, false))
    }

    @Test
    fun gapClosesGateUntilNextIdr() {
        val g = VideoDecodeGate()
        g.onFrame(1_000L, true)
        assertEquals(VideoDecodeGate.Decision(false, true), g.onFrame(1_000L + 400_000L, false))
        assertTrue(g.awaitingKeyframe)
        assertEquals(VideoDecodeGate.Decision(false, true), g.onFrame(1_000L + 403_000L, false))
        assertEquals(VideoDecodeGate.Decision(true, false), g.onFrame(1_000L + 406_000L, true))
        assertFalse(g.awaitingKeyframe)
    }

    @Test
    fun decoderProblemClosesGate() {
        val g = VideoDecodeGate()
        g.onFrame(1_000L, true)
        g.onDecoderProblem()
        assertEquals(VideoDecodeGate.Decision(false, true), g.onFrame(4_000L, false))
        g.onBootstrappedWithKeyframe()
        assertEquals(VideoDecodeGate.Decision(true, false), g.onFrame(7_000L, false))
    }

    @Test
    fun previewBufferIsAlwaysLandscapeOfCaptureSize() {
        assertEquals(640 to 480, previewBufferSizeForCapture(640, 480))
        assertEquals(1280 to 720, previewBufferSizeForCapture(720, 1280))
    }
}
