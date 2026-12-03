package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeToReplyMathTest {

    @Test
    fun rowMovesSlowerThanTheFinger() {
        assertEquals(55f, swipeReplyNextOffset(0f, 100f, 300f), 0.001f)
    }

    @Test
    fun rowNeverGoesBackwardsOrPastTheLimit() {
        assertEquals(0f, swipeReplyNextOffset(10f, -100f, 300f), 0.001f)
        assertEquals(300f, swipeReplyNextOffset(290f, 100f, 300f), 0.001f)
    }
}
