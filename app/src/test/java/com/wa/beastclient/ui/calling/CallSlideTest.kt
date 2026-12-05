package com.wa.beastclient.ui.calling

import org.junit.Assert.assertEquals
import org.junit.Test

class CallSlideTest {
    @Test
    fun shortSlideDoesNothing() {
        assertEquals(CallSlideResult.NONE, resolveCallSlide(0f))
        assertEquals(CallSlideResult.NONE, resolveCallSlide(0.59f))
        assertEquals(CallSlideResult.NONE, resolveCallSlide(-0.59f))
    }

    @Test
    fun slideRightPastThresholdAnswers() {
        assertEquals(CallSlideResult.ANSWER, resolveCallSlide(CALL_SLIDE_TRIGGER))
        assertEquals(CallSlideResult.ANSWER, resolveCallSlide(1f))
    }

    @Test
    fun slideLeftPastThresholdDeclines() {
        assertEquals(CallSlideResult.DECLINE, resolveCallSlide(-CALL_SLIDE_TRIGGER))
        assertEquals(CallSlideResult.DECLINE, resolveCallSlide(-1f))
    }
}
