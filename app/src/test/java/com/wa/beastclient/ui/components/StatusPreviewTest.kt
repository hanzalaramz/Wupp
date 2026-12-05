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

    @Test
    fun aCardPlaysWhenMostOfItIsOnScreen() {
        // Viewport 0..400 px, cards 100 px wide.
        val slots = listOf(
            StatusPreview.CardSlot("a", -50, 100), // half off the start: 50%
            StatusPreview.CardSlot("b", 60, 100), // fully in
            StatusPreview.CardSlot("c", 170, 100), // fully in
            StatusPreview.CardSlot("d", 330, 100), // 70 px in: 70%
            StatusPreview.CardSlot("e", 380, 100), // 20 px in: 20%
            StatusPreview.CardSlot("f", 500, 100) // off screen
        )
        assertEquals(listOf("b", "c", "d"), StatusPreview.cardsInView(slots, 0, 400))
    }

    @Test
    fun contentPaddingAreaCountsAsOnScreen() {
        // With 16 px start padding the viewport starts at -16.
        val slots = listOf(StatusPreview.CardSlot("a", -16, 100))
        assertEquals(listOf("a"), StatusPreview.cardsInView(slots, -16, 300))
    }

    @Test
    fun emptyOrZeroWidthCardsNeverPlay() {
        assertEquals(emptyList<Any>(), StatusPreview.cardsInView(emptyList(), 0, 400))
        assertEquals(emptyList<Any>(), StatusPreview.cardsInView(listOf(StatusPreview.CardSlot("a", 10, 0)), 0, 400))
    }

    @Test
    fun onlyVideoCardsPlayAndAtMostFour() {
        val inView = listOf("own", "p1", "v1", "v2", "p2", "v3", "v4", "v5")
        val videos = setOf<Any>("own", "v1", "v2", "v3", "v4", "v5")
        assertEquals(setOf<Any>("own", "v1", "v2", "v3"), StatusPreview.playingCardKeys(inView, videos))
        assertEquals(setOf<Any>("v1"), StatusPreview.playingCardKeys(listOf("p1", "v1"), videos))
        assertEquals(emptySet<Any>(), StatusPreview.playingCardKeys(listOf("p1", "p2"), videos))
    }

    @Test
    fun onlyADownloadedVideoFileIsPlayed() {
        val clip = fileWithBytes("clip2.mp4")
        assertEquals(clip, StatusPreview.downloadedVideoFile(clip.absolutePath))
        assertNull(StatusPreview.downloadedVideoFile(null))
        assertNull(StatusPreview.downloadedVideoFile(""))
        assertNull(StatusPreview.downloadedVideoFile(tmp.root.resolve("missing.mp4").absolutePath))
        assertNull(StatusPreview.downloadedVideoFile(tmp.newFile("empty.mp4").absolutePath))
    }
}
