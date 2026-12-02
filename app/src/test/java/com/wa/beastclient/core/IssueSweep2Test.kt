package com.wa.beastclient.core

import com.wa.beastclient.core.service.effectiveGhostPresence
import com.wa.beastclient.core.service.isStickerMedia
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.ui.HomeFilterChip
import com.wa.beastclient.ui.components.findPhoneLinks
import com.wa.beastclient.ui.filterHomeThreads
import com.wa.beastclient.ui.screens.chatListTitle
import com.wa.beastclient.ui.searchContactsWithoutChat
import com.wa.beastclient.ui.searchNameRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IssueSweep2Test {

    // #394 search order

    @Test
    fun nameMatchesBeatMessageOnlyMatches() {
        val chats = listOf(
            ChatEntity(jid = "1@s.whatsapp.net", name = "Work group", lastMessagePreview = "ask ggt", lastMessageTimestamp = 300),
            ChatEntity(jid = "2@s.whatsapp.net", name = "Ggt Ali", lastMessagePreview = "hey", lastMessageTimestamp = 100),
            ChatEntity(jid = "3@s.whatsapp.net", name = "Big ggt fan", lastMessagePreview = "hi", lastMessageTimestamp = 200)
        )
        val result = filterHomeThreads(chats, HomeFilterChip.ALL, "ggt", hideLocked = false)
        assertEquals(listOf("2@s.whatsapp.net", "3@s.whatsapp.net", "1@s.whatsapp.net"), result.map { it.jid })
        assertEquals(0, searchNameRank("Ggt Ali", "", "ggt"))
        assertEquals(4, searchNameRank("Work", "1@s.whatsapp.net", "ggt"))
    }

    @Test
    fun contactsWithoutChatsAreSuggested() {
        val contacts = listOf(
            ContactEntity(jid = "10@s.whatsapp.net", name = "Gigi"),
            ContactEntity(jid = "11@s.whatsapp.net", name = "Ali Gibbs"),
            ContactEntity(jid = "12@s.whatsapp.net", name = "Already chatting Gi")
        )
        val result = searchContactsWithoutChat(contacts, setOf("12@s.whatsapp.net"), "gi")
        assertEquals(listOf("Gigi", "Ali Gibbs"), result.map { it.name })
        assertTrue(searchContactsWithoutChat(contacts, emptySet(), "g").isEmpty())
    }

    // #395 communities when their tab is hidden

    @Test
    fun communitiesJoinListsOnlyWhenTheirTabIsHidden() {
        val chats = listOf(
            ChatEntity(jid = "c@g.us", name = "My community", isGroup = true, isCommunityParent = true, lastMessagePreview = "x", lastMessageTimestamp = 2),
            ChatEntity(jid = "g@g.us", name = "A group", isGroup = true, lastMessagePreview = "y", lastMessageTimestamp = 1)
        )
        assertEquals(1, filterHomeThreads(chats, HomeFilterChip.ALL, "", false, groupFilter = true).size)
        assertEquals(2, filterHomeThreads(chats, HomeFilterChip.ALL, "", false, groupFilter = true, includeCommunityParents = true).size)
    }

    @Test
    fun unsavedNumbersAreFormatted() {
        assertEquals("+92 300 1234567", chatListTitle(ChatEntity(jid = "923001234567@s.whatsapp.net", name = "923001234567")))
        assertEquals("Ali", chatListTitle(ChatEntity(jid = "923001234567@s.whatsapp.net", name = "Ali")))
        assertEquals("120363", chatListTitle(ChatEntity(jid = "120363@g.us", name = "120363", isGroup = true)))
    }

    // #356 phone numbers in messages

    @Test
    fun phoneNumbersInTextAreFound() {
        val text = "call +92 304 5476244 or +1 (555) 123-4567, not 2024 or +12"
        assertEquals(listOf("923045476244", "15551234567"), findPhoneLinks(text).map { it.second })
        assertTrue(findPhoneLinks("order #12345678 shipped").isEmpty())
    }

    // #245 / #368 stickers never go to the gallery

    @Test
    fun stickersAreRecognised() {
        assertTrue(isStickerMedia("STICKER", ""))
        assertTrue(isStickerMedia("IMAGE", "sticker"))
        assertFalse(isStickerMedia("IMAGE", "IMAGE"))
    }

    // #119 online only while Wupp is open

    @Test
    fun hiddenWhenGhostOrInBackground() {
        assertFalse(effectiveGhostPresence(userGhostMode = false, appVisible = true))
        assertTrue(effectiveGhostPresence(userGhostMode = false, appVisible = false))
        assertTrue(effectiveGhostPresence(userGhostMode = true, appVisible = true))
    }
}
