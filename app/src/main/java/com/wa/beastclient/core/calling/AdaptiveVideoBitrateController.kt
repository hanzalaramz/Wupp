package com.wa.beastclient.core.calling

/**
 * AIMD (Additive Increase, Multiplicative Decrease) adaptive video bitrate controller
 * driven by live `whatsapp-rust` call stats (`peer_keyframe_requests`, audio loss
 * concealment ratio) and outbound video send-queue backpressure.
 *
 * Cuts bitrate quickly when the link congests (preventing frozen video) and climbs back
 * smoothly once the link stays clean for several seconds (preventing oscillation).
 */
internal class AdaptiveVideoBitrateController(
    val maxBitrateBps: Int,
    val minBitrateBps: Int = DEFAULT_MIN_BITRATE_BPS
) {
    companion object {
        const val DEFAULT_MIN_BITRATE_BPS = 200_000
        const val EVAL_INTERVAL_MS = 2_000L
        private const val SEVERE_STEP_DOWN_COOLDOWN_MS = 2_000L
        private const val MODERATE_STEP_DOWN_COOLDOWN_MS = 2_500L
        private const val CLEAN_STREAK_BEFORE_RAMP_MS = 6_000L
        private const val STEP_UP_COOLDOWN_MS = 4_000L
        private const val MIN_STEP_UP_BPS = 80_000
        private const val BITRATE_STEP_QUANTUM_BPS = 10_000
    }

    private val effectiveMinBps = minBitrateBps.coerceAtMost(maxBitrateBps)
    var currentBitrateBps: Int = maxBitrateBps
        private set

    private var lastEvalMs: Long = 0L
    private var lastStepDownMs: Long = 0L
    private var lastStepUpMs: Long = 0L
    private var cleanStreakMs: Long = 0L

    private var prevKeyframeRequests: Int = -1
    private var prevAudioConcealed: Int = -1
    private var prevAudioDelivered: Int = -1

    /**
     * Evaluates a new stats window and returns the new target bitrate in bps if
     * `MediaCodec.PARAMETER_KEY_VIDEO_BITRATE` should be updated, or `null` to keep current.
     */
    fun evaluate(
        nowMs: Long,
        peerKeyframeRequests: Int,
        audioConcealed: Int,
        audioDelivered: Int,
        videoDropsSinceLast: Int
    ): Int? {
        if (prevKeyframeRequests < 0) {
            prevKeyframeRequests = peerKeyframeRequests
            prevAudioConcealed = audioConcealed
            prevAudioDelivered = audioDelivered
            lastEvalMs = nowMs
            return null
        }

        val elapsedMs = nowMs - lastEvalMs
        if (elapsedMs < EVAL_INTERVAL_MS) {
            return null
        }

        val dKey = (peerKeyframeRequests - prevKeyframeRequests).coerceAtLeast(0)
        val dConcealed = (audioConcealed - prevAudioConcealed).coerceAtLeast(0)
        val dDelivered = (audioDelivered - prevAudioDelivered).coerceAtLeast(0)

        prevKeyframeRequests = peerKeyframeRequests
        prevAudioConcealed = audioConcealed
        prevAudioDelivered = audioDelivered
        lastEvalMs = nowMs

        val totalAudio = dConcealed + dDelivered
        val lossRatio = if (totalAudio >= 10) {
            dConcealed.toDouble() / totalAudio.toDouble()
        } else {
            0.0
        }

        val severeCongestion = videoDropsSinceLast >= 3 || dKey >= 3 || lossRatio >= 0.15
        val moderateCongestion = videoDropsSinceLast >= 1 || dKey >= 2 || lossRatio >= 0.08
        val cleanWindow = videoDropsSinceLast == 0 && dKey == 0 && lossRatio < 0.02

        return when {
            severeCongestion -> {
                cleanStreakMs = 0L
                if (nowMs - lastStepDownMs >= SEVERE_STEP_DOWN_COOLDOWN_MS &&
                    currentBitrateBps > effectiveMinBps
                ) {
                    applyBitrate(quantize((currentBitrateBps * 0.70).toInt()), nowMs, isStepUp = false)
                } else {
                    null
                }
            }
            moderateCongestion -> {
                cleanStreakMs = 0L
                if (nowMs - lastStepDownMs >= MODERATE_STEP_DOWN_COOLDOWN_MS &&
                    currentBitrateBps > effectiveMinBps
                ) {
                    applyBitrate(quantize((currentBitrateBps * 0.78).toInt()), nowMs, isStepUp = false)
                } else {
                    null
                }
            }
            cleanWindow -> {
                cleanStreakMs += elapsedMs
                if (cleanStreakMs >= CLEAN_STREAK_BEFORE_RAMP_MS &&
                    nowMs - lastStepUpMs >= STEP_UP_COOLDOWN_MS &&
                    currentBitrateBps < maxBitrateBps
                ) {
                    val bump = maxOf((currentBitrateBps * 0.15).toInt(), MIN_STEP_UP_BPS)
                    applyBitrate(quantize(currentBitrateBps + bump), nowMs, isStepUp = true)
                } else {
                    null
                }
            }
            else -> {
                // Mild/ambiguous signal (e.g. single keyframe request or 2-8% loss): hold steady.
                cleanStreakMs = 0L
                null
            }
        }
    }

    private fun applyBitrate(targetBps: Int, nowMs: Long, isStepUp: Boolean): Int? {
        val clamped = targetBps.coerceIn(effectiveMinBps, maxBitrateBps)
        if (clamped == currentBitrateBps) return null
        currentBitrateBps = clamped
        if (isStepUp) {
            lastStepUpMs = nowMs
        } else {
            lastStepDownMs = nowMs
        }
        return clamped
    }

    private fun quantize(bps: Int): Int {
        val rounded = ((bps + BITRATE_STEP_QUANTUM_BPS / 2) / BITRATE_STEP_QUANTUM_BPS) * BITRATE_STEP_QUANTUM_BPS
        return rounded.coerceIn(effectiveMinBps, maxBitrateBps)
    }
}
