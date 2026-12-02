package com.wa.beastclient.core.calling

import android.content.Context
import androidx.annotation.RawRes
import com.wa.beastclient.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Soundboard audio emoji bundled as normalized 16 kHz 16-bit mono PCM WAV in `res/raw`.
 * Only `fbi_1` carries CC BY 4.0 attribution (`attribution_4`); the rest are CC0 public domain.
 */
data class CallAudioEmoji(
    val id: String,
    val emoji: String,
    val label: String,
    @param:RawRes val rawResId: Int,
    val attribution: String = ""
)

val CALL_AUDIO_EMOJIS: List<CallAudioEmoji> = listOf(
    CallAudioEmoji(
        id = "fbi",
        emoji = "\uD83D\uDEA8",
        label = "FBI Open Up",
        rawResId = R.raw.call_emoji_fbi,
        attribution = "fbi_1 (CC BY 4.0)"
    ),
    CallAudioEmoji(
        id = "rimshot",
        emoji = "\uD83E\uDD41",
        label = "Ba Dum Tss",
        rawResId = R.raw.call_emoji_rimshot
    ),
    CallAudioEmoji(
        id = "buzzer",
        emoji = "\u274C",
        label = "Wrong Buzzer",
        rawResId = R.raw.call_emoji_buzzer
    ),
    CallAudioEmoji(
        id = "fart",
        emoji = "\uD83D\uDCA8",
        label = "Whoops",
        rawResId = R.raw.call_emoji_fart
    ),
    CallAudioEmoji(
        id = "meow",
        emoji = "\uD83D\uDE3F",
        label = "Sad Meow",
        rawResId = R.raw.call_emoji_meow
    ),
    CallAudioEmoji(
        id = "cry",
        emoji = "\uD83D\uDE2D",
        label = "Sobbing",
        rawResId = R.raw.call_emoji_cry
    )
)

internal fun findCallAudioEmoji(id: String): CallAudioEmoji? =
    CALL_AUDIO_EMOJIS.firstOrNull { it.id == id }

internal fun parsePcm16MonoWav(bytes: ByteArray): ShortArray {
    if (bytes.size < 44) return ShortArray(0)
    if (bytes[0] != 'R'.code.toByte() ||
        bytes[1] != 'I'.code.toByte() ||
        bytes[2] != 'F'.code.toByte() ||
        bytes[3] != 'F'.code.toByte() ||
        bytes[8] != 'W'.code.toByte() ||
        bytes[9] != 'A'.code.toByte() ||
        bytes[10] != 'V'.code.toByte() ||
        bytes[11] != 'E'.code.toByte()
    ) {
        return ShortArray(0)
    }

    var offset = 12
    val le = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    while (offset + 8 <= bytes.size) {
        val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
        val chunkSize = le.getInt(offset + 4)
        val dataStart = offset + 8
        if (chunkSize < 0) break
        if (chunkId == "data") {
            val availableBytes = (bytes.size - dataStart).coerceAtLeast(0)
            val safeByteLen = minOf(chunkSize, availableBytes)
            val sampleCount = safeByteLen / 2
            val out = ShortArray(sampleCount)
            for (i in 0 until sampleCount) {
                out[i] = le.getShort(dataStart + i * 2)
            }
            return out
        }
        val paddedSize = chunkSize + (chunkSize and 1)
        offset = dataStart + paddedSize
    }
    return ShortArray(0)
}

internal fun mixSoundboardSample(
    baseSample: Short,
    effectSample: Short,
    baseGain: Float,
    effectGain: Float
): Short {
    val blended = baseSample.toFloat() * baseGain + effectSample.toFloat() * effectGain
    return blended.toInt()
        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        .toShort()
}

/**
 * Thread-safe dual-cursor 16 kHz PCM injector that feeds one cursor into the VoIP capture uplink
 * (so the remote peer hears it) and a parallel cursor into local AudioTrack playout (so the caller
 * hears it via the active call audio route without microphone/speaker echo loops).
 */
internal class CallSoundboardInjector {
    private val lock = Any()
    private var activeClipId: String? = null
    private var activeSamples: ShortArray = ShortArray(0)
    private var remoteCursor: Int = 0
    private var localCursor: Int = 0
    private var playbackGeneration: Long = 0L
    private var onCompleteCallback: ((String) -> Unit)? = null

