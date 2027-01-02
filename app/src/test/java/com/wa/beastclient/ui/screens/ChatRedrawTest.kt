@file:OptIn(InternalComposeTracingApi::class)

package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.MessageReactionEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Counts what redraws in a real group chat. Only the part that changed may. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-xhdpi")
class ChatRedrawTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val dao get() = WaUiDatabase.getInstance(app).waDao()
    private val now = System.currentTimeMillis()

    private val drawn = mutableMapOf<String, Int>()
    private var counting = false
    private lateinit var ui: ChatScreenState

    @Before
    fun openChat() {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = counting
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                drawn.merge(info.substringBefore(" (").substringAfterLast('.'), 1, Int::plus)
            }

            override fun traceEventEnd() = Unit
        })
        runBlocking(Dispatchers.IO) {
            WaUiDatabase.getInstance(app).clearAllTables()
            dao.upsertChat(ChatEntity(jid = GROUP, name = "Trip", isGroup = true, lastMessageTimestamp = now, lastMessagePreview = ""))
            dao.upsertChat(ChatEntity(jid = person(40), name = "Omar", lastMessageTimestamp = now - 1, lastMessagePreview = ""))
            repeat(60) { i -> dao.upsertMessage(message(i)) }
        }
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { GlobalStealthConfig(ghostPresence = false) }
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
                ui = rememberChatScreenState(GROUP, viewModel)
                ChatScreen(chatJid = GROUP, viewModel = viewModel, onBack = {}, ui = ui)
            }
        }
        composeRule.waitUntil("the chat never showed up", 10_000) {
            composeRule.onAllNodesWithText("Message 59.", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    @After
    fun stopCounting() {
        counting = false
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
    }

    private fun person(i: Int) = "1555020${2000 + i}@s.whatsapp.net"

    /** Two in a row from each person. */
    private fun message(i: Int) = MessageEntity(
        id = "m$i", chatJid = GROUP, senderJid = person(i / 2 % 5), senderName = "Person ${i / 2 % 5}", isFromMe = false,
        timestamp = now - (60 - i) * 60_000L, body = "Message $i.", deliveryStatus = "READ"
    )

    /** The lists wait a moment to gather changes, so give them real time as well as frames. */
    private fun settle() {
        repeat(8) {
            composeRule.waitForIdle()
            Thread.sleep(150)
        }
        composeRule.waitForIdle()
    }

    private fun countWhile(change: () -> Unit) {
        drawn.clear()
        counting = true
        change()
        settle()
        counting = false
    }

    private fun save(change: suspend () -> Unit) = runBlocking(Dispatchers.IO) { change() }

    private fun times(name: String) = drawn[name] ?: 0

    private fun assertRedrawn(rows: Int, bubbles: Int) {
        assertEquals("rows, of $drawn", rows, times("MessageRowItem"))
        assertEquals("bubbles, of $drawn", bubbles, times("MessageBubble"))
        assertEquals("the screen around them, of $drawn", 0, times("ChatScreen") + times("ChatLayout") + times("MessageList"))
    }

    @Test
    fun aMessageInAnotherChatRedrawsNothingHere() {
        countWhile {
            save { dao.upsertChat(ChatEntity(jid = person(40), name = "Omar", lastMessageTimestamp = now, lastMessagePreview = "Hi!", unreadCount = 1)) }
        }
        assertRedrawn(rows = 0, bubbles = 0)
    }

    @Test
    fun savingAnotherContactRedrawsNothing() {
        countWhile { save { dao.upsertContacts(listOf(ContactEntity(jid = person(41), name = "Someone else", isSaved = true))) } }
        assertRedrawn(rows = 0, bubbles = 0)
    }

    /** The names are looked up again in the background, and only hers turned out different. */
    @Test
    fun savingSomeoneWhoWroteHereRedrawsOnlyTheirBubbles() {
        countWhile { save { dao.upsertContacts(listOf(ContactEntity(jid = person(3), name = "Sara", isSaved = true))) } }
        assertTrue(composeRule.onAllNodesWithText("Sara", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        val theirs = (0..59).count { it / 2 % 5 == 3 && isOnScreen("Message $it.") }
        assertTrue("she has bubbles on screen", theirs > 0)
        assertRedrawn(rows = 0, bubbles = theirs)
    }

    private fun isOnScreen(text: String) = composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Its own row, and the one above it, which isn't the last of its run anymore. */
    @Test
    fun aNewMessageRedrawsItsNeighbourAtMost() {
        countWhile { save { dao.upsertMessage(message(60).copy(senderJid = person(4), senderName = "Person 4", timestamp = now)) } }
        assertEquals("rows, of $drawn", 2, times("MessageRowItem"))
        assertEquals("bubbles, of $drawn", 2, times("MessageBubble"))
    }

    @Test
    fun aReactionRedrawsItsOwnBubble() {
        countWhile { save { dao.upsertReaction(MessageReactionEntity(messageId = "m59", actor = person(1), emoji = "❤️", updatedAt = now)) } }
        assertRedrawn(rows = 0, bubbles = 1)
    }

    @Test
    fun typingRedrawsNoBubble() {
        countWhile { composeRule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Hello") }
        assertRedrawn(rows = 0, bubbles = 0)
    }

    /** The blur behind the message bar grows with it, but isn't built again for every step of the way. */
    @Test
    fun openingTheAttachTrayRedrawsNoBubbleThatWasThere() {
        val before = (0..59).count { isOnScreen("Message $it.") }
        countWhile { composeRule.runOnUiThread { ui.showAttachTray = true } }
        assertEquals("the edge, of $drawn", 0, times("SoftGlassBarEdge"))
        assertTrue("$before bubbles were there, of $drawn", times("MessageBubble") < before / 2)
    }

    /** Where a bubble is gets looked up now and for this one only, for the menu that opens beside it. */
    @Test
    fun aLongPressOpensTheMenuWithoutRedrawingBubbles() {
        countWhile { composeRule.onAllNodesWithText("Message 57.", substring = true).onFirst().performTouchInput { longClick() } }
        assertEquals("m57", ui.actionMenuTarget?.id)
        assertRedrawn(rows = 0, bubbles = 0)
        countWhile { composeRule.runOnUiThread { ui.actionMenuTarget = null } }
        assertRedrawn(rows = 0, bubbles = 0)
    }

    private companion object {
        const val GROUP = "120363000000000001@g.us"
    }
}
