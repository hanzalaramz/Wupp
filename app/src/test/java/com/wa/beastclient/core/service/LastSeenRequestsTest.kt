package com.wa.beastclient.core.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Many people never saw a last seen: a request made before we were online was lost (#842). */
@OptIn(ExperimentalCoroutinesApi::class)
class LastSeenRequestsTest {
    private val sara = "15550100001@s.whatsapp.net"
    private val tries = mutableListOf<Long>()
    private var online = true

    private fun TestScope.requests() = LastSeenRequests({ currentTime }) { tries += currentTime; online }

    @Test
    fun aRequestThatCouldNotGoOutIsTriedAgainSoon() = runTest {
        online = false
        val requests = requests()
        launch { requests.ask(sara) { true } }
        runCurrent()
        online = true
        advanceUntilIdle()
        assertEquals(listOf(0L, LastSeenRequests.RETRY_MS), tries)
    }

    @Test
    fun itGivesUpAfterAFewTriesAndReopeningAsksAgain() = runTest {
        online = false
        val requests = requests()
        requests.ask(sara) { true }
        assertEquals(LastSeenRequests.MAX_TRIES, tries.size)
        online = true
        requests.ask(sara) { true }
        assertEquals(LastSeenRequests.MAX_TRIES + 1, tries.size)
    }

    @Test
    fun reopeningAChatDoesNotAskAgainForTenMinutes() = runTest {
        val requests = requests()
        requests.ask(sara) { true }
        advanceTimeBy(LastSeenRequests.REPEAT_MS - 1)
        requests.ask(sara) { true }
        assertEquals(1, tries.size)
        advanceTimeBy(1)
        requests.ask(sara) { true }
        assertEquals(2, tries.size)
    }

    @Test
    fun aQuickReconnectWaitsOutTheMinuteInsteadOfGivingUp() = runTest {
        val requests = requests()
        requests.ask(sara) { true }
        advanceTimeBy(5_000)
        requests.onReconnected()
        requests.ask(sara) { true }
        assertEquals(listOf(0L, LastSeenRequests.MIN_GAP_MS), tries)
    }

    @Test
    fun closingTheChatOrHidingStopsTheWait() = runTest {
        val requests = requests()
        requests.ask(sara) { true }
        requests.onReconnected()
        val open = launch { requests.ask(sara) { true } }
        runCurrent()
        open.cancel()
        var hidden = false
        launch { requests.ask(sara) { !hidden } }
        runCurrent()
        hidden = true
        advanceUntilIdle()
        assertEquals(1, tries.size)
    }
}
