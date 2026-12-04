package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.ui.components.WuppGlassNavBar
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home top bar and the tab pill used to stay on the old tab for up to half a second after a
 * swipe, because they only changed once the page had settled. This drives a real pager with a
 * finger and checks they change while the page is still moving.
 *
 * Frames go to app/build/outputs/roborazzi when run with -Proborazzi.record=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class HomePagerChromeSwipeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val tabOrder = listOf(0, 1, 5, 3)
    private val titles = mapOf(0 to "Chats", 1 to "Updates", 5 to "Calls", 3 to "Settings")

    @Test
    fun headerAndPillFollowTheSwipeBeforeItSettles() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h640dp-xxhdpi")
        var chrome: HomePagerChrome? = null
        var settledPage = -1
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = androidx.compose.ui.platform.LocalContext.current.assets
            ) {
                val pagerState = rememberPagerState(pageCount = { tabOrder.size })
                val c = rememberHomePagerChrome(pagerState, tabOrder)
                chrome = c
                settledPage = pagerState.settledPage
                val chromeTab by c.chromeTab
                Column(Modifier.fillMaxSize().background(LocalWaColors.current.appSurface)) {
                    Text(
                        text = titles.getValue(chromeTab),
                        color = Color.White,
                        modifier = Modifier.testTag("title").height(48.dp)
                    )
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("pager")
                    ) { page ->
                        Box(
                            Modifier.fillMaxSize().background(
                                listOf(Color(0xFF1B5E20), Color(0xFF0D47A1), Color(0xFF4A148C), Color(0xFF3E2723))[page]
                            ),
                            contentAlignment = Alignment.Center
                        ) { Text(titles.getValue(tabOrder[page]), color = Color.White) }
                    }
                    WuppGlassNavBar(
                        currentTab = chromeTab,
                        unreadChatsCount = 3,
                        onSelectTab = {},
                        livePagerPosition = c.livePagerPosition,
                        pagerTabOrder = tabOrder
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals("Chats", titleText())
        assertNull("no swipe yet", chrome!!.livePagerPosition())

        // Finger down and drag 60% of the way to Updates, holding it there.
        val pager = composeRule.onNodeWithTag("pager")
        pager.performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-width * 0.3f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(-width * 0.3f, 0f))
        }
        composeRule.mainClock.advanceTimeBy(64)

        val livePos = chrome!!.livePagerPosition()
        assertNotNull("pill gets the live position mid-swipe", livePos)
        assertTrue("pager is between Chats and Updates: $livePos", livePos!! > 0.3f && livePos < 0.9f)
        assertEquals("not settled yet", 0, settledPage)
        assertEquals("title already shows where the swipe is heading", "Updates", titleText())
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/home_swipe_mid_drag.png")

        // Finger held still: the pill stays with it and doesn't spring ahead to Updates.
        composeRule.mainClock.advanceTimeBy(400)
        assertEquals(livePos, chrome!!.livePagerPosition()!!, 0.0001f)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/home_swipe_held.png")

        // Let go: it settles on Updates and the live position stops.
        pager.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(1_500)
        assertEquals(1, settledPage)
        assertEquals("Updates", titleText())
        assertNull(chrome!!.livePagerPosition())
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/home_swipe_settled.png")
    }

    @Test
    fun aShortDragThatSnapsBackKeepsTheOldTitle() {
        RuntimeEnvironment.setQualifiers("en-w360dp-h640dp-xxhdpi")
        var settledPage = -1
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = androidx.compose.ui.platform.LocalContext.current.assets
            ) {
                val pagerState = rememberPagerState(pageCount = { tabOrder.size })
                val c = rememberHomePagerChrome(pagerState, tabOrder)
                settledPage = pagerState.settledPage
                val chromeTab by c.chromeTab
                Column(Modifier.fillMaxSize()) {
                    Text(titles.getValue(chromeTab), modifier = Modifier.testTag("title"))
                    HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).fillMaxWidth().testTag("pager")) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(300)
        val pager = composeRule.onNodeWithTag("pager")
        pager.performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-width * 0.1f, 0f))
        }
        composeRule.mainClock.advanceTimeBy(64)
        assertEquals("a small nudge doesn't flip the title", "Chats", titleText())
        // Hold still before lifting, so it's a slow drag and not a flick (a flick turns the page).
        pager.performTouchInput {
            moveBy(androidx.compose.ui.geometry.Offset(-1f, 0f), delayMillis = 300)
            up()
        }
        composeRule.mainClock.advanceTimeBy(1_500)
        assertEquals(0, settledPage)
        assertEquals("Chats", titleText())
    }

    private fun titleText(): String =
        composeRule.onNodeWithTag("title").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
}
