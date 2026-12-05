package com.wa.beastclient.core.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BotAnswerStreamTest {

    private fun TestScope.stream(saved: MutableList<String>) = BotAnswerStream(
        scope = backgroundScope,
        intervalMs = 120L,
        now = { testScheduler.currentTime },
        save = { _, text -> saved += text }
    )

    @Test
    fun quickStepsAreSavedInBatchesAndTheNewestWins() = runTest {
        val saved = mutableListOf<String>()
        val s = stream(saved)
        s.offer("m", "Here", final = false)
        s.offer("m", "Here is", final = false)
        s.offer("m", "Here is the", final = false)
        s.offer("m", "Here is the answer", final = false)
        runCurrent()
        assertEquals(listOf("Here"), saved)
        advanceTimeBy(121)
        runCurrent()
        assertEquals(listOf("Here", "Here is the answer"), saved)
    }

    @Test
    fun lastStepIsSavedRightAway() = runTest {
        val saved = mutableListOf<String>()
        val s = stream(saved)
        s.offer("m", "A", final = false)
        s.offer("m", "A b", final = false)
        s.offer("m", "A b c.", final = true)
        assertEquals(listOf("A", "A b c."), saved)
        advanceUntilIdle()
        // The pending middle step is dropped, not saved over the final text.
        assertEquals(listOf("A", "A b c."), saved)
    }

    @Test
    fun anOlderShorterStepArrivingLateIsSkipped() = runTest {
        val saved = mutableListOf<String>()
        val s = stream(saved)
        s.offer("m", "One two three", final = false)
        advanceTimeBy(200)
        s.offer("m", "One two", final = false)
        advanceUntilIdle()
        assertEquals(listOf("One two three"), saved)
    }

    @Test
    fun finalTextMayRewriteTheAnswer() = runTest {
        val saved = mutableListOf<String>()
        val s = stream(saved)
        s.offer("m", "Draft answer that is long", final = false)
        s.offer("m", "Draft", final = true)
        assertEquals(listOf("Draft answer that is long", "Draft"), saved)
    }

    @Test
    fun staleStepCheck() {
        assertTrue(BotAnswerStream.isStaleStep(current = "abc def", next = "abc"))
        assertFalse(BotAnswerStream.isStaleStep(current = "abc", next = "abc def"))
        assertFalse(BotAnswerStream.isStaleStep(current = "abc def", next = "xyz"))
    }
}
