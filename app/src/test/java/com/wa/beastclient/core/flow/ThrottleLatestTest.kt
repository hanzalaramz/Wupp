package com.wa.beastclient.core.flow

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThrottleLatestTest {

    @Test
    fun firstValueGoesThroughRightAway() = runTest {
        val seen = mutableListOf<Pair<Long, Int>>()
        flow { emit(1) }.throttleLatest(200).collect { seen += currentTime to it }
        assertEquals(listOf(0L to 1), seen)
    }

    @Test
    fun burstCollapsesToFirstAndLast() = runTest {
        val out = flow {
            repeat(100) { emit(it); delay(1) }
        }.throttleLatest(200).toList()
        // 100 values over 100 ms: the first, then the newest once the window ends.
        assertEquals(listOf(0, 99), out)
    }

    @Test
    fun lastValueIsNeverDropped() = runTest {
        val out = flowOf(1, 2, 3).throttleLatest(50).toList()
        assertEquals(3, out.last())
    }

    @Test
    fun slowValuesAllPassUnchanged() = runTest {
        val out = flow {
            emit(1); delay(300)
            emit(2); delay(300)
            emit(3)
        }.throttleLatest(200).toList()
        assertEquals(listOf(1, 2, 3), out)
    }

    @Test
    fun atMostOneValuePerWindow() = runTest {
        val times = mutableListOf<Long>()
        flow {
            repeat(50) { emit(it); delay(20) } // 1 second of steady writes
        }.throttleLatest(200).collect { times += currentTime }
        times.zipWithNext().forEach { (a, b) -> assertTrue("values at $a and $b ms are closer than 200 ms", b - a >= 200) }
        assertTrue("expected about 6 updates, got ${times.size}", times.size in 5..7)
    }
}
