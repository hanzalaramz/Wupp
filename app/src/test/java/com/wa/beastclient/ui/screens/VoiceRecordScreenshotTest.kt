package com.wa.beastclient.ui.screens

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.R
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.data.media.FakeVoiceRecorder
import com.wa.beastclient.data.media.FinishedVoice
import com.wa.beastclient.data.media.LiveVoice
import com.wa.beastclient.data.media.VoiceLoudness
import com.wa.beastclient.data.media.VoiceRecordingState
import com.wa.beastclient.data.media.VoiceRecordings
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.offlineMainViewModel
import com.wa.beastclient.ui.components.VoiceRecordPanel
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Someone talking for 5.5 seconds: how loud each 20 ms is, words and pauses. */
internal val VOICE: List<Float> = List(275) { i ->
    val bar = i / 5
    val isPause = bar % 31 >= 24 || bar % 12 == 9
    if (isPause) 0.5f else 9f + 33f * ((bar * 37 % 23) / 23f) + (i % 5)
}

/** Records a voice message on the real chat screen, with a made-up voice in place of a mic. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w411dp-h891dp-night-xhdpi")
class VoiceRecordScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sara = "15550100001@s.whatsapp.net"
    private lateinit var callbacks: VoiceRecordings.Callbacks
    private lateinit var recorder: FakeVoiceRecorder
    private lateinit var viewModel: MainViewModel

    @After
    fun tearDown() = VoiceRecordings.replaceForTest(null)

    private fun open(theme: WuppThemeMode, classic: Boolean) {
        StealthMatrixManager.init(app)
        StealthMatrixManager.updateConfig { it.copy(classicFlatLook = classic) }
        VoiceRecordings.replaceForTest(
            VoiceRecordings(app, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { _, folder, _, given ->
                callbacks = given
                FakeVoiceRecorder(File(folder, "voice.ogg").apply { writeText("x") }).also { recorder = it }
            }
        )
        runBlocking(Dispatchers.IO) {
            WaUiDatabase.getInstance(app).clearAllTables()
            val dao = WaUiDatabase.getInstance(app).waDao()
            dao.upsertChat(ChatEntity(jid = sara, name = "Sara Malik", lastMessageTimestamp = 2_000, lastMessagePreview = "See you at 7"))
            listOf("Dinner tonight?", "Booked a table", "See you at 7").forEachIndexed { i, text ->
                dao.upsertMessage(
                    MessageEntity(
                        id = "m$i", chatJid = sara, senderJid = sara, senderName = "Sara", isFromMe = i == 1,
                        timestamp = System.currentTimeMillis() - (10 - i) * 60_000L, body = text, deliveryStatus = "READ"
                    )
                )
            }
        }
        viewModel = offlineMainViewModel(app)
        viewModel.saveChatDraft(sara, "")
        composeRule.setContent {
            WuppTheme(themeMode = theme, assetManager = LocalContext.current.assets) {
                ChatScreen(
                    chatJid = sara, viewModel = viewModel, onBack = {},
                    ui = rememberChatScreenState(sara, viewModel)
                )
            }
        }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("See you at 7", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // The wave moves on every frame, so from here the clock is moved by hand.
        composeRule.mainClock.autoAdvance = false
    }

    private fun record(theme: WuppThemeMode, classic: Boolean) {
        open(theme, classic)
        composeRule.runOnUiThread { viewModel.startVoiceRecording(sara) }
        talk()
    }

    private fun talk() {
        until("recorder") { viewModel.voiceRecordings.file(sara) != null }
        VOICE.forEach { callbacks.onLevel(it, 20) }
        recorder.recordedMs = 5_500
        composeRule.mainClock.advanceTimeBy(1_500)
    }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done()) {
            composeRule.mainClock.advanceTimeByFrame()
            shadowOf(Looper.getMainLooper()).idle()
            check(System.currentTimeMillis() < end) { "never happened: $what" }
            Thread.sleep(2)
        }
        composeRule.mainClock.advanceTimeBy(600)
    }

    private fun shoot(name: String) = composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/voice_record_$name.png")

    private fun pause() {
        composeRule.runOnUiThread { viewModel.pauseOrResumeVoiceRecording(sara) }
        until("can listen") { viewModel.voiceRecordings.states.value[sara]?.canListen == true }
        until("whole wave") { composeRule.onAllNodesWithContentDescription(app.getString(R.string.voice_note_bubble_voice_message_playback_position)).fetchSemanticsNodes().isNotEmpty() }
    }

    /** On phones with buttons at the bottom, that strip keeps the screen's color like in WhatsApp. */
    @Test
    fun aboveThePhonesOwnBar() {
        val voice = object : LiveVoice {
            override val recordedMs = 7_000L
            override val levels = VoiceLoudness().apply { VOICE.forEach { add(it, 20) } }.levels
            override fun waveform() = IntArray(64)
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.DARK, assetManager = LocalContext.current.assets) {
                Box(Modifier.size(411.dp, 260.dp).background(Color.DarkGray).padding(bottom = 48.dp), Alignment.BottomCenter) {
                    VoiceRecordPanel(
                        state = VoiceRecordingState(), previewId = "", voice = voice, reducedMotion = false,
                        bottomInset = 48.dp, onDiscard = {}, onPauseOrResume = {}, onListen = {}, onToggleViewOnce = {}, onSend = {}
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        shoot("button_bar")
    }

    @Test
    fun recordingThenListeningInDark() {
        record(WuppThemeMode.DARK, classic = true)
        composeRule.onNodeWithText("0:05").assertExists()
        shoot("classic")
        composeRule.onNodeWithText("Pause").performClick()
        until("can listen") { viewModel.voiceRecordings.states.value[sara]?.canListen == true }
        composeRule.onNodeWithText("Resume").assertExists()
        composeRule.onNodeWithContentDescription("Play voice message").assertExists()
        composeRule.onNodeWithContentDescription("Voice message playback position")
            .performTouchInput { down(Offset(width * 0.4f, height / 2f)); up() }
        composeRule.onNodeWithContentDescription("Enable View Once", ignoreCase = true).performClick()
        composeRule.mainClock.advanceTimeBy(800)
        assertTrue(viewModel.voiceRecordings.states.value[sara]!!.isViewOnce)
        shoot("paused")
    }

    private val mic get() = composeRule.onNodeWithContentDescription("Record Voice Note")

    /** Presses the mic and keeps the finger on it. */
    private fun hold() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        open(WuppThemeMode.DARK, classic = true)
        mic.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(400)
        talk()
    }

    @Test
    fun holdingAndSlidingAwayThrowsItInTheBin() {
        hold()
        shoot("hold")
        mic.performTouchInput { moveBy(Offset(-120f, 0f)) }
        composeRule.mainClock.advanceTimeBy(50)
        shoot("hold_sliding")
        mic.performTouchInput { moveBy(Offset(-400f, 0f)) }
        composeRule.mainClock.advanceTimeBy(300)
        shoot("hold_bin")
        until("thrown away") { "discard" in recorder.calls }
        mic.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(1_500)
        assertNull(viewModel.voiceRecordings.live(sara))
        composeRule.onNodeWithText("Slide to cancel").assertDoesNotExist()
        composeRule.onNodeWithText("Message").assertExists()
    }

    @Test
    fun slidingUpLocksItAndThePanelTakesOver() {
        hold()
        mic.performTouchInput { moveBy(Offset(0f, -200f)) }
        composeRule.mainClock.advanceTimeBy(1_000)
        assertFalse(viewModel.voiceRecordings.states.value[sara]!!.isPaused)
        composeRule.onNodeWithText("Pause").assertExists()
        composeRule.onNodeWithText("Slide to cancel").assertDoesNotExist()
    }

    /** The same bars while recording, while paused and in the sent message, like in WhatsApp. */
    @Test
    fun theSentMessageHasTheSameWave() {
        record(WuppThemeMode.DARK, classic = true)
        shoot("same_1_live")
        pause()
        shoot("same_2_paused")
        var voice: FinishedVoice? = null
        composeRule.runOnUiThread { viewModel.voiceRecordings.finish(sara) { voice = it } }
        until("finished") { voice != null }
        runBlocking {
            WaUiDatabase.getInstance(app).waDao().upsertMessage(
                MessageEntity(
                    id = "v1", chatJid = sara, senderJid = sara, senderName = "Sara", isFromMe = true, msgType = "PTT",
                    timestamp = System.currentTimeMillis(), body = "", deliveryStatus = "DELIVERED",
                    durationSec = 6, localMediaPath = voice!!.file.path, waveformCsv = voice!!.waveformCsv
                )
            )
        }
        until("sent") { composeRule.onAllNodesWithText("0:06").fetchSemanticsNodes().isNotEmpty() }
        shoot("same_3_sent")
    }

    @Test
    fun theRecordingWaitsInItsChatAndDeletingFreesTheBar() {
        record(WuppThemeMode.DARK, classic = false)
        shoot("glass")
        composeRule.runOnUiThread { viewModel.leaveVoiceRecording(sara) }
        until("paused") { "pause" in recorder.calls }
        assertEquals(5_500L, viewModel.voiceRecordings.live(sara)!!.recordedMs)
        composeRule.onNodeWithContentDescription("Discard voice note").performClick()
        until("deleted") { "discard" in recorder.calls }
        composeRule.mainClock.advanceTimeBy(1_500)
        assertNull(viewModel.voiceRecordings.live(sara))
        composeRule.onNodeWithContentDescription("Discard voice note").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-notnight-xhdpi")
    fun light() {
        record(WuppThemeMode.LIGHT, classic = true)
        shoot("light")
    }

    @Test
    @Config(qualifiers = "ar-w411dp-h891dp-night-xhdpi")
    fun arabic() {
        record(WuppThemeMode.DARK, classic = true)
        shoot("arabic")
        pause()
        shoot("arabic_paused")
    }
}
