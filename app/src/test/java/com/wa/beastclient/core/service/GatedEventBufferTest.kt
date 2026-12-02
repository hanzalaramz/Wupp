package com.wa.beastclient.core.service

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GatedEventBufferTest {

    @Test
    fun passesEverythingThroughWhenNoLinkIsStaged() = runBlocking {
        val buffer = GatedEventBuffer<String>()
        assertEquals(listOf("MESSAGE"), buffer.accept("MESSAGE", isBypass = false, currentGate = null))
        assertEquals(listOf("CONNECTION_STATE"), buffer.accept("CONNECTION_STATE", isBypass = true, currentGate = null))
        assertEquals(0, buffer.heldCount)
    }

    @Test
    fun connectedIsNotStuckBehindAHeldEvent() = runBlocking {
        // Regression: an ordinary event queued just before CONNECTED used to block the realtime
        // consumer forever, so the staged View Once link never finished.
        val gate = CompletableDeferred<Boolean>()
        val buffer = GatedEventBuffer<String>()

        assertTrue(buffer.accept("CONTACT_UPDATE", isBypass = false, currentGate = gate).isEmpty())
        assertEquals(
            listOf("CONNECTION_STATE"),
            buffer.accept("CONNECTION_STATE", isBypass = true, currentGate = gate)
        )
        assertEquals(1, buffer.heldCount)
    }

    @Test
    fun releasesHeldEventsInOrderOnceTheLinkFinishes() = runBlocking {
        val gate = CompletableDeferred<Boolean>()
        val buffer = GatedEventBuffer<String>()
        buffer.accept("A", isBypass = false, currentGate = gate)
        buffer.accept("B", isBypass = false, currentGate = gate)

        assertTrue(buffer.releaseIfSettled().isEmpty())

        gate.complete(true)
        assertEquals(listOf("A", "B"), buffer.releaseIfSettled())
        assertNull(buffer.heldGate)
        assertEquals(0, buffer.heldCount)
    }

    @Test
    fun dropsHeldEventsWhenTheLinkIsCancelled() = runBlocking {
        val gate = CompletableDeferred<Boolean>()
        val buffer = GatedEventBuffer<String>()
        buffer.accept("A", isBypass = false, currentGate = gate)

        gate.complete(false)
        assertTrue(buffer.releaseIfSettled().isEmpty())
        assertEquals(0, buffer.heldCount)
    }

    @Test
    fun laterEventsWaitBehindAnUnreleasedBatchThenFollowIt() = runBlocking {
        val gate = CompletableDeferred<Boolean>()
        val buffer = GatedEventBuffer<String>()
        buffer.accept("A", isBypass = false, currentGate = gate)
        gate.complete(true)

        // The gate is now cleared on the service, but "A" has not been flushed yet.
        assertEquals(listOf("A", "B"), buffer.accept("B", isBypass = false, currentGate = null))
    }
}
