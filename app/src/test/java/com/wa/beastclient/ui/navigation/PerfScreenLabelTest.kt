package com.wa.beastclient.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class PerfScreenLabelTest {

    @Test
    fun labelsNeverIncludeTheChatId() {
        assertEquals("home", perfScreenLabel(null))
        assertEquals("home", perfScreenLabel(WuppRoute.Home))
        assertEquals("chat", perfScreenLabel(WuppRoute.Chat("123@s.whatsapp.net")))
        assertEquals("contact_info", perfScreenLabel(WuppRoute.ContactInfo("123@s.whatsapp.net")))
    }
}
