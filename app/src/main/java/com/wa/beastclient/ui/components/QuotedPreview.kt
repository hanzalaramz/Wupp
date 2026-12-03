package com.wa.beastclient.ui.components

import androidx.annotation.StringRes
import com.wa.beastclient.R

/**
 * What a reply bar says about the message being replied to (#481).
 *
 * Older Wupp versions stored an English word ("Photo") or a list preview ("📷 Photo") as the
 * quoted text of a photo or video without a caption. These helpers recognise those, so old
 * replies also get the right icon and a translated label.
 */
internal object QuotedPreview {
    private val LEGACY_PLACEHOLDERS: Map<String, String> = mapOf(
        "Photo" to "IMAGE",
        "📷 Photo" to "IMAGE",
        "Video" to "VIDEO",
        "🎥 Video" to "VIDEO",
        "Audio" to "AUDIO",
        "Document" to "DOCUMENT",
        "📄 Document" to "DOCUMENT",
        "Sticker" to "STICKER",
        "💟 Sticker" to "STICKER"
    )

    /**
     * The quoted message's type: from the stored message when we have it, else what the
     * reply itself said, else guessed from an old stored placeholder. Upper case, or "".
     */
    fun type(storedMessageType: String?, replyQuotedType: String?, quotedBody: String?): String {
        storedMessageType?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.uppercase() }
        replyQuotedType?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.uppercase() }
        return LEGACY_PLACEHOLDERS[quotedBody?.trim().orEmpty()].orEmpty()
    }

    /**
     * The quoted text to show. Empty when it's only an old placeholder for [type], so the caller
     * shows a translated label instead.
     */
    fun text(quotedBody: String?, type: String): String {
        val body = quotedBody?.trim().orEmpty()
        if (body.isEmpty()) return ""
        val placeholderType = LEGACY_PLACEHOLDERS[body] ?: return body
        return if (type.isEmpty() || placeholderType == type.uppercase() ||
            (placeholderType == "VIDEO" && type.equals("GIF", ignoreCase = true)) ||
            (placeholderType == "AUDIO" && type.equals("PTT", ignoreCase = true))
        ) "" else body
    }

    /** Short translated label for a media type, with its emoji, as the chat list shows it. */
    @StringRes
    fun labelRes(type: String): Int? = when (type.uppercase()) {
        "IMAGE" -> R.string.home_photo
        "VIDEO", "GIF" -> R.string.home_video
        "STICKER" -> R.string.home_sticker
        "PTT" -> R.string.home_voice_message
        "AUDIO" -> R.string.home_audio
        "DOCUMENT" -> R.string.home_document
        else -> null
    }
}
