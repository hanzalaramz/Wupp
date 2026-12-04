package com.wa.beastclient.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A played receipt only goes out once the chat's privacy settings say it may. */
class PlayedReceiptGuardTest {
    @Test
    fun blockedWhileLoadingAndWhenTurnedOff() {
        assertTrue(playedReceiptsBlocked(null))
        assertTrue(playedReceiptsBlocked(false))
        assertFalse(playedReceiptsBlocked(true))
    }
}
