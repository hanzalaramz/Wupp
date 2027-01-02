package com.wa.beastclient.data.media

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import android.media.AudioManager
import android.os.Looper

/** A recorder without a mic, for tests and screenshots. */
internal class FakeVoiceRecorder(override val file: File) : VoiceRecorderEngine {
    val calls = mutableListOf<String>()
    override var recordedMs = 0L
    override var canListenWhilePaused = true
    var canResume = true
    var hasSound = true

    override fun start(skipFirstMs: Long) = true.also { calls += "start" }
    override fun pause() = true.also { calls += "pause" }
    override fun resume() = canResume.also { calls += "resume" }
    override fun finish() = hasSound.also { calls += "finish" }
    override fun discard() {
        calls += "discard"
        file.delete()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VoiceRecordingsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sara = "15550100001@s.whatsapp.net"
    private val omar = "15550100002@s.whatsapp.net"
    private val made = mutableListOf<FakeVoiceRecorder>()
    private lateinit var callbacks: VoiceRecordings.Callbacks
    private var micWorks = true

    private val recordings = VoiceRecordings(
        app,
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    ) { _, folder, _, given ->
        callbacks = given
        if (!micWorks) null else {
            FakeVoiceRecorder(File(folder, "voice${made.size}.ogg").apply { writeText("x") }).also { made += it }
        }
    }

    private fun waitUntil(what: String, done: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!done()) {
            shadowOf(Looper.getMainLooper()).idle()
            check(System.currentTimeMillis() < until) { "never happened: $what" }
            Thread.sleep(2)
        }
    }

    private fun record(chatJid: String, ms: Long = 3_000L): FakeVoiceRecorder {
        val before = made.size
        recordings.start(chatJid) { error("mic should work") }
        waitUntil("recorder for $chatJid") { made.size > before && recordings.file(chatJid) != null }
        return made.last().apply { recordedMs = ms }
    }

    private fun state(chatJid: String) = recordings.states.value[chatJid]

    /** A recording could be sent to whichever chat you opened next. */
    @Test
    fun aRecordingStaysInItsOwnChat() {
        val forSara = record(sara, ms = 3_000)
        assertNull(state(omar))
        var sentToOmar: FinishedVoice? = null
        recordings.finish(omar) { sentToOmar = it }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(sentToOmar)
        assertNotNull(state(sara))

        val forOmar = record(omar, ms = 5_000)
        waitUntil("Sara's waits") { "pause" in forSara.calls }
        assertTrue(state(sara)!!.isPaused)
        assertFalse(state(omar)!!.isPaused)

        val sent = mutableListOf<FinishedVoice?>()
        recordings.finish(omar) { sent += it }
        waitUntil("Omar's is done") { sent.size == 1 }
        assertEquals(forOmar.file, sent.single()!!.file)
        assertEquals(5_000L, sent.single()!!.durationMs)
        assertTrue(state(sara)!!.isPaused)
    }

    @Test
    fun listeningIsOfferedOnlyOnceItIsPausedAndWritten() {
        val recorder = record(sara)
        assertFalse(state(sara)!!.canListen)
        recordings.pause(sara)
        assertTrue(state(sara)!!.isPaused)
        waitUntil("can listen") { state(sara)!!.canListen }
        recordings.resume(sara) { error("should go on") }
        assertEquals(VoiceRecordingState(), state(sara))
        waitUntil("goes on") { recorder.calls.last() == "resume" }

        recorder.canListenWhilePaused = false
        recordings.pause(sara)
        waitUntil("paused") { recorder.calls.last() == "pause" }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(state(sara)!!.canListen)
    }

    @Test
    fun otherSoundsAreQuietOnlyWhileRecording() {
        val audio = shadowOf(app.getSystemService(AudioManager::class.java))
        record(sara)
        assertEquals(
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
            audio.lastAudioFocusRequest.audioFocusRequest.focusGain
        )
        assertNull(audio.lastAbandonedAudioFocusRequest)
        recordings.pause(sara)
        waitUntil("music may go on") { audio.lastAbandonedAudioFocusRequest != null }
    }

    @Test
    fun aCallComingInPausesIt() {
        val audio = shadowOf(app.getSystemService(AudioManager::class.java))
        val recorder = record(sara)
        audio.lastAudioFocusRequest.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(state(sara)!!.isPaused)
        waitUntil("paused") { "pause" in recorder.calls }
    }

    @Test
    fun losingTheMicPausesInsteadOfEndingIt() {
        record(sara)
        callbacks.onInterrupted()
        waitUntil("paused") { state(sara)?.isPaused == true }
    }

    @Test
    fun aMicThatCantBeUsedFreesTheMessageBar() {
        micWorks = false
        var failed = 0
        recordings.start(sara) { failed++ }
        waitUntil("told") { failed == 1 }
        assertNull(state(sara))
    }

    @Test
    fun aMicThatCantGoOnKeepsWhatYouSaid() {
        val recorder = record(sara).apply { canResume = false }
        recordings.pause(sara)
        var failed = 0
        recordings.resume(sara) { failed++ }
        waitUntil("told") { failed == 1 }
        assertTrue(state(sara)!!.isPaused)
        assertFalse("discard" in recorder.calls)
    }

    @Test
    fun deletingAndEmptyRecordingsLeaveNoFile() {
        val first = record(sara)
        recordings.discard(sara)
        assertNull(state(sara))
        waitUntil("gone") { !first.file.exists() }

        val second = record(sara).apply { hasSound = false }
        val sent = mutableListOf<FinishedVoice?>()
        recordings.finish(sara) { sent += it }
        waitUntil("done") { sent.size == 1 }
        assertNull(sent.single())
        assertFalse(second.file.exists())
    }

    @Test
    fun viewOnceIsPerRecording() {
        record(sara)
        recordings.toggleViewOnce(sara)
        assertTrue(state(sara)!!.isViewOnce)
        recordings.pause(sara)
        assertTrue(state(sara)!!.isViewOnce)
        recordings.discard(sara)
        record(sara)
        assertFalse(state(sara)!!.isViewOnce)
    }

    /** Like WhatsApp: the message shows the very bars you saw while talking. */
    @Test
    fun theSentWaveIsTheOneYouSawWhileRecording() {
        record(sara, ms = 6_400)
        repeat(320) { callbacks.onLevel(if (it % 80 > 55) 0.4f else 10f + 3f * (it * 7 % 13), 20) }
        val live = recordings.live(sara)!!
        val seen = List(64) { live.levels.heightAt(it.toLong())!! }
        assertTrue(seen.any { it < 0.2f } && seen.any { it > 0.9f })
        val paused = live.waveform().toList()
        val sent = mutableListOf<FinishedVoice?>()
        recordings.finish(sara) { sent += it }
        waitUntil("done") { sent.size == 1 }
        val message = VoiceWaveform.parse(sent.single()!!.waveformCsv)!!
        assertEquals(paused, message.toList())
        VoiceWaveform.toBars(message, 64).zip(seen).forEach { (drawn, live) -> assertEquals(live, drawn, 0.02f) }
    }
}
