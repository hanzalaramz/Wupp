package com.wa.beastclient.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturePhysicsTest {

    @Test
    fun rubberBandFollowsFingerOneToOneBeforeThreshold() {
        assertEquals(20f, applyRubberBandDrag(0f, 20f, thresholdPx = 100f, maxPx = 150f), 0.001f)
        assertEquals(100f, applyRubberBandDrag(40f, 60f, thresholdPx = 100f, maxPx = 150f), 0.001f)
    }

    @Test
    fun rubberBandAddsResistanceOnlyPastThreshold() {
        // Starts at 80, drags +40: first 20 is 1:1 (reaches 100), remaining 20 is at 0.35 -> 107.
        assertEquals(
            107f,
            applyRubberBandDrag(80f, 40f, thresholdPx = 100f, maxPx = 150f, pastThresholdResistance = 0.35f),
            0.001f
        )
        // Already past threshold: pure 0.35 resistance.
        assertEquals(
            114f,
            applyRubberBandDrag(100f, 40f, thresholdPx = 100f, maxPx = 150f, pastThresholdResistance = 0.35f),
            0.001f
        )
    }

    @Test
    fun pullingBackTowardZeroAlwaysFollowsOneToOneAndClamps() {
        assertEquals(70f, applyRubberBandDrag(110f, -40f, thresholdPx = 100f, maxPx = 150f), 0.001f)
        assertEquals(0f, applyRubberBandDrag(10f, -50f, thresholdPx = 100f, maxPx = 150f), 0.001f)
        assertEquals(150f, applyRubberBandDrag(145f, 100f, thresholdPx = 100f, maxPx = 150f), 0.001f)
    }

    @Test
    fun velocityProjectionMovesLandingTargetInFlickDirection() {
        val projectedRight = projectGesturePosition(positionPx = 100f, velocityPxPerSec = 1000f)
        assertTrue(projectedRight > 200f)

        val projectedLeft = projectGesturePosition(positionPx = 100f, velocityPxPerSec = -1000f)
        assertTrue(projectedLeft < 0f)

        assertEquals(100f, projectGesturePosition(positionPx = 100f, velocityPxPerSec = 0f), 0.001f)
    }
}
