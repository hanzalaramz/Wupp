package com.wa.beastclient.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LightboxPageKeyTest {

    @Test
    fun noLayoutYetGivesNull() {
        assertNull(centeredPageKey(emptyList()))
    }

    @Test
    fun picksThePageClosestToTheMiddle() {
        assertEquals("b", centeredPageKey(listOf("a" to -700, "b" to 380)))
    }

    @Test
    fun followsTheMessageNotTheIndex() {
        // The gallery loaded and the tapped photo moved to another index: the key is
        // still the tapped photo, so its own caption is shown.
        assertEquals("tapped", centeredPageKey(listOf("tapped" to 0)))
    }

    @Test
    fun ignoresNonMessageKeys() {
        assertNull(centeredPageKey(listOf<Pair<Any, Int>>(42 to 0)))
    }
}
