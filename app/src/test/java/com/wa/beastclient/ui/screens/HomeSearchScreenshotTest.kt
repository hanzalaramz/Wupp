package com.wa.beastclient.ui.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of searching from the real Home screen: the bar tapped, then a word typed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-xhdpi")
class HomeSearchScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun waitFor(text: String) = composeRule.waitUntil("'$text' never showed up", 10_000) {
        composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun shoot(name: String) {
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val opened = mutableListOf<String>()
    private lateinit var viewModel: MainViewModel

    @Before
    fun startEmpty() = runBlocking(Dispatchers.IO) { WaUiDatabase.getInstance(app).clearAllTables() }

    private fun openHome(theme: WuppThemeMode) {
        runBlocking { seedSearchChats(WaUiDatabase.getInstance(app)) }
        StealthMatrixManager.init(app)
        viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = theme, assetManager = LocalContext.current.assets) {
                HomeScreen(viewModel = viewModel, onOpenChat = { opened += it })
            }
        }
        waitFor("Sara Malik")
    }

    private fun search(theme: WuppThemeMode, prefix: String) {
        openHome(theme)
        shoot("${prefix}_home")
        composeRule.onAllNodesWithText("Search chats or contacts…").onFirst().performClick()
        shoot("${prefix}_open")
        composeRule.onNode(hasSetTextAction() and isFocused()).performTextInput("dinner")
        waitFor("Dinner at my place")
        shoot("${prefix}_typed")
    }

    private fun tapSearchBar() = composeRule.onAllNodesWithText("Search chats or contacts…").onFirst().performClick()

    @Test
    fun theBarGlidesUpAndBackBringsItDown() {
        openHome(WuppThemeMode.DARK)
        composeRule.mainClock.autoAdvance = false
        tapSearchBar()
        listOf(64L, 48L, 64L).forEachIndexed { i, ms ->
            composeRule.mainClock.advanceTimeBy(ms)
            composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/search_motion_$i.png")
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.onNode(hasSetTextAction() and isFocused()).performTextInput("omar")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(5_000) { viewModel.homeSearch.request.value.query.isEmpty() }
        composeRule.onNodeWithText("Archived").assertIsDisplayed()
    }

    @Test
    fun tappingAMessageOpensItsChatAtThatMessageAndBackKeepsTheSearch() {
        openHome(WuppThemeMode.DARK)
        tapSearchBar()
        composeRule.onNode(hasSetTextAction() and isFocused()).performTextInput("bring the kids")
        waitFor("Family")
        composeRule.onNodeWithText("Family").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("120363000000000001@g.us"), opened)
        assertEquals("s3", viewModel.openAtMessageFor("120363000000000001@g.us"))
        assertTrue(viewModel.homeSearch.isOpen.value)
        // The chat shows up under "Recent searches" once the words are cleared.
        composeRule.onNodeWithContentDescription("Clear search").performClick()
        waitFor("Recent searches")
        composeRule.onNodeWithText("Family").assertIsDisplayed()
        composeRule.onNodeWithText("Clear all").performClick()
        composeRule.onNodeWithText("Recent searches").assertDoesNotExist()
    }

    @Test
    fun recentsAndPhotos() {
        runBlocking { seedSearchPhotos(WaUiDatabase.getInstance(app), folder.root) }
        openHome(WuppThemeMode.DARK)
        listOf("15550100001@s.whatsapp.net", "15550100002@s.whatsapp.net", "120363000000000001@g.us").forEach(viewModel::rememberSearchedChat)
        tapSearchBar()
        waitFor("Recent searches")
        shoot("search_recents")
        composeRule.onNodeWithText("Photos").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Photo thumbnail").fetchSemanticsNodes().size >= 5
        }
        Thread.sleep(500)
        shoot("search_photos")
        // Taking the filter away brings the chips back.
        composeRule.onNodeWithText("Photos").performClick()
        waitFor("Videos")
        viewModel.clearRecentSearches()
    }

    @Test
    @Config(qualifiers = "ar-w411dp-h891dp-xhdpi")
    fun searchArabic() {
        openHome(WuppThemeMode.DARK)
        listOf("15550100001@s.whatsapp.net", "15550100002@s.whatsapp.net").forEach(viewModel::rememberSearchedChat)
        composeRule.onAllNodesWithText("ابحث في الدردشات أو جهات الاتصال…").onFirst().performClick()
        waitFor("عمليات البحث الأخيرة")
        shoot("search_arabic")
        composeRule.onNode(hasSetTextAction() and isFocused()).performTextInput("dinner")
        waitFor("Omar")
        shoot("search_arabic_typed")
        viewModel.clearRecentSearches()
    }

    @Test
    fun searchDark() = search(WuppThemeMode.DARK, "search_dark")

    @Test
    fun searchLight() = search(WuppThemeMode.LIGHT, "search_light")
}

