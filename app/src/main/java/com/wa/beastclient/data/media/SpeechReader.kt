package com.wa.beastclient.data.media

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Reads any sound file Android can play (`.ogg` Opus, `.m4a`, `.mp3`, `.wav`) as 16 kHz mono, a few
 * seconds at a time, so a very long recording takes no more memory than a short one.
 */
internal class SpeechReader(file: File) : Closeable {
    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var sampleRate = 48_000
    private var channels = 1
    private var encoding = AudioFormat.ENCODING_PCM_16BIT
    private var resampler: SpeechResampler? = null
    private var inputDone = false
    private var outputDone = false
    private var finished = false

    init {
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No sound in this file")
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            readFormat(format)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    /** The next few seconds, or null at the end. */
    fun read(): ShortArray? {
        if (finished) return null
        val decoder = codec ?: return null
        val parts = ArrayList<ShortArray>()
        var count = 0
        var lastProgress = SystemClock.elapsedRealtime()
        while (!outputDone && count < CHUNK_SAMPLES) {
            val fed = feed(decoder)
            val out = drain(decoder)
            if (out != null && out.isNotEmpty()) {
                parts += out
                count += out.size
            }
            val now = SystemClock.elapsedRealtime()
            if (fed || out != null) lastProgress = now
            check(now - lastProgress < STALL_MS) { "The decoder stopped responding" }
        }
        if (outputDone) {
            finished = true
            resampler?.finish()?.takeIf { it.isNotEmpty() }?.let {
                parts += it
                count += it.size
            }
        }
        if (count == 0) return null
        val all = ShortArray(count)
        var at = 0
        for (part in parts) {
            part.copyInto(all, at)
            at += part.size
        }
        return all
    }

    /** Hands the decoder as much as it takes. */
    private fun feed(decoder: MediaCodec): Boolean {
        var fed = false
        while (!inputDone) {
            val index = decoder.dequeueInputBuffer(0L)
            if (index < 0) break
            val buffer = decoder.getInputBuffer(index)
            val size = if (buffer == null) -1 else extractor.readSampleData(buffer, 0)
            if (size < 0) {
                decoder.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                decoder.queueInputBuffer(index, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                extractor.advance()
            }
            fed = true
        }
        return fed
    }

    /** One decoded buffer, or null when there's nothing yet. */
    private fun drain(decoder: MediaCodec): ShortArray? {
        val index = decoder.dequeueOutputBuffer(info, 10_000L)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            readFormat(decoder.outputFormat)
            return ShortArray(0)
        }
        if (index < 0) return null
        val buffer = decoder.getOutputBuffer(index)
        val samples = if (buffer != null && info.size > 0) {
            buffer.position(info.offset)
            buffer.limit(info.offset + info.size)
            val mono = toMono(buffer.slice(), channels, encoding)
            val to16k = resampler?.takeIf { it.fromRate == sampleRate }
                ?: SpeechResampler(sampleRate).also { resampler = it }
            to16k.process(mono)
        } else {
            ShortArray(0)
        }
        decoder.releaseOutputBuffer(index, false)
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
        return samples
    }

    private fun readFormat(format: MediaFormat) {
        if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        }
        if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        }
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        }
    }

    override fun close() {
        val decoder = codec
        codec = null
        runCatching { decoder?.stop() }
        runCatching { decoder?.release() }
        runCatching { extractor.release() }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 3 * SAMPLE_RATE
        private const val STALL_MS = 10_000L

        /** All channels mixed into one, as 16-bit sample values. */
        fun toMono(pcm: ByteBuffer, channels: Int, encoding: Int): FloatArray {
            val ch = channels.coerceAtLeast(1)
            pcm.order(ByteOrder.nativeOrder())
            if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                val floats = pcm.asFloatBuffer()
                return FloatArray(floats.remaining() / ch) { f ->
                    var sum = 0f
                    for (c in 0 until ch) sum += floats.get(f * ch + c)
                    sum / ch * 32_768f
                }
            }
            val shorts = pcm.asShortBuffer()
            return FloatArray(shorts.remaining() / ch) { f ->
                var sum = 0f
                for (c in 0 until ch) sum += shorts.get(f * ch + c)
                sum / ch
            }
        }
    }
}

