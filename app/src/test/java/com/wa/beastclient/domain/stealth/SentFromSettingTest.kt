package com.wa.beastclient.domain.stealth

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Sent from" in message info: on unless turned off, and part of a settings backup (#812). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SentFromSettingTest {
    @After
    fun turnBackOn() {
        StealthMatrixManager.importPortableSettings(mapOf(KEY to true))
    }

    @Test
    fun onByDefault() {
        assertTrue(GlobalStealthConfig().showSentFrom)
    }

    @Test
    fun turningItOffIsSavedAndRestored() {
        assertEquals(true, StealthMatrixManager.exportPortableSettings()[KEY])
        assertEquals(1, StealthMatrixManager.importPortableSettings(mapOf(KEY to false)))
        assertFalse(StealthMatrixManager.config.value.showSentFrom)
        assertEquals(false, StealthMatrixManager.exportPortableSettings()[KEY])
    }

    private companion object {
        const val KEY = "show_sent_from"
    }
}
