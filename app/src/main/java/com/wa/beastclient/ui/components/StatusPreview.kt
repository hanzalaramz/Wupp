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
}
