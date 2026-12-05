package com.wa.beastclient.core.perf

import android.app.Application
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/** The chat pre-load has to really read the first page, and a warm chat must not read it again. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PagingWarmUpTest {

    private class CountingSource(private val loads: AtomicInteger) : PagingSource<Int, String>() {
        override fun getRefreshKey(state: PagingState<Int, String>): Int? = null
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, String> {
            loads.incrementAndGet()
            return LoadResult.Page(listOf("newest", "older"), prevKey = null, nextKey = null)
        }
    }

    private fun TestScope.cachedPages(loads: AtomicInteger): Flow<PagingData<String>> =
        Pager(PagingConfig(pageSize = 10, enablePlaceholders = false)) { CountingSource(loads) }
            .flow
            .cachedIn(backgroundScope)

    @Test
    fun takingTheFirstValueAloneReadsNothing() = runTest {
        // What the old pre-load did: it only built the pager.
        val loads = AtomicInteger()
        cachedPages(loads).first()
        advanceUntilIdle()
        assertEquals(0, loads.get())
    }

    @Test
    fun warmUpReadsTheFirstPage() = runTest {
        val loads = AtomicInteger()
        val pages = cachedPages(loads)
        val loaded = PagingWarmUp.loadFirstPage(pages, 2_000L, StandardTestDispatcher(testScheduler))
        assertTrue(loaded)
        assertEquals(1, loads.get())
    }

    @Test
    fun aWarmListIsServedFromMemory() = runTest {
        val loads = AtomicInteger()
        val pages = cachedPages(loads)
        assertTrue(PagingWarmUp.loadFirstPage(pages, 2_000L, StandardTestDispatcher(testScheduler)))
        // Opening the chat (or warming it again) replays the cached page without another read.
        assertTrue(PagingWarmUp.loadFirstPage(pages, 2_000L, StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertEquals(1, loads.get())
    }

    @Test
    fun givesUpWhenThereIsNoList() = runTest {
        assertFalse(PagingWarmUp.loadFirstPage(emptyFlow<PagingData<String>>(), 100L, StandardTestDispatcher(testScheduler)))
    }
}
