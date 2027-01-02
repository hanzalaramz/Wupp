package com.wa.beastclient.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.R
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.saveForScreen
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import java.io.File
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.rules.TestName
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The chat's harder cases: photos of every kind (sent, bright, captioned, forwarded, an album),
 * a message being written in Classic Flat Style, and a small phone with big text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ChatLookStatesScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val testName = TestName()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var ui: ChatScreenState

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun tearDown() = StealthMatrixManager.updateConfig { GlobalStealthConfig() }

    private fun photo(name: String, w: Int, h: Int, color: Int): String {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(color)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFF5B8DB8.toInt() }
        canvas.drawCircle(w * 0.5f, h * 0.4f, minOf(w, h) * 0.22f, paint)
        val file = File(folder.root, "$name.png")
        bitmap.saveForScreen(file)
        return file.path
    }

    private fun msg(id: String, fromMe: Boolean, type: String = "TEXT", body: String = "", sender: String = SARA, name: String = "Sara") =
        MessageEntity(
            id = id, chatJid = CHAT, senderJid = if (fromMe) ME else sender, senderName = if (fromMe) "" else name,
            isFromMe = fromMe, timestamp = NOON, body = body, msgType = type, deliveryStatus = "READ"
        )

    private fun MessageEntity.withPhoto(name: String, w: Int, h: Int, color: Int) =
        copy(mediaWidth = w, mediaHeight = h, localMediaPath = photo(name, w, h, color))

    private fun open(
        qualifiers: String,
        config: GlobalStealthConfig,
        messages: List<MessageEntity>,
        theme: WuppThemeMode = WuppThemeMode.DARK,
        fontScale: Float = 1f,
        group: Boolean = false,
        // Two minutes apart, so photos in a row don't become an album.
        gapMs: Long = 120_000L
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { config }
        // The tests share one database, so each gets a chat of its own.
        val chat = if (group) GROUP else "1555010${1000 + Math.floorMod(testName.methodName.hashCode(), 9000)}@s.whatsapp.net"
        runBlocking {
            val dao = WaUiDatabase.getInstance(app).waDao()
            dao.upsertChat(
                ChatEntity(
                    jid = chat, name = if (group) "Weekend trip" else "Sara", isGroup = group,
                    lastMessageTimestamp = NOON, lastMessagePreview = ""
                )
            )
            messages.forEachIndexed { i, m ->
                dao.upsertMessage(
                    m.copy(
                        id = "$chat/${m.id}", chatJid = chat, timestamp = m.timestamp + i * gapMs,
                        senderJid = if (m.senderJid == SARA) SARA.takeIf { group } ?: chat else m.senderJid
                    )
                )
            }
        }
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = theme, assetManager = LocalContext.current.assets) {
                ui = rememberChatScreenState(chat, viewModel)
                ChatScreen(chatJid = chat, viewModel = viewModel, onBack = {}, ui = ui)
            }
        }
        composeRule.waitUntil("the chat never showed up", 10_000) {
            composeRule.onAllNodesWithText("last one", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    private fun settle() = repeat(5) {
        composeRule.waitForIdle()
        Thread.sleep(150)
    }

    private fun shot(name: String) = composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/chat_look_$name.png")

    @Test
    fun photosOfEveryKind() {
        open(
            "en-w411dp-h1700dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            listOf(
                msg("waiting", false, "IMAGE").copy(mediaWidth = 900, mediaHeight = 400),
                msg("bright", false, "IMAGE").withPhoto("bright", 900, 600, 0xFFF7F7F7.toInt()),
                msg("mine", true, "IMAGE").withPhoto("mine", 900, 600, 0xFF2E3B2F.toInt()),
                msg("caption", false, "IMAGE", body = "With a few words under it").withPhoto("caption", 900, 600, 0xFF3A2E3B.toInt()),
                msg("forwarded", true, "IMAGE").withPhoto("forwarded", 900, 600, 0xFF2E333B.toInt()).copy(isForwarded = true),
                msg("end", false, body = "last one")
            )
        )
        shot("photos")
    }

    @Test
    fun albums() {
        fun photos(prefix: String, count: Int, fromMe: Boolean) = List(count) { i ->
            msg("$prefix$i", fromMe, "IMAGE").withPhoto("$prefix$i", 600, 600, if (i % 2 == 0) 0xFF2E333B.toInt() else 0xFF3A2E3B.toInt())
                .copy(albumParentId = prefix)
        }
        open(
            "en-w411dp-h1000dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            photos("in", 5, fromMe = false) + photos("out", 3, fromMe = true) + msg("end", false, body = "last one"),
            gapMs = 1_000L
        )
        shot("albums")
    }

    /** Drawn by hand in this style, so it has no label of its own for a screen reader. */
    @Test
    fun theStickerButtonSaysWhatItIs() {
        open(
            "en-w411dp-h700dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = false),
            listOf(msg("end", false, body = "last one"))
        )
        composeRule.onNodeWithContentDescription("Sticker").assertIsDisplayed()
    }

    @Test
    fun waitingPhotoInLight() {
        open(
            "en-w411dp-h700dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            listOf(
                msg("waiting", false, "IMAGE").copy(mediaWidth = 900, mediaHeight = 500),
                msg("video", true, "VIDEO").copy(mediaWidth = 900, mediaHeight = 500, durationSec = 65),
                msg("end", false, body = "last one")
            ),
            theme = WuppThemeMode.LIGHT
        )
        shot("waiting_light")
    }

    @Test
    fun groupPhotosAndVoice() {
        val sound = File(folder.root, "voice.ogg").apply { writeBytes(ByteArray(64) { 1 }) }.path
        val omar = "15550100002@s.whatsapp.net"
        open(
            "en-w411dp-h1100dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            listOf(
                msg("g1", false, "IMAGE").withPhoto("g1", 900, 600, 0xFF2E333B.toInt()),
                msg("g2", false, "PTT", sender = omar, name = "Omar").copy(durationSec = 12, localMediaPath = sound),
                msg("g3", true, "PTT").copy(durationSec = 8, localMediaPath = sound),
                msg("g4", false, body = "last one", sender = omar, name = "Omar")
            ),
            group = true
        )
        shot("group")
    }

    /** One arrowhead for a message passed on once, two for "Forwarded many times". */
    @Test
    fun forwardedLabels() {
        open(
            "en-w411dp-h500dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            listOf(
                msg("once", false, body = "Passed on once").copy(isForwarded = true, forwardingScore = 1),
                msg("many", true, body = "Passed on a lot").copy(isForwarded = true, forwardingScore = 7),
                msg("end", false, body = "last one")
            )
        )
        composeRule.onNodeWithText(app.getString(R.string.chat_forwarded)).assertExists()
        composeRule.onNodeWithText(app.getString(R.string.chat_forwarded_many_times)).assertExists()
        shot("forwarded")
    }

    @Test
    fun writingInClassicStyle() {
        open(
            "en-w411dp-h500dp-420dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            listOf(msg("end", false, body = "last one"))
        )
        val camera = app.getString(R.string.chat_camera_photo_or_video)
        composeRule.onNodeWithContentDescription(camera).assertIsDisplayed()
        val empty = composeRule.onNodeWithContentDescription(app.getString(R.string.chat_attach)).getBoundsInRoot()
        val text = "A longer message that needs more than one line in the box"
        composeRule.runOnIdle {
            ui.replyTarget = msg("end", false, body = "last one")
            ui.draftValue = TextFieldValue(text, TextRange(text.length))
        }
        settle()
        // The camera makes room: attach slides to the end of the box, and the mic becomes send.
        assertTrue(composeRule.onAllNodesWithContentDescription(camera).fetchSemanticsNodes().isEmpty())
        val attach = composeRule.onNodeWithContentDescription(app.getString(R.string.chat_attach)).getBoundsInRoot()
        assertEquals(empty.left.value + 48f, attach.left.value, 1f)
        val send = composeRule.onNodeWithContentDescription(app.getString(R.string.chat_sticker_send)).getBoundsInRoot()
        assertEquals("attach stays beside the last line", send.bottom.value - 12f, attach.bottom.value, 14f)
        shot("writing")
    }

    @Test
    fun smallPhoneWithBigText() {
        val sound = File(folder.root, "voice.ogg").apply { writeBytes(ByteArray(64) { 1 }) }.path
        open(
            "en-w320dp-h640dp-320dpi", GlobalStealthConfig(ghostPresence = false, classicFlatLook = true),
            listOf(
                msg("wide", false, "IMAGE").withPhoto("wide", 1200, 600, 0xFF2E333B.toInt()),
                msg("v1", false, "PTT").copy(durationSec = 36, localMediaPath = sound),
                msg("v2", true, "PTT").copy(durationSec = 36, localMediaPath = sound),
                msg("t", true, body = "Short"),
                msg("end", false, body = "last one")
            ),
            fontScale = 1.3f
        )
        // Nothing falls off the side of the screen.
        val width = composeRule.onRoot().getBoundsInRoot().right
        listOf(R.string.chat_record_voice_note, R.string.full_screen_status_viewer_more, R.string.chat_forward_media).forEach { id ->
            val b = composeRule.onNodeWithContentDescription(app.getString(id)).getBoundsInRoot()
            assertTrue("${app.getString(id)} ends at ${b.right} of $width", b.right <= width)
        }
        shot("small_phone")
    }

    private companion object {
        const val SARA = "15550100001@s.whatsapp.net"
        const val CHAT = SARA
        const val GROUP = "120363000000000001@g.us"
        const val ME = "15550100009@s.whatsapp.net"
        const val NOON = 1_798_376_400_000L
    }
}
