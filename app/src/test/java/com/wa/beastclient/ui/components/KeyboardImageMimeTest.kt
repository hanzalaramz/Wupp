package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Issue #305: the composer must accept images the keyboard pastes in. */
class KeyboardImageMimeTest {

    @Test
    fun `picks the image type a keyboard offers`() {
        assertEquals("image/png", pickKeyboardImageMime(listOf("image/png")))
        assertEquals("image/gif", pickKeyboardImageMime(listOf("text/plain", null, "image/gif")))
        assertEquals("IMAGE/WEBP", pickKeyboardImageMime(listOf("IMAGE/WEBP")))
    }

    @Test
    fun `refuses content that has no image in it`() {
        assertNull(pickKeyboardImageMime(emptyList()))
        assertNull(pickKeyboardImageMime(listOf("text/plain", "video/mp4", null)))
    }

    @Test
    fun `tells the keyboard it accepts images`() {
        assertEquals(listOf("image/*"), KEYBOARD_IMAGE_MIME_TYPES.toList())
    }
}
