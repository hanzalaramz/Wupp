package com.wa.beastclient.data.media

import android.media.AudioFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

class VoiceTranscriptionManagerTest {

    @Test
    fun cleanWhisperTranscript_stripsBlankAndNoiseMarkers() {
        assertEquals("", VoiceTranscriptionManager.cleanWhisperTranscript("  [BLANK_AUDIO]  "))
        assertEquals("", VoiceTranscriptionManager.cleanWhisperTranscript("(silence) [Music]"))
        assertEquals(
            "Hey, I'll be there in five minutes.",
            VoiceTranscriptionManager.cleanWhisperTranscript("  Hey,   I'll be there [NOISE] in five minutes.  ")
        )
    }

    @Test
    fun orderedLanguages_putsDeviceLanguageFirst() {
        val esOrdered = VoiceTranscriptionManager.orderedLanguages(Locale("es", "ES"))
        assertEquals("es", esOrdered.first().code)
        assertEquals(VoiceTranscriptionManager.SUPPORTED_LANGUAGES.size, esOrdered.size)

        val arOrdered = VoiceTranscriptionManager.orderedLanguages(Locale("ar", "AE"))
        assertEquals("ar", arOrdered.first().code)

        // Unsupported locale falls back to English first.
        val unknownOrdered = VoiceTranscriptionManager.orderedLanguages(Locale("zu", "ZA"))
        assertEquals("en", unknownOrdered.first().code)
    }

    @Test
    fun toMonoPcm16_averagesStereoChannels() {
        val stereo = shortArrayOf(1000, 3000, -2000, 2000)
        val buf = ByteBuffer.allocate(stereo.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in stereo) buf.putShort(s)

        val mono = VoiceTranscriptionManager.toMonoPcm16(
            bytes = buf.array(),
            channels = 2,
            encoding = AudioFormat.ENCODING_PCM_16BIT
        )
        assertEquals(2, mono.size)
        assertEquals(2000.toShort(), mono[0])
        assertEquals(0.toShort(), mono[1])
    }

    @Test
    fun resampleLinear_downsamples48kTo16k() {
        val input = ShortArray(480) { (it * 10).toShort() }
        val output = VoiceTranscriptionManager.resampleLinear(input, 48_000, 16_000)
        assertEquals(160, output.size)
        assertTrue(output.first() == 0.toShort())
        assertTrue(output.last() > 4000)
    }
}
