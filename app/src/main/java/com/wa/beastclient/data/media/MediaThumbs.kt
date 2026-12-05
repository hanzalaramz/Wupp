package com.wa.beastclient.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.wa.beastclient.domain.accounts.AccountManager
import java.io.File

/**
 * The small preview pictures WhatsApp sends inside photo and video messages (#481). The bridge
 * saves them as `media/thumbs/<message id>.jpg` when the message arrives, and also saves the one
 * that comes with a reply under the replied-to message's id. Nothing here talks to WhatsApp.
 *
 * Used for the blurred picture behind a photo or video that isn't downloaded yet, and for the
 * small square in a reply bar.
 */
internal object MediaThumbs {
    /** Longest side of the blurred picture. The bubble scales it up smoothly. */
    private const val BLUR_SIDE_PX = 40
    private const val BLUR_RADIUS_PX = 2
    /** Longest side of the reply-bar picture, about two times its 50dp square. */
    private const val SHARP_SIDE_PX = 160

    private val blurredCache = LruCache<String, ImageBitmap>(64)
    private val sharpCache = LruCache<String, ImageBitmap>(64)

    /** Same file-name rule as the bridge (`safe_file_component`), so both find the same file. */
    fun safeName(id: String): String =
        id.map { c -> if ((c.isLetterOrDigit() && c.code < 128) || c == '-' || c == '_' || c == '.') c else '_' }
            .joinToString("")
            .take(96)
            .ifEmpty { "item" }
            .let { if (it == "." || it == "..") "item" else it }

    fun file(context: Context, messageId: String): File =
        File(AccountManager.dataDir(context), "media/thumbs/${safeName(messageId)}.jpg")

    /** Where the bridge keeps a sticker's small preview (#403). */
    fun stickerFile(context: Context, messageId: String): File =
        File(AccountManager.dataDir(context), "media/sticker_thumbs/${safeName(messageId)}.png")

    /** Deletes a message's or status's saved preview, e.g. once a status has expired. Touches the disk. */
    fun delete(context: Context, messageId: String) {
        if (messageId.isBlank()) return
        runCatching { file(context, messageId).delete() }
        blurredCache.remove(messageId)
        sharpCache.remove(messageId)
    }

    /** Already-loaded blurred preview, without touching the disk. */
    fun cachedBlurred(messageId: String): ImageBitmap? = blurredCache.get(messageId)

    /** Already-loaded reply-bar preview, without touching the disk. */
    fun cachedSharp(messageId: String): ImageBitmap? = sharpCache.get(messageId)

    /** The preview, softly blurred, or null if none came with the message. Call off the main thread. */
    fun loadBlurred(context: Context, messageId: String): ImageBitmap? {
        if (messageId.isBlank()) return null
        blurredCache.get(messageId)?.let { return it }
        val small = decode(file(context, messageId), BLUR_SIDE_PX) ?: return null
        val w = small.width
        val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val soft = boxBlur(boxBlur(px, w, h, BLUR_RADIUS_PX), w, h, BLUR_RADIUS_PX)
        val out = Bitmap.createBitmap(soft, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
        small.recycle()
        blurredCache.put(messageId, out)
        return out
    }

    /** The preview as sent, for the reply bar, or null if none was saved. Call off the main thread. */
    fun loadSharp(context: Context, messageId: String): ImageBitmap? {
        if (messageId.isBlank()) return null
        sharpCache.get(messageId)?.let { return it }
        val bmp = decode(file(context, messageId), SHARP_SIDE_PX)?.asImageBitmap() ?: return null
        sharpCache.put(messageId, bmp)
        return bmp
    }

    /** Decodes [f] with its longest side at most [maxSide] px. */
    private fun decode(f: File, maxSide: Int): Bitmap? {
        if (!f.isFile || f.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSide)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(f.absolutePath, opts) ?: return null
            val (w, h) = fitWithin(decoded.width, decoded.height, maxSide)
            if (w == decoded.width && h == decoded.height) {
                decoded
            } else {
                Bitmap.createScaledBitmap(decoded, w, h, true).also { if (it !== decoded) decoded.recycle() }
            }
        }.getOrNull()
    }

    /** Largest power-of-two sample size that keeps the longest side at or above [maxSide]. */
    internal fun sampleSizeFor(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        val longest = maxOf(width, height)
        while (longest / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    /** Size that fits inside [maxSide] x [maxSide] keeping the shape; never upscales, never 0. */
    internal fun fitWithin(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= maxSide || longest <= 0) return width.coerceAtLeast(1) to height.coerceAtLeast(1)
        val scale = maxSide.toFloat() / longest
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }

    /** Box blur over ARGB pixels (horizontal then vertical), clamping at the edges. */
    internal fun boxBlur(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        if (radius <= 0 || w <= 0 || h <= 0 || src.size < w * h) return src.copyOf()
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        blurPass(src, tmp, w, h, radius, horizontal = true)
        blurPass(tmp, out, w, h, radius, horizontal = false)
        return out
    }

    private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val div = 2 * r + 1
        for (line in 0 until lines) {
            for (i in 0 until len) {
                var a = 0
                var red = 0
                var g = 0
                var b = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, len - 1)
                    val p = if (horizontal) src[line * w + j] else src[j * w + line]
                    a += p ushr 24
                    red += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                }
                val v = ((a / div) shl 24) or ((red / div) shl 16) or ((g / div) shl 8) or (b / div)
                if (horizontal) dst[line * w + i] = v else dst[i * w + line] = v
            }
        }
    }
}
