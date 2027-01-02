package com.wa.beastclient.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.data.media.VoiceTranscriptState
import com.wa.beastclient.data.media.VoiceTranscriptionManager
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.sin

/**
 * A whole chat on a phone the size of the one WhatsApp was measured on (1080 px wide, 420 dpi):
 * voice messages, a tall photo and short texts, in glass and in Classic Flat Style. Pixels can be
 * compared one to one with a screenshot of the official app.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ChatLookScreenshotTest(private val name: String, private val theme: WuppThemeMode, private val flat: Boolean) {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = listOf(
            arrayOf("dark_glass", WuppThemeMode.DARK, false),
            arrayOf("dark_flat", WuppThemeMode.DARK, true),
            arrayOf("light_glass", WuppThemeMode.LIGHT, false),
            arrayOf("light_flat", WuppThemeMode.LIGHT, true),
            arrayOf("black_flat", WuppThemeMode.AMOLED, true),
            arrayOf("dark_flat_ar", WuppThemeMode.DARK, true)
        )

        private const val SARA = "15550100001@s.whatsapp.net"
        private const val NOON = 1_798_376_400_000L
    }

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val locale = if (name.endsWith("_ar")) "ar-ldrtl" else "en"
        RuntimeEnvironment.setQualifiers("$locale-w411dp-h914dp-420dpi")
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { GlobalStealthConfig(ghostPresence = false, classicFlatLook = flat) }
        transcriptsReady(true)
    }

    @After
    fun tearDown() {
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        transcriptsReady(false)
    }

    /** Shows the Transcribe row without downloading a speech model. */
    private fun transcriptsReady(ready: Boolean) {
        val field = VoiceTranscriptionManager::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val state = field.get(VoiceTranscriptionManager) as MutableStateFlow<VoiceTranscriptState>
        state.value = VoiceTranscriptState(enabled = ready, isModelDownloaded = ready)
    }

    private fun speech(seed: Int): String = List(64) { i ->
        val word = abs(sin((i + seed) * 0.55)) * abs(sin((i + seed) * 0.13 + 1.0))
        if ((i + seed) % 11 == 0) 0 else (20 + word * 80).toInt().coerceIn(0, 100)
    }.joinToString(",")

    /** A tall, dark night scene, the kind of photo whose edge shows every frame and shadow around it. */
    private fun photo(): String {
        val bitmap = Bitmap.createBitmap(450, 1000, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(0xFF1B2030.toInt())
        paint.color = 0xFFE8E2C8.toInt()
        canvas.drawCircle(310f, 210f, 62f, paint)
        for (i in 0 until 14) canvas.drawCircle((i * 97 % 430) + 10f, (i * 61 % 480) + 24f, 3.5f, paint)
        paint.color = 0xFF27304A.toInt()
        canvas.drawCircle(90f, 980f, 330f, paint)
        paint.color = 0xFF1F2740.toInt()
        canvas.drawCircle(400f, 1060f, 340f, paint)
        val file = File(folder.root, "photo.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.path
    }

    private fun msg(id: String, minute: Int, fromMe: Boolean, type: String = "TEXT", body: String = "") = MessageEntity(
        id = id, chatJid = SARA, senderJid = if (fromMe) "15550100009@s.whatsapp.net" else SARA, senderName = "Sara",
        isFromMe = fromMe, timestamp = NOON + minute * 60_000L, body = body, msgType = type,
        deliveryStatus = if (fromMe) "DELIVERED" else "READ"
    )

    @Test
    fun chat() {
        val sound = File(folder.root, "voice.ogg").apply { writeBytes(ByteArray(64) { 1 }) }.path
        runBlocking {
            val dao = WaUiDatabase.getInstance(app).waDao()
            dao.upsertChat(ChatEntity(jid = SARA, name = "Sara", lastMessageTimestamp = NOON, lastMessagePreview = ""))
            listOf(
                msg("v1", 12, false, "PTT").copy(durationSec = 42, waveformCsv = speech(0), localMediaPath = sound, deliveryStatus = "PLAYED"),
                msg("v2", 12, false, "PTT").copy(durationSec = 25, waveformCsv = speech(5), localMediaPath = sound, deliveryStatus = "PLAYED"),
                msg("t1", 15, true, body = "Sounds good"),
                msg("p1", 21, false, "IMAGE").copy(mediaWidth = 450, mediaHeight = 1000, localMediaPath = photo()),
                msg("t2", 21, false, body = "Look what I found outside"),
                msg("v3", 24, true, "PTT").copy(durationSec = 14, waveformCsv = speech(9), localMediaPath = sound)
            ).forEachIndexed { i, m -> dao.upsertMessage(m.copy(timestamp = m.timestamp + i)) }
        }
        val viewModel = offlineMainViewModel(app)
        composeRule.setContent {
            WuppTheme(themeMode = theme, assetManager = LocalContext.current.assets) {
                val ui = rememberChatScreenState(SARA, viewModel)
                ChatScreen(chatJid = SARA, viewModel = viewModel, onBack = {}, ui = ui)
            }
        }
        composeRule.waitUntil("the chat never showed up", 10_000) {
            composeRule.onAllNodesWithText("Sounds good", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        // Pictures are read in the background.
        repeat(6) {
            composeRule.waitForIdle()
            Thread.sleep(150)
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/chat_look_$name.png")
        if (flat) assertClassicPlaces()
    }

    /** The middle of each Classic button, in dp from the side it belongs to, as measured in WhatsApp. */
    private fun assertClassicPlaces() {
        val width = composeRule.onRoot().getBoundsInRoot().right
        val rtl = name.endsWith("_ar")
        fun fromStart(label: Int): Float {
            val b = button(label).getBoundsInRoot()
            val middle = (b.left + b.right) / 2
            return (if (rtl) width - middle else middle).value
        }
        fun near(what: String, expected: Float, label: Int) =
            assertEquals(what, expected, fromStart(label), 1.5f)
        near("back", 24f, R.string.full_screen_status_viewer_back)
        near("video call", 299f, R.string.chat_video_call)
        near("voice call", 347f, R.string.chat_voice_call)
        near("more", 389f, R.string.full_screen_status_viewer_more)
        near("stickers", 32f, R.string.ui_chat_sticker)
        near("attach", 273f, R.string.chat_attach)
        near("camera", 321f, R.string.chat_camera_photo_or_video)
        near("mic", 377.5f, R.string.chat_record_voice_note)
        val mic = button(R.string.chat_record_voice_note).getBoundsInRoot()
        assertEquals(48f, (mic.right - mic.left).value, 0.5f)
    }

    /** Some labels follow the phone's language and some the app's own, which these tests leave alone. */
    private fun button(label: Int) =
        composeRule.onNode(hasContentDescription(app.getString(label)) or hasContentDescription(appString(label)))
}
