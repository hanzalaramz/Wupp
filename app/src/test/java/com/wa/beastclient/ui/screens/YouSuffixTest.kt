package com.wa.beastclient.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

/** Your own chat is "Name (You)", and never "Name (You) (You)". */
class YouSuffixTest {
    @Test
    fun theSuffixIsAddedOnce() {
        assertEquals("Hanzala (You)", withYouSuffix("Hanzala"))
        assertEquals("Hanzala (You)", withYouSuffix("Hanzala (You)"))
        assertEquals("Hanzala (You)", withYouSuffix(withYouSuffix("Hanzala")))
    }
}
