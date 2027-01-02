package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Two bubbles of 100 × 50, one under the other, that can move down. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "mdpi")
class BubbleSpotsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val spots = BubbleSpots()
    private var down by mutableIntStateOf(0)
    private var showsFirst by mutableStateOf(true)

    @Before
    fun show() {
        composeRule.setContent {
            Column(modifier = Modifier.offset { IntOffset(0, down) }) {
                Box(modifier = Modifier.size(100.dp, 50.dp)) {
                    if (showsFirst) Box(modifier = Modifier.size(100.dp, 50.dp).bubbleSpot(spots, "first", RectangleShape))
                }
                Box(modifier = Modifier.size(100.dp, 50.dp).bubbleSpot(spots, "second", RectangleShape))
            }
        }
        composeRule.waitForIdle()
    }

    private fun after(change: () -> Unit): Rect? {
        composeRule.runOnIdle(change)
        composeRule.waitForIdle()
        return spots.spot.value
    }

    @Test
    fun aBubbleIsOnlyLookedUpOnceAsked() {
        assertNull(spots.spot.value)
        assertNull("moving alone looks nothing up", after { down = 30 })
        assertEquals(Rect(0f, 80f, 100f, 130f), after { spots.follow("second") })
    }

    @Test
    fun theFollowedBubbleIsFollowedUntilItIsLetGo() {
        assertEquals(Rect(0f, 0f, 100f, 50f), after { spots.follow("first") })
        assertEquals(Rect(0f, 40f, 100f, 90f), after { down = 40 })
        assertEquals("the other one now", Rect(0f, 90f, 100f, 140f), after { spots.follow("second") })
        assertEquals("an old one letting go changes nothing", Rect(0f, 90f, 100f, 140f), after { spots.stopFollowing("first") })
        assertNull(after { spots.stopFollowing("second") })
        assertNull(after { down = 0 })
    }

    @Test
    fun aMenuStaysWhereItsBubbleWasLast() {
        after { spots.follow("first") }
        assertEquals(Rect(0f, 0f, 100f, 50f), after { showsFirst = false })
        after { down = 20 }
        assertEquals("and finds it again", Rect(0f, 20f, 100f, 70f), after { showsFirst = true })
    }
}
