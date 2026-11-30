package com.wa.beastclient.data.media

/** What we learned about a video file before sending. Codec fields are MIME types ("video/avc"). */
data class VideoProbe(
    val containerMime: String,
    val fileExtension: String,
    val videoCodecMime: String?,
    val audioCodecMime: String?,
    val isHdr: Boolean
)

enum class VideoSendAction { SEND_AS_IS, TRANSCODE }

/**
 * Pure decision: only an MP4 with H.264 video, AAC (or no) audio and SDR colour is sent untouched,
 * because that is what every WhatsApp client can play. Anything else (HEVC, HDR, MOV, 3GP, MKV, WebM,
 * AMR/Opus/AC3 audio, unknown codecs) is converted first.
 */
object VideoSendPolicy {
    private const val H264 = "video/avc"
    private const val AAC = "audio/mp4a-latm"

    fun decide(probe: VideoProbe): VideoSendAction {
        val container = probe.containerMime.trim().lowercase()
        val ext = probe.fileExtension.trim().lowercase().removePrefix(".")
        val isMp4 = container == "video/mp4" || ((container.isEmpty() || container == "video/*") && ext in setOf("mp4", "m4v"))
        val videoOk = probe.videoCodecMime.equals(H264, ignoreCase = true)
        val audioOk = probe.audioCodecMime == null || probe.audioCodecMime.equals(AAC, ignoreCase = true)
        return if (isMp4 && videoOk && audioOk && !probe.isHdr) VideoSendAction.SEND_AS_IS else VideoSendAction.TRANSCODE
    }
}
