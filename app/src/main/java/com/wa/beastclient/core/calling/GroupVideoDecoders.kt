package com.wa.beastclient.core.calling

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import java.util.concurrent.ConcurrentHashMap

/**
 * Group video calls: one H.264 decoder per person, each drawing into that person's own tile.
 *
 * The bridge names the sender of every picture in a group call. Before, all senders' pictures went
 * into one decoder, so their streams mixed into each other and loss recovery had to be off. Now
 * each sender gets their own decoder, their own wait-for-keyframe gate and their own loss check,
 * just like a 1:1 call.
 *
 * Only the video decoder thread feeds pictures. The UI attaches and detaches each tile's surface.
 * Every decoder call happens under [lock], so a surface the UI let go of is never drawn into.
 */
internal class GroupVideoDecoders(
    private val buildFormat: (ByteArray?) -> MediaFormat,
    private val openDecoder: (MediaFormat, Surface) -> MediaCodec?,
    private val parameterSets: (ByteArray) -> ByteArray?,
    private val requestKeyframe: () -> Unit,
    private val onTilesChanged: (List<GroupVideoTile>) -> Unit
) {
    companion object {
        private const val TAG = "GroupVideo"

        /** The most people shown at once. A later sender waits until a tile is free. */
        const val MAX_TILES = 8

        /** A sender with no picture for this long has stopped their video: their tile goes away. */
        const val STALE_AFTER_MS = 6_000L

        private const val PRUNE_EVERY_MS = 500L
        private const val INPUT_TIMEOUT_US = 10_000L

        /** After a decoder could not be opened (the phone may be out of them), wait before trying. */
        private const val OPEN_RETRY_MS = 2_000L
    }

    private class Stream(val senderJid: String) {
        var cachedSpsPps: ByteArray? = null
        var cachedIdr: ByteArray? = null
        var cachedIdrTs90k = 0L
        var deltasSinceIdr = 0
        val gate = VideoDecodeGate()
        val frameNums = H264FrameNumTracker()
        var decoder: MediaCodec? = null
        var decoderSurface: Surface? = null
        var decoderSpsPps: ByteArray? = null
        var openRetryAtMs = 0L
        var lastPacketMs = 0L
        var width = 0
        var height = 0
        var orientationDegrees = 0
        var codecRotationDegrees = 0
        var hasFrame = false
    }

    private val lock = Any()

    /** Senders in the order their video started. Guarded by [lock]. */
    private val streams = LinkedHashMap<String, Stream>()
    private val surfaces = ConcurrentHashMap<String, Surface>()
    private val info = MediaCodec.BufferInfo()

    // Decoder thread only.
    private var lastKeyframeRequestMs = 0L
    private var keyframeRequestsUnanswered = 0
    private var lastPruneMs = 0L

    /** One picture from [senderJid]. Called on the decoder thread only. */
    fun onPacket(
        senderJid: String,
        payload: ByteArray,
        ts90k: Long,
        isKey: Boolean,
        orientationQuarterTurns: Int,
        nowMs: Long
    ) {
        var snapshot: List<GroupVideoTile>? = null
        var wantKeyframe = false
        synchronized(lock) {
            var changed = false
            val existing = streams[senderJid]
            val stream = if (existing != null) {
                existing
            } else {
                if (streams.size >= MAX_TILES) return
                changed = true
                Stream(senderJid).also { streams[senderJid] = it }
            }
            stream.lastPacketMs = nowMs
            val degrees = whatsappOrientationToClockwiseDegrees(orientationQuarterTurns)
            if (degrees != stream.orientationDegrees) {
                stream.orientationDegrees = degrees
                changed = true
            }
            if (isKey) {
                stream.deltasSinceIdr = 0
                stream.cachedIdr = payload
                stream.cachedIdrTs90k = ts90k
                keyframeRequestsUnanswered = 0
            } else {
                stream.deltasSinceIdr++
            }
            var spsChanged = false
            parameterSets(payload)?.let { ps ->
                val configured = stream.decoderSpsPps
                spsChanged = isKey && configured != null && !ps.contentEquals(configured)
                stream.cachedSpsPps = ps
            }
            // Lost pictures show as a gap in time or in the H.264 frame numbers.
            val tsLoss = stream.gate.observe(ts90k, isKey)
            val fnLoss = stream.frameNums.inspect(payload)
            if (fnLoss && !isKey) stream.gate.onDecoderProblem()

            if (drainLocked(stream)) changed = true
            wantKeyframe = feedLocked(stream, payload, ts90k, isKey, spsChanged, tsLoss || fnLoss, nowMs)
            if (drainLocked(stream)) changed = true
            if (changed) snapshot = snapshotLocked()
        }
        snapshot?.let(onTilesChanged)
        if (wantKeyframe) maybeRequestKeyframe(nowMs)
    }

    /** Shows decoded pictures that are ready, and drops senders who stopped. Decoder thread only. */
    fun tick(nowMs: Long) {
        var snapshot: List<GroupVideoTile>? = null
        synchronized(lock) {
            if (streams.isEmpty()) return
            var changed = false
            for (stream in streams.values) {
                if (drainLocked(stream)) changed = true
            }
            if (nowMs - lastPruneMs >= PRUNE_EVERY_MS) {
                lastPruneMs = nowMs
                val it = streams.values.iterator()
                while (it.hasNext()) {
                    val stream = it.next()
                    if (nowMs - stream.lastPacketMs >= STALE_AFTER_MS) {
                        releaseDecoderLocked(stream)
                        it.remove()
                        changed = true
                    }
                }
            }
            if (changed) snapshot = snapshotLocked()
        }
        snapshot?.let(onTilesChanged)
    }

    /** [senderJid]'s tile has a surface to draw into. */
    fun attachSurface(senderJid: String, surface: Surface) {
        surfaces[senderJid] = surface
    }

    /** [senderJid]'s tile is letting go of [surface]. Only that surface is forgotten. */
    fun detachSurface(senderJid: String, surface: Surface) {
        surfaces.remove(senderJid, surface)
    }

    /** Stops [senderJid]'s decoder if it still draws into a surface the tile let go of. */
    fun releaseDetached(senderJid: String) {
        synchronized(lock) {
            val stream = streams[senderJid] ?: return
            if (stream.decoder != null && stream.decoderSurface !== surfaces[senderJid]) {
                releaseDecoderLocked(stream)
                stream.gate.onDecoderProblem()
            }
        }
    }

    /** The call's video ended: every decoder stops and every tile goes away. */
    fun releaseAll() {
        val hadTiles = synchronized(lock) {
            for (stream in streams.values) releaseDecoderLocked(stream)
            val had = streams.isNotEmpty()
            streams.clear()
            had
        }
        if (hadTiles) onTilesChanged(emptyList())
    }

    /** Feeds one picture to its sender's decoder. @return true when a keyframe should be asked for. */
    private fun feedLocked(
        stream: Stream,
        payload: ByteArray,
        ts90k: Long,
        isKey: Boolean,
        spsChanged: Boolean,
        lossSuspected: Boolean,
        nowMs: Long
    ): Boolean {
        val surface = surfaces[stream.senderJid]
        if (surface == null || !surface.isValid) {
            // No tile on screen for them yet (or any more): nothing to draw into.
            if (stream.decoder != null) releaseDecoderLocked(stream)
            stream.gate.onDecoderProblem()
            return false
        }
        if (spsChanged && stream.decoder != null) {
            // A new picture size or profile: start over from this keyframe.
            releaseDecoderLocked(stream)
            stream.gate.onDecoderProblem()
        }
        var feedCurrent = true
        if (stream.decoder == null || stream.decoderSurface !== surface) {
            releaseDecoderLocked(stream)
            stream.gate.onDecoderProblem()
            if (nowMs < stream.openRetryAtMs) return false
            val plan = resolveDecoderBootstrap(
                isCurrentKey = isKey,
                currentPayload = payload,
                currentTs90k = ts90k,
                cachedSpsPps = stream.cachedSpsPps,
                cachedIdrFrame = stream.cachedIdr,
                cachedIdrTs90k = stream.cachedIdrTs90k
            ) ?: return true
            val opened = openDecoder(buildFormat(plan.csd0), surface)
            if (opened == null) {
                stream.openRetryAtMs = nowMs + OPEN_RETRY_MS
                Log.w(TAG, "No decoder free for a group video tile")
                return false
            }
            stream.decoder = opened
            stream.decoderSurface = surface
            stream.decoderSpsPps = plan.csd0
            val bootIdr = plan.bootstrapIdrFrame
            if (bootIdr == null) {
                stream.gate.onBootstrappedWithKeyframe()
            } else {
                val queued = runCatching {
                    queueLocked(opened, bootIdr, plan.bootstrapIdrTs90k, true)
                }.getOrDefault(false)
                // A cached keyframe is a still picture. The current frame may only follow it when
                // nothing was lost in between; otherwise wait for a fresh keyframe.
                if (queued && stream.deltasSinceIdr <= 1 && !lossSuspected) {
                    stream.gate.onBootstrappedWithKeyframe()
                } else {
                    stream.gate.onDecoderProblem()
                    return true
                }
            }
            feedCurrent = plan.feedCurrentFrame
        }
        // Drop pictures that build on something lost, keeping the last good one on screen, until
        // a keyframe arrives.
        val decision = stream.gate.decide(isKey)
        if (!decision.feed) return decision.requestKeyframe
        if (!feedCurrent) return false
        val dec = stream.decoder ?: return false
        return try {
            if (queueLocked(dec, payload, ts90k, isKey)) {
                false
            } else {
                // Not decoded: every picture after it would build on a missing one.
                stream.gate.onDecoderProblem()
                true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Group video decoder failed, starting it again: ${t.message}")
            releaseDecoderLocked(stream)
            stream.gate.onDecoderProblem()
            true
        }
    }

    /** @return false when the picture did not reach the decoder. */
    private fun queueLocked(dec: MediaCodec, data: ByteArray, ts90k: Long, isKey: Boolean): Boolean {
        val inIdx = dec.dequeueInputBuffer(INPUT_TIMEOUT_US)
        if (inIdx < 0) return false
        val inBuf = dec.getInputBuffer(inIdx)
        inBuf?.clear()
        val ptsUs = (ts90k * 1_000L) / 90L
        if (inBuf == null || data.size > inBuf.remaining()) {
            dec.queueInputBuffer(inIdx, 0, 0, ptsUs, 0)
            return false
        }
        inBuf.put(data)
        val flags = if (isKey) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        dec.queueInputBuffer(inIdx, 0, data.size, ptsUs, flags)
        return true
    }

    /** Shows every decoded picture that is ready. @return true when the tile's look changed. */
    private fun drainLocked(stream: Stream): Boolean {
        val dec = stream.decoder ?: return false
        var changed = false
        try {
            while (true) {
                val outIdx = dec.dequeueOutputBuffer(info, 0)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val format = dec.outputFormat
                    val (w, h) = decodedVideoSize(format)
                    if (w > 0 && h > 0 && (w != stream.width || h != stream.height)) {
                        stream.width = w
                        stream.height = h
                        changed = true
                    }
                    val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                        runCatching { format.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)
                    } else {
                        0
                    }
                    if (rotation != stream.codecRotationDegrees) {
                        stream.codecRotationDegrees = rotation
                        changed = true
                    }
                } else if (outIdx >= 0) {
                    dec.releaseOutputBuffer(outIdx, true)
                    if (!stream.hasFrame) {
                        stream.hasFrame = true
                        changed = true
                    }
                } else {
                    break
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Group video output failed, starting the decoder again: ${t.message}")
            releaseDecoderLocked(stream)
            stream.gate.onDecoderProblem()
        }
        return changed
    }

    private fun releaseDecoderLocked(stream: Stream) {
        stream.decoder?.let { dec ->
            runCatching { dec.stop() }
            runCatching { dec.release() }
        }
        stream.decoder = null
        stream.decoderSurface = null
    }

    private fun snapshotLocked(): List<GroupVideoTile> = streams.values.map { stream ->
        GroupVideoTile(
            senderJid = stream.senderJid,
            videoWidth = stream.width,
            videoHeight = stream.height,
            orientationDegrees = stream.orientationDegrees,
            codecRotationDegrees = stream.codecRotationDegrees,
            hasFrame = stream.hasFrame
        )
    }

    /** Asks the group for keyframes, at most every 0.7 s, and every 2 s once a few went unanswered. */
    private fun maybeRequestKeyframe(nowMs: Long) {
        val minGapMs = if (keyframeRequestsUnanswered >= 3) 2_000L else 700L
        if (nowMs - lastKeyframeRequestMs < minGapMs) return
        lastKeyframeRequestMs = nowMs
        keyframeRequestsUnanswered++
        runCatching { requestKeyframe() }
    }
}

/** The visible size of a decoder's output, crop included. `0 to 0` when it doesn't say. */
internal fun decodedVideoSize(format: MediaFormat): Pair<Int, Int> {
    val w = when {
        format.containsKey("crop-right") && format.containsKey("crop-left") ->
            format.getInteger("crop-right") - format.getInteger("crop-left") + 1
        format.containsKey(MediaFormat.KEY_WIDTH) -> format.getInteger(MediaFormat.KEY_WIDTH)
        else -> 0
    }
    val h = when {
        format.containsKey("crop-bottom") && format.containsKey("crop-top") ->
            format.getInteger("crop-bottom") - format.getInteger("crop-top") + 1
        format.containsKey(MediaFormat.KEY_HEIGHT) -> format.getInteger(MediaFormat.KEY_HEIGHT)
        else -> 0
    }
    return w to h
}
