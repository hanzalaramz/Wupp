package com.wa.beastclient.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatOpenHelpersTest {

    @Test
    fun emptyChatLeavesTheListAlone() {
        assertNull(initialOpenScrollTarget(hasUnreadDivider = false, dividerIndex = -1, unreadCount = 5, itemCount = 0))
    }

    @Test
    fun opensAtTheLoadedUnreadDivider() {
        assertEquals(12, initialOpenScrollTarget(hasUnreadDivider = true, dividerIndex = 12, unreadCount = 13, itemCount = 50))
    }

    @Test
    fun dividerNotLoadedYetWaitsForTheSlowerSearch() {
        assertNull(initialOpenScrollTarget(hasUnreadDivider = true, dividerIndex = -1, unreadCount = 80, itemCount = 50))
    }

    @Test
    fun withoutDividerScrollsUpToShowTheUnreadOnes() {
        assertEquals(4, initialOpenScrollTarget(hasUnreadDivider = false, dividerIndex = -1, unreadCount = 5, itemCount = 50))
        assertEquals(49, initialOpenScrollTarget(hasUnreadDivider = false, dividerIndex = -1, unreadCount = 500, itemCount = 50))
    }

    @Test
    fun oneOrNoUnreadOpensAtTheNewestMessage() {
        assertEquals(0, initialOpenScrollTarget(hasUnreadDivider = false, dividerIndex = -1, unreadCount = 1, itemCount = 50))
        assertEquals(0, initialOpenScrollTarget(hasUnreadDivider = false, dividerIndex = -1, unreadCount = 0, itemCount = 50))
    }

    @Test
    fun avatarsShrinkButStayAtLeastTheTargetSize() {
        assertEquals(1, avatarSampleSize(320, 320))
        assertEquals(2, avatarSampleSize(640, 640))
        assertEquals(4, avatarSampleSize(1440, 1280))
        // Long thin picture: the short side decides, so it never ends up blurry.
        assertEquals(1, avatarSampleSize(2000, 400))
        assertEquals(1, avatarSampleSize(0, 0))
    }

    @Test
    fun avatarKeyChangesWithThePicture() {
        val a = avatarCacheKey("123@s.whatsapp.net", "/a.jpg")
        val b = avatarCacheKey("123@s.whatsapp.net", "/b.jpg")
        assertNotEquals(a, b)
        assertEquals("123@s.whatsapp.net|", avatarCacheKey("123@s.whatsapp.net", null))
    }
}
