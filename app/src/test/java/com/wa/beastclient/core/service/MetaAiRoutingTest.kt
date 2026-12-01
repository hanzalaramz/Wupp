package com.wa.beastclient.core.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaAiRoutingTest {

    @Test
    fun canonicalMetaAiJidNormalizesPnAndLidToBotDomain() {
        assertEquals("13135550002@bot", WaRealtimeService.canonicalMetaAiJid("13135550002@s.whatsapp.net"))
        assertEquals("13135550002@bot", WaRealtimeService.canonicalMetaAiJid("13135550002@lid"))
        assertEquals("13135550002@bot", WaRealtimeService.canonicalMetaAiJid("13135550002:0@s.whatsapp.net"))
        assertEquals("13135550002@bot", WaRealtimeService.canonicalMetaAiJid("13135550002@bot"))
        assertEquals("923001234567@s.whatsapp.net", WaRealtimeService.canonicalMetaAiJid("923001234567@s.whatsapp.net"))
    }

    @Test
    fun legacyMetaAiJidsAreRecognized() {
        assertTrue(MetaAiJids.isLegacy("13135550002@s.whatsapp.net"))
        assertTrue(MetaAiJids.isLegacy("13135550002@bot"))
        assertTrue(MetaAiJids.isMetaAi("13135550002@lid"))
    }

    @Test
    fun freshBotJidOutranksLegacyPersistedId() {
        val picked = MetaAiJids.pickActive(
            persisted = MetaAiJids.LEGACY_BOT_JID,
            localChats = listOf("867051314767696@bot" to "Meta AI")
        )
        assertEquals("867051314767696@bot", picked)
    }

    @Test
    fun resolveOutboundRoutesLegacyToActiveBotJid() {
        val target = MetaAiJids.resolveOutbound(
            rawJid = "13135550002@bot",
            activeJid = "867051314767696@bot"
        )
        assertEquals("867051314767696@bot", target)
    }
}
