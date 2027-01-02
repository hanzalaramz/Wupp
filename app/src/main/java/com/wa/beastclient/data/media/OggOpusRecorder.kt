package com.wa.beastclient.data.media

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import com.wa.beastclient.core.logging.AppLogManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.sqrt
import kotlin.math.max

/**
 * Pure RFC 7845 / RFC 3533 OggOpus container writer with unreflected Ogg CRC-32 (0x04C11DB7).
 */
internal class OggOpusMuxer(
    private val output: OutputStream,
    private val sampleRateHz: Int = 48_000,
    private val channelCount: Int = 1,
    private val preSkipSamples: Int = 312,
    serial: Int? = null
) {
    private val streamSerial: Int = serial ?: SecureRandom().nextInt().let { if (it == 0) 0x57555050 else it }
    private var pageSequence: Int = 0
    private var totalGranule48k: Long = 0L
    private var headersWritten: Boolean = false
    private var finished: Boolean = false

    private val pendingPackets = ArrayList<ByteArray>(MAX_PACKETS_PER_PAGE)
    private var pendingGranuleDelta: Long = 0L
    private var pendingSegmentCount: Int = 0

    fun writeHeaders() {
        if (headersWritten) return
        headersWritten = true
        val opusHead = buildOpusHeadPacket(
            channelCount = channelCount,
            preSkipSamples = preSkipSamples,
            inputSampleRateHz = sampleRateHz
        )
        writePage(
            headerType = FLAG_BOS,
            granulePos = 0L,
            packets = listOf(opusHead)
        )
        val opusTags = buildOpusTagsPacket(vendor = "Wupp")
        writePage(
            headerType = FLAG_NONE,
            granulePos = 0L,
            packets = listOf(opusTags)
        )
    }

    fun writeOpusPacket(packet: ByteArray) {
        if (finished || packet.isEmpty() || isCodecConfigHeaderPacket(packet)) return
        writeHeaders()

        val packetCopy = packet.copyOf()
        val segsForPacket = (packetCopy.size / 255) + 1
        if (pendingPackets.isNotEmpty() &&
            (pendingSegmentCount + segsForPacket > 255 || pendingPackets.size >= MAX_PACKETS_PER_PAGE)
        ) {
            flushPendingAudioPage(isEos = false)
        }

        pendingPackets.add(packetCopy)
        pendingSegmentCount += segsForPacket
        pendingGranuleDelta += opusPacketSampleCount48k(packetCopy).toLong()
    }

    fun finish() {
        if (finished) return
        finished = true
        writeHeaders()
        if (pendingPackets.isNotEmpty()) {
            flushPendingAudioPage(isEos = true)
        } else {
            writePage(
                headerType = FLAG_EOS,
                granulePos = totalGranule48k,
                packets = emptyList()
            )
        }
        output.flush()
    }

    /** Writes the packets still waiting for a full page, so the file can be played as it is now. */
    fun flush() {
        if (finished) return
        flushPendingAudioPage(isEos = false)
        output.flush()
    }

    private fun flushPendingAudioPage(isEos: Boolean) {
        if (pendingPackets.isEmpty()) return
        totalGranule48k += pendingGranuleDelta
        writePage(
            headerType = if (isEos) FLAG_EOS else FLAG_NONE,
            granulePos = totalGranule48k,
            packets = pendingPackets
        )
        pendingPackets.clear()
        pendingGranuleDelta = 0L
        pendingSegmentCount = 0
    }

    private fun writePage(headerType: Int, granulePos: Long, packets: List<ByteArray>) {
        val segTable = ByteArrayOutputStream()
        var payloadSize = 0
        for (pkt in packets) {
            var remaining = pkt.size
            while (remaining >= 255) {
                segTable.write(255)
                remaining -= 255
            }
            segTable.write(remaining)
            payloadSize += pkt.size
        }
        val segBytes = segTable.toByteArray()
        val headerSize = 27 + segBytes.size
        val pageBytes = ByteArray(headerSize + payloadSize)
        val buf = ByteBuffer.wrap(pageBytes).order(ByteOrder.LITTLE_ENDIAN)

        buf.put('O'.code.toByte())
        buf.put('g'.code.toByte())
        buf.put('g'.code.toByte())
        buf.put('S'.code.toByte())
        buf.put(0) // stream structure version
        buf.put(headerType.toByte())
        buf.putLong(granulePos)
        buf.putInt(streamSerial)
        buf.putInt(pageSequence++)
        buf.putInt(0) // placeholder CRC-32
        buf.put(segBytes.size.toByte())
        buf.put(segBytes)
        for (pkt in packets) {
            buf.put(pkt)
        }

        val crc = computeOggCrc32(pageBytes)
        ByteBuffer.wrap(pageBytes, 22, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
        output.write(pageBytes)
    }

    companion object {
        private const val FLAG_NONE = 0x00
        private const val FLAG_BOS = 0x02
        private const val FLAG_EOS = 0x04
        private const val MAX_PACKETS_PER_PAGE = 25

        private val OGG_CRC_TABLE = IntArray(256).also { table ->
            for (i in 0 until 256) {
                var r = i shl 24
                for (bit in 0 until 8) {
                    r = if ((r and Int.MIN_VALUE) != 0) {
                        (r shl 1) xor 0x04C11DB7
                    } else {
                        r shl 1
                    }
                }
                table[i] = r
            }
        }

        internal fun computeOggCrc32(data: ByteArray): Int {
            var crc = 0
            for (b in data) {
                val idx = ((crc ushr 24) xor (b.toInt() and 0xFF)) and 0xFF
                crc = (crc shl 8) xor OGG_CRC_TABLE[idx]
            }
            return crc
        }

        internal fun buildOpusHeadPacket(
            channelCount: Int = 1,
            preSkipSamples: Int = 312,
            inputSampleRateHz: Int = 48_000
        ): ByteArray {
            val out = ByteArray(19)
            val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("OpusHead".toByteArray(Charsets.US_ASCII))
            buf.put(1) // version
            buf.put(channelCount.toByte())
            buf.putShort(preSkipSamples.toShort())
            buf.putInt(inputSampleRateHz)
            buf.putShort(0) // output gain (0 dB)
            buf.put(0) // channel mapping family 0 (mono/stereo)
            return out
        }

        internal fun buildOpusTagsPacket(vendor: String = "Wupp"): ByteArray {
            val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
            val out = ByteArray(16 + vendorBytes.size)
            val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("OpusTags".toByteArray(Charsets.US_ASCII))
            buf.putInt(vendorBytes.size)
            buf.put(vendorBytes)
            buf.putInt(0) // user comment list length
            return out
        }

        internal fun isCodecConfigHeaderPacket(packet: ByteArray): Boolean {
            if (packet.size >= 8) {
                val prefix = String(packet, 0, 8, Charsets.US_ASCII)
                if (prefix == "OpusHead" || prefix == "OpusTags" || prefix == "AOPUSHDR") {
                    return true
                }
            }
            return false
        }

        /**
         * Parses an RFC 6716 Opus TOC byte (and optional frame-count byte for code 3)
         * to compute exact decoded sample count at 48 kHz.
         */
        internal fun opusPacketSampleCount48k(packet: ByteArray): Int {
            if (packet.isEmpty()) return 960
            val toc = packet[0].toInt() and 0xFF
            val config = (toc shr 3) and 0x1F
            val code = toc and 0x03

            val frameSamples48k = when {
                config < 12 -> { // SILK-only
                    when (config and 0x03) {
                        0 -> 480   // 10ms
                        1 -> 960   // 20ms
                        2 -> 1920  // 40ms
                        else -> 2880 // 60ms
                    }
                }
                config < 16 -> { // Hybrid
                    if ((config and 0x01) == 0) 480 else 960
                }
                else -> { // CELT-only
                    when (config and 0x03) {
                        0 -> 120  // 2.5ms
                        1 -> 240  // 5ms
                        2 -> 480  // 10ms
                        else -> 960 // 20ms
                    }
                }
            }

            val frameCount = when (code) {
                0 -> 1
                1, 2 -> 2
                else -> if (packet.size >= 2) (packet[1].toInt() and 0x3F).coerceAtLeast(1) else 1
            }
            return frameSamples48k * frameCount
        }
    }
}

internal fun compute64BarWaveformFromPcmLevels(levels: List<Int>): IntArray {
    if (levels.isEmpty()) return IntArray(VoiceWaveform.SAMPLES)
    val bins = IntArray(VoiceWaveform.SAMPLES) { bin ->
        val start = (bin * levels.size) / VoiceWaveform.SAMPLES
        val end = (((bin + 1) * levels.size) / VoiceWaveform.SAMPLES).coerceAtLeast(start + 1).coerceAtMost(levels.size)
        var peak = 0
        for (i in start.coerceAtMost(levels.lastIndex) until end) {
            if (levels[i] > peak) peak = levels[i]
        }
        peak
    }
    // Scale so the loudest part is 100, like WhatsApp phones do, so quiet recordings
    // don't show up as a flat line on the other side.
    val top = bins.maxOrNull() ?: 0
    if (top <= 0) return IntArray(VoiceWaveform.SAMPLES)
    return IntArray(VoiceWaveform.SAMPLES) { (bins[it] * 100 / top).coerceIn(0, 100) }
}

/**
 * Records 48 kHz mono PCM via AudioRecord, encodes directly with Android's MediaCodec ("audio/opus"),
 * and writes an RFC 7845 OggOpus (.ogg) file compatible with native WhatsApp PTT playback.
 *
 * While paused, everything said so far is in the file, so it can be played before it's sent.
 */
internal class OpusOggVoiceRecorder(
    override val file: File,
    private val onLevel: (level: Float, ms: Int) -> Unit,
    private val onInterrupted: () -> Unit,
    private val sampleRateHz: Int = 48_000,
    private val bitRate: Int = 32_000
) : VoiceRecorderEngine {
    private var audioRecord: AudioRecord? = null
    private var codec: MediaCodec? = null
    private var workerThread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    private var failed = false

    /** Everything recorded before the pause is written to the file. */
    @Volatile
    private var settled = false

    /** Set when stop timed out: the encoder thread releases the native objects itself on exit. */
    @Volatile
    private var releaseByWorker = false

    @Volatile
    private var recordedSamples = 0L

    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    override val recordedMs: Long get() = recordedSamples * 1000L / sampleRateHz
    override val canListenWhilePaused: Boolean get() = true

    @SuppressLint("MissingPermission")
    override fun start(skipFirstMs: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false
        }
        var rec: AudioRecord? = null
        var enc: MediaCodec? = null
        return try {
            val frameBytes = sampleRateHz / 50 * 2 // 20ms = 960 samples @ 48kHz
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return false
            val recBufSize = max(minBuf * 2, frameBytes * 8)

            rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                recBufSize
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return false
            }

            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, sampleRateHz, 1).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, frameBytes * 2)
            }
            enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            rec.startRecording()

            audioRecord = rec
            codec = enc
            running = true

            workerThread = Thread({
                encodeLoop(rec, enc, frameBytes, skipFirstMs)
            }, "wupp-opus-rec").apply { start() }

            true
        } catch (t: Throwable) {
            AppLogManager.log("ERROR", "VoiceRecorder", "Opus AudioRecord start failed: ${t.message}", t)
            running = false
            runCatching { rec?.stop() }
            runCatching { rec?.release() }
            runCatching { enc?.stop() }
            runCatching { enc?.release() }
            audioRecord = null
            codec = null
            false
        }
    }

    /** Lets go of the mic. Returns once what was said so far is in the file. */
    override fun pause(): Boolean {
        if (!running) return false
        if (!paused) {
            settled = false
            paused = true
            runCatching { audioRecord?.stop() }
        }
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SETTLE_TIMEOUT_MS)
        lock.withLock {
            while (running && !settled && System.nanoTime() < deadline) {
                changed.await(20L, TimeUnit.MILLISECONDS)
            }
        }
        return true
    }

    override fun resume(): Boolean {
        if (!running || workerThread?.isAlive != true) return false
        if (!paused) return true
        val rec = audioRecord ?: return false
        val started = runCatching { rec.startRecording() }.isSuccess &&
            rec.recordingState == AudioRecord.RECORDSTATE_RECORDING
        if (!started) return false
        lock.withLock {
            paused = false
            changed.signalAll()
        }
        return true
    }

    /** Blocks up to 5s for the encoder to finish; call it off the main thread. */
    override fun finish(): Boolean {
        val finished = shutdown(joinMs = 5_000L)
        return finished && !failed && file.exists() && file.length() > 128L
    }

    override fun discard() {
        shutdown(joinMs = 2_000L)
        runCatching { file.delete() }
    }

    /**
     * Stops the encoder thread and frees the native recorder and codec. If the thread is still
     * inside AudioRecord.read or MediaCodec after [joinMs], releasing them here would race native
     * code and crash the process (#265), so the thread is told to release them when it exits.
     *
     * @return true when the encoder thread finished in time.
     */
    private fun shutdown(joinMs: Long): Boolean {
        lock.withLock {
            running = false
            changed.signalAll()
        }
        val worker = workerThread
        runCatching { worker?.join(joinMs) }
        workerThread = null
        if (worker != null && worker.isAlive) {
            releaseByWorker = true
            AppLogManager.log("WARN", "VoiceRecorder", "Encoder still busy after ${joinMs}ms; releasing on its thread")
            return false
        }
        releaseNative()
        return true
    }

    @Synchronized
    private fun releaseNative() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
    }

    private fun encodeLoop(rec: AudioRecord, enc: MediaCodec, frameBytes: Int, skipFirstMs: Long) {
        val frame = ByteArray(frameBytes)
        // Bytes of [frame] filled so far. A pause in the middle of a frame carries on in it later,
        // so pausing leaves no gap or click.
        var filled = 0
        var skipBytes = skipFirstMs * sampleRateHz / 1000L * 2L
        var out: FileOutputStream? = null
        var muxer: OggOpusMuxer? = null
        try {
            out = FileOutputStream(file)
            val mux = OggOpusMuxer(output = out, sampleRateHz = sampleRateHz, channelCount = 1, preSkipSamples = 312)
            muxer = mux
            mux.writeHeaders()

            while (true) {
                if (running && paused) {
                    if (!settled) settle(enc, mux)
                    lock.withLock { if (running && paused) changed.await(250L, TimeUnit.MILLISECONDS) }
                    continue
                }
                while (running && !paused && filled < frameBytes) {
                    val n = rec.read(frame, filled, frameBytes - filled)
                    if (n <= 0) {
                        // Another app or the system took the mic: wait, paused, with what we have.
                        if (running && !paused) {
                            settled = false
                            paused = true
                            runCatching { rec.stop() }
                            onInterrupted()
                        }
                        break
                    }
                    filled += n
                }
                if (running && filled < frameBytes) continue
                if (skipBytes > 0L) {
                    skipBytes -= filled
                    filled = 0
                    if (running) continue
                }
                if (filled > 0) {
                    frame.fill(0, filled, frameBytes)
                    onLevel(VoiceShape.level(rmsPcm16(frame)), FRAME_MS)
                    feed(enc, mux, frame)
                    filled = 0
                    drain(enc, mux, timeoutUs = 0L)
                }
                if (!running) break
            }
            finishEncoding(enc, mux)
        } catch (t: Throwable) {
            AppLogManager.log("ERROR", "VoiceRecorder", "Opus encodeLoop failed: ${t.message}", t)
            // Keep what was already written: a message cut short beats losing all of it.
            failed = recordedSamples == 0L || runCatching { checkNotNull(muxer).finish() }.isFailure
            if (running) {
                paused = true
                settled = true
                onInterrupted()
            }
        } finally {
            runCatching { out?.close() }
            if (releaseByWorker) releaseNative()
        }
    }

    /** Hands one frame to the encoder, emptying it when it has no room. */
    private fun feed(enc: MediaCodec, muxer: OggOpusMuxer, frame: ByteArray) {
        repeat(MAX_FEED_TRIES) {
            val index = enc.dequeueInputBuffer(10_000L)
            if (index >= 0) {
                val buffer = checkNotNull(enc.getInputBuffer(index))
                buffer.clear()
                buffer.put(frame)
                enc.queueInputBuffer(index, 0, frame.size, recordedSamples * 1_000_000L / sampleRateHz, 0)
                recordedSamples += frame.size / 2
                return
            }
            drain(enc, muxer, timeoutUs = 0L)
        }
        error("the encoder stopped taking sound")
    }

    /** Writes out every packet the encoder has ready. True once it says that was the last one. */
    private fun drain(enc: MediaCodec, muxer: OggOpusMuxer, timeoutUs: Long): Boolean {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = enc.dequeueOutputBuffer(info, timeoutUs)
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return false
            if (index < 0) continue
            val buffer = enc.getOutputBuffer(index)
            val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
            if (buffer != null && info.size > 0 && !isConfig) {
                val packet = ByteArray(info.size)
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                buffer.get(packet)
                muxer.writeOpusPacket(packet)
            }
            enc.releaseOutputBuffer(index, false)
            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return true
        }
    }

    private fun settle(enc: MediaCodec, muxer: OggOpusMuxer) {
        drain(enc, muxer, timeoutUs = 30_000L)
        muxer.flush()
        lock.withLock {
            settled = true
            changed.signalAll()
        }
    }

    private fun finishEncoding(enc: MediaCodec, muxer: OggOpusMuxer) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2L)
        var queued = false
        var ended = false
        while (!ended && System.nanoTime() < deadline) {
            if (!queued) {
                val index = enc.dequeueInputBuffer(10_000L)
                if (index >= 0) {
                    val at = recordedSamples * 1_000_000L / sampleRateHz
                    enc.queueInputBuffer(index, 0, 0, at, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    queued = true
                }
            }
            ended = drain(enc, muxer, timeoutUs = 20_000L)
        }
        muxer.finish()
    }

    private companion object {
        const val FRAME_MS = 20
        const val SETTLE_TIMEOUT_MS = 500L

        /** Two seconds without room for one frame: it's stuck. */
        const val MAX_FEED_TRIES = 200
    }
}

/** Loudness of 16-bit sound, 0 to 1. */
internal fun rmsPcm16(pcm: ByteArray): Double {
    val samples = pcm.size / 2
    if (samples == 0) return 0.0
    var sum = 0.0
    for (i in 0 until samples) {
        val value = ((pcm[i * 2 + 1].toInt() shl 8) or (pcm[i * 2].toInt() and 0xFF)) / 32768.0
        sum += value * value
    }
    return sqrt(sum / samples)
}

internal fun hasExtractableAudioTrack(file: File): Boolean {
    if (!file.exists() || file.length() <= 128L) return false
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.absolutePath)
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/", ignoreCase = true)) {
                return true
            }
        }
        false
    } catch (_: Throwable) {
        false
    } finally {
        runCatching { extractor.release() }
    }
}
