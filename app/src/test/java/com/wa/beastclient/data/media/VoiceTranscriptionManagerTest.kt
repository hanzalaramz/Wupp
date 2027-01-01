package com.wa.beastclient.data.media

import android.media.AudioFormat
import com.wa.beastclient.data.media.VoiceTranscriptionManager.LanguageChoice
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class VoiceTranscriptionManagerTest {
    private fun language(code: String) = TranscriptCatalog.language(code)!!

    @Test
    fun catalog_hasAModelForEveryLanguage() {
        val languages = TranscriptCatalog.LANGUAGES
        assertEquals(languages.size, languages.map { it.code }.distinct().size)
        languages.forEach { TranscriptCatalog.model(it) }
        assertEquals(TranscriptCatalog.MODELS.map { it.name }.toSet(), languages.map { it.modelFile }.toSet())
    }

    @Test
    fun deviceLanguage_understandsAndroidsCodes() {
        fun device(tag: String) = TranscriptCatalog.deviceLanguage(Locale.forLanguageTag(tag)).code
        assertEquals("ur", device("ur-PK"))
        assertEquals("id", device("id-ID"))
        assertEquals("he", device("he-IL"))
        assertEquals("no", device("nb-NO"))
        assertEquals("zh-Hans", device("zh-CN"))
        assertEquals("zh-Hant", device("zh-TW"))
        assertEquals("sr-Latn", device("sr-Latn-RS"))
        assertEquals("en", device("zu-ZA"))
    }

    @Test
    fun orderedLanguages_putsDeviceLanguageThenAutoFirst() {
        val ordered = VoiceTranscriptionManager.orderedLanguages(Locale.forLanguageTag("ar-AE"))
        assertEquals("ar", ordered[0]?.code)
        assertEquals(null, ordered[1])
        assertEquals(TranscriptCatalog.LANGUAGES.size + 1, ordered.size)
    }

    @Test
    fun filesFor_autoStartsWithOneModel() {
        fun names(code: String, have: Set<String>) =
            TranscriptCatalog.filesFor(code, language("ur"), have).map { it.name }.toSet()
        val shared = setOf("silero_vad.onnx", "tinypar.tpar")
        assertEquals(shared + "fr-de.tzf", names("fr", emptySet()))
        assertEquals(shared + "tinylid.bin" + "hi-mr-ur.tzf", names("auto", emptySet()))
        assertEquals(shared + "tinylid.bin" + "fr-de.tzf", names("auto", setOf("fr-de.tzf")))
    }

    @Test
    fun chooseLanguage_prefersWhatWasHeard_thenThePhone_thenWhatsDownloaded() {
        val urdu = language("ur")
        fun choose(vararg heard: Pair<String, Float>, have: Set<String>) =
            VoiceTranscriptionManager.chooseLanguage(heard.toList(), urdu, have)

        val both = setOf("hi-mr-ur.tzf", "en-ru-uk.tzf")
        assertEquals(LanguageChoice.Use(language("en")), choose("en" to 0.95f, "ur" to 0.03f, have = both))
        assertEquals(LanguageChoice.Use(urdu), choose("hi" to 0.55f, "ur" to 0.43f, have = both))
        assertEquals(LanguageChoice.Use(language("hi")), choose("hi" to 0.97f, "ur" to 0.02f, have = both))
        assertEquals(LanguageChoice.Download(language("fr")), choose("fr" to 0.9f, "en" to 0.05f, have = both))
        assertEquals(LanguageChoice.Use(language("fr")), choose("fr" to 0.3f, have = setOf("fr-de.tzf")))
        assertEquals(LanguageChoice.NoSpeech, choose(have = both))
        assertEquals(LanguageChoice.NoSpeech, choose("other" to 1f, have = both))
        // Mostly something else: no download of a language nobody spoke.
        assertEquals(LanguageChoice.NoSpeech, choose("other" to 0.9f, "fr" to 0.05f, have = both))
        assertEquals(LanguageChoice.Use(language("en")), choose("fr" to 0.35f, "en" to 0.2f, have = both))
    }

    @Test
    fun removableFiles_keepsWhatOtherModelsNeed() {
        val shared = setOf("silero_vad.onnx", "tinypar.tpar")
        val two = shared + "fr-de.tzf" + "ar.tzf"
        assertEquals(setOf("ar.tzf"), VoiceTranscriptionManager.removableFiles("ar", two))
        assertEquals(two, VoiceTranscriptionManager.removableFiles("auto", two))
        assertEquals(shared + "ar.tzf", VoiceTranscriptionManager.removableFiles("ar", shared + "ar.tzf"))
    }

    @Test
    fun checkedDownload_countsAndChecksumsEverything() {
        var last = 0L
        val download = VoiceTranscriptionManager.CheckedDownload(ByteArrayInputStream("abc".toByteArray())) { last = it }
        assertEquals('a'.code, download.read())
        download.readToEnd()
        assertEquals(3L, download.count)
        assertEquals(3L, last)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", download.sha256())
    }

    @Test
    fun toMono_averagesChannels() {
        val shorts = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder())
        for (s in shortArrayOf(1000, 3000, -2000, 2000)) shorts.putShort(s)
        shorts.flip()
        assertArrayEquals(
            floatArrayOf(2000f, 0f),
            SpeechReader.toMono(shorts, 2, AudioFormat.ENCODING_PCM_16BIT),
            0f
        )
        val floats = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putFloat(0.5f).putFloat(-0.25f)
        floats.flip()
        assertArrayEquals(
            floatArrayOf(16_384f, -8_192f),
            SpeechReader.toMono(floats, 1, AudioFormat.ENCODING_PCM_FLOAT),
            0f
        )
    }

    private fun tone(hz: Int, rate: Int) =
        FloatArray(rate) { (10_000 * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun resample(input: FloatArray, rate: Int, piece: Int): ShortArray {
        val resampler = SpeechResampler(rate)
        val parts = input.toList().chunked(piece).map { resampler.process(it.toFloatArray()) } + resampler.finish()
        return parts.flatMap { it.toList() }.toShortArray()
    }

    @Test
    fun resampler_keepsVoiceAndDropsWhatsTooHigh() {
        for (rate in listOf(8_000, 16_000, 44_100, 48_000)) {
            val voice = resample(tone(440, rate), rate, piece = 960)
            assertEquals("$rate", 16_000, voice.size)
            // The same tone, except at the very ends.
            val expected = tone(440, 16_000)
            for (i in 200 until 15_800) {
                assertTrue("$rate at $i", abs(voice[i] - expected[i]) < 100)
            }
        }
        // 10 kHz doesn't exist at 16 kHz; kept, it would turn into a 6 kHz whistle.
        val high = resample(tone(10_000, 48_000), 48_000, piece = 960)
        assertTrue((200 until 15_800).all { abs(high[it].toInt()) < 100 })
    }

    @Test
    fun resampler_givesTheSameInAnyPieces() {
        val input = tone(700, 44_100)
        assertArrayEquals(resample(input, 44_100, piece = 44_100), resample(input, 44_100, piece = 377))
    }
}
