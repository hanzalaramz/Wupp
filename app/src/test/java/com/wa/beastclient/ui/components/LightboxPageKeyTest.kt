package com.wa.beastclient.ui.components

import androidx.compose.foundation.pager.PageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LightboxPageKeyTest {

    private fun page(index: Int, key: Any, offset: Int) = object : PageInfo {
        override val index: Int = index
        override val key: Any = key
        override val offset: Int = offset
    }

    @Test
    fun noLayoutYetGivesNull() {
        assertNull(centeredLightboxPageKey(emptyList()))
    }

    @Test
    fun picksThePageClosestToTheMiddle() {
        val pages = listOf(page(3, "a", -700), page(4, "b", 380))
        assertEquals("b", centeredLightboxPageKey(pages))
    }

    @Test
    fun followsTheMessageNotTheIndex() {
        // The gallery loaded and the tapped photo moved from index 0 to index 7:
        // the key is still the tapped photo, so its own caption is shown.
        val pages = listOf(page(7, "tapped", 0))
        assertEquals("tapped", centeredLightboxPageKey(pages))
    }

    @Test
    fun ignoresNonMessageKeys() {
        assertNull(centeredLightboxPageKey(listOf(page(0, 42, 0))))
    }
}
