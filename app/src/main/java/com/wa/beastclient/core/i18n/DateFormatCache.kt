package com.wa.beastclient.core.i18n

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Reuses date formatters instead of building a new [SimpleDateFormat] for every timestamp.
 *
 * Every chat bubble and chat row formats its time each time it's drawn. Building a
 * SimpleDateFormat loads locale data and allocates a calendar, so doing it per row while
 * scrolling adds up. Formatters are cached per thread (SimpleDateFormat isn't thread-safe) and
 * per pattern, locale and time zone, so a language or time zone change still takes effect.
 */
object DateFormatCache {

    private val perThread = ThreadLocal<HashMap<String, SimpleDateFormat>>()

    fun get(pattern: String, locale: Locale = Locale.getDefault()): SimpleDateFormat {
        val zone = TimeZone.getDefault()
        val key = pattern + '\u0000' + locale.toLanguageTag() + '\u0000' + zone.id
        val map = perThread.get() ?: HashMap<String, SimpleDateFormat>().also { perThread.set(it) }
        return map.getOrPut(key) {
            SimpleDateFormat(pattern, locale).apply { timeZone = zone }
        }
    }

    fun format(pattern: String, epochMs: Long, locale: Locale = Locale.getDefault()): String =
        get(pattern, locale).format(Date(epochMs))
}
