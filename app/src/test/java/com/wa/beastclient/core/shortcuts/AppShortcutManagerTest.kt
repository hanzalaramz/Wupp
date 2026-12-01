package com.wa.beastclient.core.shortcuts

import com.wa.beastclient.data.db.ChatEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppShortcutManagerTest {

    private fun sampleChat(
        jid: String,
        name: String,
        ts: Long = 1000L,
        isPinned: Boolean = false,
        pinOrder: Long = 0L,
        isLocked: Boolean = false,
        isArchived: Boolean = false,
        isCommunityParent: Boolean = false,
        preview: String = "Hello"
    ) = ChatEntity(
        jid = jid,
        name = name,
        lastMessageTimestamp = ts,
        isPinned = isPinned,
        pinOrder = pinOrder,
        isLocked = isLocked,
        isArchived = isArchived,
        isCommunityParent = isCommunityParent,
        lastMessagePreview = preview
    )

    @Test
    fun selectDynamicShortcutChatsExcludesPrivateArchivedAndSystemThreads() {
        val chats = listOf(
            sampleChat("111@s.whatsapp.net", "Locked Chat", ts = 9000L, isLocked = true),
            sampleChat("222@s.whatsapp.net", "Archived Chat", ts = 8000L, isArchived = true),
            sampleChat("333@newsletter", "Channel", ts = 7000L),
            sampleChat("status@broadcast", "Status", ts = 6000L),
            sampleChat("444@g.us", "Community", ts = 5000L, isCommunityParent = true),
            sampleChat("555@s.whatsapp.net", "Alice", ts = 4000L),
            sampleChat("666@s.whatsapp.net", "Bob", ts = 3000L, isPinned = true, pinOrder = 10L),
            sampleChat("777@g.us", "Family", ts = 2000L)
        )

        val selected = AppShortcutManager.selectDynamicShortcutChats(chats, maxCount = 2)
        assertEquals(listOf("666@s.whatsapp.net", "555@s.whatsapp.net"), selected.map { it.jid })
    }

    @Test
    fun formatLabelsRespectAndroidRecommendedLengths() {
        assertEquals("Alice", AppShortcutManager.formatShortLabel("Alice"))
        assertEquals("Alexander", AppShortcutManager.formatShortLabel("Alexander Hamilton"))
        val longSingleWord = AppShortcutManager.formatShortLabel("Bartholomew")
        assertTrue(longSingleWord.length <= 10)
        assertTrue(longSingleWord.endsWith("…"))
        assertEquals("Chat", AppShortcutManager.formatShortLabel("   "))

        val longLabel = AppShortcutManager.formatLongLabel("A Very Long Group Conversation Title Here")
        assertTrue(longLabel.length <= 25)
        assertTrue(longLabel.endsWith("…"))
    }

    @Test
    fun buildChatShortcutIdIsDeterministicAndSafe() {
        val id1 = AppShortcutManager.buildChatShortcutId("acc-1", "1234567890@s.whatsapp.net")
        val id2 = AppShortcutManager.buildChatShortcutId("acc-1", "1234567890@s.whatsapp.net")
        val idOther = AppShortcutManager.buildChatShortcutId("acc-2", "1234567890@s.whatsapp.net")

        assertEquals(id1, id2)
        assertFalse(id1 == idOther)
        assertTrue(id1.startsWith("chat_acc-1_"))
    }

    @Test
    fun shouldPublishConversationNotificationRespectsPrivacyAndThreadTypes() {
        assertTrue(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = true,
                isPrivateConversation = false,
                isAppLockEnabled = false,
                chatJid = "15551234567@s.whatsapp.net"
            )
        )
        assertTrue(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = true,
                isPrivateConversation = false,
                isAppLockEnabled = false,
                chatJid = "120363012345678901@g.us"
            )
        )
        assertFalse(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = false,
                isPrivateConversation = false,
                isAppLockEnabled = false,
                chatJid = "15551234567@s.whatsapp.net"
            )
        )
        assertFalse(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = true,
                isPrivateConversation = true,
                isAppLockEnabled = false,
                chatJid = "15551234567@s.whatsapp.net"
            )
        )
        assertFalse(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = true,
                isPrivateConversation = false,
                isAppLockEnabled = true,
                chatJid = "15551234567@s.whatsapp.net"
            )
        )
        assertFalse(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = true,
                isPrivateConversation = false,
                isAppLockEnabled = false,
                chatJid = "120363000000000000@newsletter"
            )
        )
        assertFalse(
            AppShortcutManager.shouldPublishConversationNotification(
                showPreview = true,
                isPrivateConversation = false,
                isAppLockEnabled = false,
                chatJid = "status@broadcast"
            )
        )
    }
}
