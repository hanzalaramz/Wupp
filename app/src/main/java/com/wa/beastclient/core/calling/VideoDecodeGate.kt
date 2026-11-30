package com.wa.beastclient.core.calling

/**
 * Detects timestamp discontinuities in the incoming H.264 stream (frames lost between the Rust
 * playout channel and the decoder, a stalled feed, or a restarted sender such as a camera flip).
 *
 * A delta (P) frame that follows a gap references pictures the decoder never saw, which paints
 * green/purple macroblock garbage until the next IDR. When [observe] returns true the caller must
 * stop feeding P-frames, keep showing the last good frame, and ask the peer for a keyframe.
 */
internal class VideoDecodeGapDetector(
    /** Backstop only (frame_num continuity is the primary loss signal): 2.5 s in 90 kHz ticks. */
    private val maxGap90k: Long = 225_000L
) {
    private var lastTs90k: Long = -1L

    /** @return true when a delta frame arrived after a backwards jump or an implausibly long gap. */
    fun observe(ts90k: Long, isKey: Boolean): Boolean {
        val prev = lastTs90k
        lastTs90k = ts90k
        if (prev < 0L || isKey) return false
        // RTP timestamps wrap at 2^32; interpret the difference as a signed 32-bit value.
        val delta = ((ts90k - prev).toInt()).toLong()
        return delta < 0L || delta > maxGap90k
    }

    fun reset() {
        lastTs90k = -1L
    }
}

/**
 * Wait-for-IDR state machine used by the decoder loop. After any loss signal the gate closes:
 * delta frames are dropped (never reach the decoder) and a peer keyframe is requested until an
 * IDR arrives.
 */
internal class VideoDecodeGate(
    private val detector: VideoDecodeGapDetector = VideoDecodeGapDetector()
) {
    var awaitingKeyframe: Boolean = true
        private set

    /** Result of offering a frame to the gate. */
    data class Decision(val feed: Boolean, val requestKeyframe: Boolean)

    /** Call for every received packet so discontinuities are never missed. */
    fun observe(ts90k: Long, isKey: Boolean): Boolean {
        val gap = detector.observe(ts90k, isKey)
        if (gap) awaitingKeyframe = true
        return gap
    }

    /** Decide whether the current frame may reach the decoder. */
    fun decide(isKey: Boolean): Decision {
        if (awaitingKeyframe) {
            if (!isKey) return Decision(feed = false, requestKeyframe = true)
            awaitingKeyframe = false
        }
        return Decision(feed = true, requestKeyframe = false)
    }

    fun onFrame(ts90k: Long, isKey: Boolean): Decision {
        observe(ts90k, isKey)
        return decide(isKey)
    }

    /** Decoder rejected/dropped input, errored, or was rebuilt: need a fresh IDR. */
    fun onDecoderProblem() {
        awaitingKeyframe = true
    }

    /** Decoder was (re)created from a bootstrap IDR so P-frames may follow immediately. */
    fun onBootstrappedWithKeyframe() {
        awaitingKeyframe = false
    }
}

/**
 * Preview buffer size (landscape, as the camera delivers it) for a camera capture size. The
 * preview surface must be resized to this BEFORE the capture session is created, otherwise the
 * camera streams the previous camera's size while the UI transform assumes the new one
 * (stretched / squeezed self-view after a front/back flip).
 */
internal fun previewBufferSizeForCapture(camW: Int, camH: Int): Pair<Int, Int> =
    maxOf(camW, camH).coerceAtLeast(1) to minOf(camW, camH).coerceAtLeast(1)
