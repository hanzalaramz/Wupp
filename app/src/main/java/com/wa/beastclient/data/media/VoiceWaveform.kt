package com.wa.beastclient.data.media

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import kotlinx.coroutines.Dispatchers
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Voice note waveforms, built the way WhatsApp phones build them: 64 values from 0 to 100,
 * taken from the loudness of the decoded sound and scaled so the loudest part is 100.
 *
 * The sender's phone puts this waveform in the message itself. Wupp keeps that one, and only
 * builds its own from the audio file when the message came without one (or when an older Wupp
 * build stored a made-up one).
 */
object VoiceWaveform {
    const val SAMPLES = 64

    /** Decoding is CPU work; keep it to two at a time so scrolling an old chat stays smooth. */
    val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)

    /** Older Wupp builds stored 40 values guessed from file bytes or packet sizes, not from the sound. */
    private const val LEGACY_FAKE_SIZE = 40

    /** Above this, sample short slices across the file instead of decoding all of it. */
    private const val FULL_DECODE_MAX_US = 10L * 60L * 1_000_000L
    private const val SLICE_US = 250_000L
    private const val WINDOW_MS = 10

    fun parse(csv: String): IntArray? {
        if (csv.isBlank()) return null
        val values = csv.split(',').mapNotNull { it.trim().toIntOrNull() }
        if (values.size < 8) return null
        return IntArray(values.size) { values[it].coerceIn(0, 100) }
    }

    /** True when [csv] is a waveform worth showing as is (from the sender, or built from the sound). */
    fun isTrusted(csv: String): Boolean {
        val values = parse(csv) ?: return false
        return values.size != LEGACY_FAKE_SIZE
    }

    /**
     * Turns loudness windows into [samples] values: the mean of each block, scaled so the loudest
     * block is 100. All-silent audio gives all zeros.
     */
    fun fromAmplitudes(amplitudes: FloatArray, samples: Int = SAMPLES): IntArray {
        if (amplitudes.isEmpty() || samples <= 0) return IntArray(max(samples, 0))
        val blocks = FloatArray(samples) { b ->
            val start = (b.toLong() * amplitudes.size / samples).toInt()
            val end = max(start + 1, ((b + 1).toLong() * amplitudes.size / samples).toInt())
                .coerceAtMost(amplitudes.size)
            if (start >= amplitudes.size) {
                amplitudes.last()
            } else {
                var sum = 0f
                for (i in start until end) sum += amplitudes[i]
                sum / (end - start)
            }
        }
        val peak = blocks.maxOrNull() ?: 0f
        if (peak <= 0f) return IntArray(samples)
        return IntArray(samples) { ((blocks[it] / peak) * 100f).toInt().coerceIn(0, 100) }
    }

    /** Waveform for a file, or null when it can't be decoded. */
    fun fromFile(file: File): IntArray? {
        val amps = decodeAmplitudes(file) ?: return null
        if (amps.size < 4) return null
        return fromAmplitudes(amps)
    }

    fun fromFileCsv(file: File): String = fromFile(file)?.joinToString(",").orEmpty()

    /**
     * Heights for [bars] drawn bars, each 0..1. Takes the loudest value under each bar so short
     * words don't vanish, then scales by the loudest bar so quiet senders still fill the bubble.
     */
    fun toBars(values: IntArray, bars: Int): List<Float> {
        if (values.isEmpty() || bars <= 0) return List(max(bars, 0)) { 0f }
        val raw = FloatArray(bars) { b ->
            val start = (b.toLong() * values.size / bars).toInt().coerceAtMost(values.lastIndex)
            val end = max(start + 1, ((b + 1).toLong() * values.size / bars).toInt())
                .coerceAtMost(values.size)
            var peak = 0
            for (i in start until end) peak = max(peak, values[i])
            peak.toFloat()
        }
        val top = raw.maxOrNull() ?: 0f
        if (top <= 0f) return List(bars) { 0f }
        return raw.map { (it / top).coerceIn(0f, 1f) }
    }

    /** Mean loudness (0..1) for every 10 ms of audio, or for slices across a long file. */
    private fun decodeAmplitudes(file: File): FloatArray? {
        if (!file.exists() || file.length() <= 64L) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i
                    format = f
                    break
                }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            if (durationUs > FULL_DECODE_MAX_US) {
                decodeSlices(extractor, c, durationUs)
            } else {
                decodeAll(extractor, c)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Decoder output format; reported once, then kept for every later slice. */
    private class Pcm {
        var isFloat = false
        var windowSize = 480
    }

    private class Windows(private val size: Int) {
        val out = ArrayList<Float>(1024)
        var sum = 0.0
        var count = 0

        fun add(level: Float) {
            sum += level
            count++
            if (count >= size) flush()
        }

        fun flush() {
            if (count > 0) out.add((sum / count).toFloat())
            sum = 0.0
            count = 0
        }
    }

    private fun decodeAll(extractor: MediaExtractor, codec: MediaCodec): FloatArray {
        val pcm = Pcm()
        val windows = ArrayList<Float>(1024)
        pump(extractor, codec, pcm, windows, stopAtUs = Long.MAX_VALUE)
        return windows.toFloatArray()
    }

    private fun decodeSlices(extractor: MediaExtractor, codec: MediaCodec, durationUs: Long): FloatArray {
        val result = FloatArray(SAMPLES)
        val pcm = Pcm()
        for (i in 0 until SAMPLES) {
            val startUs = durationUs * i / SAMPLES
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec.flush()
            val windows = ArrayList<Float>(32)
            pump(extractor, codec, pcm, windows, stopAtUs = extractor.sampleTime.coerceAtLeast(0L) + SLICE_US)
            result[i] = if (windows.isEmpty()) 0f else windows.average().toFloat()
        }
        return result
    }

    /** Feeds packets until end of stream (or [stopAtUs]) and reads PCM levels into [windows]. */
    private fun pump(
        extractor: MediaExtractor,
        codec: MediaCodec,
        pcm: Pcm,
        out: ArrayList<Float>,
        stopAtUs: Long
    ) {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var idle = 0
        var windows = Windows(pcm.windowSize)
        fun finish() {
            windows.flush()
            out.addAll(windows.out)
        }
        while (true) {
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)
                    val size = if (buf != null) extractor.readSampleData(buf, 0) else -1
                    val ts = extractor.sampleTime
                    if (size < 0 || ts > stopAtUs) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, size, ts.coerceAtLeast(0L), 0)
                        extractor.advance()
                    }
                }
            }
            val outIdx = codec.dequeueOutputBuffer(info, 10_000)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val f = codec.outputFormat
                    val rate = f.getIntegerOr(MediaFormat.KEY_SAMPLE_RATE, 48_000)
                    val channels = f.getIntegerOr(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
                    pcm.windowSize = max(1, rate * channels * WINDOW_MS / 1000)
                    pcm.isFloat = f.getIntegerOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) ==
                        AudioFormat.ENCODING_PCM_FLOAT
                }
                outIdx >= 0 -> {
                    idle = 0
                    val buf = codec.getOutputBuffer(outIdx)
                    if (windows.out.isEmpty() && windows.count == 0) windows = Windows(pcm.windowSize)
                    if (buf != null && info.size > 0) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val ordered = buf.order(ByteOrder.nativeOrder())
                        if (pcm.isFloat) {
                            val fb = ordered.asFloatBuffer()
                            while (fb.hasRemaining()) windows.add(min(1f, abs(fb.get())))
                        } else {
                            val sb = ordered.asShortBuffer()
                            while (sb.hasRemaining()) windows.add(abs(sb.get().toInt()) / 32768f)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        finish()
                        return
                    }
                }
                else -> if (inputDone && ++idle > 50) {
                    finish()
                    return
                }
            }
        }
    }

    private fun MediaFormat.getIntegerOr(key: String, fallback: Int): Int =
        if (containsKey(key)) getInteger(key) else fallback
}
