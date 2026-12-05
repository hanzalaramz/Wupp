package com.wa.beastclient.data.media

import android.app.Application
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** #481: the preview pictures saved by the bridge. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MediaThumbsTest {

    @Test
    fun fileNamesFollowTheBridgeRule() {
        assertEquals("3EB0ABC123", MediaThumbs.safeName("3EB0ABC123"))
        assertEquals("a_b_c", MediaThumbs.safeName("a/b:c"))
        assertEquals("item", MediaThumbs.safeName(""))
        assertEquals("item", MediaThumbs.safeName(".."))
        assertEquals("_", MediaThumbs.safeName("é"))
        assertEquals(96, MediaThumbs.safeName("x".repeat(200)).length)
    }

    @Test
    fun blurKeepsAFlatColourAndSpreadsASinglePixel() {
        val w = 5
        val h = 5
        val flat = IntArray(w * h) { 0xFF336699.toInt() }
        assertArrayEquals(flat, MediaThumbs.boxBlur(flat, w, h, 2))

        val dot = IntArray(w * h) { 0xFF000000.toInt() }
        dot[2 * w + 2] = 0xFFFFFFFF.toInt()
        val out = MediaThumbs.boxBlur(dot, w, h, 1)
        val centreRed = (out[2 * w + 2] shr 16) and 0xFF
        val nextRed = (out[2 * w + 1] shr 16) and 0xFF
        val farRed = (out[0] shr 16) and 0xFF
        assertTrue(centreRed in 1 until 255)
        assertTrue(nextRed in 1..centreRed)
        assertEquals(0, farRed)
        assertTrue(out.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun zeroRadiusOrBadSizeReturnsACopy() {
        val px = intArrayOf(1, 2, 3, 4)
        assertArrayEquals(px, MediaThumbs.boxBlur(px, 2, 2, 0))
        assertArrayEquals(px, MediaThumbs.boxBlur(px, 3, 3, 1))
    }

    @Test
    fun sizesFitWithoutUpscaling() {
        assertEquals(40 to 30, MediaThumbs.fitWithin(400, 300, 40))
        assertEquals(30 to 40, MediaThumbs.fitWithin(300, 400, 40))
        assertEquals(20 to 10, MediaThumbs.fitWithin(20, 10, 40))
        assertEquals(40 to 1, MediaThumbs.fitWithin(4000, 10, 40))
        assertEquals(1, MediaThumbs.sampleSizeFor(60, 60, 40))
        assertEquals(4, MediaThumbs.sampleSizeFor(200, 100, 40))
        assertEquals(1, MediaThumbs.sampleSizeFor(10, 10, 40))
    }

    @Test
    fun deleteRemovesAnExpiredStatusPreview() {
        val context = RuntimeEnvironment.getApplication()
        val f = MediaThumbs.file(context, "status-1")
        f.parentFile?.mkdirs()
        f.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(f.isFile)
        MediaThumbs.delete(context, "status-1")
        assertFalse(f.exists())
        // Nothing to delete is fine too.
        MediaThumbs.delete(context, "status-1")
        MediaThumbs.delete(context, "")
    }
}
