package com.wa.beastclient.ui.components

import com.wa.beastclient.data.db.GroupReceiptEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusViewersTest {
    private fun r(jid: String, status: String, ts: Long, name: String = "") =
        GroupReceiptEntity(messageId = "m1", participantJid = jid, participantName = name, status = status, timestamp = ts)

    @Test
    fun sortsNewestFirstAndSkipsDelivered() {
        val out = buildStatusViewers(
            listOf(
                r("1@s.whatsapp.net", "READ", 100),
                r("2@s.whatsapp.net", "PLAYED", 300),
                r("3@s.whatsapp.net", "DELIVERED", 400)
            )
        )
        assertEquals(listOf("2@s.whatsapp.net", "1@s.whatsapp.net"), out.map { it.jid })
    }

    @Test
    fun mergesLidAndPhoneAndRemovesOwn() {
        val out = buildStatusViewers(
            receipts = listOf(
                r("99@lid", "READ", 200, "Sam"),
                r("5551@s.whatsapp.net", "READ", 150),
                r("7:3@s.whatsapp.net", "READ", 50)
            ),
            lidToPn = mapOf("99@lid" to "5551@s.whatsapp.net"),
            ownJids = setOf("7@s.whatsapp.net")
        )
        assertEquals(1, out.size)
        assertEquals("5551@s.whatsapp.net", out[0].jid)
        assertEquals("Sam", out[0].storedName)
        assertEquals(200L, out[0].viewedAt)
    }
}
