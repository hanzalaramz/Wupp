package com.wa.beastclient.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

/**
 * Width, height and a small JPEG preview for a photo or video Wupp is about to send (#285).
 * WhatsApp puts these in the message so other phones can size and preview it before download.
 * Everything here runs on this phone; nothing extra goes to WhatsApp beyond the message itself.
 */
internal object OutboundMediaMeta {
    private const val THUMB_MAX_SIDE = 96
    private const val THUMB_QUALITY = 60

    data class Meta(val width: Int, val height: Int, val thumbnail: File?)

    fun build(source: File, isVideo: Boolean, cacheDir: File): Meta? = runCatching {
        if (isVideo) buildForVideo(source, cacheDir) else buildForImage(source, cacheDir)
    }.getOrNull()

    private fun buildForVideo(source: File, cacheDir: File): Meta? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(source.absolutePath)
            var w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val t = w; w = h; h = t
            }
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            return Meta(w, h, frame?.let { writeThumb(it, cacheDir) })
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun buildForImage(source: File, cacheDir: File): Meta? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        var w = bounds.outWidth
        var h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val orientation = runCatching {
            ExifInterface(source.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= THUMB_MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            source.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return Meta(w, h, null)
        val upright = if (degrees != 0) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else decoded
        if (degrees == 90 || degrees == 270) {
            val t = w; w = h; h = t
        }
        return Meta(w, h, writeThumb(upright, cacheDir))
    }

    private fun writeThumb(bitmap: Bitmap, cacheDir: File): File? {
        val scale = THUMB_MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val out = File(cacheDir, "outthumb_${System.nanoTime()}.jpg")
        val ok = FileOutputStream(out).use { small.compress(Bitmap.CompressFormat.JPEG, THUMB_QUALITY, it) }
        if (small !== bitmap) small.recycle()
        bitmap.recycle()
        return if (ok && out.length() > 0L) out else null.also { out.delete() }
    }
}
