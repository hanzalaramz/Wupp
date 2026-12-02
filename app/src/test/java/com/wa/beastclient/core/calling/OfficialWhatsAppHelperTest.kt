package com.wa.beastclient.core.calling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfficialWhatsAppHelperTest {

    @Test
    fun onlyOneToOnePhoneChatsGetADirectLink() {
        assertEquals("923001234567", OfficialWhatsAppHelper.chatLinkDigits("923001234567@s.whatsapp.net"))
        assertEquals("923001234567", OfficialWhatsAppHelper.chatLinkDigits("923001234567:12@s.whatsapp.net"))
        // Groups, channels and @lid chats can't be linked to; the app just opens.
        assertNull(OfficialWhatsAppHelper.chatLinkDigits("120363000000000000@g.us"))
        assertNull(OfficialWhatsAppHelper.chatLinkDigits("120363000000000000@newsletter"))
        assertNull(OfficialWhatsAppHelper.chatLinkDigits("98765432101234@lid"))
        assertNull(OfficialWhatsAppHelper.chatLinkDigits("12@s.whatsapp.net"))
    }
}
