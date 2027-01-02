package com.wa.beastclient.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import com.wa.beastclient.R
import com.wa.beastclient.data.db.MessageRow
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

// Small pictures of photos and videos: made in the background, kept in memory.

@Composable
internal fun HdMediaBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(WuppRadius.XSmall))
            .background(Color.White.copy(alpha = 0.94f))
            .padding(horizontal = 3.5.dp, vertical = 0.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.ui_chat_hd),
            color = WuppChatColors.HdBadgeInk,
            fontSize = WuppTextSize.Micro,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 11.sp
        )
    }
}

internal data class MediaPreviewMeta(
    val bitmap: ImageBitmap?,
    val origWidth: Int,
    val origHeight: Int,
    /** The corner under the time is light, so white text there needs help. */
    val isBrightUnderTime: Boolean = false
)

internal fun mediaPreviewCacheKey(path: String, isVideo: Boolean): String =
    if (isVideo) "v|$path" else "i|$path"

/**
 * Decoded photo and video previews for chat bubbles, kept in memory by size.
 *
 * Budget: an eighth of the app's heap, capped at 64 MB. That's roughly 10–20 full-width
 * previews, enough to scroll back and forth through a screenful of media without decoding
 * anything twice.
 */
internal object MediaPreviewCache {
    private val maxKb: Int = (Runtime.getRuntime().maxMemory() / 1024L / 8L)
        .coerceIn(8L * 1024L, 64L * 1024L).toInt()

    private val cache = object : android.util.LruCache<String, MediaPreviewMeta>(maxKb) {
        override fun sizeOf(key: String, value: MediaPreviewMeta): Int {
            val bmp = value.bitmap ?: return 1
            return (bmp.width.toLong() * bmp.height.toLong() * 4L / 1024L).toInt().coerceAtLeast(1)
        }
    }

    fun get(key: String): MediaPreviewMeta? = cache.get(key)

    fun put(key: String, meta: MediaPreviewMeta) {
        // Only cache real previews; a failed decode should be retried next time.
        if (meta.bitmap != null) cache.put(key, meta)
    }
}

/**
 * The chat's already-decoded preview of a photo or video, or null if it isn't in memory.
 * Never decodes, so it's safe on the main thread. The media viewer uses it to show the
 * picture on its first frame instead of a black page.
 */
internal fun cachedMediaPreviewBitmap(path: String, isVideo: Boolean): ImageBitmap? =
    MediaPreviewCache.get(mediaPreviewCacheKey(path, isVideo))?.bitmap

/** Decodes and caches a preview bitmap off the main thread so a media viewer opens ready (Part C2.5). */
internal fun prewarmMediaPreviewBitmap(path: String, isVideo: Boolean): ImageBitmap? =
    runCatching { loadMediaPreviewMeta(path, isVideo).bitmap }.getOrNull()

/** Decodes a preview (on the caller's thread, so call it off main) and caches it. */
internal fun loadMediaPreviewMeta(path: String, isVideo: Boolean): MediaPreviewMeta {
    val key = mediaPreviewCacheKey(path, isVideo)
    MediaPreviewCache.get(key)?.let { return it }
    val meta = if (isVideo) extractVideoPreviewMeta(path) else decodeImagePreviewMeta(path)
    MediaPreviewCache.put(key, meta)
    return meta
}

/** One background thread for prefetching, so it never competes with on-screen decodes. */
private val mediaPrefetchDispatcher = Dispatchers.IO.limitedParallelism(1)

/**
 * Decodes photo and video previews for the few rows just off screen, so they're ready (and the
 * right size) by the time they scroll in. Only files already on the phone; nothing is downloaded.
 */
internal suspend fun prefetchMediaPreviews(
    items: LazyPagingItems<MessageRow>,
    firstVisible: Int,
    lastVisible: Int
) {
    val count = items.itemCount
    if (count == 0) return
    // reverseLayout: higher indices are older messages, above the screen. Look further that way
    // (scrolling up through history) and a little the other way.
    val indices = ((lastVisible + 1)..(lastVisible + 6)) + ((firstVisible - 1) downTo (firstVisible - 2))
    val wanted = ArrayList<Pair<String, Boolean>>(8)
    for (i in indices) {
        if (i < 0 || i >= count) continue
        val msg = items.peek(i) ?: continue
        if (msg.isViewOnce) continue
        if (msg.msgType != "IMAGE" && msg.msgType != "VIDEO" && msg.msgType != "GIF") continue
        val path = msg.localMediaPath?.takeIf { it.isNotBlank() } ?: continue
        val isImageGif = msg.mimeType.equals("image/gif", ignoreCase = true) ||
            path.endsWith(".gif", ignoreCase = true)
        if (isImageGif) continue
        val isVideo = msg.msgType == "VIDEO" || msg.msgType == "GIF" ||
            msg.mimeType.startsWith("video/", ignoreCase = true)
        val absolute = File(path).absolutePath
        if (MediaPreviewCache.get(mediaPreviewCacheKey(absolute, isVideo)) == null) {
            wanted += absolute to isVideo
        }
    }
    if (wanted.isEmpty()) return
    withContext(mediaPrefetchDispatcher) {
        for ((path, isVideo) in wanted) {
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) return@withContext
            val file = File(path)
            if (!file.exists() || file.length() <= 0L) continue
            runCatching { loadMediaPreviewMeta(path, isVideo) }
        }
    }
}

