package com.wa.beastclient.ui.components

import java.io.File

/**
 * Which picture a status card on the Updates tab shows. Nothing here talks to WhatsApp.
 */
internal object StatusPreview {
    fun isVideo(msgType: String, mimeType: String): Boolean =
        msgType.equals("VIDEO", ignoreCase = true) ||
            msgType.equals("GIF", ignoreCase = true) ||
            mimeType.startsWith("video/", ignoreCase = true)

    /**
     * The downloaded photo, else the small preview WhatsApp sent inside the status ([thumb]),
     * else null. A downloaded video is never returned: it isn't a picture, so videos use the
     * preview. Checks the disk, so call it off the main thread.
     */
    fun cardImageFile(localMediaPath: String?, isVideo: Boolean, thumb: File): File? {
        if (!isVideo) {
            localMediaPath?.takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.takeIf { it.isFile && it.length() > 0L }
                ?.let { return it }
        }
        return thumb.takeIf { it.isFile && it.length() > 0L }
    }

    /** The downloaded video file, or null if it isn't on the phone. Checks the disk. */
    fun downloadedVideoFile(localMediaPath: String?): File? =
        localMediaPath?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isFile && it.length() > 0L }

    /**
     * Most card videos that play at once. Phones have only a few hardware video decoders, and the
     * open chat or a call may need one too.
     */
    const val MAX_PLAYING_CARD_VIDEOS = 4

    /** How much of a card has to be on screen for its video to play. */
    const val CARD_IN_VIEW_FRACTION = 0.6f

    /** One card of the status row, as the list laid it out: start offset and width in px. */
    data class CardSlot(val key: Any, val offset: Int, val size: Int)

    /** Keys of the cards that are at least [minFraction] inside the row's viewport, in order. */
    fun cardsInView(
        slots: List<CardSlot>,
        viewportStart: Int,
        viewportEnd: Int,
        minFraction: Float = CARD_IN_VIEW_FRACTION
    ): List<Any> = slots.filter { slot ->
        if (slot.size <= 0) return@filter false
        val shown = minOf(slot.offset + slot.size, viewportEnd) - maxOf(slot.offset, viewportStart)
        shown > 0 && shown >= slot.size * minFraction
    }.map { it.key }

    /** The video cards in view that may play, left to right, at most [max] of them. */
    fun playingCardKeys(inView: List<Any>, videoKeys: Set<Any>, max: Int = MAX_PLAYING_CARD_VIDEOS): Set<Any> =
        inView.asSequence().filter { it in videoKeys }.take(max).toSet()
}
