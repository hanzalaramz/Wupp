package com.wa.beastclient.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced

/**
 * Remembers where photo and video bubbles sit on screen, so the full-screen viewer can grow
 * out of the one that was tapped (and shrink back into it), like the official app.
 *
 * Holds only the most recent bubbles; looking one up checks it's still on screen.
 */
object MediaOrigins {
    private const val MAX_TRACKED = 64

    private val coords = object : LinkedHashMap<String, LayoutCoordinates>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LayoutCoordinates>?): Boolean =
            size > MAX_TRACKED
    }

    internal fun record(messageId: String, layout: LayoutCoordinates) {
        coords[messageId] = layout
    }

    /** Where the bubble for [messageId] is on screen now, or null if it isn't showing. */
    fun boundsOf(messageId: String): Rect? =
        coords[messageId]?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { it.width > 0f && it.height > 0f }
}

/** Tracks this photo/video bubble's spot for [MediaOrigins]. Storing it is cheap: no math until a tap. */
fun Modifier.trackMediaOrigin(messageId: String): Modifier =
    if (messageId.isBlank()) this else onPlaced { MediaOrigins.record(messageId, it) }

/** Scale and shift that make the full-screen photo sit exactly over its chat bubble. */
internal data class MediaZoomTransform(val scale: Float, val translationX: Float, val translationY: Float)

/**
 * At [progress] 0 the full-screen photo (shown fitted and centred in a [fullWidth] x [fullHeight]
 * screen) is shrunk and moved onto [origin], the tapped bubble; at 1 it fills the screen as usual.
 * Assumes the bubble shows the photo at its real shape, which it does except for very tall or wide ones.
 */
internal fun mediaZoomTransform(origin: Rect, fullWidth: Float, fullHeight: Float, progress: Float): MediaZoomTransform {
    if (fullWidth <= 0f || fullHeight <= 0f || origin.width <= 0f || origin.height <= 0f) {
        return MediaZoomTransform(1f, 0f, 0f)
    }
    val p = progress.coerceIn(0f, 1f)
    // Fully open is exactly "no change" (no rounding leftovers or -0 shifts).
    if (p >= 1f) return MediaZoomTransform(1f, 0f, 0f)
    val aspect = origin.width / origin.height
    val shownWidth = if (aspect > fullWidth / fullHeight) fullWidth else fullHeight * aspect
    val startScale = origin.width / shownWidth
    val startX = origin.center.x - fullWidth / 2f
    val startY = origin.center.y - fullHeight / 2f
    return MediaZoomTransform(
        scale = startScale + (1f - startScale) * p,
        translationX = startX * (1f - p),
        translationY = startY * (1f - p)
    )
}
