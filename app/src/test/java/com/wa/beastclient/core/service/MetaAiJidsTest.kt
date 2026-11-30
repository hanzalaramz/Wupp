package com.wa.beastclient.core.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaAiJidsTest {
    @Test
    fun legacyMatchesAnyServerButLidNeverMatches() {
        assertTrue(MetaAiJids.isMetaAi("13135550002@s.whatsapp.net"))
        assertTrue(MetaAiJids.isMetaAi("13135550002@bot"))
        assertTrue(MetaAiJids.isMetaAi("13135550002@lid"))
        assertFalse(MetaAiJids.isMetaAi("923001234567@s.whatsapp.net"))
        assertFalse(MetaAiJids.isMetaAi("999@lid", "Meta AI", "999@bot"))
    }

    @Test
    fun otherIdsNeedBotServerAndNameOrActive() {
        assertFalse(MetaAiJids.isMetaAi("111@bot"))
        assertTrue(MetaAiJids.isMetaAi("111@bot", "Meta AI"))
        assertTrue(MetaAiJids.isMetaAi("111:2@bot", null, "111@bot"))
        assertFalse(MetaAiJids.isMetaAi("111@s.whatsapp.net", "Meta AI"))
    }

    @Test
    fun freshBotIsAnyNonLegacyBotJid() {
        assertFalse(MetaAiJids.isFreshBotJid("13135550002@bot"))
        assertTrue(MetaAiJids.isFreshBotJid("111@bot"))
        assertFalse(MetaAiJids.isFreshBotJid("111@lid"))
    }

    @Test
    fun pickActiveUsesPersistedThenNamedChatThenLegacy() {
        assertEquals("1@bot", MetaAiJids.pickActive("1@bot", listOf("2@bot" to "Meta AI")))
        assertEquals(
            "2@bot",
            MetaAiJids.pickActive(null, listOf("13135550002@bot" to "Meta AI", "2@bot" to "Meta AI"))
        )
        assertEquals("13135550002@bot", MetaAiJids.pickActive(null, listOf("2@bot" to "Some Bot")))
        assertEquals("13135550002@bot", MetaAiJids.pickActive("", emptyList()))
    }

    @Test
    fun onlyBotsNamedMetaAiCanBePromoted() {
        assertTrue(MetaAiJids.canPromote("111@bot", listOf(null, " meta ai ")))
        assertFalse(MetaAiJids.canPromote("111@bot", listOf("Other Bot", null, "")))
        assertFalse(MetaAiJids.canPromote("13135550002@bot", listOf("Meta AI")))
        assertFalse(MetaAiJids.canPromote("111@lid", listOf("Meta AI")))
    }

    @Test
    fun outboundMapsToActiveWhenKnown() {
        assertEquals("2@bot", MetaAiJids.resolveOutbound("13135550002@s.whatsapp.net", "2@bot"))
        assertEquals("2@bot", MetaAiJids.resolveOutbound("13135550002@bot", "2@bot"))
        assertEquals("13135550002@bot", MetaAiJids.resolveOutbound("13135550002@bot", null))
        assertEquals("555@s.whatsapp.net", MetaAiJids.resolveOutbound("555@s.whatsapp.net", "2@bot"))
    }
}
