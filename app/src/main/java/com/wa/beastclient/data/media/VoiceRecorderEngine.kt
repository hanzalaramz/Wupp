package com.wa.beastclient.data.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/**
 * One recording in progress. Every call can block for a moment, so none of them belong on the main
 * thread; [VoiceRecordings] makes them one after another on a background one.
 */
internal interface VoiceRecorderEngine {
    /** Where the sound goes. Known once [start] returned true. */
    val file: File

    /** How much has been recorded, without the pauses. */
    val recordedMs: Long

    /** True when [file] can be played while paused. */
    val canListenWhilePaused: Boolean

    /** [skipFirstMs]: sound to leave out at the start, so the start beep isn't in the message. */
    fun start(skipFirstMs: Long): Boolean
    fun pause(): Boolean
    fun resume(): Boolean

    /** Stops and closes [file]. False when there's nothing usable in it. */
    fun finish(): Boolean
    fun discard()

    /** True when it doesn't say by itself how loud it is, so [sampleLevel] is called every [VOICE_BAR_MS]. */
    val hasToBeAsked: Boolean get() = false
    fun sampleLevel() = Unit
}

/** Android's own recorder: for Android 8 and 9, and phones whose Opus encoder won't start. */
internal class SystemVoiceRecorder(
    private val context: Context,
    private val folder: File,
    private val name: String,
    private val onLevel: (level: Float, ms: Int) -> Unit
) : VoiceRecorderEngine {
    private var recorder: MediaRecorder? = null
    override var file: File = File(folder, name)
        private set

    @Volatile
    private var earlierMs = 0L

    /** When the current stretch began, or 0 while paused. */
    @Volatile
    private var stretchStartedAt = 0L

    override val recordedMs: Long
        get() = earlierMs + stretchStartedAt.let { if (it > 0L) SystemClock.elapsedRealtime() - it else 0L }

    /** Its file only becomes playable once it's closed. */
    override val canListenWhilePaused: Boolean get() = false

    override val hasToBeAsked: Boolean get() = true

    override fun start(skipFirstMs: Long): Boolean {
        if (skipFirstMs > 0L) SystemClock.sleep(skipFirstMs)
        for ((index, profile) in voiceRecorderProfiles(Build.VERSION.SDK_INT).withIndex()) {
            val candidate = File(folder, "${name}_$index.${profile.ext}")
            val started = runCatching {
                val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                try {
                    instance.setAudioSource(MediaRecorder.AudioSource.MIC)
                    if (profile.isOggOpus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        instance.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                        instance.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                    } else {
                        instance.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                        instance.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    }
                    instance.setAudioChannels(1)
                    instance.setAudioSamplingRate(profile.sampleRateHz)
                    instance.setAudioEncodingBitRate(profile.bitRate)
                    instance.setOutputFile(candidate.absolutePath)
                    instance.prepare()
                    instance.start()
                } catch (t: Throwable) {
                    runCatching { instance.release() }
                    throw t
                }
                instance
            }.onFailure { runCatching { candidate.delete() } }.getOrNull() ?: continue
            recorder = started
            file = candidate
            stretchStartedAt = SystemClock.elapsedRealtime()
            return true
        }
        return false
    }

    override fun pause(): Boolean {
        if (stretchStartedAt == 0L) return true
        if (runCatching { recorder?.pause() }.isFailure) return false
        earlierMs = recordedMs
        stretchStartedAt = 0L
        return true
    }

    override fun resume(): Boolean {
        if (stretchStartedAt > 0L) return true
        if (recorder == null || runCatching { recorder?.resume() }.isFailure) return false
        stretchStartedAt = SystemClock.elapsedRealtime()
        return true
    }

    override fun finish(): Boolean {
        earlierMs = recordedMs
        stretchStartedAt = 0L
        val rec = recorder ?: return false
        recorder = null
        val stopped = runCatching { rec.stop() }.isSuccess
        runCatching { rec.release() }
        return stopped && file.length() > 128L
    }

    override fun discard() {
        finish()
        runCatching { file.delete() }
    }

    override fun sampleLevel() {
        if (stretchStartedAt == 0L) return
        val loudest = runCatching { recorder?.maxAmplitude }.getOrNull() ?: return
        // This recorder only tells the highest peak. In talking that's about four times the loudness.
        onLevel(VoiceShape.level(loudest / 32768.0 / 4.0), VOICE_BAR_MS)
    }
}

internal data class VoiceRecorderProfile(
    val isOggOpus: Boolean,
    val sampleRateHz: Int,
    val bitRate: Int,
    val ext: String
)

internal fun voiceRecorderProfiles(sdkInt: Int): List<VoiceRecorderProfile> {
    val m4a = VoiceRecorderProfile(isOggOpus = false, sampleRateHz = 44_100, bitRate = 64_000, ext = "m4a")
    if (sdkInt < Build.VERSION_CODES.Q) return listOf(m4a)
    return listOf(
        VoiceRecorderProfile(isOggOpus = true, sampleRateHz = 48_000, bitRate = 32_000, ext = "ogg"),
        VoiceRecorderProfile(isOggOpus = true, sampleRateHz = 16_000, bitRate = 24_000, ext = "ogg"),
        m4a
    )
}
