package com.wa.beastclient.core.calling

import android.telecom.DisconnectCause
import androidx.core.telecom.CallEndpointCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelecomCallCoordinatorTest {

    @Test
    fun endpointTypeMapsCleanlyToCallAudioRouteAndBack() {
        val pairs = listOf(
            CallEndpointCompat.TYPE_EARPIECE to CallAudioRoute.EARPIECE,
            CallEndpointCompat.TYPE_SPEAKER to CallAudioRoute.SPEAKER,
            CallEndpointCompat.TYPE_BLUETOOTH to CallAudioRoute.BLUETOOTH,
            CallEndpointCompat.TYPE_WIRED_HEADSET to CallAudioRoute.WIRED_HEADSET
        )
        for ((endpointType, route) in pairs) {
            assertEquals(route, mapTelecomEndpointTypeToRoute(endpointType))
            assertEquals(endpointType, mapRouteToTelecomEndpointType(route))
        }
        assertNull(mapTelecomEndpointTypeToRoute(CallEndpointCompat.TYPE_UNKNOWN))
        assertNull(mapTelecomEndpointTypeToRoute(CallEndpointCompat.TYPE_STREAMING))
    }

    @Test
    fun buildTelecomAddressUsesTelForDigitsAndSipForJidFallback() {
        assertEquals(
            "tel:+15551234567",
            buildTelecomAddressString(phoneDigits = "+1 (555) 123-4567", peerJid = "15551234567@s.whatsapp.net")
        )
        assertEquals(
            "sip:120363012345678901@wupp.local",
            buildTelecomAddressString(phoneDigits = "", peerJid = "120363012345678901@g.us")
        )
        assertEquals(
            "sip:peer@wupp.local",
            buildTelecomAddressString(phoneDigits = "", peerJid = "@s.whatsapp.net")
        )
    }

    @Test
    fun resolveDisconnectCauseMapsLocalAndRemoteReasonsAccurately() {
        assertEquals(
            DisconnectCause.REJECTED,
            resolveTelecomDisconnectCause(reason = "local", wasAnswered = false, wasIncoming = true)
        )
        assertEquals(
            DisconnectCause.LOCAL,
            resolveTelecomDisconnectCause(reason = "local", wasAnswered = true, wasIncoming = true)
        )
        assertEquals(
            DisconnectCause.LOCAL,
            resolveTelecomDisconnectCause(reason = "local", wasAnswered = false, wasIncoming = false)
        )
        assertEquals(
            DisconnectCause.REJECTED,
            resolveTelecomDisconnectCause(reason = "declined", wasAnswered = false, wasIncoming = false)
        )
        assertEquals(
            DisconnectCause.BUSY,
            resolveTelecomDisconnectCause(reason = "busy", wasAnswered = false, wasIncoming = false)
        )
        assertEquals(
            DisconnectCause.MISSED,
            resolveTelecomDisconnectCause(reason = "timeout", wasAnswered = false, wasIncoming = true)
        )
        assertEquals(
            DisconnectCause.ANSWERED_ELSEWHERE,
            resolveTelecomDisconnectCause(reason = "answered_elsewhere", wasAnswered = false, wasIncoming = true)
        )
        assertEquals(
            DisconnectCause.ERROR,
            resolveTelecomDisconnectCause(reason = "error", wasAnswered = false, wasIncoming = false)
        )
        assertEquals(
            DisconnectCause.REMOTE,
            resolveTelecomDisconnectCause(reason = "terminated", wasAnswered = true, wasIncoming = true)
        )
    }

    // A hang-up Android refuses leaves the call "ringing" there, and the volume keys stay dead.
    @Test
    fun everyEndReasonBecomesOneAndroidAccepts() {
        val accepted = setOf(DisconnectCause.LOCAL, DisconnectCause.REMOTE, DisconnectCause.MISSED, DisconnectCause.REJECTED)
        for (code in accepted) assertEquals(code, telecomSafeDisconnectCode(code))
        assertEquals(DisconnectCause.REMOTE, telecomSafeDisconnectCode(DisconnectCause.ANSWERED_ELSEWHERE))
        assertEquals(DisconnectCause.REMOTE, telecomSafeDisconnectCode(DisconnectCause.BUSY))
        assertEquals(DisconnectCause.LOCAL, telecomSafeDisconnectCode(DisconnectCause.ERROR))
        assertEquals(DisconnectCause.LOCAL, telecomSafeDisconnectCode(DisconnectCause.UNKNOWN))
        for (reason in listOf("rejected", "busy", "missed", "answered_elsewhere", "error", "local", "ended", "")) {
            for (answered in listOf(true, false)) for (incoming in listOf(true, false)) {
                val code = telecomSafeDisconnectCode(resolveTelecomDisconnectCause(reason, answered, incoming))
                assertTrue("$reason -> $code", code in accepted)
            }
        }
    }
}
