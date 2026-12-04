package com.wa.beastclient.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatReadingPositionTest {

    private val screen = 1000

    @Test
    fun readingInsideALongAnswerKeepsItsTopStillWhenItGrows() {
        // Top edge already above the screen: new text must not move what you're reading.
        assertEquals(120, readingPositionCorrection(previousSize = 3000, newSize = 3120, offset = 400, visibleHeight = screen))
    }

    @Test
    fun shrinkIsCorrectedTooSoSmallReflowsDoNotAddUp() {
        // #473: only growth used to be corrected, so shrink-then-grow crept the chat upward.
        val down = readingPositionCorrection(previousSize = 3000, newSize = 2950, offset = 400, visibleHeight = screen)
        val up = readingPositionCorrection(previousSize = 2950, newSize = 3000, offset = 400 + down, visibleHeight = screen)
        assertEquals(-50, down)
        assertEquals(0, down + up)
    }

    @Test
    fun neverScrollsPastTheNewestMessage() {
        assertEquals(-30, readingPositionCorrection(previousSize = 3000, newSize = 2900, offset = 30, visibleHeight = screen))
    }

    @Test
    fun aShortAnswerAtTheBottomIsFollowed() {
        assertEquals(0, readingPositionCorrection(previousSize = 300, newSize = 500, offset = 0, visibleHeight = screen))
    }

    @Test
    fun followStopsOnceTheAnswerTopReachesTheTopOfTheScreen() {
        // Grows from 900 to 1300 px while at the bottom: scroll 300 so its top sits at the top edge.
        assertEquals(300, readingPositionCorrection(previousSize = 900, newSize = 1300, offset = 0, visibleHeight = screen))
    }

    @Test
    fun atTheBottomOfALongAnswerNewTextRunsOnBelow() {
        // Like WhatsApp: the top you scrolled past stays where it is; the down arrow shows new text.
        assertEquals(80, readingPositionCorrection(previousSize = 2500, newSize = 2580, offset = 0, visibleHeight = screen))
    }

    @Test
    fun noChangeNoScroll() {
        assertEquals(0, readingPositionCorrection(previousSize = 800, newSize = 800, offset = 10, visibleHeight = screen))
        assertEquals(0, readingPositionCorrection(previousSize = 800, newSize = 900, offset = 10, visibleHeight = 0))
    }
}
