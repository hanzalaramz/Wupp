package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Status cards on the Updates tab: which picture they show. */
class StatusPreviewTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun fileWithBytes(name: String) = tmp.newFile(name).apply { writeBytes(byteArrayOf(1, 2, 3)) }

    @Test
    fun downloadedPhotoWinsOverThePreview() {
        val photo = fileWithBytes("photo.jpg")
        val thumb = fileWithBytes("thumb.jpg")
        assertEquals(photo, StatusPreview.cardImageFile(photo.absolutePath, isVideo = false, thumb = thumb))
    }

    @Test
    fun photoNotDownloadedYetUsesThePreview() {
        val thumb = fileWithBytes("thumb.jpg")
        assertEquals(thumb, StatusPreview.cardImageFile(null, isVideo = false, thumb = thumb))
        assertEquals(thumb, StatusPreview.cardImageFile("", isVideo = false, thumb = thumb))
        val missing = tmp.root.resolve("gone.jpg").absolutePath
        assertEquals(thumb, StatusPreview.cardImageFile(missing, isVideo = false, thumb = thumb))
        val empty = tmp.newFile("empty.jpg").absolutePath
        assertEquals(thumb, StatusPreview.cardImageFile(empty, isVideo = false, thumb = thumb))
    }

    @Test
    fun videoAlwaysUsesThePreviewEvenWhenDownloaded() {
        val video = fileWithBytes("clip.mp4")
        val thumb = fileWithBytes("thumb.jpg")
        assertEquals(thumb, StatusPreview.cardImageFile(video.absolutePath, isVideo = true, thumb = thumb))
    }

    @Test
    fun nothingToShowGivesNull() {
        val noThumb = tmp.root.resolve("none.jpg")
        assertNull(StatusPreview.cardImageFile(null, isVideo = true, thumb = noThumb))
        assertNull(StatusPreview.cardImageFile(null, isVideo = false, thumb = noThumb))
    }

    @Test
    fun videoAndGifStatusesCountAsVideo() {
        assertTrue(StatusPreview.isVideo("VIDEO", ""))
        assertTrue(StatusPreview.isVideo("GIF", ""))
        assertTrue(StatusPreview.isVideo("UNKNOWN", "video/mp4"))
        assertFalse(StatusPreview.isVideo("IMAGE", "image/jpeg"))
        assertFalse(StatusPreview.isVideo("TEXT", ""))
    }
}
