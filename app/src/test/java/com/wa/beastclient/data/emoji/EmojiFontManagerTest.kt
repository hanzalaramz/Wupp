package com.wa.beastclient.data.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiFontManagerTest {

    @Test
    fun acceptsTrueTypeOpenTypeAndCollections() {
        assertTrue(EmojiFontManager.isFontSignature(byteArrayOf(0, 1, 0, 0)))
        assertTrue(EmojiFontManager.isFontSignature("OTTO".toByteArray()))
        assertTrue(EmojiFontManager.isFontSignature("true".toByteArray()))
        assertTrue(EmojiFontManager.isFontSignature("ttcf".toByteArray()))
    }

    @Test
    fun rejectsOtherFiles() {
        assertFalse(EmojiFontManager.isFontSignature("PK\u0003\u0004".toByteArray()))
        assertFalse(EmojiFontManager.isFontSignature("<htm".toByteArray()))
        assertFalse(EmojiFontManager.isFontSignature(byteArrayOf(0, 1)))
    }

    @Test
    fun unknownKeysFallBackToThePhonesEmoji() {
        assertEquals(EmojiStyle.SYSTEM, EmojiStyle.fromKey("apple"))
        assertEquals(EmojiStyle.NOTO, EmojiStyle.fromKey("noto"))
    }

    @Test
    fun downloadableStylesArePinned() {
        EmojiStyle.entries.filter { it.isDownloadable }.forEach { style ->
            assertTrue(style.url.startsWith("https://"))
            assertTrue("${style.name} url must pin a version", style.url.contains("@"))
            assertEquals(64, style.sha256.length)
            assertTrue(style.creditRes != 0)
        }
    }
}
