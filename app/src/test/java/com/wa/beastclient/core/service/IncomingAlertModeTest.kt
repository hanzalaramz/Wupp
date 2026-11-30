package com.wa.beastclient.core.service

import com.wa.beastclient.core.service.WaRealtimeService.Companion.IncomingAlertMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** Issue #303: messages from other chats must still alert while a chat is open. */
class IncomingAlertModeTest {

    private val chat1 = "111@s.whatsapp.net"
    private val chat2 = "222@s.whatsapp.net"

    @Test
    fun `app in background always alerts fully`() {
        assertEquals(
            IncomingAlertMode.FULL_ALERT,
            WaRealtimeService.resolveIncomingAlertMode(isUiForeground = false, activeChatJid = null, messageChatJid = chat2)
        )
        assertEquals(
            IncomingAlertMode.FULL_ALERT,
            WaRealtimeService.resolveIncomingAlertMode(isUiForeground = false, activeChatJid = chat1, messageChatJid = chat2)
        )
    }

    @Test
    fun `reading another chat alerts fully`() {
        assertEquals(
            IncomingAlertMode.FULL_ALERT,
            WaRealtimeService.resolveIncomingAlertMode(isUiForeground = true, activeChatJid = chat1, messageChatJid = chat2)
        )
    }

    @Test
    fun `on the chat list only the soft tone plays`() {
        assertEquals(
            IncomingAlertMode.IN_APP_TONE,
            WaRealtimeService.resolveIncomingAlertMode(isUiForeground = true, activeChatJid = null, messageChatJid = chat2)
        )
        assertEquals(
            IncomingAlertMode.IN_APP_TONE,
            WaRealtimeService.resolveIncomingAlertMode(isUiForeground = true, activeChatJid = "", messageChatJid = chat2)
        )
    }
}
