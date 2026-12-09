package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * #623: on a 500-line message, "Read more" keeps opening the next part on every tap until the
 * whole text shows. Taps go through the real touch path, inside the bottom-anchored chat list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReadMoreStepsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val cowText = "Cow - Part 1 (Lines 1-500)\n\n" +
        (1..500).joinToString("\n") { "$it. Cows are gentle animals that live on farms." }

    private lateinit var opened: SnapshotStateMap<String, Int>
    private lateinit var listState: LazyListState

    private fun shownText(): String {
        val node = composeRule.onNode(hasText("Cow - Part 1", substring = true)).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.text.text
    }

    private fun tapReadMore() {
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(0) } }
        composeRule.waitForIdle()
        val textNode = composeRule.onNode(hasText("Cow - Part 1", substring = true))
        val results = mutableListOf<TextLayoutResult>()
        textNode.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.first()
        val at = layout.layoutInput.text.text.lastIndexOf("Read more")
        assertTrue("Read more is shown", at >= 0)
        val box = layout.getBoundingBox(at + 2)
        // Touch input counts from the node's visible part; the text may start above the screen.
        val node = textNode.fetchSemanticsNode()
        val hidden = node.positionInRoot - node.boundsInRoot.topLeft
        textNode.performTouchInput { click(box.center + hidden) }
        composeRule.waitForIdle()
    }

    @Test
    fun everyTapOpensMoreUntilTheWholeTextShows() {
        RuntimeEnvironment.setQualifiers("en-w393dp-h852dp-xxhdpi")
        val msg = MessageEntity(
            id = "cow",
            chatJid = "1@s.whatsapp.net",
            senderJid = "me@s.whatsapp.net",
            isFromMe = true,
            timestamp = 1_764_870_000_000L,
            body = cowText,
            msgType = "TEXT"
        )
        composeRule.setContent {
            opened = remember { mutableStateMapOf() }
            listState = rememberLazyListState()
            val readMore = remember {
                ReadMoreState(
                    openedSteps = { opened[it] ?: 0 },
                    expand = { opened[it] = (opened[it] ?: 0) + 1 },
                    canCollapse = { true }
                )
            }
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                CompositionLocalProvider(LocalReadMore provides readMore) {
                    LazyColumn(state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize()) {
                        item(key = msg.id) {
                            Box(Modifier.fillMaxWidth().padding(8.dp)) {
                                Box(Modifier.widthIn(max = 320.dp).padding(horizontal = 9.dp, vertical = 6.dp)) {
                                    InlineTimestampMessage(msg = msg)
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        var lastLength = shownText().length
        var taps = 0
        while (shownText().contains("Read more")) {
            tapReadMore()
            taps++
            assertEquals("tap $taps is counted", taps, opened["cow"] ?: 0)
            val now = shownText().length
            assertTrue("tap $taps opens more ($lastLength -> $now)", now > lastLength)
            lastLength = now
            assertTrue("stops after a sane number of taps", taps < 15)
        }
        assertTrue(shownText().contains("500. Cows are gentle"))
        assertTrue("needed several steps, like WhatsApp", taps >= 3)
    }
}
