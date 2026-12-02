package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issues #305 and #300: the composer accepts images, GIFs and stickers from the keyboard. */
class KeyboardImageMimeTest {

    @Test
    fun `picks the image type a keyboard offers`() {
        assertEquals("image/png", pickKeyboardImageMime(listOf("image/png")))
        assertEquals("image/gif", pickKeyboardImageMime(listOf("text/plain", null, "image/gif")))
        assertEquals("IMAGE/WEBP", pickKeyboardImageMime(listOf("IMAGE/WEBP")))
    }

    @Test
    fun `prefers a sendable gif then a sticker over a plain image`() {
        assertEquals("video/mp4", pickKeyboardImageMime(listOf("image/gif", "video/mp4")))
        assertEquals("image/gif", pickKeyboardImageMime(listOf("image/png", "image/gif")))
        assertEquals("image/webp", pickKeyboardImageMime(listOf("image/png", "image/webp")))
    }

    @Test
    fun `refuses content that has no image in it`() {
        assertNull(pickKeyboardImageMime(emptyList()))
        assertNull(pickKeyboardImageMime(listOf("text/plain", "audio/ogg", null)))
    }

    @Test
    fun `tells the keyboard the exact gif and sticker types it accepts`() {
        val types = KEYBOARD_IMAGE_MIME_TYPES.toList()
        assertTrue(types.containsAll(listOf("image/gif", "image/webp", "image/png", "video/mp4", "image/*")))
    }
}
