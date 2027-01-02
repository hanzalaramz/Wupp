package com.wa.beastclient.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

class VoiceLevelsTest {
    /** Talking in 20 ms steps: words up to [loud], pauses at [room]. */
    private fun talk(loud: Float, room: Float, steps: Int) = FloatArray(steps) { i ->
        if (i % 100 > 70) room else loud * (0.3f + 0.7f * Random(i / 4).nextFloat())
    }

    /** Sent waves looked right before the live one was matched to them, so they may not change. */
    @Test
    fun theSentWaveIsMadeTheWayItAlwaysWas() {
        for (loud in listOf(24f, 45f, 90f, 160f)) for (steps in listOf(60, 250, 3_000, 20_000)) {
            val levels = talk(loud, room = 0.4f, steps = steps)
            val before = compute64BarWaveformFromPcmLevels(levels.map { min(100, max(6, it.roundToInt())) })
            assertEquals("$loud/$steps", before.toList(), VoiceShape.waveform(levels).toList())
        }
    }

    /** What you saw while talking is what's sent: here one live bar for each of the 64. */
    @Test
    fun theLiveWaveEndsUpAsTheSentOne() {
        for (loud in listOf(5f, 30f, 80f)) {
            val recording = VoiceLoudness()
            talk(loud, room = 0.2f, steps = 320).forEach { recording.add(it, 20) }
            assertEquals(64L, recording.levels.count)
            val sent = VoiceWaveform.toBars(recording.waveform(), 64)
            sent.forEachIndexed { i, height -> assertEquals(height, recording.levels.heightAt(i.toLong())!!, 0.011f) }
        }
    }

    /** A soft mic used to give one solid block: every level was under the lowest one. */
    @Test
    fun quietTalkingIsAWaveToo() {
        val wave = VoiceShape.waveform(talk(loud = 3f, room = 0.1f, steps = 640))
        assertEquals(100, wave.max())
        assertTrue("${wave.min()}", wave.min() <= 31)
        assertTrue(wave.distinct().size > 8)
    }

    @Test
    fun aQuietRoomIsARowOfDots() {
        val recording = VoiceLoudness()
        repeat(200) { recording.add(0.3f + 0.2f * (it % 3), 20) }
        assertEquals(0f, recording.levels.heightAt(39)!!)
        assertEquals(0, recording.waveform().max())
        assertTrue(VoiceLoudness().waveform().all { it == 0 })
    }

    @Test
    fun barsKeepTheirNumberAsOldOnesDropOff() {
        var levels = VoiceLevels.NONE
        repeat(VoiceLevels.KEEP + 10) { levels = levels.plus(if (it == 265) 50f else 100f) }
        assertEquals(VoiceLevels.KEEP + 10L, levels.count)
        assertEquals(0.5f, levels.heightAt(265)!!, 0.001f)
        assertNull(levels.heightAt(9))
        assertNull(levels.heightAt(266))
    }

    @Test
    fun loudnessOfSixteenBitSound() {
        assertEquals(0.5, rmsPcm16(byteArrayOf(0, 0x40, 0, 0xC0.toByte())), 0.0001)
        assertEquals(0.0, rmsPcm16(ByteArray(0)), 0.0)
    }
}
