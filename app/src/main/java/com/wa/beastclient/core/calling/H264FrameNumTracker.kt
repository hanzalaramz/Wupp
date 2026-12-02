package com.wa.beastclient.core.calling

/** Minimal MSB-first bit reader with exp-Golomb support. Throws on overrun (callers use runCatching). */
internal class H264BitReader(private val data: ByteArray) {
    private var pos = 0

    fun bit(): Int {
        if (pos >= data.size * 8) throw IndexOutOfBoundsException("bit overrun")
        val v = (data[pos shr 3].toInt() shr (7 - (pos and 7))) and 1
        pos++
        return v
    }

    fun bits(n: Int): Int {
        var v = 0
        repeat(n) { v = (v shl 1) or bit() }
        return v
    }

    fun ue(): Int {
        var zeros = 0
        while (bit() == 0) {
            zeros++
            if (zeros > 31) throw IllegalStateException("bad exp-golomb")
        }
        return if (zeros == 0) 0 else ((1 shl zeros) - 1) + bits(zeros)
    }

    fun se(): Int {
        val k = ue()
        return if (k and 1 == 1) (k + 1) / 2 else -(k / 2)
    }
}

/** Removes emulation-prevention bytes (00 00 03 -> 00 00). Copies at most [maxLen] input bytes. */
internal fun h264Unescape(data: ByteArray, from: Int, to: Int, maxLen: Int = Int.MAX_VALUE): ByteArray {
    // `from + maxLen` overflowed with the default Int.MAX_VALUE, which made every SPS parse fail
    // (huge allocation -> OutOfMemoryError, swallowed) and silently disabled loss detection.
    val limit = if (maxLen >= to - from) to else from + maxLen
    val end = minOf(limit, data.size)
    if (end <= from) return ByteArray(0)
    val out = java.io.ByteArrayOutputStream(end - from)
    var zeros = 0
    var i = from
    while (i < end) {
        val b = data[i].toInt() and 0xFF
        if (zeros >= 2 && b == 3) {
            zeros = 0
        } else {
            out.write(b)
            zeros = if (b == 0) zeros + 1 else 0
        }
        i++
    }
    return out.toByteArray()
}

/**
 * Splits an Annex-B access unit into NAL unit ranges (start offset of the NAL header byte,
 * exclusive end offset, trailing zero bytes trimmed).
 */
internal fun splitAnnexBNals(data: ByteArray): List<IntRange> {
    val starts = ArrayList<Int>(4)
    var i = 0
    while (i + 2 < data.size) {
        if (data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) {
            starts.add(i + 3)
            i += 3
        } else {
            i++
        }
    }
    val result = ArrayList<IntRange>(starts.size)
    for (k in starts.indices) {
        var end = if (k + 1 < starts.size) starts[k + 1] - 3 else data.size
        while (end > starts[k] && data[end - 1] == 0.toByte()) end--
        if (end > starts[k]) result.add(starts[k] until end)
    }
    return result
}

/**
 * Detects missing reference pictures from H.264 `frame_num` continuity. The Rust VoIP library
 * drops frames silently (full playout channel, incomplete slices), so a hole in frame_num is the
 * only reliable loss signal we get. Feed every received access unit in order via [inspect].
 *
 * Rules: after an IDR (frame_num 0) every following picture must have frame_num equal to
 * (frame_num of the previous reference picture + 1) mod MaxFrameNum. Non-reference pictures do not
 * advance the counter. Detection is skipped when the SPS allows gaps in frame_num, when the SPS
 * could not be parsed (e.g. scaling matrices), or before any SPS has been seen.
 */
internal class H264FrameNumTracker {
    private var maxFrameNum = 0
    private var gapsAllowed = false
    private var separateColourPlane = false
    private var prevRefFrameNum = -1

    /** @return true when this access unit shows that earlier pictures were lost. */
    fun inspect(au: ByteArray): Boolean {
        var loss = false
        for (r in splitAnnexBNals(au)) {
            val header = au[r.first].toInt() and 0xFF
            val type = header and 0x1F
            val refIdc = (header shr 5) and 3
            when (type) {
                7 -> parseSps(au, r)
                1, 5 -> if (inspectSlice(au, r, type, refIdc)) loss = true
            }
        }
        return loss
    }

    fun reset() {
        prevRefFrameNum = -1
    }

    private fun parseSps(au: ByteArray, r: IntRange) {
        val parsed = runCatching {
            val rbsp = h264Unescape(au, r.first + 1, r.last + 1)
            val br = H264BitReader(rbsp)
            val profile = br.bits(8)
            br.bits(8) // constraint flags + reserved
            br.bits(8) // level_idc
            br.ue() // sps id
            var sepPlane = false
            if (profile in HIGH_PROFILES) {
                val chroma = br.ue()
                if (chroma == 3) sepPlane = br.bit() == 1
                br.ue() // bit_depth_luma_minus8
                br.ue() // bit_depth_chroma_minus8
                br.bit() // qpprime_y_zero_transform_bypass_flag
                if (br.bit() == 1) throw UnsupportedOperationException("scaling matrices")
            }
            val log2MaxFrameNum = br.ue() + 4
            val pocType = br.ue()
            when (pocType) {
                0 -> br.ue()
                1 -> {
                    br.bit()
                    br.se()
                    br.se()
                    val n = br.ue()
                    if (n > 255) throw IllegalStateException("bad poc cycle")
                    repeat(n) { br.se() }
                }
            }
            br.ue() // max_num_ref_frames
            val gaps = br.bit() == 1
            Triple(log2MaxFrameNum, gaps, sepPlane)
        }.getOrNull()
        if (parsed == null || parsed.first > 16) {
            maxFrameNum = 0 // unknown: detection disabled until a parsable SPS arrives
            return
        }
        maxFrameNum = 1 shl parsed.first
        gapsAllowed = parsed.second
        separateColourPlane = parsed.third
        log2FrameNum = parsed.first
    }

    private var log2FrameNum = 0

    private fun inspectSlice(au: ByteArray, r: IntRange, type: Int, refIdc: Int): Boolean {
        if (maxFrameNum == 0) return false
        val frameNum = runCatching {
            val rbsp = h264Unescape(au, r.first + 1, r.last + 1, maxLen = 24)
            val br = H264BitReader(rbsp)
            if (br.ue() != 0) return false // not the first slice of the picture
            br.ue() // slice_type
            br.ue() // pps id
            if (separateColourPlane) br.bits(2)
            br.bits(log2FrameNum)
        }.getOrNull() ?: return false

        if (type == 5) {
            prevRefFrameNum = frameNum
            return false
        }
        var loss = false
        if (prevRefFrameNum >= 0 && !gapsAllowed) {
            loss = frameNum != (prevRefFrameNum + 1) % maxFrameNum
        }
        if (refIdc != 0 || prevRefFrameNum < 0) prevRefFrameNum = frameNum
        return loss
    }

    private companion object {
        val HIGH_PROFILES = setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)
    }
}