/**
 * Changes the sample rate to 16 kHz piece by piece. Sounds too high for the new rate are filtered
 * out first; left in, they fold back into the voice as noise and cost accuracy.
 */
internal class SpeechResampler(val fromRate: Int, toRate: Int = SpeechReader.SAMPLE_RATE) {
    private val up: Int
    private val down: Int
    private val half: Int
    /** One filter for each position a new sample can have between two old ones. */
    private val filters: Array<FloatArray>

    // The input still needed. held[0] is input sample number `start`.
    private var held: FloatArray
    private var heldCount: Int
    private var start: Long
    private var inputCount = 0L
    private var outputCount = 0L

    init {
        require(fromRate > 0 && toRate > 0) { "Bad sample rate" }
        var a = fromRate
        var b = toRate
        while (b != 0) a = b.also { b = a % b }
        up = toRate / a
        down = fromRate / a
        val ratio = fromRate.toDouble() / toRate
        half = ceil(ZEROS * max(1.0, ratio)).toInt()
        val cutoff = min(1.0, 1.0 / ratio) * 0.95
        filters = if (fromRate == toRate) emptyArray() else Array(up) { phase ->
            val taps = DoubleArray(2 * half) { k ->
                val t = (k - half + 1) - phase.toDouble() / up
                val x = PI * cutoff * t
                val sinc = if (x == 0.0) 1.0 else sin(x) / x
                val window = 0.5 + 0.5 * cos(PI * (t / half).coerceIn(-1.0, 1.0))
                sinc * window
            }
            val sum = taps.sum()
            FloatArray(taps.size) { (taps[it] / sum).toFloat() }
        }
        // Silence before the first sample, for the filter to start in.
        held = FloatArray(8_192)
        heldCount = half - 1
        start = -(half - 1).toLong()
    }

    fun process(input: FloatArray): ShortArray {
        if (up == down) return ShortArray(input.size) { toShort(input[it]) }
        inputCount += input.size
        hold(input)
        return emit(Long.MAX_VALUE)
    }

    /** The last few samples, still waiting for what comes after them. */
    fun finish(): ShortArray {
        if (up == down) return ShortArray(0)
        hold(FloatArray(half))
        return emit((inputCount * up + down - 1) / down)
    }

    private fun hold(input: FloatArray) {
        if (heldCount + input.size > held.size) {
            held = held.copyOf(max(held.size * 2, heldCount + input.size))
        }
        input.copyInto(held, heldCount)
        heldCount += input.size
    }

    private fun emit(limit: Long): ShortArray {
        val end = start + heldCount
        val out = ShortArray(((heldCount.toLong() * up) / down + 2).toInt())
        var n = 0
        while (outputCount < limit) {
            val position = outputCount * down
            val base = position / up
            if (base + half >= end) break
            val filter = filters[(position % up).toInt()]
            val from = (base - half + 1 - start).toInt()
            var sum = 0f
            for (k in filter.indices) sum += held[from + k] * filter[k]
            out[n++] = toShort(sum)
            outputCount++
        }
        // Drop what no later sample needs.
        val keepFrom = outputCount * down / up - half + 1
        val drop = (keepFrom - start).coerceIn(0L, heldCount.toLong()).toInt()
        if (drop > 0) {
            held.copyInto(held, 0, drop, heldCount)
            heldCount -= drop
            start += drop
        }
        return out.copyOf(n)
    }

    private fun toShort(value: Float): Short =
        value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

    private companion object {
        /** How sharp the filter is: its length on each side, in new samples. */
        const val ZEROS = 16
    }
}
