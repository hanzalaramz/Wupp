package com.wa.beastclient.core

import android.app.ApplicationExitInfo
import com.wa.beastclient.core.links.WhatsAppLink
import com.wa.beastclient.core.links.WhatsAppLinks
import com.wa.beastclient.core.logging.AppLogManager
import com.wa.beastclient.core.service.isPresenceSubscribable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IssueFixesTest {

    // #138 WhatsApp links

    @Test
    fun clickToChatLinksOpenTheChatWithDraft() {
        assertEquals(
            WhatsAppLink.OpenChat("923001234567@s.whatsapp.net", "hi there"),
            WhatsAppLinks.parse("https://wa.me/923001234567?text=hi%20there")
        )
        assertEquals(
            WhatsAppLink.OpenChat("15551234567@s.whatsapp.net", "a+b c"),
            WhatsAppLinks.parse("https://api.whatsapp.com/send?phone=+15551234567&text=a%2Bb+c")
        )
        assertEquals(
            WhatsAppLink.OpenChat("447700900123@s.whatsapp.net", ""),
            WhatsAppLinks.parse("whatsapp://send?phone=447700900123")
        )
        assertEquals(
            WhatsAppLink.OpenChat("15551234567@s.whatsapp.net", ""),
            WhatsAppLinks.parse("https://www.whatsapp.com/send/?phone=15551234567")
        )
    }

    @Test
    fun textOnlyLinksGoToTheSharePicker() {
        assertEquals(WhatsAppLink.ShareText("hello"), WhatsAppLinks.parse("https://wa.me/?text=hello"))
    }

    @Test
    fun channelAndGroupLinksOpenInWupp() {
        assertEquals(
            WhatsAppLink.GroupInvite("AbCdEf123", "https://chat.whatsapp.com/AbCdEf123"),
            WhatsAppLinks.parse("https://chat.whatsapp.com/AbCdEf123")
        )
        assertEquals(
            WhatsAppLink.GroupInvite("AbCdEf123", "https://chat.whatsapp.com/invite/AbCdEf123?x=1"),
            WhatsAppLinks.parse("https://chat.whatsapp.com/invite/AbCdEf123?x=1")
        )
        assertEquals(
            WhatsAppLink.Channel("0029VaXyz12", "https://www.whatsapp.com/channel/0029VaXyz12/"),
            WhatsAppLinks.parse("https://www.whatsapp.com/channel/0029VaXyz12/")
        )
        assertTrue(WhatsAppLinks.opensInWupp("https://whatsapp.com/channel/0029VaXyz12"))
        assertFalse(WhatsAppLinks.opensInWupp("https://call.whatsapp.com/voice/xyz"))
        assertFalse(WhatsAppLinks.opensInWupp("https://example.com/channel/0029VaXyz12"))
    }

    @Test
    fun callAndShortLinksAreHandedOff() {
        val urls = listOf(
            "https://chat.whatsapp.com/",
            "https://whatsapp.com/channel/",
            "https://call.whatsapp.com/voice/xyz",
            "https://wa.me/message/ABCDEF"
        )
        urls.forEach { assertTrue(it, WhatsAppLinks.parse(it) is WhatsAppLink.HandOff) }
    }

    @Test
    fun otherSitesAndJunkAreIgnored() {
        assertNull(WhatsAppLinks.parse("https://example.com/send?phone=123456789"))
        assertNull(WhatsAppLinks.parse("not a url"))
        assertNull(WhatsAppLinks.parse(""))
    }

    // #289 presence

    @Test
    fun presenceOnlyForOtherPeople() {
        assertTrue(isPresenceSubscribable("923001234567@s.whatsapp.net", "15550001111@s.whatsapp.net"))
        assertTrue(isPresenceSubscribable("123456789@lid", ""))
        assertFalse(isPresenceSubscribable("1203630@g.us", ""))
        assertFalse(isPresenceSubscribable("123@newsletter", ""))
        assertFalse(isPresenceSubscribable("status@broadcast", ""))
        assertFalse(isPresenceSubscribable("15550001111@s.whatsapp.net", "15550001111:12@s.whatsapp.net"))
    }

    // #265 crash logs

    @Test
    fun nativeCrashesAndAnrsAreAlwaysReported() {
        assertTrue(AppLogManager.isReportableExit(ApplicationExitInfo.REASON_CRASH_NATIVE, 1_000L, 0L))
        assertTrue(AppLogManager.isReportableExit(ApplicationExitInfo.REASON_ANR, 1_000L, 0L))
        assertFalse(AppLogManager.isReportableExit(ApplicationExitInfo.REASON_USER_REQUESTED, 1_000L, 0L))
        // Java crash already written by the in-process handler: skip the duplicate.
        assertFalse(AppLogManager.isReportableExit(ApplicationExitInfo.REASON_CRASH, 100_000L, 99_000L))
        assertTrue(AppLogManager.isReportableExit(ApplicationExitInfo.REASON_CRASH, 100_000L, 0L))
    }

    @Test
    fun tombstoneBytesBecomeReadableFrames() {
        val bytes = byteArrayOf(0x0A, 0x12) + "libwhatsbridge.so".toByteArray() + byteArrayOf(0, 1, 2) +
            "abort: ok".toByteArray() + byteArrayOf(0x7F, 3) + "xy".toByteArray()
        val text = AppLogManager.readableTraceText(bytes, isText = false)
        assertEquals("libwhatsbridge.so\nabort: ok", text)
        assertEquals("line 1\nline 2", AppLogManager.readableTraceText("line 1\n\nline 2\n".toByteArray(), isText = true))
    }
}
