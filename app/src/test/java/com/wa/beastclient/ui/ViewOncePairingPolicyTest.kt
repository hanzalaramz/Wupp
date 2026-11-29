package com.wa.beastclient.ui

import com.wa.beastclient.domain.stealth.ViewOncePairingProfile
import com.wa.beastclient.ui.components.isQrOnlyPairingRequired
import com.wa.beastclient.ui.components.resolveQrRemainingSeconds
import com.wa.beastclient.ui.components.shouldShowViewOnceFallbackBanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewOncePairingPolicyTest {

    @Test
    fun qrOnlyPairingIsEnforcedOnlyForViewOnceProfiles() {
        assertFalse(isQrOnlyPairingRequired(ViewOncePairingProfile.STANDARD))
        assertTrue(isQrOnlyPairingRequired(ViewOncePairingProfile.ANDROID_COMPANION))
        assertTrue(isQrOnlyPairingRequired(ViewOncePairingProfile.ANDROID_HYBRID))
        assertTrue(isQrOnlyPairingRequired(ViewOncePairingProfile.IOS_HYBRID))
        assertTrue(isQrOnlyPairingRequired(ViewOncePairingProfile.BUSINESS_ANDROID))
    }

    @Test
    fun wireKeyLookupRoundTripsAndDefaultsSafelyToStandard() {
        ViewOncePairingProfile.entries.forEach { profile ->
            assertEquals(profile, ViewOncePairingProfile.fromWireKey(profile.wireKey))
            assertEquals(profile, ViewOncePairingProfile.fromWireKey(profile.wireKey.lowercase()))
        }
        assertEquals(ViewOncePairingProfile.STANDARD, ViewOncePairingProfile.fromWireKey(null))
        assertEquals(ViewOncePairingProfile.STANDARD, ViewOncePairingProfile.fromWireKey("UNKNOWN"))
    }

    @Test
    fun nextFallbackCyclesThroughAllMobileProfilesCleanly() {
        assertEquals(ViewOncePairingProfile.ANDROID_COMPANION, ViewOncePairingProfile.STANDARD.nextFallback())
        assertEquals(ViewOncePairingProfile.ANDROID_HYBRID, ViewOncePairingProfile.ANDROID_COMPANION.nextFallback())
        assertEquals(ViewOncePairingProfile.IOS_HYBRID, ViewOncePairingProfile.ANDROID_HYBRID.nextFallback())
        assertEquals(ViewOncePairingProfile.BUSINESS_ANDROID, ViewOncePairingProfile.IOS_HYBRID.nextFallback())
        assertEquals(ViewOncePairingProfile.ANDROID_COMPANION, ViewOncePairingProfile.BUSINESS_ANDROID.nextFallback())
    }

    @Test
    fun fallbackBannerOnlyShowsWhenViewOnceModeIsActiveAndStubStripped() {
        assertFalse(shouldShowViewOnceFallbackBanner(ViewOncePairingProfile.STANDARD, strippedWarning = true))
        assertFalse(shouldShowViewOnceFallbackBanner(ViewOncePairingProfile.ANDROID_COMPANION, strippedWarning = false))
        assertTrue(shouldShowViewOnceFallbackBanner(ViewOncePairingProfile.ANDROID_COMPANION, strippedWarning = true))
        assertTrue(shouldShowViewOnceFallbackBanner(ViewOncePairingProfile.BUSINESS_ANDROID, strippedWarning = true))
    }

    @Test
    fun qrCountdownClampsCleanlyAcrossWindow() {
        assertEquals(0, resolveQrRemainingSeconds(receivedAtMs = 0L, timeoutSecs = 20, nowMs = 5_000L))
        assertEquals(20, resolveQrRemainingSeconds(receivedAtMs = 10_000L, timeoutSecs = 20, nowMs = 10_000L))
        assertEquals(15, resolveQrRemainingSeconds(receivedAtMs = 10_000L, timeoutSecs = 20, nowMs = 15_400L))
        assertEquals(0, resolveQrRemainingSeconds(receivedAtMs = 10_000L, timeoutSecs = 20, nowMs = 35_000L))
    }
}
