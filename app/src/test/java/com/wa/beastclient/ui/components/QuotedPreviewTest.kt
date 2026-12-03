package com.wa.beastclient.ui.components

import com.wa.beastclient.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #481: what a reply bar shows for the message being replied to. */
class QuotedPreviewTest {

    @Test
    fun typePrefersTheStoredMessageThenTheReply() {
        assertEquals("VIDEO", QuotedPreview.type("VIDEO", "IMAGE", "Photo"))
        assertEquals("IMAGE", QuotedPreview.type(null, "image", ""))
        assertEquals("GIF", QuotedPreview.type("", "GIF", null))
    }

    @Test
    fun oldPlaceholdersStillGiveTheType() {
        assertEquals("IMAGE", QuotedPreview.type(null, "", "Photo"))
        assertEquals("IMAGE", QuotedPreview.type(null, null, "📷 Photo"))
        assertEquals("DOCUMENT", QuotedPreview.type(null, "", " Document "))
        assertEquals("", QuotedPreview.type(null, "", "Nice photo"))
    }

    @Test
    fun placeholderTextGivesWayToTheTranslatedLabel() {
        assertEquals("", QuotedPreview.text("Photo", "IMAGE"))
        assertEquals("", QuotedPreview.text("🎥 Video", "VIDEO"))
        assertEquals("", QuotedPreview.text("Video", "GIF"))
        assertEquals("", QuotedPreview.text("Audio", "PTT"))
        assertEquals("", QuotedPreview.text(null, "IMAGE"))
    }

    @Test
    fun realTextIsKept() {
        assertEquals("Look at this", QuotedPreview.text("Look at this", "IMAGE"))
        // Someone really wrote "Photo" in a text message.
        assertEquals("Photo", QuotedPreview.text("Photo", "TEXT"))
        assertEquals("Photo", QuotedPreview.text("Photo", "VIDEO"))
    }

    @Test
    fun labelsCoverEveryMediaType() {
        assertEquals(R.string.home_photo, QuotedPreview.labelRes("image"))
        assertEquals(R.string.home_video, QuotedPreview.labelRes("GIF"))
        assertEquals(R.string.home_voice_message, QuotedPreview.labelRes("PTT"))
        assertEquals(R.string.home_document, QuotedPreview.labelRes("DOCUMENT"))
        assertNull(QuotedPreview.labelRes("TEXT"))
    }
}
