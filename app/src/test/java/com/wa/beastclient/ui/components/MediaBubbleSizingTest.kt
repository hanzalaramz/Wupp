package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaBubbleSizingTest {

    private fun ratio(s: MediaBubbleSize) = s.widthDp / s.heightDp

    @Test
    fun tallPhoneSnapshotKeepsItsWholeShape() {
        // The cat photo from the comparison: 9:16, was cropped to 248x325 before.
        val s = MediaBubbleSizing.fit(1080, 1920)
        assertEquals(MediaBubbleSizing.MAX_HEIGHT_DP, s.heightDp, 0.01f)
        assertEquals(1080f / 1920f, ratio(s), 0.001f)
    }

    @Test
    fun wideScreenshotKeepsItsWholeShape() {
        // The 2.2:1 website screenshot, was cropped at the sides before.
        val s = MediaBubbleSizing.fit(2200, 1000)
        assertEquals(MediaBubbleSizing.MAX_WIDTH_DP, s.widthDp, 0.01f)
        assertEquals(2.2f, ratio(s), 0.001f)
    }

    @Test
    fun squareAndLandscapeFillTheWidth() {
        val square = MediaBubbleSizing.fit(1000, 1000)
        assertEquals(MediaBubbleSizing.MAX_WIDTH_DP, square.widthDp, 0.01f)
        assertEquals(MediaBubbleSizing.MAX_WIDTH_DP, square.heightDp, 0.01f)
        val photo43 = MediaBubbleSizing.fit(4000, 3000)
        assertEquals(4f / 3f, ratio(photo43), 0.001f)
    }

    @Test
    fun onlyExtremeShapesAreCropped() {
        // A long scrolling screenshot: kept readable, not a 50dp sliver.
        val tall = MediaBubbleSizing.fit(1080, 9000)
        assertEquals(MediaBubbleSizing.MIN_WIDTH_DP, tall.widthDp, 0.01f)
        assertEquals(MediaBubbleSizing.MAX_HEIGHT_DP, tall.heightDp, 0.01f)
        // A panorama.
        val wide = MediaBubbleSizing.fit(9000, 1000)
        assertEquals(MediaBubbleSizing.MAX_WIDTH_DP, wide.widthDp, 0.01f)
        assertEquals(MediaBubbleSizing.MIN_HEIGHT_DP, wide.heightDp, 0.01f)
    }

    @Test
    fun smallScreensGetANarrowerMaximum() {
        assertEquals(MediaBubbleSizing.MAX_WIDTH_DP, MediaBubbleSizing.maxWidthFor(411f), 0.01f)
        assertEquals(360f * 0.72f, MediaBubbleSizing.maxWidthFor(360f), 0.01f)
        val s = MediaBubbleSizing.fit(2000, 1000, MediaBubbleSizing.maxWidthFor(360f))
        assertEquals(360f * 0.72f, s.widthDp, 0.01f)
        assertEquals(2f, ratio(s), 0.001f)
    }

    @Test
    fun unknownSizeUsesAPlaceholder() {
        val s = MediaBubbleSizing.fit(0, 0)
        assertEquals(MediaBubbleSizing.UNKNOWN_WIDTH_DP, s.widthDp, 0.01f)
        assertEquals(MediaBubbleSizing.UNKNOWN_HEIGHT_DP, s.heightDp, 0.01f)
    }
}
