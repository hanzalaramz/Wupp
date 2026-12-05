package com.wa.beastclient.core.calling

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullScreenCallAccessTest {
    @Test
    fun asksWhenCallingIsOnAndAndroidBlocksTheCallScreen() {
        assertTrue(shouldAskForFullScreenCalls(callingEnabled = true, allowed = false, dismissed = false))
    }

    @Test
    fun doesNotAskWhenAllowedDismissedOrCallingOff() {
        assertFalse(shouldAskForFullScreenCalls(callingEnabled = true, allowed = true, dismissed = false))
        assertFalse(shouldAskForFullScreenCalls(callingEnabled = true, allowed = false, dismissed = true))
        assertFalse(shouldAskForFullScreenCalls(callingEnabled = false, allowed = false, dismissed = false))
    }
}