    fun playClip(clipId: String, samples: ShortArray, onFinished: (String) -> Unit) {
        if (samples.isEmpty()) {
            onFinished(clipId)
            return
        }
        synchronized(lock) {
            playbackGeneration += 1L
            activeClipId = clipId
            activeSamples = samples
            remoteCursor = 0
            localCursor = 0
            onCompleteCallback = onFinished
        }
    }

    fun stop(): String? = synchronized(lock) {
        val prev = activeClipId
        playbackGeneration += 1L
        activeClipId = null
        activeSamples = ShortArray(0)
        remoteCursor = 0
        localCursor = 0
        onCompleteCallback = null
        prev
    }

    fun hasPendingLocalMonitor(): Boolean = synchronized(lock) {
        activeSamples.isNotEmpty() && localCursor < activeSamples.size
    }

    fun mixIntoRemoteUplink(frame: ShortArray, count: Int) {
        mixChannel(frame, count, isRemote = true, baseGain = 0.78f, effectGain = 0.88f)
    }

    /**
     * Pulls the raw soundboard overlay samples for the remote uplink channel into [out]
     * without pre-mixing them into the microphone capture buffer. This lets WebRTC APM
     * (AEC3/NS/AGC2) clean the microphone audio first, and then mix the emoji cleanly
     * afterward so Noise Suppression and Echo Cancellation never distort sound effects.
     *
     * @return true if an active emoji clip contributed samples to [out].
     */
    fun pullRemoteUplinkEffect(out: ShortArray, count: Int): Boolean {
        if (count <= 0) return false
        var finishedId: String? = null
        var callback: ((String) -> Unit)? = null
        var produced = false

        synchronized(lock) {
            val samples = activeSamples
            if (samples.isEmpty()) return false
            var pos = remoteCursor
            if (pos >= samples.size) return false

            val limit = count.coerceAtMost(out.size)
            for (i in 0 until limit) {
                out[i] = if (pos < samples.size) samples[pos++] else 0
            }
            remoteCursor = pos
            produced = true

            if (remoteCursor >= samples.size && localCursor >= samples.size) {
                finishedId = activeClipId
                callback = onCompleteCallback
                activeClipId = null
                activeSamples = ShortArray(0)
                remoteCursor = 0
                localCursor = 0
                onCompleteCallback = null
            }
        }

        val doneId = finishedId
        val cb = callback
        if (doneId != null && cb != null) {
            cb(doneId)
        }
        return produced
    }

    fun mixIntoLocalPlayout(frame: ShortArray, count: Int) {
        mixChannel(frame, count, isRemote = false, baseGain = 0.86f, effectGain = 0.68f)
    }

    private fun mixChannel(
        frame: ShortArray,
        count: Int,
        isRemote: Boolean,
        baseGain: Float,
        effectGain: Float
    ) {
        if (count <= 0) return
        var finishedId: String? = null
        var callback: ((String) -> Unit)? = null

        synchronized(lock) {
            val samples = activeSamples
            if (samples.isEmpty()) return
            var pos = if (isRemote) remoteCursor else localCursor
            if (pos >= samples.size) return

            val limit = count.coerceAtMost(frame.size)
            for (i in 0 until limit) {
                val fx = if (pos < samples.size) samples[pos++] else 0
                frame[i] = mixSoundboardSample(frame[i], fx, baseGain, effectGain)
            }

            if (isRemote) {
                remoteCursor = pos
            } else {
                localCursor = pos
            }

            if (remoteCursor >= samples.size && localCursor >= samples.size) {
                finishedId = activeClipId
                callback = onCompleteCallback
                activeClipId = null
                activeSamples = ShortArray(0)
                remoteCursor = 0
                localCursor = 0
                onCompleteCallback = null
            }
        }

        val doneId = finishedId
        val cb = callback
        if (doneId != null && cb != null) {
            cb(doneId)
        }
    }
}

object CallAudioEmojiStore {
    private val cache = ConcurrentHashMap<String, ShortArray>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun preloadAsync(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            CALL_AUDIO_EMOJIS.forEach { loadPcmSamples(appCtx, it) }
        }
    }

    fun loadPcmSamples(context: Context, emoji: CallAudioEmoji): ShortArray {
        cache[emoji.id]?.let { return it }
        val decoded = runCatching {
            context.applicationContext.resources.openRawResource(emoji.rawResId).use { input ->
                parsePcm16MonoWav(input.readBytes())
            }
        }.getOrElse { ShortArray(0) }
        if (decoded.isNotEmpty()) {
            cache.putIfAbsent(emoji.id, decoded)
        }
        return cache[emoji.id] ?: decoded
    }
}
