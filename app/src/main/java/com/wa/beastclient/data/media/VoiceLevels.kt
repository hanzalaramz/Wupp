package com.wa.beastclient.data.media

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One bar of the live wave stands for this much sound. */
internal const val VOICE_BAR_MS = 100

/**
 * The one way a voice message's wave gets its shape, for the live wave, the paused one and the
 * message that's sent: every bar is as tall as its sound is loud next to the loudest moment.
 */
internal object VoiceShape {
    private const val MIN_LEVEL = 6
    private const val MAX_LEVEL = 100

    /** Recordings with a loudest moment under this are turned up to it: quiet talking is a wave too. */
    private const val QUIET_BELOW = 20f
    private const val MAX_GAIN = 12f

    /** [rms] of 16-bit sound (0 to 1) as the level the wave is made of. Normal talking is 10 to 60. */
    fun level(rms: Double): Float = (rms * 240.0).toFloat()

    /** True when nothing so far was louder than a quiet room. */
    private fun isSilence(loudest: Float) = loudest * MAX_GAIN < QUIET_BELOW

    private fun scaled(level: Float, loudest: Float): Int {
        val gain = if (loudest >= QUIET_BELOW) 1f else min(QUIET_BELOW / loudest, MAX_GAIN)
        return min(MAX_LEVEL, max(MIN_LEVEL, (level * gain).roundToInt()))
    }

    /** How tall a live bar is, 0 (a dot) to 1, when [loudest] is the loudest level so far. */
    fun height(level: Float, loudest: Float): Float =
        if (isSilence(loudest)) 0f else scaled(level, loudest).toFloat() / scaled(loudest, loudest)

    /** The 64 values, 0 to 100, that go out with the message. */
    fun waveform(levels: FloatArray): IntArray {
        val loudest = levels.maxOrNull() ?: 0f
        if (isSilence(loudest)) return IntArray(VoiceWaveform.SAMPLES)
        return compute64BarWaveformFromPcmLevels(levels.map { scaled(it, loudest) })
    }
}

/** The last bars of a recording. [recent] ends with bar number [count] - 1. */
internal class VoiceLevels(val count: Long, private val recent: FloatArray, private val loudest: Float) {
    /** Height of bar number [index], 0 to 1, or null when it's too old or not there yet. */
    fun heightAt(index: Long): Float? =
        recent.getOrNull((index - (count - recent.size)).toInt())?.let { VoiceShape.height(it, loudest) }

    fun plus(level: Float): VoiceLevels {
        val keep = min(recent.size, KEEP - 1)
        val next = FloatArray(keep + 1)
        recent.copyInto(next, 0, recent.size - keep)
        next[keep] = level
        return VoiceLevels(count + 1, next, max(loudest, level))
    }

    companion object {
        /** Enough to fill the wave on a tablet. */
        const val KEEP = 256
        val NONE = VoiceLevels(0L, FloatArray(0), 0f)
    }
}

/** How loud a whole recording was, moment by moment. */
internal class VoiceLoudness {
    private var all = FloatArray(1024)
    private var size = 0
    private var barPeak = 0f
    private var barMs = 0

    /** The last bars, for the live wave. */
    @Volatile
    var levels: VoiceLevels = VoiceLevels.NONE
        private set

    /** [level] was the loudness for [ms] of sound. */
    @Synchronized
    fun add(level: Float, ms: Int) {
        if (size == all.size) all = all.copyOf(size * 2)
        all[size++] = level
        barPeak = max(barPeak, level)
        barMs += ms
        if (barMs >= VOICE_BAR_MS) {
            levels = levels.plus(barPeak)
            barPeak = 0f
            barMs = 0
        }
    }

    @Synchronized
    fun waveform(): IntArray = VoiceShape.waveform(all.copyOf(size))
}
