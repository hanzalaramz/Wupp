package com.wa.beastclient.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchivedPinsTest {
    private val chat = "1@s.whatsapp.net"

    @Test
    fun undoGivesThePinBackOnce() {
        val pins = ArchivedPins()
        pins.remember(chat, syncedOrder = 42L, localAt = null)
        assertEquals(ArchivedPins.Pin(syncedOrder = 42L, localAt = null), pins.take(chat))
        assertNull(pins.take(chat))
    }

    @Test
    fun wuppOnlyPinIsKeptApart() {
        val pins = ArchivedPins()
        pins.remember(chat, syncedOrder = null, localAt = 7L)
        assertEquals(ArchivedPins.Pin(syncedOrder = null, localAt = 7L), pins.take(chat))
    }

    @Test
    fun archivingAgainWithoutAPinForgetsTheOldOne() {
        val pins = ArchivedPins()
        pins.remember(chat, syncedOrder = 42L, localAt = null)
        pins.remember(chat, syncedOrder = null, localAt = null)
        assertNull(pins.take(chat))
    }
}