private fun ensureSoftwareBitmap(bmp: Bitmap): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
        val copy = runCatching { bmp.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        if (copy != null) {
            bmp.recycle()
            return copy
        }
    }
    return bmp
}

/** Looks at a few dots along the bottom of a photo, where the time is drawn (either side, for right to left). */
internal fun isBrightUnderTime(bmp: Bitmap): Boolean {
    if (bmp.width < 8 || bmp.height < 8) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) return true
    fun brightness(xs: IntRange): Int {
        var sum = 0
        for (x in xs) for (y in 89..97 step 4) {
            val px = bmp.getPixel(bmp.width * x / 100, bmp.height * y / 100)
            sum += ((px shr 16 and 0xFF) * 3 + (px shr 8 and 0xFF) * 6 + (px and 0xFF)) / 10
        }
        return sum / (xs.count() * 3)
    }
    val sides = if (bmp.width > bmp.height) 75..95 else 55..95
    return maxOf(brightness(sides), brightness(100 - sides.last..100 - sides.first)) > BRIGHT_PHOTO
}

/** From about here on a 0 to 255 scale, white text with a soft shadow is no longer easy to read. */
private const val BRIGHT_PHOTO = 150

private fun isMostlyBlackFrame(bmp: Bitmap): Boolean {
    val w = bmp.width
    val h = bmp.height
    if (w <= 0 || h <= 0) return true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
        return false
    }
    var totalLum = 0L
    var maxLum = 0L
    var samples = 0
    for (gx in 1..4) {
        val x = ((w * gx) / 5).coerceIn(0, w - 1)
        for (gy in 1..4) {
            val y = ((h * gy) / 5).coerceIn(0, h - 1)
            val px = bmp.getPixel(x, y)
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = (r * 3L + g * 6L + b) / 10L
            totalLum += lum
            if (lum > maxLum) maxLum = lum
            samples++
        }
    }
    return samples == 0 || ((totalLum / samples) < 12L && maxLum < 26L)
}

private fun decodeVideoFrameSafe(
    retriever: MediaMetadataRetriever,
    timeUs: Long,
    option: Int
): Bitmap? {
    val raw = runCatching {
        when {
            // The BitmapParams overload is Android 11+; Android 9 and 10 use the plain one below.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val params = MediaMetadataRetriever.BitmapParams().apply {
                    preferredConfig = Bitmap.Config.ARGB_8888
                }
                retriever.getScaledFrameAtTime(timeUs, option, 720, 720, params)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> {
                retriever.getScaledFrameAtTime(timeUs, option, 720, 720)
            }
            else -> {
                retriever.getFrameAtTime(timeUs, option)
            }
        }
    }.getOrNull() ?: runCatching {
        retriever.getFrameAtTime(timeUs, option)
    }.getOrNull() ?: return null
    return ensureSoftwareBitmap(raw)
}

