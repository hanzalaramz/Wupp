package com.wa.beastclient.core

import androidx.navigation3.runtime.NavKey
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.domain.contacts.DeviceContactFallbackResolver
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.ui.components.localizeCallBody
import com.wa.beastclient.ui.components.localizeCallText
import com.wa.beastclient.ui.components.parseCallLog
import com.wa.beastclient.ui.inheritCommunityAvatars
import com.wa.beastclient.ui.navigation.WuppBackStackOps
import com.wa.beastclient.ui.navigation.WuppRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IssueSweep4Test {

    // #407 call text goes through string resources (English in JVM tests)

    @Test
    fun savedCallPhrasesAreTranslatedWhenShown() {
        assertEquals("Video call", localizeCallText("Video call"))
        assertEquals("Answered elsewhere", localizeCallText("answered elsewhere"))
        assertEquals("22 sec", localizeCallText("22 sec"))
        assertEquals("3 min 5 sec", localizeCallText("3 min 5 sec"))
        assertEquals("1 hr 2 min", localizeCallText("1 hr 2 min"))
        assertEquals("Something else", localizeCallText("Something else"))
        assertEquals("Missed voice call · Tap to call back", localizeCallBody("Missed voice call|Tap to call back"))
    }

    @Test
    fun missedAndVideoCallsAreDetected() {
        val missed = MessageEntity(id = "1", chatJid = "a@s.whatsapp.net", senderJid = "a@s.whatsapp.net", timestamp = 1L, body = "Missed video call|Tap to call back", msgType = "CALL")
        val info = parseCallLog(missed)
        assertTrue(info.isMissed)
        assertTrue(info.isVideo)
        val answered = missed.copy(body = "Voice call|22 sec", durationSec = 22)
        assertFalse(parseCallLog(answered).isMissed)
        assertFalse(parseCallLog(answered).isVideo)
    }

    // #395 phone numbers keep their full country code

    @Test
    fun threeDigitCountryCodesStayWhole() {
        assertEquals(3, DeviceContactFallbackResolver.countryCodeLength("966501234567"))
        assertEquals(2, DeviceContactFallbackResolver.countryCodeLength("923001234567"))
        assertEquals(1, DeviceContactFallbackResolver.countryCodeLength("15551234567"))
        assertEquals("+966 50 123 4567", DeviceContactFallbackResolver.formatIntlPhoneFallback("966501234567"))
        assertEquals("+92 300 1234567", DeviceContactFallbackResolver.formatIntlPhoneFallback("923001234567"))
        assertEquals("+1 (555) 123-4567", DeviceContactFallbackResolver.formatIntlPhoneFallback("15551234567"))
    }

    // #395 community announcement groups show the community picture

    @Test
    fun announcementGroupUsesCommunityPicture() {
        val parent = ChatEntity(jid = "p@g.us", name = "C", isGroup = true, isCommunityParent = true, avatarPath = "/a.jpg")
        val announce = ChatEntity(jid = "s@g.us", name = "S", isGroup = true, parentGroupJid = "p@g.us", isDefaultSubgroup = true)
        val other = ChatEntity(jid = "o@g.us", name = "O", isGroup = true, parentGroupJid = "p@g.us")
        val out = inheritCommunityAvatars(listOf(parent, announce, other)).associateBy { it.jid }
        assertEquals("/a.jpg", out["s@g.us"]?.avatarPath)
        assertNull(out["o@g.us"]?.avatarPath)
    }

    // #388 / #403 per-chat privacy and history

    @Test
    fun perChatHidingAndHistoryExclusion() {
        val cfg = GlobalStealthConfig(perChatHideNames = setOf("a@s.whatsapp.net"), historyExcludedChats = setOf("bots@g.us"))
        assertTrue(cfg.hidesNamesIn("a@s.whatsapp.net"))
        assertFalse(cfg.hidesNamesIn("b@s.whatsapp.net"))
        assertTrue(cfg.copy(hideChatContactNames = true).hidesNamesIn("b@s.whatsapp.net"))
        assertFalse(cfg.hidesDpsIn("a@s.whatsapp.net"))
        assertEquals(cfg.antiDeleteEnabled, cfg.keepsHistoryFor("x@g.us"))
        assertFalse(cfg.keepsHistoryFor("bots@g.us"))
    }

    // Back returns to the chat a number or link was opened from

    @Test
    fun chatOpenedFromAChatGoesOnTop() {
        val stack = mutableListOf<NavKey>(WuppRoute.Home, WuppRoute.Chat("a"))
        WuppBackStackOps.pushChat(stack, "b")
        assertEquals(listOf(WuppRoute.Home, WuppRoute.Chat("a"), WuppRoute.Chat("b")), stack)
        WuppBackStackOps.popBack(stack)
        assertEquals(WuppRoute.Chat("a"), stack.last())
    }

    @Test
    fun reopeningAChatAlreadyBelowGoesBackToIt() {
        val stack = mutableListOf<NavKey>(WuppRoute.Home, WuppRoute.Chat("a"), WuppRoute.ContactInfo("a"))
        WuppBackStackOps.pushChat(stack, "a")
        assertEquals(listOf(WuppRoute.Home, WuppRoute.Chat("a")), stack)
    }

    @Test
    fun longChainsAreCapped() {
        val stack = mutableListOf<NavKey>(WuppRoute.Home)
        repeat(30) { WuppBackStackOps.pushChat(stack, "c$it") }
        assertEquals(WuppBackStackOps.MAX_DEPTH, stack.size)
        assertEquals(WuppRoute.Home, stack.first())
        assertEquals(WuppRoute.Chat("c29"), stack.last())
    }

    @Test
    fun openingFromOutsideStillStartsFromHome() {
        val stack = mutableListOf<NavKey>(WuppRoute.Home, WuppRoute.Chat("a"), WuppRoute.Chat("b"))
        WuppBackStackOps.openChat(stack, "c")
        assertEquals(listOf(WuppRoute.Home, WuppRoute.Chat("c")), stack)
    }
}
