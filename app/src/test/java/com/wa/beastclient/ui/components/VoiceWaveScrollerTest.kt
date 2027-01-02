package com.wa.beastclient.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceWaveScrollerTest {
    /** Bars arrive unevenly, like from a real mic; the wave still moves a little on every frame. */
    @Test
    fun theWaveGlidesBetweenBarsWithoutStoppingOrJumping() {
        val scroller = VoiceWaveScroller()
        val late = longArrayOf(0, 12, -8, 20, 4, -10)
        var shown = scroller.onFrame(0L, 0L)
        val steps = mutableListOf<Double>()
        for (frame in 1..1_200) {
            val ms = frame * 1_000L / 120
            val count = (0L..ms / 100 + 1).last { it == 0L || it * 100 + late[(it % late.size).toInt()] <= ms }
            val next = scroller.onFrame(ms * 1_000_000L, count)
            assertTrue("never ahead of the mic", next <= count)
            if (frame > 240) steps += next - shown
            shown = next
        }
        val even = 1_000.0 / 120 / 100
        assertTrue("slowest ${steps.min()}", steps.min() > even * 0.2)
        assertTrue("fastest ${steps.max()}", steps.max() < even * 2)
    }
}
