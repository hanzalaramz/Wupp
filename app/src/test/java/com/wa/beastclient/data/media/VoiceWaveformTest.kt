package com.wa.beastclient.data.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceWaveformTest {

    @Test
    fun keepsTheSendersWaveform() {
        val fromPhone = List(64) { (it * 7) % 101 }.joinToString(",")
        assertTrue(VoiceWaveform.isTrusted(fromPhone))
        assertEquals(64, VoiceWaveform.parse(fromPhone)!!.size)
    }

    @Test
    fun rejectsOldMadeUpWaveformsAndJunk() {
        // Older builds stored 40 values guessed from file bytes.
        val legacy = List(40) { 55 + it % 4 }.joinToString(",")
        assertFalse(VoiceWaveform.isTrusted(legacy))
        assertFalse(VoiceWaveform.isTrusted(""))
        assertFalse(VoiceWaveform.isTrusted("1,2,3"))
        assertNull(VoiceWaveform.parse("a,b,c"))
    }

    @Test
    fun parseClampsTo0To100() {
        val values = VoiceWaveform.parse("-5,0,50,100,250,10,20,30")!!
        assertArrayEquals(intArrayOf(0, 0, 50, 100, 100, 10, 20, 30), values)
    }

    @Test
    fun amplitudesBecome64ValuesWithTheLoudestAt100() {
        // 640 windows: silence, then speech twice as loud in the second half.
        val amps = FloatArray(640) { i ->
            when {
                i < 160 -> 0f
                i < 400 -> 0.1f
                else -> 0.2f
            }
        }
        val wave = VoiceWaveform.fromAmplitudes(amps)
        assertEquals(64, wave.size)
        assertEquals(0, wave[0])
        assertEquals(50, wave[20])
        assertEquals(100, wave[63])
    }

    @Test
    fun silentAudioIsFlat() {
        assertTrue(VoiceWaveform.fromAmplitudes(FloatArray(300)).all { it == 0 })
        assertTrue(VoiceWaveform.fromAmplitudes(FloatArray(0)).all { it == 0 })
    }

    @Test
    fun shortAudioStillFills64Values() {
        val wave = VoiceWaveform.fromAmplitudes(floatArrayOf(0.1f, 0.4f, 0.2f))
        assertEquals(64, wave.size)
        assertEquals(100, wave.max())
        assertTrue(wave.all { it in 0..100 })
    }

    @Test
    fun barsKeepPeaksAndScaleToTheLoudest() {
        val values = IntArray(64) { if (it == 10) 40 else 10 }
        val bars = VoiceWaveform.toBars(values, 42)
        assertEquals(42, bars.size)
        assertEquals(1f, bars.max(), 0.0001f)
        assertEquals(0.25f, bars.min(), 0.0001f)
        // A quiet sender still reaches full height.
        assertEquals(1f, VoiceWaveform.toBars(IntArray(64) { 20 }, 42).max(), 0.0001f)
        assertTrue(VoiceWaveform.toBars(IntArray(64), 42).all { it == 0f })
    }
}
