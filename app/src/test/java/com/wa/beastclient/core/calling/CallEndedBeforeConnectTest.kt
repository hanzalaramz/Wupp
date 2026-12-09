package com.wa.beastclient.core.calling

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallEndedBeforeConnectTest {

    @Test
    fun recognisesACallThatEndedWhileConnecting() {
        assertTrue(
            isCallEndedBeforeConnect(
                "accept call failed: relay connect failed: call ended during relay connect"
            )
        )
        assertTrue(isCallEndedBeforeConnect("accept call failed: call ended during answer setup"))
        assertTrue(isCallEndedBeforeConnect("no pending call offer found for ABC123"))
    }

    @Test
    fun leavesRealFailuresAlone() {
        assertFalse(isCallEndedBeforeConnect(null))
        assertFalse(isCallEndedBeforeConnect(""))
        assertFalse(isCallEndedBeforeConnect("accept call failed: callKey decrypt failed: bad mac"))
        assertFalse(isCallEndedBeforeConnect("client not initialized"))
    }
}
