package com.wa.beastclient.data.media

/**
 * What we learned about a video file before sending. Codec fields are MIME types ("video/avc").
 * [shortSidePx] and [frameRate] are 0 when the file did not report them.
 */
data class VideoProbe(
    val containerMime: String,
    val fileExtension: String,
    val videoCodecMime: String?,
    val audioCodecMime: String?,
    val isHdr: Boolean,
    val shortSidePx: Int = 0,
    val frameRate: Int = 0
)

enum class VideoSendAction { SEND_AS_IS, TRANSCODE }

/**
 * Pure decision: only an MP4 with H.264 video, AAC (or no) audio, SDR colour, at most 1080p short
 * side and at most 30 fps is sent untouched. Anything else (HEVC, HDR, MOV, 3GP, MKV, WebM,
 * AMR/Opus/AC3 audio, unknown codecs, 4K, 60 fps) is converted first. Unknown size or fps never
 * triggers a conversion by itself.
 */
object VideoSendPolicy {
    const val MAX_SHORT_SIDE_PX = 1080
    const val MAX_FRAME_RATE = 30
    private const val H264 = "video/avc"
    private const val AAC = "audio/mp4a-latm"

    fun decide(probe: VideoProbe): VideoSendAction {
        val container = probe.containerMime.trim().lowercase()
        val ext = probe.fileExtension.trim().lowercase().removePrefix(".")
        val isMp4 = container == "video/mp4" || ((container.isEmpty() || container == "video/*") && ext in setOf("mp4", "m4v"))
        val videoOk = probe.videoCodecMime.equals(H264, ignoreCase = true)
        val audioOk = probe.audioCodecMime == null || probe.audioCodecMime.equals(AAC, ignoreCase = true)
        val sizeOk = probe.shortSidePx <= MAX_SHORT_SIDE_PX
        val fpsOk = probe.frameRate <= MAX_FRAME_RATE
        return if (isMp4 && videoOk && audioOk && !probe.isHdr && sizeOk && fpsOk) {
            VideoSendAction.SEND_AS_IS
        } else {
            VideoSendAction.TRANSCODE
        }
    }

    /** True when the picture must be scaled down (never up) during conversion. */
    fun needsDownscale(probe: VideoProbe): Boolean = probe.shortSidePx > MAX_SHORT_SIDE_PX
}
