package com.wa.beastclient.ui

import com.wa.beastclient.ui.components.shouldPromptTelegramCommunity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramCommunityPromptPolicyTest {

    @Test
    fun promptsOnlyOnceWhenSettledOnHomeScreenWithoutBlockingOverlays() {
        assertTrue(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                hasActiveChatOpen = false,
                isCallActive = false,
                hasHigherPriorityDialog = false
            )
        )
    }

    @Test
    fun suppressesPromptWhenDismissedLockedInChatInCallOrBusy() {
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = true,
                hasActiveChatOpen = false,
                isCallActive = false,
                hasHigherPriorityDialog = false
            )
        )
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = false,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                hasActiveChatOpen = false,
                isCallActive = false,
                hasHigherPriorityDialog = false
            )
        )
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = false,
                isAppLocked = false,
                alreadyPrompted = false,
                hasActiveChatOpen = false,
                isCallActive = false,
                hasHigherPriorityDialog = false
            )
        )
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = true,
                alreadyPrompted = false,
                hasActiveChatOpen = false,
                isCallActive = false,
                hasHigherPriorityDialog = false
            )
        )
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                hasActiveChatOpen = true,
                isCallActive = false,
                hasHigherPriorityDialog = false
            )
        )
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                hasActiveChatOpen = false,
                isCallActive = true,
                hasHigherPriorityDialog = false
            )
        )
        assertFalse(
            shouldPromptTelegramCommunity(
                setupDone = true,
                isLoggedIn = true,
                isAppLocked = false,
                alreadyPrompted = false,
                hasActiveChatOpen = false,
                isCallActive = false,
                hasHigherPriorityDialog = true
            )
        )
    }
}
