package com.wa.beastclient.data.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import com.wa.beastclient.core.logging.AppLogManager
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.domain.accounts.AccountManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the message bar of one chat needs to know about its recording. */
internal data class VoiceRecordingState(
    val isPaused: Boolean = false,
    /** Paused, and what was said so far can be played. */
    val canListen: Boolean = false,
    val isViewOnce: Boolean = false
)

/** The parts of a recording that keep moving, read on every screen frame. Still readable once it's over. */
internal interface LiveVoice {
    val recordedMs: Long
    val levels: VoiceLevels

    /** All of it so far, the way it's sent. */
    fun waveform(): IntArray
}

/** A recording that is done and ready to send. */
internal class FinishedVoice(val file: File, val durationMs: Long, val waveformCsv: String)

/**
 * The voice messages being recorded, each tied to the chat it was started in.
 *
 * At most one has the mic. Leaving its chat, a phone call or another app taking the sound pauses
 * it, and it waits in its own chat until you go back. It lives as long as the app does, not as
 * long as one screen. Call everything here on the main thread.
 */
internal class VoiceRecordings(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val newEngine: EngineFactory = EngineFactory(::startPhoneRecorder)
) {
    /** Starts a recorder that writes into the folder, or returns null when the mic can't be used. */
    fun interface EngineFactory {
        fun start(context: Context, folder: File, skipFirstMs: Long, callbacks: Callbacks): VoiceRecorderEngine?
    }

    class Callbacks(val onLevel: (level: Float, ms: Int) -> Unit, val onInterrupted: () -> Unit)

    private class Session(val chatJid: String, val worker: CoroutineDispatcher) : LiveVoice {
        /** The message this one replies to, kept while you're out of the chat. */
        var replyTo: ChatMessage? = null

        /** Set and used on [worker] only, apart from reading how far it is. */
        @Volatile
        var engine: VoiceRecorderEngine? = null

        val loudness = VoiceLoudness()

        @Volatile
        var isOver = false

        override val recordedMs: Long get() = engine?.recordedMs ?: 0L
        override val levels: VoiceLevels get() = loudness.levels
        override fun waveform(): IntArray = loudness.waveform()
    }

    private val sessions = ConcurrentHashMap<String, Session>()
    private val _states = MutableStateFlow<Map<String, VoiceRecordingState>>(emptyMap())

    /** By chat. A chat that isn't in here isn't recording. */
    val states: StateFlow<Map<String, VoiceRecordingState>> = _states.asStateFlow()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focus: AudioFocusRequest? = null

    init {
        // A recording that was waiting when the app was closed can't be carried on.
        val openedAt = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            runCatching { folder().listFiles()?.filter { it.lastModified() < openedAt }?.forEach { it.delete() } }
        }
    }

    private fun folder(): File = File(AccountManager.dataDir(context), "voice_recordings").apply { mkdirs() }

    /** The recording of [chatJid], if there is one. */
    fun live(chatJid: String): LiveVoice? = sessions[chatJid]

    /** The file to listen to while paused. */
    fun file(chatJid: String): File? = sessions[chatJid]?.engine?.file

    fun replyTo(chatJid: String): ChatMessage? = sessions[chatJid]?.replyTo

    fun keepReply(chatJid: String, replyTo: ChatMessage?) {
        sessions[chatJid]?.replyTo = replyTo
    }

    /** Starts recording for [chatJid]. [onFailed] is called when the mic can't be used. */
    fun start(chatJid: String, onFailed: () -> Unit) {
        if (sessions.containsKey(chatJid)) return
        pauseAll()
        val session = Session(chatJid, Dispatchers.IO.limitedParallelism(1))
        sessions[chatJid] = session
        _states.update { it + (chatJid to VoiceRecordingState()) }
        takeSound()
        SoundPoolManager.playPttStart()
        val callbacks = Callbacks(
            onLevel = session.loudness::add,
            onInterrupted = { scope.launch { if (sessions[chatJid] === session) pause(chatJid) } }
        )
        scope.launch(session.worker) {
            val target = folder()
            val engine = runCatching { newEngine.start(context, target, START_BEEP_MS, callbacks) }.getOrNull()
            if (engine == null) {
                withContext(Dispatchers.Main.immediate) {
                    val wasWaiting = sessions.remove(chatJid, session)
                    if (wasWaiting) forget(session)
                    giveSoundBack()
                    if (wasWaiting) onFailed()
                }
                return@launch
            }
            session.engine = engine
            if (engine.hasToBeAsked) sampleLevels(session, engine)
        }
    }

    private fun sampleLevels(session: Session, engine: VoiceRecorderEngine) {
        scope.launch(session.worker) {
            while (!session.isOver) {
                delay(VOICE_BAR_MS.toLong())
                if (!session.isOver) engine.sampleLevel()
            }
        }
    }

    fun pause(chatJid: String) {
        val session = sessions[chatJid] ?: return
        if (_states.value[chatJid]?.isPaused != false) return
        update(chatJid) { it.copy(isPaused = true, canListen = false) }
        scope.launch(session.worker) {
            val engine = session.engine
            val ready = engine != null && engine.pause() && engine.canListenWhilePaused && engine.recordedMs > 0L
            withContext(Dispatchers.Main.immediate) {
                giveSoundBack()
                if (sessions[chatJid] === session) update(chatJid) { it.copy(canListen = it.isPaused && ready) }
            }
        }
    }

    fun pauseAll() = _states.value.keys.forEach(::pause)

    /** Carries on after a pause. [onFailed] is called when the mic can't be used right now. */
    fun resume(chatJid: String, onFailed: () -> Unit) {
        val session = sessions[chatJid] ?: return
        if (_states.value[chatJid]?.isPaused != true) return
        _states.value.keys.filter { it != chatJid }.forEach(::pause)
        update(chatJid) { it.copy(isPaused = false, canListen = false) }
        takeSound()
        scope.launch(session.worker) {
            if (session.engine?.resume() == true) return@launch
            withContext(Dispatchers.Main.immediate) {
                if (sessions[chatJid] === session) {
                    pause(chatJid)
                    onFailed()
                }
            }
        }
    }

    fun toggleViewOnce(chatJid: String) = update(chatJid) { it.copy(isViewOnce = !it.isViewOnce) }

    fun discard(chatJid: String) {
        val session = sessions.remove(chatJid) ?: return
        SoundPoolManager.playPttCancel()
        forget(session)
        scope.launch(session.worker) {
            session.engine?.discard()
            withContext(Dispatchers.Main.immediate) { giveSoundBack() }
        }
    }

    fun discardAll() = _states.value.keys.forEach(::discard)

    /**
     * Ends the recording and hands it to [onDone], or null when nothing usable was recorded. The
     * message bar is free again right away. Runs to the end even when the screen is closed.
     */
    fun finish(chatJid: String, onDone: suspend (FinishedVoice?) -> Unit) {
        val session = sessions.remove(chatJid) ?: return
        forget(session)
        scope.launch {
            val voice = withContext(session.worker) {
                val engine = session.engine ?: return@withContext null
                if (!engine.finish()) {
                    runCatching { engine.file.delete() }
                    return@withContext null
                }
                FinishedVoice(
                    file = engine.file,
                    durationMs = engine.recordedMs,
                    waveformCsv = session.waveform().joinToString(",")
                )
            }
            giveSoundBack()
            onDone(voice)
        }
    }

    private fun forget(session: Session) {
        session.isOver = true
        _states.update { it - session.chatJid }
    }

    private fun update(chatJid: String, change: (VoiceRecordingState) -> VoiceRecordingState) {
        _states.update { all -> all[chatJid]?.let { all + (chatJid to change(it)) } ?: all }
    }

    /** Quiets music and other sounds while the mic is on, so they don't end up in the message. */
    private fun takeSound() {
        VoiceNotePlaybackManager.pause()
        val manager = audioManager ?: return
        if (focus != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener { change ->
                // A call came in, or you started something with sound.
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pauseAll()
            }
            .build()
        focus = request
        runCatching { manager.requestAudioFocus(request) }
            .onFailure { AppLogManager.log("WARN", "VoiceRecorder", "Couldn't quiet other sounds: ${it.message}") }
    }

    /** Lets the music go on, once no recording has the mic any more. */
    private fun giveSoundBack() {
        if (_states.value.values.any { !it.isPaused }) return
        val request = focus ?: return
        focus = null
        runCatching { audioManager?.abandonAudioFocusRequest(request) }
    }

    companion object {
        /** The start beep is this long (`ptt_start.wav`), plus a little for the speaker to go quiet. */
        private const val START_BEEP_MS = 120L

        @Volatile
        private var shared: VoiceRecordings? = null

        fun get(context: Context): VoiceRecordings = shared ?: synchronized(this) {
            shared ?: VoiceRecordings(context.applicationContext).also { shared = it }
        }

        /** For tests: a recorder without a mic. Null goes back to the real one. */
        @androidx.annotation.VisibleForTesting
        fun replaceForTest(recordings: VoiceRecordings?) {
            shared = recordings
        }
    }
}

/**
 * Opus in an Ogg file first, which is what WhatsApp's own voice messages are. Android's recorder
 * is the fallback for Android 8 and 9 and for phones where that won't start.
 */
private fun startPhoneRecorder(
    context: Context,
    folder: File,
    skipFirstMs: Long,
    callbacks: VoiceRecordings.Callbacks
): VoiceRecorderEngine? {
    val name = "ptt_rec_${System.currentTimeMillis()}"
    val opus = OpusOggVoiceRecorder(File(folder, "${name}_opus.ogg"), callbacks.onLevel, callbacks.onInterrupted)
    if (opus.start(skipFirstMs)) return opus
    runCatching { opus.file.delete() }
    return SystemVoiceRecorder(context, folder, name, callbacks.onLevel).takeIf { it.start(skipFirstMs) }
}
