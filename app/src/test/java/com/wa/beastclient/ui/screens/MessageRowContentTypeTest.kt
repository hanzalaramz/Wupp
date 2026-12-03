package com.wa.beastclient.ui.screens

import com.wa.beastclient.data.db.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MessageRowContentTypeTest {

    private fun msg(type: String, fromMe: Boolean = false) = MessageEntity(
        id = "m-$type-$fromMe",
        chatJid = "123@s.whatsapp.net",
        senderJid = "123@s.whatsapp.net",
        timestamp = 1L,
        msgType = type,
        isFromMe = fromMe
    )

    @Test
    fun photosVideosAndGifsShareOneType() {
        val image = messageRowContentType(msg("IMAGE"))
        assertEquals(image, messageRowContentType(msg("VIDEO")))
        assertEquals(image, messageRowContentType(msg("GIF")))
    }

    @Test
    fun voiceNotesAndAudioShareOneType() {
        assertEquals(messageRowContentType(msg("PTT", true)), messageRowContentType(msg("AUDIO", true)))
    }

    @Test
    fun directionSplitsBubbles() {
        assertNotEquals(messageRowContentType(msg("TEXT", true)), messageRowContentType(msg("TEXT", false)))
    }

    @Test
    fun centeredRowsIgnoreDirection() {
        assertEquals("call", messageRowContentType(msg("CALL", true)))
        assertEquals("call", messageRowContentType(msg("CALL", false)))
        assertEquals("system", messageRowContentType(msg("SYSTEM")))
    }

    @Test
    fun unknownTypesFallBackToText() {
        assertEquals("in_text", messageRowContentType(msg("UNDECRYPTABLE")))
        assertEquals("out_text", messageRowContentType(msg("SOMETHING_NEW", true)))
    }

    @Test
    fun notLoadedRowsGetTheirOwnType() {
        assertEquals("msg_placeholder", messageRowContentType(null))
    }
}
