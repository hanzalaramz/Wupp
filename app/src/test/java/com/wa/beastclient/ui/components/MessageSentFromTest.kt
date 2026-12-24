package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageSentFromTest {
    private fun id(prefix: String, length: Int) = prefix.padEnd(length, '7')
    private fun theirs(id: String) = MessageSentFrom.guess(id, isFromMe = false)

    @Test
    fun knownStyles() {
        assertEquals(MessageSentFrom.ANDROID, theirs(id("AC", 32)))
        assertEquals(MessageSentFrom.ANDROID, theirs(id("A5", 32)))
        assertEquals(MessageSentFrom.ANDROID, theirs(id("A3", 32)))
        assertEquals(MessageSentFrom.IPHONE, theirs(id("3A", 20)))
        assertEquals(MessageSentFrom.IPAD, theirs(id("3C", 20)))
        assertEquals(MessageSentFrom.MAC, theirs(id("3B", 20)))
        assertEquals(MessageSentFrom.WINDOWS, theirs(id("3F", 20)))
        assertEquals(MessageSentFrom.WEB_OR_DESKTOP, theirs(id("3EB0", 22)))
        assertEquals(MessageSentFrom.WEB_OR_DESKTOP, theirs(id("3EB0", 20)))
    }

    @Test
    fun ownMessagesMayBeFromWupp() {
        assertEquals(MessageSentFrom.WUPP_WEB_OR_DESKTOP, MessageSentFrom.guess(id("3EB0", 22), isFromMe = true))
        assertEquals(MessageSentFrom.ANDROID, MessageSentFrom.guess(id("AC", 32), isFromMe = true))
    }

    @Test
    fun anythingElseIsUnknown() {
        assertNull(theirs(""))
        assertNull(theirs("3A"))
        // Right start, wrong length.
        assertNull(theirs(id("3A", 32)))
        assertNull(theirs(id("3A", 22)))
        assertNull(theirs(id("AC", 20)))
        assertNull(theirs(id("3EB0", 32)))
        // Right length, unknown start.
        assertNull(theirs(id("B1", 32)))
        assertNull(theirs(id("3E", 20)))
        // Not a phone-style ID at all.
        assertNull(theirs("3A" + "-".repeat(18)))
        assertNull(theirs("3a" + "f".repeat(18)))
        assertNull(theirs("wamid.HBgLMTY1MDM4Nzk0MzkV"))
    }
}
