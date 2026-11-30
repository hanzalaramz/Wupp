package com.wa.beastclient.core.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaAiJidsTest {
    @Test
    fun recognisesKnownAddresses() {
        assertTrue(MetaAiJids.isMetaAi("13135550002@s.whatsapp.net"))
        assertTrue(MetaAiJids.isMetaAi("13135550002@bot"))
        assertTrue(MetaAiJids.isMetaAi("867051314767696:0@bot"))
        assertFalse(MetaAiJids.isMetaAi("923001234567@s.whatsapp.net"))
    }

    @Test
    fun unknownBotNeedsMetaAiName() {
        assertFalse(MetaAiJids.isMetaAi("111@bot"))
        assertTrue(MetaAiJids.isMetaAi("111@bot", "Meta AI"))
        assertFalse(MetaAiJids.isMetaAi("111@s.whatsapp.net", "Meta AI"))
    }

    @Test
    fun freshBotExcludesLegacy() {
        assertFalse(MetaAiJids.isFreshBotJid("13135550002@bot"))
        assertTrue(MetaAiJids.isFreshBotJid("867051314767696@bot"))
    }

    @Test
    fun pickActivePrefersPersistedThenFreshThenLegacy() {
        assertEquals("1@bot", MetaAiJids.pickActive("1@bot", listOf("867051314767696@bot")))
        assertEquals(
            "867051314767696@bot",
            MetaAiJids.pickActive(null, listOf("13135550002@bot", "867051314767696@bot"))
        )
        assertEquals("13135550002@bot", MetaAiJids.pickActive(null, listOf("13135550002@bot")))
        assertEquals("13135550002@bot", MetaAiJids.pickActive("", emptyList()))
    }
}
