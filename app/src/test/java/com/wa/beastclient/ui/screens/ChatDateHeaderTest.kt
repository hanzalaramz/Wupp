package com.wa.beastclient.ui.screens

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/** The day shown between messages: today, yesterday, a weekday for the past week, then the date. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en")
class ChatDateHeaderTest {
    private val zone = TimeZone.getDefault()

    /** Saturday 2 January 2027, 00:30 UTC. */
    private val now = 1_798_849_800_000L
    private val day = 86_400_000L

    @Before
    fun utc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun restore() = TimeZone.setDefault(zone)

    @Test
    fun theWeekdayIsUsedForThePastWeek() {
        assertEquals("Today", formatChatDateHeader(now, now))
        assertEquals("Yesterday", formatChatDateHeader(now - 3_600_000L, now))
        assertEquals("Thursday", formatChatDateHeader(now - 2 * day, now))
        assertEquals("Sunday", formatChatDateHeader(now - 6 * day, now))
        // A week ago has today's weekday, so it needs the date.
        assertEquals("December 26, 2026", formatChatDateHeader(now - 7 * day, now))
        // A message from a phone with a wrong clock.
        assertEquals("January 4, 2027", formatChatDateHeader(now + 2 * day, now))
    }
}
