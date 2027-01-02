@file:OptIn(InternalComposeTracingApi::class)

package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Counts what redraws on the real Home screen. Only the part that changed may. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-xhdpi")
class HomeRedrawTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val dao get() = WaUiDatabase.getInstance(app).waDao()
    private val now = System.currentTimeMillis()

    private val drawn = mutableMapOf<String, Int>()
    private var counting = false

    @Before
    fun openHome() {
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = counting
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                drawn.merge(info.substringBefore(" (").substringAfterLast('.'), 1, Int::plus)
            }

            override fun traceEventEnd() = Unit
        })
        runBlocking(Dispatchers.IO) {
            WaUiDatabase.getInstance(app).clearAllTables()
            repeat(40) { i ->
                dao.upsertChat(
                    ChatEntity(
                        jid = jid(i), name = "Person $i",
                        lastMessageTimestamp = now - i * 3_600_000L, lastMessagePreview = "Message $i"
                    )
                )
            }
        }
        StealthMatrixManager.init(app)
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
                HomeScreen(viewModel = viewModel, onOpenChat = {})
            }
        }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("Person 3").fetchSemanticsNodes().isNotEmpty() }
        settle()
    }

    @After
    fun stopCounting() {
        counting = false
    }

    private fun jid(i: Int) = "1555020${1000 + i}@s.whatsapp.net"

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

    private fun times(name: String) = drawn[name] ?: 0

    @Test
    fun aNewMessageRedrawsItsOwnRowOnly() {
        countWhile {
            runBlocking(Dispatchers.IO) {
                dao.upsertChat(ChatEntity(jid = jid(3), name = "Person 3", lastMessageTimestamp = now, lastMessagePreview = "Hi!", unreadCount = 1))
            }
        }
        assertEquals(drawn.toString(), 1, times("ChatListRow"))
        assertEquals(drawn.toString(), 0, times("HomeScreen") + times("HomeFrame") + times("HomeDialogs"))
    }

    @Test
    fun savingAContactRedrawsNoOtherRow() {
        countWhile {
            runBlocking(Dispatchers.IO) {
                dao.upsertContacts(listOf(ContactEntity(jid = "15550209999@s.whatsapp.net", name = "Someone else", isSaved = true)))
            }
        }
        assertEquals(drawn.toString(), 0, times("ChatListRow") + times("HomeScreen") + times("HomeFrame") + times("HomeDialogs"))
    }

    @Test
    fun openingTheMenuRedrawsNoRow() {
        countWhile { composeRule.onNodeWithContentDescription("Menu").performClick() }
        assertEquals(drawn.toString(), 0, times("ChatListRow") + times("HomeScreen") + times("HomeFrame") + times("HomeDialogs"))
    }
}
