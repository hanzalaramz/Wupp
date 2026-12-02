package com.wa.beastclient.core.calling

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStartTypeTest {

    @Test
    fun turningVideoOnMidCallKeepsItAVoiceCallInTheLog() {
        // A voice call where someone turns the camera on: WhatsApp still logs "Voice call".
        val started = CallUiState(isVideo = false, startedAsVideo = false)
        val upgraded = started.copy(isVideo = true, hasRemoteVideo = true)
        assertTrue(upgraded.isVideo)
        assertFalse(upgraded.startedAsVideo)
    }

    @Test
    fun videoCallsStayVideo() {
        val started = CallUiState(isVideo = true, startedAsVideo = true)
        assertTrue(started.copy(isCameraOff = true).startedAsVideo)
    }
}
