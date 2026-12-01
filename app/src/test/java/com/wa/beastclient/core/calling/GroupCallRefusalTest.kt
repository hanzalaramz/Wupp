package com.wa.beastclient.core.calling

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupCallRefusalTest {

    @Test
    fun recognisesTheServer427Refusal() {
        assertTrue(
            isGroupCallNotAllowedError(
                "group call start failed: call service response failed: group offer rejected with error 427"
            )
        )
    }

    @Test
    fun ignoresOtherCallErrors() {
        assertFalse(isGroupCallNotAllowedError(null))
        assertFalse(isGroupCallNotAllowedError("group call start failed: timeout"))
        assertFalse(isGroupCallNotAllowedError("group offer rejected with error 4270"))
    }

    @Test
    fun cooldownLastsFourHours() {
        val refusedAt = 1_000_000L
        assertTrue(isGroupCallCooldownActive(refusedAt, refusedAt))
        assertTrue(isGroupCallCooldownActive(refusedAt, refusedAt + GROUP_CALL_REFUSED_COOLDOWN_MS - 1))
        assertFalse(isGroupCallCooldownActive(refusedAt, refusedAt + GROUP_CALL_REFUSED_COOLDOWN_MS))
    }

    @Test
    fun noRefusalOrClockGoingBackMeansNoCooldown() {
        assertFalse(isGroupCallCooldownActive(0L, 5_000L))
        assertFalse(isGroupCallCooldownActive(10_000L, 5_000L))
    }
}
