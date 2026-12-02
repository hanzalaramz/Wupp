package com.wa.beastclient.ui.components

/**
 * Size of a photo or video inside a chat bubble, in dp.
 *
 * Photos keep their real shape inside a max box: tall ones get narrower, wide ones get shorter.
 * Only very tall or very wide ones (past [MIN_WIDTH_DP] / [MIN_HEIGHT_DP]) are cropped, so they
 * stay readable and tappable. Unknown sizes get a neutral placeholder box.
 */
internal data class MediaBubbleSize(val widthDp: Float, val heightDp: Float)

internal object MediaBubbleSizing {
    /** Never wider than this, nor more than [MAX_WIDTH_SCREEN_FRACTION] of the screen. */
    const val MAX_WIDTH_DP = 294f
    const val MAX_WIDTH_SCREEN_FRACTION = 0.72f
    const val MAX_HEIGHT_DP = 352f
    const val MIN_WIDTH_DP = 132f
    const val MIN_HEIGHT_DP = 120f

    /** Placeholder until a size is known (before download, older messages). */
    const val UNKNOWN_WIDTH_DP = 248f
    const val UNKNOWN_HEIGHT_DP = 206f

    fun maxWidthFor(screenWidthDp: Float): Float =
        if (screenWidthDp > 0f) minOf(MAX_WIDTH_DP, screenWidthDp * MAX_WIDTH_SCREEN_FRACTION) else MAX_WIDTH_DP

    /**
     * @param mediaWidth photo/video width in pixels (after rotation), 0 if unknown
     * @param mediaHeight photo/video height in pixels (after rotation), 0 if unknown
     * @param maxWidthDp widest the media may be, see [maxWidthFor]
     */
    fun fit(mediaWidth: Int, mediaHeight: Int, maxWidthDp: Float = MAX_WIDTH_DP): MediaBubbleSize {
        val maxW = maxWidthDp.coerceAtLeast(MIN_WIDTH_DP)
        if (mediaWidth <= 0 || mediaHeight <= 0) {
            return MediaBubbleSize(minOf(UNKNOWN_WIDTH_DP, maxW), UNKNOWN_HEIGHT_DP)
        }
        val ratio = mediaWidth.toFloat() / mediaHeight.toFloat()
        // Fill the max box along whichever side runs out first, keeping the shape.
        var w: Float
        var h: Float
        if (ratio >= maxW / MAX_HEIGHT_DP) {
            w = maxW
            h = maxW / ratio
        } else {
            h = MAX_HEIGHT_DP
            w = MAX_HEIGHT_DP * ratio
        }
        // Very wide or very tall: keep a usable size and crop the overflow instead.
        if (h < MIN_HEIGHT_DP) h = MIN_HEIGHT_DP
        if (w < MIN_WIDTH_DP) w = MIN_WIDTH_DP
        return MediaBubbleSize(w, h)
    }
}
