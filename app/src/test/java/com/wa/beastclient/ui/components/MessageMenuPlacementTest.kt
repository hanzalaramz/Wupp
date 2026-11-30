package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageMenuPlacementTest {
    private val overlayH = 2000
    private val pillH = 150
    private val menuH = 900
    private val gap = 24
    private val top = 16
    private val bottom = 30

    private fun place(bTop: Int, bBottom: Int, menu: Int = menuH) =
        placeMessageMenu(overlayH, bTop, bBottom, pillH, menu, gap, top, bottom)

    private fun assertClean(p: MessageMenuPlacement, menu: Int = menuH) {
        val effMenu = menu.coerceAtMost(maxMenuHeightPx(overlayH, pillH, gap, top, bottom))
        assertTrue("pill inside top", p.pillY >= top)
        assertTrue("menu inside bottom", p.menuY + effMenu <= overlayH - bottom)
        assertTrue("no overlap", p.menuY >= p.pillY + pillH)
    }

    @Test
    fun middleBubbleGetsPillAboveAndMenuBelow() {
        val p = place(bTop = 600, bBottom = 700)
        assertEquals(600 - gap - pillH, p.pillY)
        assertEquals(700 + gap, p.menuY)
        assertClean(p)
    }

    @Test
    fun bubbleNearBottomStacksBothAbove() {
        val p = place(bTop = 1700, bBottom = 1800)
        assertTrue(p.menuY + menuH <= 1700)
        assertClean(p)
    }

    @Test
    fun bubbleNearTopStacksBothBelow() {
        val p = place(bTop = 20, bBottom = 120)
        assertEquals(120 + gap, p.pillY)
        assertClean(p)
    }

    @Test
    fun tallBubbleKeepsPairTogether() {
        val p = place(bTop = -400, bBottom = 2600)
        assertClean(p)
    }

    @Test
    fun hugeMenuIsCappedAndStillClean() {
        val p = place(bTop = 800, bBottom = 900, menu = 5000)
        assertClean(p, menu = 5000)
    }

    @Test
    fun sweepNeverOverlaps() {
        for (t in -500..2400 step 37) {
            for (h in listOf(60, 300, 1200)) {
                assertClean(place(t, t + h))
            }
        }
    }

    @Test
    fun hiddenMenuStillPlacesPill() {
        val p = place(bTop = 600, bBottom = 700, menu = 0)
        assertEquals(600 - gap - pillH, p.pillY)
    }

    @Test
    fun cramped_screenKeepsMenuInsideAndApart() {
        // Menu bigger than the free space, bubble pushed to the very bottom.
        val p = placeMessageMenu(
            overlayH = 700, bubbleTop = 650, bubbleBottom = 760,
            pillH = 150, menuH = 900, gap = gap, topSafe = top, bottomSafe = bottom
        )
        val menu = maxMenuHeightPx(700, 150, gap, top, bottom)
        assertTrue(p.pillY >= top)
        assertTrue(p.menuY >= p.pillY + 150)
        assertTrue(p.menuY + menu <= 700 - bottom)
    }
}
