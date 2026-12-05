package com.wa.beastclient.core.calling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Group video calls: reading who sent a picture, naming their tile, and laying the tiles out. */
class GroupVideoTilesTest {

    private fun packet(sender: String, payload: ByteArray): ByteArray {
        val senderBytes = sender.toByteArray(Charsets.UTF_8)
        val header = byteArrayOf(
            1, // keyframe
            0, // orientation
            (senderBytes.size and 0xFF).toByte(),
            ((senderBytes.size shr 8) and 0xFF).toByte(),
            0x10, 0x20, 0x30, 0x40 // timestamp
        )
        return header + senderBytes + payload
    }

    @Test
    fun groupPacketNamesItsSenderAndWherePictureStarts() {
        val payload = byteArrayOf(0, 0, 0, 1, 0x65)
        val bytes = packet("12345@lid", payload)
        val (sender, start) = videoPacketSender(bytes)!!
        assertEquals("12345@lid", sender)
        assertEquals(17, start)
        assertEquals(payload.toList(), bytes.copyOfRange(start, bytes.size).toList())
    }

    @Test
    fun oneToOnePacketHasNoSender() {
        val payload = byteArrayOf(0, 0, 0, 1, 0x41)
        val (sender, start) = videoPacketSender(packet("", payload))!!
        assertEquals("", sender)
        assertEquals(8, start)
    }

    @Test
    fun packetWithoutPictureIsSkipped() {
        assertNull(videoPacketSender(ByteArray(8)))
        // A sender but no picture after it.
        assertNull(videoPacketSender(packet("1@lid", ByteArray(0))))
        // A sender length longer than the packet.
        assertNull(videoPacketSender(byteArrayOf(0, 0, 50, 0, 0, 0, 0, 0, 1, 2, 3)))
    }

    @Test
    fun tileNameIsTheKnownNameElseTheNumber() {
        assertEquals("Sara", groupTileDisplayName("1@lid", resolvedName = " Sara ", resolvedPhone = "15550100"))
        assertEquals("+15550100", groupTileDisplayName("1@lid", resolvedName = "", resolvedPhone = "15550100"))
        assertEquals("+923001234567", groupTileDisplayName("923001234567@s.whatsapp.net", "", ""))
        // A LID alone gives no number: the tile says "Participant".
        assertEquals("", groupTileDisplayName("98765@lid", "", ""))
    }

    @Test
    fun tilesFillRowsOfTwoWithAnOddLastOneFullWidth() {
        assertEquals(emptyList<Int>(), groupVideoTileRows(0))
        assertEquals(listOf(1), groupVideoTileRows(1))
        assertEquals(listOf(1, 1), groupVideoTileRows(2))
        assertEquals(listOf(2, 1), groupVideoTileRows(3))
        assertEquals(listOf(2, 2), groupVideoTileRows(4))
        assertEquals(listOf(2, 2, 1), groupVideoTileRows(5))
        assertEquals(listOf(2, 2, 2, 2), groupVideoTileRows(GroupVideoDecoders.MAX_TILES))
    }
}
