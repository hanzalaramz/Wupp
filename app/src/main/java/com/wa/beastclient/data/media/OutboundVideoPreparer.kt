@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.wa.beastclient.data.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Effect
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/** Outcome of getting a video ready for WhatsApp. */
sealed class OutboundVideoResult {
    /** [file] is safe to send as a normal video (H.264/AAC MP4). */
    data class Ready(val file: File, val mimeType: String, val converted: Boolean) : OutboundVideoResult()

    /** Conversion failed: the original should go out as a plain file instead of a broken video. */
    data class SendAsDocument(val file: File, val reason: String) : OutboundVideoResult()
}

/**
 * Makes sure outgoing videos are H.264 + AAC in an MP4 (at most 1080p short side, 30 fps), which every
 * WhatsApp client plays. Already-compatible files are left alone; everything else is converted with
 * Media3 Transformer (HDR is tone-mapped to SDR). Conversions run one at a time.
 */
object OutboundVideoPreparer {
    private const val TARGET_VIDEO_BITRATE = 4_000_000
    private val conversionLock = Mutex()

    fun probe(file: File, containerMime: String): VideoProbe {
        var videoMime: String? = null
        var audioMime: String? = null
        var hdr = false
        var width = 0
        var height = 0
        var rotation = 0
        var fps = 0
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoMime == null) {
                    videoMime = mime
                    val transfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                        format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                    } else {
                        -1
                    }
                    hdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
                    val w = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
                    val h = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
                    width = w
                    height = h
                    rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
                    fps = runCatching {
                        if (!format.containsKey(MediaFormat.KEY_FRAME_RATE)) 0
                        else Math.round(format.getFloat(MediaFormat.KEY_FRAME_RATE))
                    }.recoverCatching {
                        format.getInteger(MediaFormat.KEY_FRAME_RATE)
                    }.getOrDefault(0)
                } else if (mime.startsWith("audio/") && audioMime == null) {
                    audioMime = mime
                }
            }
        } catch (_: Throwable) {
            // Unreadable: leave codecs null so the policy converts it.
        } finally {
            runCatching { extractor.release() }
        }
        return VideoProbe(containerMime, file.extension, videoMime, audioMime, hdr, width, height, rotation, fps)
    }

    /** Throws [CancellationException] if cancelled (any partial output is deleted). */
    suspend fun prepare(context: Context, source: File, probe: VideoProbe): OutboundVideoResult {
        if (VideoSendPolicy.decide(probe) == VideoSendAction.SEND_AS_IS) {
            return OutboundVideoResult.Ready(source, "video/mp4", converted = false)
        }
        val dest = File(source.parentFile, "vid_${System.currentTimeMillis()}.mp4")
        val error = try {
            conversionLock.withLock {
                transcodeToH264Aac(
                    context.applicationContext,
                    source,
                    dest,
                    downscaleTo = VideoSendPolicy.downscaleTarget(probe),
                    limitFps = probe.frameRate > VideoSendPolicy.MAX_FRAME_RATE
                )
            }
        } catch (e: CancellationException) {
            runCatching { dest.delete() }
            throw e
        }
        return if (error == null && dest.exists() && dest.length() > 0L) {
            OutboundVideoResult.Ready(dest, "video/mp4", converted = true)
        } else {
            runCatching { dest.delete() }
            OutboundVideoResult.SendAsDocument(source, error ?: "empty output")
        }
    }

    /** Returns null on success, otherwise a short error description. */
    private suspend fun transcodeToH264Aac(
        context: Context,
        src: File,
        dest: File,
        downscaleTo: Pair<Int, Int>?,
        limitFps: Boolean
    ): String? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<String?> { cont ->
                runCatching { dest.delete() }
                val transformer = try {
                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(TARGET_VIDEO_BITRATE).build()
                        )
                        .build()
                    Transformer.Builder(context)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(encoderFactory)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (cont.isActive) cont.resume(null)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                if (cont.isActive) cont.resume(exportException.message ?: "export failed")
                            }
                        })
                        .build()
                } catch (t: Throwable) {
                    cont.resume(t.message ?: "transformer init failed")
                    return@suspendCancellableCoroutine
                }
                try {
                    val itemBuilder = EditedMediaItem.Builder(MediaItem.fromUri(android.net.Uri.fromFile(src)))
                    val videoEffects = mutableListOf<Effect>()
                    // Only set when the short side is above 1080, so this never upscales.
                    downscaleTo?.let { (w, h) ->
                        videoEffects += Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)
                    }
                    if (limitFps) videoEffects += FrameDropEffect.createDefaultFrameDropEffect(VideoSendPolicy.MAX_FRAME_RATE.toFloat())
                    if (videoEffects.isNotEmpty()) itemBuilder.setEffects(Effects(emptyList(), videoEffects))
                    val sequence = EditedMediaItemSequence.Builder(itemBuilder.build()).build()
                    val composition = Composition.Builder(listOf(sequence))
                        .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                        .build()
                    transformer.start(composition, dest.absolutePath)
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resume(t.message ?: "transcode start failed")
                    return@suspendCancellableCoroutine
                }
                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post {
                        runCatching { transformer.cancel() }
                        runCatching { dest.delete() }
                    }
                }
            }
        }
}
