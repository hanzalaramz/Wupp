package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.core.shortcuts.AppShortcutManager.StaticShortcutAction
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.StatusEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.appearance.HomeAppearanceManager
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opens every tab, menu, bar and sheet of the real Home screen once, each on its own data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-xhdpi")
class HomeScreenPartsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var viewModel: MainViewModel
    private var tab by mutableIntStateOf(0)
    private var shortcut by mutableStateOf<StaticShortcutAction?>(null)

    @Before
    fun setUp() {
        runBlocking(Dispatchers.IO) { WaUiDatabase.getInstance(app).clearAllTables() }
        runBlocking { seed() }
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { it.copy(separateGroupsAndChats = true, separateChannelsTab = true) }
        viewModel = offlineMainViewModel(app)
    }

    @After
    fun tearDown() {
        StealthMatrixManager.updateConfig { it.copy(separateGroupsAndChats = false, separateChannelsTab = false) }
        HomeAppearanceManager.update { it.copy(hiddenNavTabs = emptySet()) }
    }

    private suspend fun seed() {
        val dao = WaUiDatabase.getInstance(app).waDao()
        val day = 86_400_000L
        val now = System.currentTimeMillis() - 3 * day
        fun chat(jid: String, name: String, n: Int, text: String) =
            ChatEntity(jid = jid, name = name, lastMessageTimestamp = now - n * day, lastMessagePreview = text, isGroup = jid.endsWith("@g.us"))
        dao.upsertChat(chat(SARA, "Sara Malik", 0, "See you at 7").copy(unreadCount = 2))
        dao.upsertChat(chat(OMAR, "Omar", 1, "Thanks!").copy(isPinned = true, lastMessageFromMe = true, lastMessageStatus = "READ"))
        dao.upsertChat(chat("15550100003@s.whatsapp.net", "Lina", 2, "📷 Photo").copy(isMuted = true))
        dao.upsertChat(chat(FAMILY, "Family", 1, "Dinner on Sunday").copy(unreadCount = 4))
        dao.upsertChat(chat("120363000000000002@g.us", "Book club", 9, "Who's in?").copy(isArchived = true))
        dao.upsertChat(chat("120363000000000009@newsletter", "Daily News", 2, "Morning update").copy(aboutText = "News"))
        listOf(SARA to "See you at 7", OMAR to "Thanks!").forEachIndexed { i, (jid, text) ->
            dao.upsertMessage(
                MessageEntity(id = "h$i", chatJid = jid, senderJid = jid, senderName = "Sara Malik", timestamp = now, body = text, deliveryStatus = "READ")
            )
        }
        dao.upsertMessage(
            MessageEntity(
                id = "gone", chatJid = SARA, senderJid = SARA, senderName = "Sara Malik", timestamp = now - day,
                body = "Never mind", deliveryStatus = "READ", isDeletedBySender = true, deletedAt = now
            )
        )
        dao.upsertStatus(
            StatusEntity(id = "st1", senderJid = SARA, senderName = "Sara Malik", timestamp = System.currentTimeMillis() - 60_000L, caption = "Hello all")
        )
        dao.upsertMessage(
            MessageEntity(id = "c1", chatJid = OMAR, senderJid = OMAR, senderName = "Omar", timestamp = now - day, body = "Missed voice call", msgType = "CALL")
        )
    }

    private fun open() {
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
                HomeScreen(
                    viewModel = viewModel,
                    onOpenChat = {},
                    currentTab = tab,
                    onSelectTab = { tab = it },
                    pendingShortcutAction = shortcut,
                    onShortcutActionConsumed = { shortcut = null }
                )
            }
        }
        waitFor("Sara Malik")
    }

    private fun waitFor(text: String) = composeRule.waitUntil("'$text' never showed up", 10_000) {
        composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun SemanticsNodeInteraction.tap() = performTouchInput { click() }

    private fun tapText(text: String) = composeRule.onAllNodesWithText(text).onFirst().tap()

    private fun tapButton(label: String) = composeRule.onAllNodesWithContentDescription(label).onFirst().tap()

    private fun menu(item: String) {
        tapButton("Menu")
        waitFor("Scheduled messages")
        tapText(item)
        composeRule.waitForIdle()
    }

    private fun shoot(name: String) {
        repeat(3) {
            composeRule.waitForIdle()
            Thread.sleep(80)
        }
        composeRule.waitForIdle()
        capture(name)
    }

    /** What's on the screen, as text, plus a picture when no menu or sheet is up (the test can't draw glass over another window). */
    private fun capture(name: String) {
        val windows = composeRule.onAllNodes(isRoot())
        val count = windows.fetchSemanticsNodes().size
        File("build/outputs/roborazzi").mkdirs()
        File("build/outputs/roborazzi/home_parts_$name.txt")
            .writeText((0 until count).joinToString("\n\n") { windows[it].printToString(maxDepth = 60) })
        if (count == 1) windows[0].captureRoboImage("build/outputs/roborazzi/home_parts_$name.png")
    }

    @Test
    fun everyTab() {
        open()
        shoot("tab_chats")
        listOf(4 to "Family", 1 to "Sara Malik", 6 to "Daily News", 2 to "Communities", 5 to "Omar", 3 to "Settings").forEach { (id, text) ->
            composeRule.runOnIdle { tab = id }
            waitFor(text)
            shoot("tab_$id")
        }
    }

    @Test
    fun theMenuAndTheScreensItOpens() {
        open()
        tapButton("Menu")
        waitFor("Scheduled messages")
        shoot("menu")
        tapText("Archived")
        waitFor("Archived")
        shoot("archived")
        composeRule.runOnIdle { viewModel.closeArchivedScreen() }
        composeRule.waitForIdle()
        menu("Scheduled messages")
        shoot("scheduled")
    }

    @Test
    fun linkedDevices() {
        open()
        tapButton("Menu")
        waitFor("Linked devices")
        // Its spinner never stops, so the clock is moved by hand.
        composeRule.mainClock.autoAdvance = false
        tapText("Linked devices")
        composeRule.mainClock.advanceTimeBy(1_000)
        capture("linked")
    }

    @Test
    fun homeAppearance() {
        open()
        tapButton("Menu")
        waitFor("Home appearance")
        composeRule.onAllNodesWithText("Home appearance", substring = true).onFirst().tap()
        shoot("appearance")
    }

    @Test
    fun selectingChats() {
        open()
        composeRule.onAllNodesWithText("Sara Malik").onFirst().performTouchInput { longClick() }
        waitFor("1 selected")
        waitFor("Mute notifications")
        shoot("row_menu")
        tapText("Omar")
        waitFor("2 selected")
        shoot("two_selected")
        tapButton("More actions")
        waitFor("Select all")
        shoot("selection_menu")
        tapText("Select all")
        waitFor("3 selected")
        tapButton("Delete locally")
        waitFor("Delete")
        shoot("delete")
    }

    @Test
    fun aHiddenSettingsTabOpensAsItsOwnScreen() {
        HomeAppearanceManager.update { it.copy(hiddenNavTabs = setOf(3)) }
        open()
        composeRule.runOnIdle { shortcut = StaticShortcutAction.SETTINGS }
        waitFor("Settings")
        shoot("settings_screen")
        composeRule.onAllNodesWithContentDescription("Back").onFirst().tap()
        waitFor("Sara Malik")
        shoot("settings_closed")
    }

    @Test
    fun theNewChatPage() {
        open()
        composeRule.runOnIdle { shortcut = StaticShortcutAction.NEW_CHAT }
        shoot("new_chat")
    }

    @Test
    fun aStatus() {
        open()
        composeRule.runOnIdle { tab = 1 }
        waitFor("Sara Malik")
        composeRule.mainClock.autoAdvance = false
        tapText("Sara Malik")
        composeRule.mainClock.advanceTimeBy(1_000)
        capture("status")
    }

    private companion object {
        const val SARA = "15550100001@s.whatsapp.net"
        const val OMAR = "15550100002@s.whatsapp.net"
        const val FAMILY = "120363000000000001@g.us"
    }
}
