package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The page slides in, so what its very first frame says is on screen for a moment. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-xhdpi")
class ContactInfoOpeningTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun aContactOpensWithTheName() = opensWithTheName("15550100001@s.whatsapp.net", "Sara")

    @Test
    fun aGroupOpensWithTheName() = opensWithTheName("120363000000000001@g.us", "Weekend trip", group = true)

    @Test
    fun anArchivedChatOpensWithTheName() = opensWithTheName("15550100002@s.whatsapp.net", "Omar", archived = true)

    /** Someone from a group you never wrote to has no chat, only a contact. */
    @Test
    fun aSavedContactWithoutAChatShowsTheName() {
        StealthMatrixManager.init(app)
        val viewModel = offlineMainViewModel(app)
        runBlocking {
            WaUiDatabase.getInstance(app).waDao().upsertContacts(listOf(ContactEntity(jid = "15550100003@s.whatsapp.net", name = "Mina", isSaved = true)))
        }
        show("15550100003@s.whatsapp.net", viewModel)
        composeRule.waitUntil(10_000L) { composeRule.onAllNodesWithText("Mina").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun opensWithTheName(jid: String, name: String, group: Boolean = false, archived: Boolean = false) {
        StealthMatrixManager.init(app)
        val viewModel = offlineMainViewModel(app)
        runBlocking {
            WaUiDatabase.getInstance(app).waDao().upsertChat(
                ChatEntity(jid = jid, name = name, isGroup = group, isArchived = archived, lastMessageTimestamp = 1_000L)
            )
            // Home has loaded the list by the time anyone opens this page. Other tests use the same
            // database and IDs, so wait for this name and not just for a chat.
            val home = launch(Dispatchers.Default) { viewModel.allChats.collect { } }
            withTimeout(10_000L) { while (viewModel.cachedChat(jid)?.name != name) delay(20) }
            home.cancel()
        }

        composeRule.mainClock.autoAdvance = false
        show(jid, viewModel)

        assertTrue("No name yet", composeRule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty())
        if (group) assertEquals(0, composeRule.onAllNodesWithText(jid.substringBefore("@")).fetchSemanticsNodes().size)
    }

    private fun show(jid: String, viewModel: MainViewModel) = composeRule.setContent {
        WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
            ContactInfoScreen(chatJid = jid, viewModel = viewModel, onBack = {}, onOpenChat = {})
        }
    }
}