/** Made-up chats: a few people, a group, an archived group, and messages about dinner over some weeks. */
internal suspend fun seedSearchChats(db: WaUiDatabase) {
    val dao = db.waDao()
    val now = System.currentTimeMillis()
    val day = 86_400_000L
    val sara = "15550100001@s.whatsapp.net"
    val omar = "15550100002@s.whatsapp.net"
    val family = "120363000000000001@g.us"
    val club = "120363000000000002@g.us"
    dao.upsertChat(ChatEntity(jid = sara, name = "Sara Malik", lastMessageTimestamp = now - 60_000L, lastMessagePreview = "See you at 7", unreadCount = 2))
    dao.upsertChat(ChatEntity(jid = omar, name = "Omar", lastMessageTimestamp = now - 120_000L, lastMessagePreview = "Thanks!"))
    dao.upsertChat(ChatEntity(jid = family, name = "Family", isGroup = true, lastMessageTimestamp = now - day, lastMessagePreview = "Ok"))
    dao.upsertChat(
        ChatEntity(jid = club, name = "Dinner club", isGroup = true, isArchived = true, lastMessageTimestamp = now - 20 * day, lastMessagePreview = "Who's in?")
    )
    var n = 0
    suspend fun say(chat: String, who: String, text: String, ago: Long, mine: Boolean = false) = dao.upsertMessage(
        MessageEntity(
            id = "s${n++}", chatJid = chat, senderJid = if (mine) "me" else who, senderName = if (who == omar) "Omar" else "Sara Malik",
            isFromMe = mine, timestamp = now - ago, body = text, deliveryStatus = "READ"
        )
    )
    say(sara, sara, "See you at 7", 60_000L)
    say(omar, omar, "Thanks!", 120_000L)
    say(family, omar, "Ok", day)
    say(family, sara, "Dinner at my place this Sunday, bring the kids", 90 * 60_000L)
    say(sara, sara, "What should I bring for dinner?", day, mine = true)
    say(family, omar, "We still need to pick a day. Dinner on Friday works for me", 3 * day)
    say(club, sara, "Dinner was great, thank you all", 20 * day)
    repeat(9) { i -> say(omar, omar, "Dinner idea number ${i + 1}", (30 + i) * day) }
}

/** Plain colored pictures from two months. */
private suspend fun seedSearchPhotos(db: WaUiDatabase, dir: File) {
    val now = System.currentTimeMillis()
    val colors = listOf(0xFF4E8F8B, 0xFFC98A52, 0xFF6E7FB8, 0xFF8FA65A, 0xFFB5657A)
    colors.forEachIndexed { i, argb ->
        val file = File(dir, "p$i.png")
        val bitmap = Bitmap.createBitmap(90, 90, Bitmap.Config.ARGB_8888).apply { eraseColor(argb.toInt()) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        db.waDao().upsertMessage(
            MessageEntity(
                id = "photo$i", chatJid = "15550100002@s.whatsapp.net", senderJid = "15550100002@s.whatsapp.net",
                timestamp = now - (if (i < 2) i + 1 else 40 + i) * 86_400_000L, msgType = "IMAGE", localMediaPath = file.path
            )
        )
    }
}
