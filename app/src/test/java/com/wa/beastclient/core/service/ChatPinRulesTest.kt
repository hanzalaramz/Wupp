package com.wa.beastclient.core.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPinRulesTest {

    @Test
    fun recordRoundTripsThroughEncoding() {
        val rec = PinRecord(pinned = true, at = 1_700_000_000_123L, needsApply = true, needsUpload = false, uploadTries = 2)
        assertEquals(rec, PinRecord.decode(rec.encode()))
    }

    @Test
    fun brokenRecordDecodesToNull() {
        assertNull(PinRecord.decode(null))
        assertNull(PinRecord.decode("1|abc|0|0|0"))
        assertNull(PinRecord.decode("1|2|3"))
    }

    @Test
    fun phoneChangeWinsWhenNothingIsWaitingToBeSent() {
        assertTrue(ChatPinRules.acceptRemote(null, 10L))
        assertTrue(ChatPinRules.acceptRemote(PinRecord(pinned = true, at = 500L), 10L))
    }

    @Test
    fun newerUnsentWuppChangeBeatsOlderPhoneChange() {
        val local = PinRecord(pinned = true, at = 500L, needsUpload = true)
        assertFalse(ChatPinRules.acceptRemote(local, 400L))
        assertTrue(ChatPinRules.acceptRemote(local, 600L))
    }

    @Test
    fun historyCannotUndoANewerUnpin() {
        val unpinned = PinRecord(pinned = false, at = 2_000L)
        assertEquals(unpinned, ChatPinRules.overrideHistory(unpinned, historyPinnedAt = 1_000L))
        assertEquals(unpinned, ChatPinRules.overrideHistory(unpinned, historyPinnedAt = 0L))
    }

    @Test
    fun newerHistoryPinIsKept() {
        val old = PinRecord(pinned = false, at = 1_000L)
        assertNull(ChatPinRules.overrideHistory(old, historyPinnedAt = 5_000L))
        assertNull(ChatPinRules.overrideHistory(null, historyPinnedAt = 5_000L))
    }

    @Test
    fun pinOrderIsZeroWhenUnpinned() {
        assertEquals(0L, ChatPinRules.pinOrderFor(PinRecord(pinned = false, at = 99L)))
        assertEquals(99L, ChatPinRules.pinOrderFor(PinRecord(pinned = true, at = 99L)))
        assertEquals(1L, ChatPinRules.pinOrderFor(PinRecord(pinned = true, at = 0L)))
    }

    @Test
    fun waitingPhonePinExpiresAfterThirtyDays() {
        val rec = PinRecord(pinned = true, at = 0L, needsApply = true)
        assertFalse(ChatPinRules.applyExpired(rec, ChatPinRules.APPLY_WAIT_MS))
        assertTrue(ChatPinRules.applyExpired(rec, ChatPinRules.APPLY_WAIT_MS + 1))
    }

    @Test
    fun pruningDropsOldestFinishedRecordsAndKeepsPendingWork() {
        val records = (0 until ChatPinRules.MAX_RECORDS + 3).associate { i ->
            "c$i" to PinRecord(pinned = true, at = i.toLong(), needsUpload = i == 0)
        }
        val dropped = ChatPinRules.keysToPrune(records)
        assertEquals(listOf("c1", "c2", "c3"), dropped)
        assertTrue(ChatPinRules.keysToPrune(mapOf("a" to PinRecord(true, 1L))).isEmpty())
    }
}
