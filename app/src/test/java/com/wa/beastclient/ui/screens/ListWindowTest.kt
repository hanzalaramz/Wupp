@file:OptIn(InternalComposeTracingApi::class)

package com.wa.beastclient.ui.screens

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.wa.beastclient.R
import com.wa.beastclient.core.service.ReadReceiptBatcher
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.data.media.StickerSoundPlayer
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild

/** Rows are ready before a fast swipe reaches them, and a row built early does nothing yet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-xhdpi")
class ListWindowTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val dao get() = WaUiDatabase.getInstance(app).waDao()
    private val now = System.currentTimeMillis()

    /** Rows built between frames, and rows a frame had to wait for. */
    private val early = mutableListOf<String>()
    private val late = mutableListOf<String>()

    @Before
    fun setUp() {
        // Compose only builds rows ahead when it thinks it runs on a phone.
        ShadowBuild.setFingerprint("phone")
        setTimePerFrame(TimeUnit.SECONDS.toNanos(10))
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                if (ROWS.none { ".$it (" in info }) return
                val ahead = Throwable().stackTrace.any { "PrefetchScheduler" in it.className }
                (if (ahead) early else late) += info
            }

            override fun traceEventEnd() = Unit
        })
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { GlobalStealthConfig(ghostPresence = false) }
    }

    @After
    fun tearDown() {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = false
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) = Unit
            override fun traceEventEnd() = Unit
        })
        setTimePerFrame(0L)
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        WaRealtimeService.activeChatJid.value = null
        WaRealtimeService.isUiForeground = false
    }

    /**
     * Compose measures with the real clock how much it can still build in a frame. A busy build
     * machine would get less done than a quiet one, so every frame here has time to spare. With 0
     * Compose works it out again.
     */
    private fun setTimePerFrame(nanos: Long) {
        Class.forName("androidx.compose.foundation.lazy.layout.AndroidPrefetchScheduler")
            .getDeclaredField("frameIntervalNs").apply { isAccessible = true }.setLong(null, nanos)
    }

    private fun person(i: Int) = "1555020${2000 + i}@s.whatsapp.net"

    private fun message(i: Int, count: Int, type: String = "TEXT", seconds: Int = 0) = MessageEntity(
        id = "m$i", chatJid = GROUP, senderJid = person(i / 2 % 5), senderName = "Person ${i / 2 % 5}", isFromMe = false,
        timestamp = now - (count - i) * 60_000L, body = if (type == "TEXT") "Message $i." else "", msgType = type,
        durationSec = seconds, deliveryStatus = "DELIVERED"
    )

    private fun openChat(messages: List<MessageEntity>) {
        runBlocking(Dispatchers.IO) {
            WaUiDatabase.getInstance(app).clearAllTables()
            dao.upsertChat(ChatEntity(jid = GROUP, name = "Trip", isGroup = true, lastMessageTimestamp = now, lastMessagePreview = ""))
            messages.forEach { dao.upsertMessage(it) }
        }
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
                ChatScreen(chatJid = GROUP, viewModel = viewModel, onBack = {}, ui = rememberChatScreenState(GROUP, viewModel))
            }
        }
        composeRule.waitUntil("the chat never showed up", 10_000) {
            composeRule.onAllNodesWithText("Message ${messages.size - 1}.", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        rest()
    }

    /** The database answers in real time. */
    private fun rest() {
        repeat(6) {
            composeRule.waitForIdle()
            Thread.sleep(100)
        }
        composeRule.waitForIdle()
    }

    /** One frame, and the spare time after it. */
    private fun frame() {
        composeRule.mainClock.advanceTimeByFrame()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
    }

    /** A fast swipe: the finger speeds up like a real one, then holds still before it lets go. */
    private fun swipe(up: Boolean) {
        early.clear()
        late.clear()
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput { down(Offset(centerX, if (up) 1400f else 300f)) }
        for (step in listOf(8f, 25f, 50f, 90f, 140f, 200f, 260f, 300f, 300f, 300f)) {
            composeRule.onRoot().performTouchInput { moveBy(Offset(0f, if (up) -step else step)) }
            frame()
        }
        repeat(20) { frame() }
        composeRule.onRoot().performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
    }

    private fun assertAllReady() {
        assertTrue("nothing was built ahead", early.isNotEmpty())
        assertEquals("rows a frame had to wait for, next to ${early.size} built ahead", 0, late.size)
    }

    @Test
    fun aFastSwipeInAChatFindsItsRowsReady() {
        // One page of messages, so no row can wait for the database.
        openChat(List(60) { message(it, 60) })
        swipe(up = false)
        assertAllReady()
    }

    @Test
    fun aFastSwipeInTheChatListFindsItsRowsReady() {
        runBlocking(Dispatchers.IO) {
            WaUiDatabase.getInstance(app).clearAllTables()
            repeat(80) { i ->
                dao.upsertChat(ChatEntity(jid = person(i), name = "Chat $i", lastMessageTimestamp = now - i * 60_000L, lastMessagePreview = "Hello $i"))
            }
        }
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
                HomeScreen(viewModel = viewModel, onOpenChat = {})
            }
        }
        composeRule.waitUntil("the chats never showed up", 10_000) {
            composeRule.onAllNodesWithText("Chat 3").fetchSemanticsNodes().isNotEmpty()
        }
        rest()
        swipe(up = true)
        assertAllReady()
    }

    @Test
    fun aRowBuiltAheadOwesNoReadReceiptYet() {
        openChat(List(60) { message(it, 60) })
        WaRealtimeService.isUiForeground = true
        WaRealtimeService.activeChatJid.value = GROUP
        composeRule.mainClock.autoAdvance = false
        val shown = onScreen()
        val seen = mutableSetOf<String>()
        // A little scroll: some rows come in, and more are built above them.
        composeRule.onRoot().performTouchInput { down(center) }
        repeat(5) {
            composeRule.onRoot().performTouchInput { moveBy(Offset(0f, 60f)) }
            frame()
        }
        repeat(120) {
            frame()
            seen += seenMessages()
        }
        shown += onScreen()
        assertTrue("no row was built ahead of the screen", early.size + late.size > shown.size)
        assertTrue("nothing was reported as seen", seen.isNotEmpty())
        assertEquals("seen without being on screen", emptySet<String>(), seen - shown)
    }

    @Test
    fun aStickerSoundStopsWhenItsBubbleLeavesTheScreen() {
        openChat(List(60) { if (it == 50) message(it, 60, type = "STICKER", seconds = 2) else message(it, 60) })
        markPlaying("m50")
        composeRule.waitForIdle()
        val speaker = app.getString(R.string.chat_sticker_sound_stop)
        composeRule.onNodeWithContentDescription(speaker).assertIsDisplayed()

        // Just off the screen: the list still keeps the bubble, but it may not be heard.
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput { down(Offset(centerX, 300f)) }
        var framesOffScreen = 0
        while (framesOffScreen < 3) {
            composeRule.onRoot().performTouchInput { moveBy(Offset(0f, 60f)) }
            frame()
            val button = composeRule.onAllNodesWithContentDescription(speaker).fetchSemanticsNodes()
            if (button.none { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0f }) framesOffScreen++
        }
        assertNull(StickerSoundPlayer.playingId.value)
    }

    /** A test has no working audio decoder, so the sound is only marked as playing. */
    @Suppress("UNCHECKED_CAST")
    private fun markPlaying(id: String) {
        val playing = StickerSoundPlayer::class.java.getDeclaredField("_playingId").apply { isAccessible = true }.get(null)
        (playing as MutableStateFlow<String?>).value = id
    }

    private fun onScreen(): MutableSet<String> = (0 until 120).filter { i ->
        composeRule.onAllNodesWithText("Message $i.", substring = true).fetchSemanticsNodes()
            .any { it.boundsInRoot.height > 0f && it.layoutInfo.isPlaced }
    }.mapTo(mutableSetOf()) { "m$it" }

    @Suppress("UNCHECKED_CAST")
    private fun seenMessages(): Set<String> =
        (ReadReceiptBatcher::class.java.getDeclaredField("rememberedIds").apply { isAccessible = true }.get(null) as Set<String>)
            .filterTo(mutableSetOf()) { it.startsWith("m") }

    private companion object {
        const val GROUP = "120363000000000001@g.us"
        val ROWS = listOf("MessageRowItem", "ChatListRow")
    }
}
