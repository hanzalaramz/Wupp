package com.wa.beastclient.domain.stealth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextDirectionTest {
    @Test
    fun fromCode_isForgivingAndDefaultsToAuto() {
        assertEquals(ChatTextDirection.RTL, ChatTextDirection.fromCode("RTL"))
        assertEquals(ChatTextDirection.LTR, ChatTextDirection.fromCode(" ltr "))
        assertEquals(ChatTextDirection.AUTO, ChatTextDirection.fromCode("nonsense"))
        assertEquals(ChatTextDirection.AUTO, ChatTextDirection.fromCode(null))
    }

    @Test
    fun roundTrip_keepsOnlyForcedChats() {
        val map = mapOf(
            "a@s.whatsapp.net" to ChatTextDirection.RTL,
            "b@g.us" to ChatTextDirection.LTR,
            "c@s.whatsapp.net" to ChatTextDirection.AUTO
        )
        val parsed = parsePerChatTextDirection(encodePerChatTextDirection(map))
        assertEquals(
            mapOf("a@s.whatsapp.net" to ChatTextDirection.RTL, "b@g.us" to ChatTextDirection.LTR),
            parsed
        )
    }

    @Test
    fun emptyAndBrokenInputGiveEmptyMap() {
        assertTrue(parsePerChatTextDirection(null).isEmpty())
        assertTrue(parsePerChatTextDirection("").isEmpty())
        assertTrue(parsePerChatTextDirection("{garbage").isEmpty())
        assertEquals("", encodePerChatTextDirection(emptyMap()))
    }

    @Test
    fun unknownModeIsDropped() {
        assertTrue(parsePerChatTextDirection("{\"x@g.us\":\"sideways\"}").isEmpty())
    }
}
