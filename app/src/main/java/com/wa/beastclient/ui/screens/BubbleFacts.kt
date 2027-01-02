package com.wa.beastclient.ui.screens

import androidx.compose.runtime.Immutable
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.domain.contacts.DeviceContactFallbackResolver
import com.wa.beastclient.ui.components.MediaAlbum
import com.wa.beastclient.ui.components.ParsedLocationPayload
import com.wa.beastclient.ui.components.isContactMessage
import com.wa.beastclient.ui.components.isDocumentMessage
import com.wa.beastclient.ui.components.jumboEmojiCount
import com.wa.beastclient.ui.components.parseLocationPayload
import java.io.File

/** What the card above a reply shows of the message it replies to. */
@Immutable
internal data class QuoteFacts(
    val sender: SenderDisplayInfo? = null,
    val mentionsCsv: String = "",
    val mediaPath: String? = null,
    val msgType: String? = null,
    val isViewOnce: Boolean = false,
    val durationSec: Int = 0
)

/**
 * Everything a bubble looks up about its message: what kind it is, whether its file is on the
 * phone, and the names and pictures of people. Working this out can read the disk and go through
 * the contacts, so [ChatRows] does it in the background.
 */
@Immutable
internal data class BubbleFacts(
    /** Where the photo, video, voice message or file is. Null while it isn't on the phone. */
    val localPath: String?,
    val isDocument: Boolean,
    val isContact: Boolean,
    val location: ParsedLocationPayload?,
    /** One to three emoji and nothing else. They are drawn big with no bubble behind them, like WhatsApp. */
    val isBigEmoji: Boolean,
    val albumCaption: String,
    /** The round forward button goes beside it: a photo or video that is here, or an album that is complete. */
    val canForward: Boolean,
    val sender: SenderDisplayInfo?,
    val senderName: String,
    val senderJid: String,
    val senderAvatarPath: String?,
    val senderAltJid: String,
    /** Your own picture, shown on the voice notes you send. */
    val ownAvatarJid: String,
    val ownAvatarPath: String?,
    val quote: QuoteFacts?,
    val mentions: ((String) -> String?)?
)

internal fun bubbleFacts(
    msg: ChatMessage,
    album: List<ChatMessage> = emptyList(),
    sender: SenderDisplayInfo? = null,
    senderAvatarPath: String? = null,
    senderAltJid: String = "",
    ownAvatarJid: String = "",
    ownAvatarPath: String? = null,
    quote: QuoteFacts? = null,
    mentions: ((String) -> String?)? = null
): BubbleFacts {
    fun isGroupId(text: String) = DeviceContactFallbackResolver.isGroupJidLikeIdentifier(text, msg.chatJid)
    val senderJid = msg.senderJid.takeIf { it.isNotBlank() && !isGroupId(it) }.orEmpty()
    val isPhotoOrVideo = msg.msgType == "IMAGE" || msg.msgType == "VIDEO" || msg.msgType == "GIF"
    return BubbleFacts(
        localPath = msg.localMediaPath?.takeIf { hasLocalMediaFile(msg) },
        isDocument = isDocumentMessage(msg),
        isContact = isContactMessage(msg),
        location = if (msg.msgType != "LOCATION" || msg.isDeletedBySender) null else parseLocationPayload(msg.body, msg.mimeType),
        // In groups the sender name sits above them with no bubble, as for stickers. A reply keeps
        // the bubble so the quoted message has a card (the emoji are still big).
        isBigEmoji = msg.msgType == "TEXT" &&
            !msg.isDeletedBySender &&
            msg.quotedId.isNullOrBlank() &&
            msg.linkUrl.isBlank() &&
            msg.mentionsCsv.isBlank() &&
            jumboEmojiCount(msg.body) > 0,
        albumCaption = MediaAlbum.caption(album),
        canForward = when {
            !isPhotoOrVideo -> false
            album.isNotEmpty() -> album.all { hasLocalMediaFile(it) }
            else -> hasLocalMediaFile(msg) && WaRealtimeService.isForwardableMessageType(msg)
        },
        sender = sender,
        senderName = sender?.primary?.takeIf { it.isNotBlank() && !isGroupId(it) }
            ?: msg.senderName.takeIf { it.isNotBlank() && !isGroupId(it) }
            ?: senderJid.substringBefore("@").takeIf { it.isNotBlank() }
            ?: "~ Member",
        senderJid = senderJid,
        senderAvatarPath = senderAvatarPath,
        senderAltJid = senderAltJid,
        ownAvatarJid = ownAvatarJid,
        ownAvatarPath = ownAvatarPath,
        quote = quote,
        mentions = mentions
    )
}

/** The message's own file is on the phone and isn't empty. */
internal fun hasLocalMediaFile(m: ChatMessage): Boolean =
    m.localMediaPath?.takeIf { it.isNotBlank() }?.let(::File)?.let { it.exists() && it.length() > 0L } == true
