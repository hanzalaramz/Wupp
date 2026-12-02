package com.wa.beastclient.core.service

import com.wa.beastclient.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewOnceModeAvailabilityTest {

    @Test
    fun onlyTestBuildsOfferViewOnceMode() {
        // Debug (test) builds have it, release builds don't. Runs for both variants.
        assertEquals(BuildConfig.DEBUG, WaRealtimeService.isAndroidCompanionModeAvailable)
    }

    @Test
    fun releaseBuildsHideTheSwitchUnlessItIsAlreadyOn() {
        assertFalse(WaRealtimeService.shouldShowViewOnceModeToggle(available = false, currentlyOn = false))
        // Someone already using it must still be able to switch back.
        assertTrue(WaRealtimeService.shouldShowViewOnceModeToggle(available = false, currentlyOn = true))
        assertTrue(WaRealtimeService.shouldShowViewOnceModeToggle(available = true, currentlyOn = false))
    }

    @Test
    fun releaseBuildsCannotTurnItOn() {
        assertFalse(WaRealtimeService.canTurnOnViewOnceMode(available = false))
        assertTrue(WaRealtimeService.canTurnOnViewOnceMode(available = true))
    }
}