private fun extractVideoPreviewMeta(path: String): MediaPreviewMeta {
    val retriever = MediaMetadataRetriever()
    var origW = 0
    var origH = 0
    return try {
        retriever.setDataSource(path)
        val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val swapped = (rot % 180) != 0
        origW = if (swapped) rawH else rawW
        origH = if (swapped) rawW else rawH
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val maxUs = ((durationMs - 120L).coerceAtLeast(0L)) * 1_000L

        var fallback: Bitmap? = null
        var chosen: Bitmap? = null

        // 1. Fast sync check first (instant on normal videos whose keyframe isn't black)
        val fastFrame = decodeVideoFrameSafe(
            retriever,
            minOf(500_000L, maxUs),
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        )
        if (fastFrame != null) {
            if (!isMostlyBlackFrame(fastFrame)) {
                chosen = fastFrame
            } else {
                fallback = fastFrame
            }
        }

        // 2. If keyframe was black/null (common on short phone videos with a single black GOP at t=0),
        //    probe exact non-keyframes with OPTION_CLOSEST across the video timeline.
        if (chosen == null) {
            val probeUs = linkedSetOf<Long>()
            probeUs.add(minOf(400_000L, maxUs))
            probeUs.add(minOf(1_100_000L, maxUs))
            if (durationMs > 1_500L) {
                probeUs.add((durationMs * 330L).coerceAtMost(maxUs))
                probeUs.add((durationMs * 500L).coerceAtMost(maxUs))
                probeUs.add((durationMs * 700L).coerceAtMost(maxUs))
            }
            probeUs.add(0L)
            for (tUs in probeUs) {
                val frame = decodeVideoFrameSafe(retriever, tUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                if (!isMostlyBlackFrame(frame)) {
                    chosen = frame
                    break
                }
                if (fallback == null) {
                    fallback = frame
                } else {
                    frame.recycle()
                }
            }
        }

        // 3. Fallback to Android ThumbnailUtils on API 29+ if retriever couldn't decode a frame
        if (chosen == null && fallback == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = runCatching {
                ThumbnailUtils.createVideoThumbnail(File(path), android.util.Size(720, 720), null)
            }.getOrNull()?.let(::ensureSoftwareBitmap)
            if (thumb != null) {
                chosen = thumb
            }
        }

        val raw = chosen ?: fallback ?: retriever.frameAtTime?.let(::ensureSoftwareBitmap)
        if (chosen != null && fallback != null && fallback !== chosen) {
            fallback.recycle()
        }
        val finalBmp = raw?.let { bmp ->
            val maxSide = maxOf(bmp.width, bmp.height)
            if (maxSide <= 720) bmp
            else {
                val scale = 720f / maxSide.toFloat()
                val w = (bmp.width * scale).toInt().coerceAtLeast(1)
                val h = (bmp.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
                if (scaled !== bmp) bmp.recycle()
                scaled
            }
        }
        val resolvedW = origW.takeIf { it > 0 } ?: (finalBmp?.width ?: 0)
        val resolvedH = origH.takeIf { it > 0 } ?: (finalBmp?.height ?: 0)
        MediaPreviewMeta(finalBmp?.asImageBitmap(), resolvedW, resolvedH)
    } catch (_: Throwable) {
        MediaPreviewMeta(null, origW, origH)
    } finally {
        runCatching { retriever.release() }
    }
}

private fun decodeImagePreviewMeta(path: String): MediaPreviewMeta {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val rawW = bounds.outWidth.coerceAtLeast(0)
        val rawH = bounds.outHeight.coerceAtLeast(0)
        val exifOrientation = runCatching {
            android.media.ExifInterface(path).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (exifOrientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val swapped = degrees == 90f || degrees == 270f
        val origW = if (swapped) rawH else rawW
        val origH = if (swapped) rawW else rawH
        var sample = 1
        while (rawW / sample > 1080 || rawH / sample > 1080) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = BitmapFactory.decodeFile(path, opts)
        if (bmp != null && degrees != 0f) {
            val matrix = android.graphics.Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            if (rotated !== bmp) bmp.recycle()
            bmp = rotated
        }
        MediaPreviewMeta(
            bitmap = bmp?.asImageBitmap(),
            origWidth = origW.takeIf { it > 0 } ?: (bmp?.width ?: 0),
            origHeight = origH.takeIf { it > 0 } ?: (bmp?.height ?: 0),
            isBrightUnderTime = bmp?.let(::isBrightUnderTime) ?: false
        )
    }.getOrElse { MediaPreviewMeta(null, 0, 0) }
}

/** Small pictures of quoted messages, so a reply scrolled back into view shows its picture at once. */
private val quotedThumbs = android.util.LruCache<String, ImageBitmap>(48)

/** The picture of a quoted photo or video if it's already in memory. Never decodes. */
internal fun cachedQuotedThumbnailBitmap(path: String, isVideo: Boolean): ImageBitmap? =
    if (isVideo) cachedMediaPreviewBitmap(path, isVideo = true) else quotedThumbs.get(path)

/** Decodes the picture of a quoted photo or video. Call it off the main thread. */
internal fun decodeQuotedThumbnailBitmap(path: String, isVideo: Boolean): ImageBitmap? {
    cachedQuotedThumbnailBitmap(path, isVideo)?.let { return it }
    val file = File(path)
    if (!file.exists() || file.length() <= 0L) return null
    return runCatching {
        if (isVideo) {
            // The same preview the video's own bubble uses. Opening the video file again for
            // every reply that quotes it was slow.
            loadMediaPreviewMeta(path, isVideo = true).bitmap
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 180 || bounds.outHeight / sample > 180) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)?.asImageBitmap()?.also { quotedThumbs.put(path, it) }
        }
    }.getOrNull()
}

internal fun formatMediaSizeLabel(bytes: Long): String {
    if (bytes <= 0L) return ""
    return if (bytes >= 1024L * 1024L) {
        String.format(Locale.US, " · %.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    } else {
        " · ${maxOf(1L, bytes / 1024L)} KB"
    }
}

internal fun formatVideoDuration(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val mins = s / 60
    val rem = s % 60
    return String.format(Locale.US, "%d:%02d", mins, rem)
}
