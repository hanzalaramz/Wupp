package com.wa.beastclient.core.i18n

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class DateFormatCacheTest {

    private lateinit var savedZone: TimeZone
    private lateinit var savedLocale: Locale

    @Before
    fun save() {
        savedZone = TimeZone.getDefault()
        savedLocale = Locale.getDefault()
    }

    @After
    fun restore() {
        TimeZone.setDefault(savedZone)
        Locale.setDefault(savedLocale)
    }

    @Test
    fun formatsLikeAFreshFormatter() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"))
        val ts = 1_764_700_000_000L
        for (pattern in listOf("h:mm a", "HH:mm:ss", "EEE", "MMMM d, yyyy", "EEEE, d MMM")) {
            for (locale in listOf(Locale.US, Locale.FRANCE, Locale.forLanguageTag("ar"), Locale.forLanguageTag("tr"))) {
                val expected = SimpleDateFormat(pattern, locale).format(Date(ts))
                assertEquals("$pattern / $locale", expected, DateFormatCache.format(pattern, ts, locale))
            }
        }
    }

    @Test
    fun reusesTheSameFormatter() {
        assertSame(DateFormatCache.get("h:mm a", Locale.US), DateFormatCache.get("h:mm a", Locale.US))
    }

    @Test
    fun followsTimeZoneChanges() {
        val ts = 1_764_700_000_000L
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val utc = DateFormatCache.get("HH:mm", Locale.US)
        val utcText = DateFormatCache.format("HH:mm", ts, Locale.US)

        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"))
        assertNotSame(utc, DateFormatCache.get("HH:mm", Locale.US))
        val pkText = DateFormatCache.format("HH:mm", ts, Locale.US)

        // Karachi is UTC+5 all year.
        val utcHour = utcText.substringBefore(":").toInt()
        val pkHour = pkText.substringBefore(":").toInt()
        assertEquals((utcHour + 5) % 24, pkHour)
    }

    @Test
    fun followsLanguageChanges() {
        val ts = 1_764_700_000_000L
        assertEquals(
            SimpleDateFormat("MMMM", Locale.FRANCE).format(Date(ts)),
            DateFormatCache.format("MMMM", ts, Locale.FRANCE)
        )
        assertEquals(
            SimpleDateFormat("MMMM", Locale.US).format(Date(ts)),
            DateFormatCache.format("MMMM", ts, Locale.US)
        )
    }
}
