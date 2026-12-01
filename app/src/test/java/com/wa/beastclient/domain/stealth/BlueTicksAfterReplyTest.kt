package com.wa.beastclient.domain.stealth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueTicksAfterReplyTest {

    @Test
    fun sendsBlueTicksOnReplyWhenEnabledAndChatOpenedWithoutReceipts() {
        assertTrue(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = false,
                chatJid = "923001234567@s.whatsapp.net",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
        assertTrue(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = false,
                chatJid = "120363012345678901@g.us",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
    }

    @Test
    fun skipsBlueTicksOnReplyWhenDisabledOfflineOrAlreadySendingReceipts() {
        assertFalse(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = false,
                offlineMode = false,
                chatJid = "923001234567@s.whatsapp.net",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
        assertFalse(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = true,
                chatJid = "923001234567@s.whatsapp.net",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
        assertFalse(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = false,
                chatJid = "923001234567@s.whatsapp.net",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = true
            )
        )
    }

    @Test
    fun skipsChannelsStatusAndSelfChat() {
        assertFalse(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = false,
                chatJid = "120363000000000000@newsletter",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
        assertFalse(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = false,
                chatJid = "status@broadcast",
                ownJid = "923009999999@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
        assertFalse(
            StealthMatrixManager.shouldSendBlueTicksOnReply(
                blueTicksAfterReply = true,
                offlineMode = false,
                chatJid = "923009999999@s.whatsapp.net",
                ownJid = "923009999999:12@s.whatsapp.net",
                effectiveSendReadReceipts = false
            )
        )
    }
}
