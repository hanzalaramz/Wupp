package com.wa.beastclient.core.perf

import com.wa.beastclient.core.perf.DevicePerformance.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePerformanceTest {

    private fun classify(
        sdk: Int = 34,
        lowRam: Boolean = false,
        mpc: Int = 0,
        ramMb: Long = 8_000,
        cores: Int = 8
    ) = DevicePerformance.classify(sdk, lowRam, mpc, ramMb, cores)

    @Test
    fun lowRamFlagIsAlwaysLow() {
        assertEquals(Tier.LOW, classify(lowRam = true, mpc = 34, ramMb = 12_000))
    }

    @Test
    fun fourGigPhonesAreLow() {
        // A "4 GB" phone reports ~3.6 GB of total memory.
        assertEquals(Tier.LOW, classify(ramMb = 3_600))
        assertEquals(Tier.LOW, classify(ramMb = 2_800))
    }

    @Test
    fun phonesBeforeAndroid12AreLow() {
        // No RenderEffect blur there anyway.
        assertEquals(Tier.LOW, classify(sdk = 30, ramMb = 12_000))
    }

    @Test
    fun declaredPerformanceClassIsTrusted() {
        assertEquals(Tier.HIGH, classify(mpc = 33, ramMb = 6_000, cores = 8))
        assertEquals(Tier.HIGH, classify(mpc = 34, ramMb = 6_000, cores = 8))
        assertEquals(Tier.MID, classify(mpc = 31, ramMb = 6_000, cores = 8))
        // A declared class lifts a 5 GB phone out of LOW.
        assertEquals(Tier.MID, classify(mpc = 31, ramMb = 5_000))
    }

    @Test
    fun undeclaredPhonesGoByRamAndCores() {
        assertEquals(Tier.LOW, classify(ramMb = 5_400))
        assertEquals(Tier.MID, classify(ramMb = 5_800, cores = 8))
        assertEquals(Tier.MID, classify(ramMb = 7_600, cores = 6))
        assertEquals(Tier.HIGH, classify(ramMb = 7_600, cores = 8))
        assertEquals(Tier.HIGH, classify(ramMb = 11_500, cores = 8))
    }

    @Test
    fun unknownRamDoesNotForceLow() {
        // totalMem of 0 means we couldn't read it; don't punish the phone for that.
        assertEquals(Tier.MID, classify(ramMb = 0, cores = 8))
    }

    @Test
    fun smoothModeAutoFollowsTier() {
        assertTrue(DevicePerformance.resolveSmoothMode("auto", Tier.LOW))
        assertFalse(DevicePerformance.resolveSmoothMode("auto", Tier.MID))
        assertFalse(DevicePerformance.resolveSmoothMode("auto", Tier.HIGH))
        // Anything unexpected behaves like auto.
        assertTrue(DevicePerformance.resolveSmoothMode("", Tier.LOW))
    }

    @Test
    fun smoothModeUserChoiceWins() {
        assertTrue(DevicePerformance.resolveSmoothMode("on", Tier.HIGH))
        assertFalse(DevicePerformance.resolveSmoothMode("off", Tier.LOW))
    }
}
