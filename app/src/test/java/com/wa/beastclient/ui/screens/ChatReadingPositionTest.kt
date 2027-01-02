package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The chat keeps your place while Meta AI types a long answer (#415, #473). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ChatReadingPositionTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ---- Rules ----

    @Test
    fun atTheNewestLineTheListFollowsTheAnswer() {
        assertEquals(0, readingShift(delta = 120, isAnchor = true, anchorOffset = 0, pinnedSlopPx = 4, keepTop = false))
        assertEquals(0, readingShift(delta = 120, isAnchor = true, anchorOffset = 3, pinnedSlopPx = 4, keepTop = false))
    }

    @Test
    fun scrolledUpEvenALittleWhatYouReadStaysStill() {
        assertEquals(120, readingShift(delta = 120, isAnchor = true, anchorOffset = 40, pinnedSlopPx = 4, keepTop = false))
        assertEquals(-50, readingShift(delta = -50, isAnchor = true, anchorOffset = 400, pinnedSlopPx = 4, keepTop = false))
    }

    @Test
    fun neverScrollsPastTheNewestMessage() {
        assertEquals(-30, readingShift(delta = -100, isAnchor = true, anchorOffset = 30, pinnedSlopPx = 4, keepTop = false))
    }

    @Test
    fun rowsAboveTheBottomOneOnlyMoveWhenExpanded() {
        assertEquals(0, readingShift(delta = 300, isAnchor = false, anchorOffset = 0, pinnedSlopPx = 4, keepTop = false))
        assertEquals(300, readingShift(delta = 300, isAnchor = false, anchorOffset = 0, pinnedSlopPx = 4, keepTop = true))
    }

    @Test
    fun newMessagesOnlyPullYouDownWhenYouAreNearTheEnd() {
        assertTrue(isNearNewestMessages(firstIndex = 1, firstOffset = 0, viewportHeight = 1000))
        assertFalse(isNearNewestMessages(firstIndex = 1, firstOffset = 800, viewportHeight = 1000))
        assertFalse(isNearNewestMessages(firstIndex = 6, firstOffset = 0, viewportHeight = 1000))
    }

    @Test
    fun scrollToNewestShowsInsideOneTallAnswer() {
        assertFalse(isFarFromNewestMessages(firstIndex = 0, firstOffset = 100, viewportHeight = 1000))
        assertTrue(isFarFromNewestMessages(firstIndex = 0, firstOffset = 700, viewportHeight = 1000))
        assertTrue(isFarFromNewestMessages(firstIndex = 4, firstOffset = 0, viewportHeight = 1000))
    }

    // ---- A real bottom-anchored list ----

    private lateinit var state: LazyListState
    private lateinit var keeper: ReadingPositionKeeper
    private val heights = mutableStateMapOf<Int, Dp>()

    private fun chat(answerHeight: Dp) {
        heights[0] = answerHeight
        for (i in 1..12) heights[i] = 100.dp
        composeRule.setContent {
            state = rememberLazyListState()
            keeper = remember { ReadingPositionKeeper(state, pinnedSlopPx = 4) }
            LaunchedEffect(keeper) {
                snapshotFlow { keeper.shiftPx }.collect { if (it != 0f) keeper.settle() }
            }
            LazyColumn(
                state = state,
                reverseLayout = true,
                modifier = Modifier
                    .height(400.dp)
                    .fillMaxWidth()
                    .testTag("list")
                    .drawReadingShift(keeper)
            ) {
                items(count = 13, key = { it }) { index ->
                    Column(Modifier.reportRowHeight(keeper, index) { index }.fillMaxWidth()) {
                        // A marker on the first line of each message.
                        Box(Modifier.height(1.dp).fillMaxWidth().testTag("top$index"))
                        Box(Modifier.height(heights.getValue(index) - 1.dp).fillMaxWidth())
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun topOf(index: Int): Float =
        composeRule.onNodeWithTag("top$index").getUnclippedBoundsInRoot().top.value

    private fun scrollBy(px: Float) {
        composeRule.runOnIdle { runBlocking<Unit> { state.scrollBy(px) } }
        composeRule.waitForIdle()
    }

    @Test
    fun answerGrowingAtTheBottomIsFollowed() {
        chat(answerHeight = 200.dp)
        val before = topOf(0)
        composeRule.runOnIdle { heights[0] = 300.dp }
        composeRule.waitForIdle()
        assertEquals(0, state.firstVisibleItemIndex)
        assertEquals(0, state.firstVisibleItemScrollOffset)
        // The answer pushed itself upward; its newest line stays at the bottom.
        assertEquals(before - 100f, topOf(0), 1f)
    }

    @Test
    fun readingInsideAGrowingAnswerNothingMovesNotEvenForOneFrame() {
        chat(answerHeight = 1000.dp)
        scrollBy(300f)
        val before = topOf(0)
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { heights[0] = 1200.dp }
        repeat(3) {
            composeRule.mainClock.advanceTimeByFrame()
            assertEquals("frame $it", before, topOf(0), 1f)
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(before, topOf(0), 1f)
        assertEquals(0f, keeper.shiftPx)
    }

    @Test
    fun manyStepsAndReflowsNeverDrift() {
        chat(answerHeight = 900.dp)
        scrollBy(250f)
        val before = topOf(0)
        // Grows, sometimes re-wraps a little shorter, grows again.
        for (h in listOf(950, 1010, 990, 1080, 1060, 1200, 1300, 1290, 1400)) {
            composeRule.runOnIdle { heights[0] = h.dp }
            composeRule.waitForIdle()
            assertEquals("height $h", before, topOf(0), 1f)
        }
    }

    @Test
    fun yourFingerOnTheListDoesNotStopTheCorrection() {
        chat(answerHeight = 1000.dp)
        scrollBy(200f)
        composeRule.onNodeWithTag("list").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, 40f))
        }
        composeRule.waitForIdle()
        val before = topOf(0)
        composeRule.runOnIdle { heights[0] = 1150.dp }
        composeRule.waitForIdle()
        assertEquals(before, topOf(0), 1f)
        composeRule.onNodeWithTag("list").performTouchInput { up() }
    }

    @Test
    fun expandedMessageOpensDownward() {
        chat(answerHeight = 100.dp)
        val before = topOf(2)
        composeRule.runOnIdle {
            keeper.keepTopOf(2)
            heights[2] = 260.dp
        }
        composeRule.waitForIdle()
        assertEquals(before, topOf(2), 1f)
    }
}
