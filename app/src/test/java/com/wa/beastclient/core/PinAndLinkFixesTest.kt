package com.wa.beastclient.core

import com.wa.beastclient.core.service.ChatPinRules
import com.wa.beastclient.core.service.PinRecord
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.ui.applyLocalPins
import com.wa.beastclient.ui.localPinKeysFor
import com.wa.beastclient.ui.withLocalPins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinAndLinkFixesTest {

    private val lid = "123456789012345@lid"
    private val pn = "923001234567@s.whatsapp.net"

    @Test
    fun localPinFollowsTheChatWhenItsIdChanges() {
        val chat = ChatEntity(jid = pn, name = "A", lastMessagePreview = "x")
        val pins = mapOf(lid to 1_000L)
        val aliases = mapOf(lid to pn)
        assertTrue(applyLocalPins(listOf(chat), pins, aliases).single().isPinned)
        // Without the alias map the old behaviour (pin lost) would come back.
        assertFalse(applyLocalPins(listOf(chat), pins).single().isPinned)
        assertEquals(listOf(lid), localPinKeysFor(pn, pins, aliases))
    }

    @Test
    fun menuChatShowsItsWuppOnlyPin() {
        val chat = ChatEntity(jid = pn, name = "A")
        assertTrue(chat.withLocalPins(mapOf(pn to 5L)).isPinned)
        assertFalse(chat.withLocalPins(emptyMap()).isPinned)
        val synced = chat.copy(isPinned = true, pinOrder = 99L)
        assertEquals(synced, synced.withLocalPins(mapOf(pn to 5L)))
    }

    @Test
    fun phoneRefusingAWuppPinIsDetected() {
        val wuppPin = PinRecord(pinned = true, at = 10_000L, fromWupp = true)
        assertTrue(ChatPinRules.phoneRejectedWuppPin(wuppPin, remotePinned = false, remoteAt = 15_000L))
        // Too late: a real unpin from the phone.
        assertFalse(ChatPinRules.phoneRejectedWuppPin(wuppPin, remotePinned = false, remoteAt = 10_000L + 10 * 60_000L))
        // Pin came from the phone, not Wupp.
        assertFalse(ChatPinRules.phoneRejectedWuppPin(wuppPin.copy(fromWupp = false), false, 15_000L))
        assertFalse(ChatPinRules.phoneRejectedWuppPin(wuppPin, remotePinned = true, remoteAt = 15_000L))
        assertFalse(ChatPinRules.phoneRejectedWuppPin(null, false, 15_000L))
    }

    @Test
    fun pinRecordsReadOldAndNewFormats() {
        val old = PinRecord.decode("1|500|0|1|2")
        assertEquals(PinRecord(pinned = true, at = 500L, needsUpload = true, uploadTries = 2), old)
        val rec = PinRecord(pinned = true, at = 700L, fromWupp = true)
        assertEquals(rec, PinRecord.decode(rec.encode()))
        assertNull(PinRecord.decode("1|2|3"))
    }

    @Test
    fun olderHistoryChunkKeepsTheUnreadCount() {
        // Older snapshot (timestamp before what we have) says 0: keep our 4.
        assertEquals(4, WaDao.resolveHistorySyncUnreadCount(false, 0, 1_000L, 4, false, 2_000L))
        // Same or newer snapshot says 0: the chat was read.
        assertEquals(0, WaDao.resolveHistorySyncUnreadCount(false, 0, 2_000L, 4, false, 2_000L))
        assertEquals(3, WaDao.resolveHistorySyncUnreadCount(false, 3, 2_500L, 0, false, 2_000L))
        assertEquals(0, WaDao.resolveHistorySyncUnreadCount(true, 3, 2_500L, 0, false, 2_000L))
    }
}
