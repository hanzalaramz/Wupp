package com.wa.beastclient.core.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionModeConfigTest {

    @Test
    fun parseAndroidVersionPartsValidatesFourSegmentBounds() {
        assertEquals(listOf(2, 26, 48, 5), WaRealtimeService.DEFAULT_ANDROID_COMPANION_VERSION)
        assertEquals(listOf(2, 26, 47, 72), WaRealtimeService.parseAndroidVersionParts("2.26.47.72"))
        assertEquals(listOf(2, 27, 1, 0), WaRealtimeService.parseAndroidVersionParts("  2.27.1.0  "))
        assertNull(WaRealtimeService.parseAndroidVersionParts("2.26.47"))
        assertNull(WaRealtimeService.parseAndroidVersionParts("2.26.47.72.1"))
        assertNull(WaRealtimeService.parseAndroidVersionParts("2.26.xx.72"))
        assertNull(WaRealtimeService.parseAndroidVersionParts("2.-1.47.72"))
        assertNull(WaRealtimeService.parseAndroidVersionParts("2.26.10000.72"))
    }

    @Test
    fun isRemoteVersionNewerComparesLexicographically() {
        assertTrue(WaRealtimeService.isRemoteVersionNewer(listOf(2, 26, 48, 0), listOf(2, 26, 47, 72)))
        assertTrue(WaRealtimeService.isRemoteVersionNewer(listOf(2, 26, 47, 73), listOf(2, 26, 47, 72)))
        assertFalse(WaRealtimeService.isRemoteVersionNewer(listOf(2, 26, 47, 72), listOf(2, 26, 47, 72)))
        assertFalse(WaRealtimeService.isRemoteVersionNewer(listOf(2, 26, 46, 99), listOf(2, 26, 47, 72)))
        assertTrue(WaRealtimeService.isRemoteVersionNewer(listOf(2, 26, 47, 72), emptyList()))
    }

    @Test
    fun parseOperatorMccMncHandlesFiveAndSixDigitOperatorsAndFallbacks() {
        assertEquals("310" to "260", WaRealtimeService.parseOperatorMccMnc("310260"))
        assertEquals("410" to "001", WaRealtimeService.parseOperatorMccMnc("41001"))
        assertEquals("000" to "000", WaRealtimeService.parseOperatorMccMnc(""))
        assertEquals("000" to "000", WaRealtimeService.parseOperatorMccMnc(null))
        assertEquals("000" to "000", WaRealtimeService.parseOperatorMccMnc("1234"))
        assertEquals("000" to "000", WaRealtimeService.parseOperatorMccMnc("31026a"))
    }

    @Test
    fun reloadOnlyWipesASessionWhatsAppSignedOut() {
        assertTrue(WaRealtimeService.shouldWipeOnUnlinkedReload("LOGGED_OUT", loggedIn = false))
        // The phone has accepted this device: keep its keys and just restart (#815).
        assertFalse(WaRealtimeService.shouldWipeOnUnlinkedReload("PAIRED", loggedIn = false))
        assertFalse(WaRealtimeService.shouldWipeOnUnlinkedReload("QR_EXPIRED", loggedIn = false))
        assertFalse(WaRealtimeService.shouldWipeOnUnlinkedReload("LOGGED_OUT", loggedIn = true))
    }

    @Test
    fun askingAgainForTheSameNumberKeepsItsCode() {
        fun reuse(age: Long = 10_000L, digits: String = "923001234567", shown: String? = "ABCD1234") =
            WaRealtimeService.canReusePairCode("923001234567", "ABCD1234", age, digits, shown)
        assertTrue(reuse())
        assertFalse(reuse(age = WaRealtimeService.PAIR_CODE_REUSE_MS))
        assertFalse(reuse(digits = "923001234568"))
        // The engine restarted, so the code on it is gone.
        assertFalse(reuse(shown = null))
    }

    @Test
    fun pairingFailuresAreReadFromTheBridgeText() {
        assertEquals(PairCodeFailure.NO_CONNECTION, PairCodeFailure.of("pair_error/no_connection: timed out"))
        assertEquals(PairCodeFailure.REFUSED, PairCodeFailure.of("java.lang.RuntimeException: pair_error/refused: code=400"))
        assertEquals(PairCodeFailure.OTHER, PairCodeFailure.of("something else"))
        assertEquals(PairCodeFailure.OTHER, PairCodeFailure.of(null))
    }

    @Test
    fun pairingNumbersDropTheInternationalPrefix() {
        assertEquals("923001234567", com.wa.beastclient.ui.pairingDigits("+92 300 1234567"))
        assertEquals("923001234567", com.wa.beastclient.ui.pairingDigits("0092-300-1234567"))
    }

    @Test
    fun shouldReinitForUnlinkedReloadCoversTerminalAndExpiredStates() {
        assertTrue(WaRealtimeService.shouldReinitForUnlinkedReload("QR_EXPIRED"))
        assertTrue(WaRealtimeService.shouldReinitForUnlinkedReload("CLIENT_OUTDATED"))
        assertTrue(WaRealtimeService.shouldReinitForUnlinkedReload("CONNECT_FAILURE"))
        assertTrue(WaRealtimeService.shouldReinitForUnlinkedReload("LOGGED_OUT"))
        assertTrue(WaRealtimeService.shouldReinitForUnlinkedReload("DISCONNECTED"))
        assertTrue(WaRealtimeService.shouldReinitForUnlinkedReload("OFFLINE_READY"))
        assertFalse(WaRealtimeService.shouldReinitForUnlinkedReload("QR_READY"))
        assertFalse(WaRealtimeService.shouldReinitForUnlinkedReload("CONNECTED"))
        assertFalse(WaRealtimeService.shouldReinitForUnlinkedReload("INITIALIZING"))
    }

    @Test
    fun formatLoggedOutErrorSummaryExplains516And401Clearly() {
        val err516 = WaRealtimeService.formatLoggedOutErrorSummary("516", "DeviceRemoved")
        assertTrue(err516.contains("516"))
        assertTrue(err516.contains("Reload QR"))

        val err401 = WaRealtimeService.formatLoggedOutErrorSummary("401", "LoggedOut")
        assertTrue(err401.contains("401"))
        assertTrue(err401.contains("Reload QR"))

        val errGeneric = WaRealtimeService.formatLoggedOutErrorSummary("", "LoggedOut")
        assertTrue(errGeneric.contains("LoggedOut"))
        assertTrue(errGeneric.contains("Reload QR"))
    }

    @Test
    fun shouldAutoDownloadIncomingMessageSkipsHistorySyncAndAllowsLiveIncomingMedia() {
        assertTrue(
            WaRealtimeService.shouldAutoDownloadIncomingMessage(
                insertedNew = true,
                isSync = false,
                isMedia = true,
                isFromMe = false,
                localMediaPathBlank = true
            )
        )
        assertFalse(
            WaRealtimeService.shouldAutoDownloadIncomingMessage(
                insertedNew = true,
                isSync = true,
                isMedia = true,
                isFromMe = false,
                localMediaPathBlank = true
            )
        )
        assertFalse(
            WaRealtimeService.shouldAutoDownloadIncomingMessage(
                insertedNew = false,
                isSync = false,
                isMedia = true,
                isFromMe = false,
                localMediaPathBlank = true
            )
        )
        assertFalse(
            WaRealtimeService.shouldAutoDownloadIncomingMessage(
                insertedNew = true,
                isSync = false,
                isMedia = true,
                isFromMe = true,
                localMediaPathBlank = true
            )
        )
        assertFalse(
            WaRealtimeService.shouldAutoDownloadIncomingMessage(
                insertedNew = true,
                isSync = false,
                isMedia = true,
                isFromMe = false,
                localMediaPathBlank = false
            )
        )
    }
}


