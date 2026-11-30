package com.wa.beastclient.data.media

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSendPolicyTest {
    private fun probe(
        container: String = "video/mp4",
        ext: String = "mp4",
        v: String? = "video/avc",
        a: String? = "audio/mp4a-latm",
        hdr: Boolean = false
    ) = VideoProbe(container, ext, v, a, hdr)

    @Test
    fun `h264 aac mp4 is sent as is`() =
        assertEquals(VideoSendAction.SEND_AS_IS, VideoSendPolicy.decide(probe()))

    @Test
    fun `mp4 without audio is sent as is`() =
        assertEquals(VideoSendAction.SEND_AS_IS, VideoSendPolicy.decide(probe(a = null)))

    @Test
    fun `hevc is transcoded`() =
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(v = "video/hevc")))

    @Test
    fun `hdr is transcoded`() =
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(hdr = true)))

    @Test
    fun `quicktime 3gp and webm containers are transcoded`() {
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(container = "video/quicktime", ext = "mov")))
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(container = "video/3gpp", ext = "3gp")))
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(container = "video/webm", ext = "webm", v = "video/x-vnd.on2.vp9")))
    }

    @Test
    fun `non aac audio is transcoded`() =
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(a = "audio/3gpp")))

    @Test
    fun `unknown video codec is transcoded`() =
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(v = null)))

    @Test
    fun `generic mime falls back to extension`() {
        assertEquals(VideoSendAction.SEND_AS_IS, VideoSendPolicy.decide(probe(container = "", ext = "mp4")))
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(container = "", ext = "mkv")))
    }
}

class VideoSendPolicyLimitsTest {
    private fun probe(short: Int = 0, fps: Int = 0) =
        VideoProbe("video/mp4", "mp4", "video/avc", "audio/mp4a-latm", false, short, fps)

    @Test
    fun `1080p 30fps is sent as is`() =
        assertEquals(VideoSendAction.SEND_AS_IS, VideoSendPolicy.decide(probe(1080, 30)))

    @Test
    fun `unknown size and fps are sent as is`() =
        assertEquals(VideoSendAction.SEND_AS_IS, VideoSendPolicy.decide(probe(0, 0)))

    @Test
    fun `4k is transcoded and downscaled`() {
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(2160, 30)))
        org.junit.Assert.assertTrue(VideoSendPolicy.needsDownscale(probe(2160, 30)))
    }

    @Test
    fun `60fps is transcoded without downscale`() {
        assertEquals(VideoSendAction.TRANSCODE, VideoSendPolicy.decide(probe(1080, 60)))
        org.junit.Assert.assertFalse(VideoSendPolicy.needsDownscale(probe(1080, 60)))
    }
}
