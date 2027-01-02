package com.wa.beastclient.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.OutboxStatus
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.db.displayCopy
import com.wa.beastclient.data.media.MediaThumbs
import com.wa.beastclient.data.media.TranscriptModelDownloadState
import com.wa.beastclient.domain.contacts.MemberLabelStore
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.components.ContactMessageCard
import com.wa.beastclient.ui.components.DocumentMessageCard
import com.wa.beastclient.ui.components.InlineGif
import com.wa.beastclient.ui.components.InlineTimestampMessage
import com.wa.beastclient.ui.components.MediaBubbleSizing
import com.wa.beastclient.ui.components.MessageMetaCluster
import com.wa.beastclient.ui.components.QuotedPreview
import com.wa.beastclient.ui.components.TranscriptDownload
import com.wa.beastclient.ui.components.UploadStateOverlay
import com.wa.beastclient.ui.components.VoiceNoteBubble
import com.wa.beastclient.ui.components.formatMessageClock
import com.wa.beastclient.ui.components.resolveMentionsInText
import com.wa.beastclient.ui.components.trackMediaOrigin
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.LocalScreenSettled
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.motion.awaitScreenSettled
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppBubbleRadiusDp
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Who wrote it, above a message in a group: name, number, admin shield and member label. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BubbleSenderLine(
    msg: ChatMessage,
    facts: BubbleFacts,
    isSenderAdmin: Boolean,
    isMediaCard: Boolean,
    isDocCard: Boolean,
    hideContactNames: Boolean,
    hideProfilePictures: Boolean,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val senderDisplay = facts.sender
    val cleanSenderJid = facts.senderJid
    val palette = WuppChatColors.SenderNames
    val colorKey = senderDisplay?.keyForColor?.takeIf {
        it.isNotBlank() && it != "participant" && it != "group"
    } ?: cleanSenderJid.takeIf { it.isNotBlank() } ?: msg.senderName.ifBlank { msg.id }
    val c = palette[abs(colorKey.hashCode()) % palette.size]
    val resolvedPrimary = StealthMatrixManager.maskGroupSenderIfHidden(facts.senderName, hideContactNames)
    val resolvedPhone = if (hideContactNames) "" else senderDisplay?.secondaryPhone.orEmpty()
    val nameInset = when {
        isMediaCard -> 6.dp
        isDocCard -> 4.dp
        else -> 0.dp
    }
    Row(
        modifier = Modifier
            .then(
                if (!hideProfilePictures) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (actions.isPicking) actions.pick(msg) else actions.openSender(msg, facts) }
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (nameInset > 0.dp) {
                    Modifier.padding(horizontal = nameInset, vertical = 3.dp)
                } else {
                    Modifier.padding(bottom = 2.dp)
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = resolvedPrimary,
            color = c,
            fontWeight = FontWeight.SemiBold,
            fontSize = WuppTextSize.BodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (isSenderAdmin || senderDisplay?.keyForColor == "admin") {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = appString(R.string.chat_group_admin),
                tint = colors.accentGreen,
                modifier = Modifier.size(12.5.dp)
            )
        }
        if (resolvedPhone.isNotBlank()) {
            Text(
                text = resolvedPhone,
                color = colors.textSecondary,
                fontSize = WuppTextSize.Caption,
                maxLines = 1
            )
        }
    }
    // Member label the person set for this group, e.g. "Moderator" (#403): plain grey text under
    // the name, like WhatsApp, which leaves it out on a reply.
    val labelContext = LocalContext.current
    val labelVersion by MemberLabelStore.version.collectAsStateWithLifecycle()
    val isReply = !msg.quotedId.isNullOrBlank()
    val memberLabel = remember(msg.chatJid, cleanSenderJid, msg.senderJid, labelVersion, hideContactNames, isReply) {
        if (hideContactNames || isReply) "" else MemberLabelStore.labelFor(
            labelContext,
            msg.chatJid,
            listOfNotNull(
                cleanSenderJid,
                msg.senderJid,
                WaRealtimeService.persistedLidToPn[cleanSenderJid]
            )
        )
    }
    if (memberLabel.isNotBlank()) {
        Text(
            text = memberLabel,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Label,
            lineHeight = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Starts where the name starts.
            modifier = Modifier.padding(
                start = nameInset,
                end = nameInset,
                bottom = if (nameInset > 0.dp) 3.dp else 0.dp
            )
        )
    }
}

/** The message this one replies to: a colored bar, name, text and a small picture. A tap goes to it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BubbleQuote(
    msg: ChatMessage,
    quote: QuoteFacts,
    isChannel: Boolean,
    channelDisplayName: String,
    mentionDisplayResolver: ((String) -> String?)?,
    isMediaCard: Boolean,
    hideContactNames: Boolean,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val (quotedDisplay, quotedMentionsCsv, quotedMediaPath, quotedMsgType, quotedIsViewOnce, quotedDurationSec) = quote
    val rawQuoted = msg.quotedSender.orEmpty()
    val rawQPrimary = quotedDisplay?.primary?.takeIf { it.isNotBlank() } ?: when {
        isChannel && (rawQuoted.isBlank() || rawQuoted == msg.chatJid || rawQuoted.endsWith("@newsletter")) ->
            channelDisplayName.ifBlank { appString(R.string.chat_channel) }
        rawQuoted.endsWith("@newsletter") ->
            channelDisplayName.ifBlank { rawQuoted.substringBefore("@") }
        rawQuoted.contains("@") -> rawQuoted.substringBefore("@")
        rawQuoted.isNotBlank() -> rawQuoted
        else -> appString(R.string.chat_quoted_message)
    }
    val qPrimary = if (hideContactNames && rawQPrimary != com.wa.beastclient.core.i18n.appString(com.wa.beastclient.R.string.ui_call_you)) appString(R.string.chat_member) else rawQPrimary
    val qPhone = if (hideContactNames) "" else quotedDisplay?.secondaryPhone.orEmpty()
    val qAccent = when {
        isChannel || qPrimary == com.wa.beastclient.core.i18n.appString(com.wa.beastclient.R.string.ui_call_you) -> colors.brightGreen
        else -> WuppChatColors.SenderNames[abs((quotedDisplay?.keyForColor ?: rawQuoted).hashCode()) % 4]
    }
    // Type from the stored quoted message, else from the reply itself (#481).
    val qTypeUpper = QuotedPreview.type(quotedMsgType, msg.quotedType, msg.quotedBody)
    val qIsVisualMedia = qTypeUpper == "IMAGE" || qTypeUpper == "VIDEO" || qTypeUpper == "GIF" || qTypeUpper == "STICKER"
    val hasQuotedThumb = !quotedIsViewOnce && !quotedMediaPath.isNullOrBlank() && qIsVisualMedia
    // Not downloaded (or not stored here): the small preview that came with it.
    val quotedPreviewId = msg.quotedId?.trim().orEmpty()
    val usePreviewThumb = !hasQuotedThumb && !quotedIsViewOnce && qTypeUpper != "STICKER" && qIsVisualMedia
    val quotedThumbContext = LocalContext.current
    val quotedThumbBmp by produceState<ImageBitmap?>(
        initialValue = when {
            hasQuotedThumb -> cachedQuotedThumbnailBitmap(quotedMediaPath, qTypeUpper == "VIDEO")
            usePreviewThumb -> MediaThumbs.cachedSharp(quotedPreviewId)
            else -> null
        },
        quotedMediaPath,
        qTypeUpper,
        quotedIsViewOnce,
        quotedPreviewId
    ) {
        value = when {
            hasQuotedThumb -> withContext(Dispatchers.IO) {
                decodeQuotedThumbnailBitmap(quotedMediaPath, qTypeUpper == "VIDEO")
            }
            usePreviewThumb -> withContext(Dispatchers.IO) {
                MediaThumbs.loadSharp(quotedThumbContext, quotedPreviewId)
            }
            else -> null
        }
    }
    val durationSuffix = if (quotedDurationSec > 0) " (${formatVideoDuration(quotedDurationSec)})" else ""
    val mediaTypeFallback = when (qTypeUpper) {
        "IMAGE" -> appString(R.string.chat_photo)
        "VIDEO" -> appString(R.string.chat_video_2, durationSuffix)
        "PTT", "AUDIO" -> appString(R.string.chat_voice_message_2, durationSuffix)
        "DOCUMENT" -> appString(R.string.contact_info_document)
        "STICKER" -> appString(R.string.ui_chat_sticker)
        "GIF" -> "GIF"
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = 148.dp)
            .padding(
                start = if (isMediaCard) 3.dp else 0.dp,
                end = if (isMediaCard) 3.dp else 0.dp,
                bottom = 5.dp
            )
            .height(IntrinsicSize.Min)
            .heightIn(min = 46.dp, max = 56.dp)
            .clip(RoundedCornerShape(WuppRadius.Small))
            .background(colors.quotedBg)
            .combinedClickable(
                onClick = {
                    val targetId = msg.quotedId?.trim().orEmpty()
                    when {
                        actions.isPicking -> actions.pick(msg)
                        targetId.isNotEmpty() -> actions.openQuoted(targetId)
                    }
                },
                onLongClick = { actions.pick(msg) }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(qAccent)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.5.dp, vertical = 5.5.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = qPrimary,
                    color = qAccent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = WuppTextSize.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (qPhone.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = qPhone,
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Caption,
                        maxLines = 1
                    )
                }
            }
            // An old stored "Photo" placeholder shows as the translated label instead.
            val quotedText = QuotedPreview.text(msg.quotedBody, qTypeUpper)
            val resolvedQuotedBody = if (quotedMentionsCsv.isNotBlank() && mentionDisplayResolver != null) {
                resolveMentionsInText(quotedText, quotedMentionsCsv, mentionDisplayResolver)
            } else {
                quotedText
            }
            val displayQuotedText = resolvedQuotedBody.ifBlank {
                mediaTypeFallback.ifBlank { appString(R.string.chat_input_placeholder) }
            }
            val quotedTint = if (colors.isDark) WuppChatColors.QuoteTextDark else colors.textSecondary
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                when {
                    quotedIsViewOnce -> {
                        Icon(
                            painter = painterResource(R.drawable.ic_view_once),
                            contentDescription = null,
                            tint = quotedTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    qTypeUpper == "VIDEO" || qTypeUpper == "GIF" -> {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = quotedTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    qTypeUpper == "PTT" || qTypeUpper == "AUDIO" -> {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = quotedTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    qTypeUpper == "IMAGE" -> {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            tint = quotedTint,
                            modifier = Modifier.size(13.5.dp)
                        )
                    }
                }
                Text(
                    text = displayQuotedText,
                    color = quotedTint,
                    fontSize = WuppTextSize.BodySmall,
                    lineHeight = 16.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (quotedThumbBmp != null) {
            Box(
                modifier = Modifier.size(50.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = quotedThumbBmp!!,
                    contentDescription = mediaTypeFallback.ifBlank { appString(R.string.chat_quoted_media) },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (qTypeUpper == "VIDEO") {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(WuppChatColors.QuotePlayDisc),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

/** A view-once photo, video or voice message that can be opened here. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.ViewOnceBody(
    msg: ChatMessage,
    effectiveOutgoing: Boolean,
    hasVaultFile: Boolean,
    isViewOnceOpened: Boolean,
    isDownloadingMedia: Boolean,
    mediaDownloadError: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalWaColors.current
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val voLabel = when (msg.msgType.uppercase()) {
        "VIDEO" -> appString(R.string.contact_info_video_cd)
        "PTT", "AUDIO" -> appString(R.string.full_screen_media_viewer_voice_message)
        "IMAGE" -> appString(R.string.chat_photo)
        else -> appString(R.string.view_once_label)
    }
    val tintColor = when {
        isViewOnceOpened -> colors.textSecondary
        effectiveOutgoing -> colors.textPrimary
        else -> colors.brightGreen
    }
    val subLabel = when {
        hasVaultFile && isViewOnceOpened ->
            appString(R.string.view_once_marked_seen_tap_to_view)
        hasVaultFile && (msg.msgType == "PTT" || msg.msgType == "AUDIO") ->
            appString(R.string.chat_tap_to_play, formatVideoDuration(msg.durationSec))
        hasVaultFile -> appString(R.string.chat_saved_in_gallery_tap_to_view)
        isDownloadingMedia -> appString(R.string.document_message_card_downloading)
        !mediaDownloadError.isNullOrBlank() -> mediaDownloadError
        msg.durationSec > 0 -> appString(R.string.chat_tap_to_download, formatVideoDuration(msg.durationSec))
        else -> appString(R.string.contact_info_tap_to_download)
    }
    Row(
        modifier = Modifier
            .widthIn(min = 195.dp)
            .clip(RoundedCornerShape(WuppRadius.Medium))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 2.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tintColor.copy(alpha = 0.16f))
                .border(0.65.dp, tintColor.copy(alpha = 0.34f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isDownloadingMedia && !hasVaultFile) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = tintColor,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_view_once),
                    contentDescription = appString(R.string.chat_view_once, voLabel),
                    tint = tintColor,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = voLabel,
                color = tintColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = WuppTextSize.BodyLarge
            )
            Text(
                text = subLabel,
                color = colors.textSecondary,
                fontSize = WuppTextSize.Label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!hasVaultFile && !isDownloadingMedia) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = appString(R.string.chat_download_view_once),
                tint = tintColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
    Spacer(modifier = Modifier.height(3.dp))
    Row(modifier = Modifier.align(Alignment.End)) {
        MessageMetaCluster(
            timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
            isEdited = msg.isEdited,
            isEphemeral = msg.isEphemeral,
            isDeleted = msg.isDeletedBySender,
            deletedAtMs = msg.deletedAt,
            isFromMe = msg.isFromMe,
            deliveryStatus = msg.deliveryStatus,
            isPinned = msg.isPinned
        )
    }
}

/** A voice message or an audio file. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VoiceBody(
    msg: ChatMessage,
    isGroup: Boolean,
    facts: BubbleFacts,
    ghostPlayedActive: Boolean,
    isDownloadingMedia: Boolean,
    mediaDownloadError: String?,
    hideProfilePictures: Boolean,
    actions: BubbleActions
) {
    val hasAudioFile = facts.localPath != null
    val transcriptState by com.wa.beastclient.data.media.VoiceTranscriptionManager.state
        .collectAsStateWithLifecycle()
    LaunchedEffect(msg.id, hasAudioFile) {
        if (!hasAudioFile && !isDownloadingMedia && mediaDownloadError == null) {
            actions.download(msg, askedFor = false)
        }
    }
    Box {
        VoiceNoteBubble(
            msg = msg,
            ghostPlayedActive = ghostPlayedActive,
            onManualSendPlayedReceipt = { actions.markPlayed(msg) },
            onRequestDownload = { actions.download(msg, askedFor = true) },
            isDownloadingMedia = isDownloadingMedia,
            mediaDownloadError = mediaDownloadError,
            avatarJid = when {
                msg.isFromMe -> facts.ownAvatarJid
                isGroup -> msg.senderJid
                else -> msg.chatJid
            },
            avatarPath = if (msg.isFromMe) facts.ownAvatarPath else facts.senderAvatarPath,
            hideAvatar = hideProfilePictures,
            onClickAvatar = if (msg.isFromMe) null else ({ actions.openSender(msg, facts) }),
            resolvedSenderLabel = facts.sender?.primary,
            transcriptEnabled = transcriptState.isReady,
            isTranscribing = msg.id in transcriptState.activeMessageIds,
            transcriptError = transcriptState.failedMessageIds[msg.id],
            liveTranscript = transcriptState.liveTexts[msg.id],
            transcriptDownload = transcriptState.missingLanguages[msg.id]?.let { code ->
                TranscriptDownload(
                    language = com.wa.beastclient.data.media.TranscriptCatalog.language(code)?.nativeName ?: code,
                    sizeMb = com.wa.beastclient.data.media.VoiceTranscriptionManager.downloadMb(code, transcriptState),
                    progress = (transcriptState.downloadState as? TranscriptModelDownloadState.Downloading)?.progress
                )
            },
            onRequestTranscribe = if (actions.canTranscribe) ({ actions.transcribe(msg) }) else null
        )
        PickCover(msg, actions)
    }
}

/** Photos and videos sent together, with their caption. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumBody(
    msg: ChatMessage,
    album: List<ChatMessage>,
    albumCaption: String,
    edge: MediaEdge,
    mentionDisplayResolver: ((String) -> String?)?,
    downloading: Set<String>,
    actions: BubbleActions
) {
    Column {
        MediaAlbumGrid(
            items = album,
            newest = msg,
            edge = edge,
            isSelectionMode = actions.isPicking,
            isItemDownloading = { it in downloading },
            onOpenItem = { actions.openMedia(it) },
            onDownloadItem = { item, askedFor -> actions.download(item, askedFor) },
            onOpenAlbum = { actions.openAlbum(album) },
            onToggleSelect = { actions.pick(msg) },
            onLongPress = { actions.pickAlbum(album) },
            showTime = albumCaption.isBlank(),
            onCancelItemUpload = { actions.cancelUpload(it) },
            onRetryItemUpload = { actions.retryUpload(it) }
        )
        // The caption goes under the whole album, with the time, like WhatsApp (#622).
        if (albumCaption.isNotBlank()) {
            Box(modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)) {
                InlineTimestampMessage(
                    // The caption may come from another photo in the album: only load more text when it's this one's.
                    msg = msg.displayCopy(
                        body = albumCaption,
                        isBodyCut = msg.isBodyCut && msg.body == albumCaption
                    ),
                    mentionDisplayResolver = mentionDisplayResolver
                )
            }
        }
    }
}

/** Where the time sits on a photo, and its color, measured from WhatsApp's chat. */
internal val PhotoTimeEnd = 11.dp
internal val PhotoTimeBottom = 7.dp
internal val PhotoTimeColor = Color.White.copy(alpha = 0.92f)

/** One photo, video or GIF, with its caption. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoOrVideoBody(
    msg: ChatMessage,
    isChannel: Boolean,
    edge: MediaEdge,
    localPath: String?,
    mentionDisplayResolver: ((String) -> String?)?,
    isDownloadingMedia: Boolean,
    mediaDownloadError: String?,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val localFile = remember(localPath) { localPath?.let(::File) }
    val isImageGif = msg.mimeType.equals("image/gif", ignoreCase = true) ||
        localFile?.extension.equals("gif", ignoreCase = true) == true
    val isVideo = !isImageGif && (
        msg.msgType == "VIDEO" ||
            msg.msgType == "GIF" ||
            msg.mimeType.startsWith("video/", ignoreCase = true)
        )
    val isPureVideo = msg.msgType == "VIDEO" ||
        (msg.mimeType.startsWith("video/", ignoreCase = true) && msg.msgType != "GIF")
    // Part A6.5: your own photo or video on its way up, or not sent.
    val showUploadState = msg.isFromMe &&
        (msg.deliveryStatus == OutboxStatus.PENDING || msg.deliveryStatus == OutboxStatus.FAILED) &&
        !actions.isPicking
    // Cached previews show at once and at their real size when a bubble scrolls
    // back in; before, every bubble re-decoded its photo (or re-extracted a video
    // frame) each time it appeared, and jumped in size when that finished.
    val previewKey = if (localFile != null && !isImageGif) {
        mediaPreviewCacheKey(localFile.absolutePath, isVideo)
    } else {
        null
    }
    val mediaScreenSettled = LocalScreenSettled.current
    val previewMeta by produceState(
        initialValue = previewKey?.let { MediaPreviewCache.get(it) },
        key1 = localFile?.absolutePath,
        key2 = isVideo,
        key3 = isImageGif
    ) {
        value = if (localFile == null || isImageGif || previewKey == null) {
            null
        } else {
            MediaPreviewCache.get(previewKey) ?: run {
                // A photo that isn't cached yet decodes after the chat has slid in,
                // so the slide doesn't stutter. Its box already has the right size.
                awaitScreenSettled(mediaScreenSettled)
                withContext(Dispatchers.IO) {
                    loadMediaPreviewMeta(localFile.absolutePath, isVideo)
                }
            }
        }
    }
    LaunchedEffect(msg.id, localFile != null) {
        // Never auto-request full VIDEO on scroll so large videos never auto-download
        if (localFile == null && !isPureVideo && !isDownloadingMedia && mediaDownloadError == null) {
            actions.download(msg, askedFor = false)
        }
    }
    val loadedBmp = previewMeta?.bitmap
    // The small preview that came with the message, softly blurred, shown until the
    // real picture is here: before download, and while a downloaded one decodes (#481).
    val thumbContext = LocalContext.current
    val needsPreviewThumb = loadedBmp == null && !(localFile != null && isImageGif)
    val previewThumb by produceState(
        initialValue = if (needsPreviewThumb) MediaThumbs.cachedBlurred(msg.id) else null,
        msg.id,
        needsPreviewThumb
    ) {
        if (needsPreviewThumb && value == null) {
            value = withContext(Dispatchers.IO) { MediaThumbs.loadBlurred(thumbContext, msg.id) }
        }
    }
    val origW = previewMeta?.origWidth?.takeIf { it > 0 } ?: (loadedBmp?.width ?: 0)
    val origH = previewMeta?.origHeight?.takeIf { it > 0 } ?: (loadedBmp?.height ?: 0)
    // Shape for the box, best first: the decoded file, the size the sender
    // reported, then the embedded preview (same shape, just tiny). The last one
    // covers messages that came without a size, so their box doesn't jump (A6.1).
    val (shapeW, shapeH) = inlineMediaShape(
        decodedW = origW, decodedH = origH,
        reportedW = msg.mediaWidth, reportedH = msg.mediaHeight,
        thumbW = previewThumb?.width ?: 0, thumbH = previewThumb?.height ?: 0
    )
    val mediaRatio = if (shapeW > 0 && shapeH > 0) {
        (shapeW.toFloat() / shapeH.toFloat()).coerceIn(0.45f, 2.2f)
    } else {
        null
    }
    // Official WhatsApp HD thresholds: videos >= 720p, photos >= 2000px longest side
    // Also "HD" when WhatsApp sent an HD copy (hidden as a duplicate, #412), and judged from the
    // size the sender reported, so the badge shows before download too.
    val hdCheckW = if (origW > 0 && origH > 0) origW else msg.mediaWidth
    val hdCheckH = if (origW > 0 && origH > 0) origH else msg.mediaHeight
    val isHdMedia = (msg.hasHdCopy && !isImageGif) || if (hdCheckW > 0 && hdCheckH > 0) {
        val minSide = minOf(hdCheckW, hdCheckH)
        val maxSide = maxOf(hdCheckW, hdCheckH)
        if (isPureVideo) (minSide >= 720 || maxSide >= 1280)
        else if (!isVideo && !isImageGif) maxSide >= 2000
        else false
    } else {
        false
    }
    // Real shape inside a max box: uses the decoded file when we have it, else the
    // size the sender reported, so the bubble is right before download and doesn't jump.
    val mediaScreenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val (mediaWidthDp, mediaHeightDp) = if (isChannel) {
        null to (mediaRatio?.let { (340f / it).coerceIn(170f, 340f).dp } ?: 220.dp)
    } else {
        val fitted = MediaBubbleSizing.fit(
            mediaWidth = shapeW,
            mediaHeight = shapeH,
            maxWidthDp = MediaBubbleSizing.maxWidthFor(mediaScreenWidthDp)
        )
        fitted.widthDp.dp + edge.tail to fitted.heightDp.dp
    }
    // Image corners follow the bubble: inset by the thin edge, or cut by the bubble
    // itself when the photo has no frame.
    val bubbleRadiusDp = LocalWuppBubbleRadiusDp.current.toFloat()
    val mediaCornerRadius = when {
        isChannel -> WuppRadius.Medium
        edge.flush -> 0.dp
        else -> (bubbleRadiusDp - 3f).coerceAtLeast(4f).dp
    }
    val mediaBoxSizeMod = if (mediaWidthDp != null) {
        Modifier.width(mediaWidthDp).height(mediaHeightDp)
    } else {
        Modifier.fillMaxWidth().height(mediaHeightDp)
    }
    Box(
        modifier = mediaBoxSizeMod
            // So the full-screen viewer can grow out of this bubble.
            .trackMediaOrigin(msg.id)
            .clip(RoundedCornerShape(mediaCornerRadius))
            .combinedClickable(
                onClick = {
                    when {
                        actions.isPicking -> actions.pick(msg)
                        localFile != null -> actions.openMedia(msg)
                        else -> actions.download(msg, askedFor = true)
                    }
                },
                onLongClick = { actions.pick(msg) }
            )
    ) {
        // Behind a photo that isn't here yet, or one with see-through parts, so the wallpaper
        // doesn't show in them.
        if (edge.flush && (loadedBmp ?: previewThumb)?.hasAlpha != false) {
            Box(Modifier.matchParentSize().background(if (msg.isFromMe) colors.outgoingBubble else colors.incomingBubble))
        }
        // The middle of the photo without the tail, where the round buttons belong.
        val centerShift = (edge.tailStart - edge.tailEnd) / 2
        if (localFile != null) {
            if (isImageGif) {
                coil3.compose.AsyncImage(
                    model = localFile,
                    contentDescription = msg.body.ifBlank { "GIF" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (loadedBmp != null) {
                // The real picture fades in over the blurred preview, like
                // WhatsApp. One already in memory (scrolling back) shows at once.
                val sharpAlpha = remember(msg.id) {
                    androidx.compose.animation.core.Animatable(if (previewThumb == null) 1f else 0f)
                }
                LaunchedEffect(msg.id) {
                    sharpAlpha.animateTo(
                        1f,
                        tween(durationMillis = WuppMotion.MEDIUM_MS, easing = WuppMotion.StandardEasing)
                    )
                }
                if (sharpAlpha.value < 1f) {
                    previewThumb?.let { thumb ->
                        Image(
                            bitmap = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Image(
                    bitmap = loadedBmp,
                    contentDescription = msg.body,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = sharpAlpha.value }
                )
            } else if (previewThumb != null) {
                Image(
                    bitmap = previewThumb!!,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                WuppChatColors.PhotoWaiting
                            )
                        )
                )
            }
            val isGif = isVideo && !isPureVideo
            if (isGif && !showUploadState) {
                InlineGif(
                    file = localFile,
                    canReplay = !actions.isPicking,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // A photo keeps its own colors down to the edge, like WhatsApp. Only where the white
            // time or video length would be hard to read does the bottom get a little darker.
            val needsFade = isVideo || isImageGif || (msg.body.isBlank() && previewMeta?.isBrightUnderTime == true)
            if (needsFade) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                            )
                        )
                )
            }
            if (isPureVideo && !showUploadState) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = centerShift)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.50f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = appString(R.string.chat_play_video),
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            if (isHdMedia || (isPureVideo && msg.durationSec > 0)) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = PhotoTimeEnd + edge.tailStart, bottom = PhotoTimeBottom),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isHdMedia) {
                        HdMediaBadge()
                    }
                    if (isPureVideo && msg.durationSec > 0) {
                        Text(
                            text = formatVideoDuration(msg.durationSec),
                            color = Color.White,
                            fontSize = WuppTextSize.BodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        } else {
            val thumb = previewThumb
            val sizeLabel = formatMediaSizeLabel(msg.fileSize)
            val typeLabel = if (isVideo) appString(R.string.chat_video_2, "") else appString(R.string.chat_photo)
            val stateLabel = when {
                isDownloadingMedia -> if (sizeLabel.isNotBlank()) appString(R.string.chat_downloading, sizeLabel) else appString(R.string.document_message_card_downloading)
                mediaDownloadError != null -> appString(R.string.chat_tap_to_retry, sizeLabel)
                else -> typeLabel + sizeLabel
            }
            val showRetryColor = mediaDownloadError != null && !isDownloadingMedia
            val downloadIcon = if (isVideo || msg.fileSize > 0) Icons.Rounded.Download else Icons.Rounded.Image
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.quotedBg),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    // Blurred preview with a compact download pill on top (#481).
                    Image(
                        bitmap = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.10f))
                    )
                    val pillLabel = when {
                        isDownloadingMedia || mediaDownloadError != null -> stateLabel
                        sizeLabel.isNotBlank() -> sizeLabel.removePrefix(" · ")
                        else -> typeLabel
                    }
                    if (!showUploadState) Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isDownloadingMedia) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = downloadIcon,
                                contentDescription = appString(R.string.chat_doc_download, msg.msgType),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = pillLabel,
                            color = if (showRetryColor) WuppChatColors.Retry else Color.White,
                            fontSize = WuppTextSize.BodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (!showUploadState) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(WuppChatColors.PhotoDisc),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isDownloadingMedia) {
                                CircularProgressIndicator(
                                    color = colors.accentGreen,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(
                                    imageVector = downloadIcon,
                                    contentDescription = appString(R.string.chat_doc_download, msg.msgType),
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = stateLabel,
                            color = if (showRetryColor) WuppChatColors.Retry else colors.textSecondary,
                            fontSize = WuppTextSize.BodySmall
                        )
                    }
                }
                if (isVideo && msg.durationSec > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = PhotoTimeEnd + edge.tailStart, bottom = PhotoTimeBottom)
                    ) {
                        Text(
                            text = formatVideoDuration(msg.durationSec),
                            color = if (thumb != null) Color.White else colors.textSecondary,
                            fontSize = WuppTextSize.BodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
        if (msg.body.isBlank()) {
            // White on a picture. On an empty box, which is light in the light themes, the bubble's own color.
            val onPicture = localFile != null || previewThumb != null
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = PhotoTimeEnd + edge.tailEnd, bottom = PhotoTimeBottom)
            ) {
                MessageMetaCluster(
                    timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
                    isEdited = msg.isEdited,
                    isEphemeral = msg.isEphemeral,
                    isDeleted = msg.isDeletedBySender,
                    deletedAtMs = msg.deletedAt,
                    isFromMe = msg.isFromMe,
                    deliveryStatus = msg.deliveryStatus,
                    tintOverride = PhotoTimeColor.takeIf { onPicture },
                    isPinned = msg.isPinned,
                    onPhoto = onPicture
                )
            }
        }
        if (showUploadState) {
            UploadStateOverlay(
                messageId = msg.id,
                notSent = msg.deliveryStatus == OutboxStatus.FAILED,
                onCancel = { actions.cancelUpload(msg) },
                onRetry = { actions.retryUpload(msg) },
                modifier = Modifier.align(Alignment.Center).offset(x = centerShift)
            )
        }
    }
    if (msg.body.isNotBlank()) {
        Box(modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)) {
            InlineTimestampMessage(
                msg = msg,
                mentionDisplayResolver = mentionDisplayResolver
            )
        }
    }
}

/** A poll with its live votes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.PollBody(
    msg: ChatMessage,
    effectiveOutgoing: Boolean,
    actions: BubbleActions
) {
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val context = LocalContext.current
    val pollDao = remember { com.wa.beastclient.data.db.WaUiDatabase.getInstance(context).waDao() }
    val poll by remember(msg.id) { pollDao.observePoll(msg.id) }.collectAsStateWithLifecycle(initialValue = null)
    val pollVotes by remember(msg.id) { pollDao.observePollVotes(msg.id) }.collectAsStateWithLifecycle(initialValue = emptyList())
    Box {
        com.wa.beastclient.ui.components.PollMessageCard(
            question = msg.body,
            poll = poll,
            votes = pollVotes,
            isFromMe = effectiveOutgoing,
            canVote = actions.canVote && poll != null && !actions.isPicking,
            voterName = { actions.voterName(it) },
            onVote = { picked -> actions.vote(msg, picked) },
            onLongClick = { actions.pick(msg) },
            onBlockedTap = { if (actions.isPicking) actions.pick(msg) }
        )
        PickCover(msg, actions)
    }
    Row(
        modifier = Modifier
            .align(Alignment.End)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        MessageMetaCluster(
            timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
            isEdited = msg.isEdited,
            isEphemeral = msg.isEphemeral,
            isDeleted = msg.isDeletedBySender,
            deletedAtMs = msg.deletedAt,
            isFromMe = msg.isFromMe,
            deliveryStatus = msg.deliveryStatus,
            isPinned = msg.isPinned
        )
    }
}

/** A business message with buttons, a list or cards. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BusinessBody(
    msg: ChatMessage,
    isDownloadingMedia: Boolean,
    mediaDownloadError: String?,
    actions: BubbleActions
) {
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val card = remember(msg.interactiveJson, msg.body) {
        com.wa.beastclient.ui.components.parseInteractiveCard(msg.interactiveJson)
            ?: com.wa.beastclient.ui.components.InteractiveCard(body = msg.body)
    }
    com.wa.beastclient.ui.components.InteractiveMessageCard(
        msg = msg,
        card = card,
        isSelectionMode = actions.isPicking,
        isDownloading = isDownloadingMedia,
        downloadError = mediaDownloadError,
        onRequestDownload = { actions.download(msg, askedFor = true) },
        onAutoRequestDownload = { actions.download(msg, askedFor = false) },
        onOpenPicture = { actions.openMedia(msg) },
        onToggleSelect = { actions.pick(msg) },
        onLongClick = { actions.pick(msg) },
        metaCluster = {
            MessageMetaCluster(
                timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
                isEdited = msg.isEdited,
                isEphemeral = msg.isEphemeral,
                isDeleted = msg.isDeletedBySender,
                deletedAtMs = msg.deletedAt,
                isFromMe = msg.isFromMe,
                deliveryStatus = msg.deliveryStatus,
                isPinned = msg.isPinned
            )
        }
    )
}

/** A shared contact. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.ContactBody(
    msg: ChatMessage,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    Box {
        ContactMessageCard(
            msg = msg,
            colors = colors,
            onLongClick = { actions.pick(msg) },
            onMessageClick = { phone ->
                val digits = phone.filter { it.isDigit() }
                when {
                    actions.isPicking -> actions.pick(msg)
                    digits.isNotBlank() -> actions.openChat("$digits@s.whatsapp.net")
                }
            }
        )
        PickCover(msg, actions)
    }
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .align(Alignment.End)
            .padding(horizontal = 4.dp)
    ) {
        MessageMetaCluster(
            timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
            isEdited = msg.isEdited,
            isEphemeral = msg.isEphemeral,
            isDeleted = msg.isDeletedBySender,
            deletedAtMs = msg.deletedAt,
            isFromMe = msg.isFromMe,
            deliveryStatus = msg.deliveryStatus,
            isPinned = msg.isPinned
        )
    }
}

/** A file: PDF, Office, archive and so on. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.DocumentBody(
    msg: ChatMessage,
    localPath: String?,
    isDownloadingMedia: Boolean,
    mediaDownloadError: String?,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val localDocFile = remember(localPath) { localPath?.let(::File) }
    LaunchedEffect(msg.id, localDocFile != null) {
        if (localDocFile == null && !isDownloadingMedia && mediaDownloadError == null) {
            actions.download(msg, askedFor = false)
        }
    }
    DocumentMessageCard(
        msg = msg,
        localFile = localDocFile,
        colors = colors,
        isDownloading = isDownloadingMedia,
        errorMsg = mediaDownloadError,
        onClick = {
            when {
                actions.isPicking -> actions.pick(msg)
                localDocFile != null -> actions.openDocument(msg)
                else -> actions.download(msg, askedFor = true)
            }
        },
        onLongClick = { actions.pick(msg) },
        onSaveToDownloads = if (localDocFile != null && !actions.isPicking) ({ actions.saveDocument(msg) }) else null
    )
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .align(Alignment.End)
            .padding(horizontal = 4.dp)
    ) {
        MessageMetaCluster(
            timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
            isEdited = msg.isEdited,
            isEphemeral = msg.isEphemeral,
            isDeleted = msg.isDeletedBySender,
            deletedAtMs = msg.deletedAt,
            isFromMe = msg.isFromMe,
            deliveryStatus = msg.deliveryStatus,
            isPinned = msg.isPinned
        )
    }
}

/** Stands in for a message that couldn't be decrypted yet. */
@Composable
internal fun ColumnScope.WaitingBody(
    msg: ChatMessage
) = NoticeBody(
    msg = msg,
    icon = Icons.Rounded.History,
    text = msg.body.ifBlank { appString(R.string.chat_waiting_for_this_message_this_may) }
)

/** Stands in for a one-time code, which WhatsApp only shows on the phone. */
@Composable
internal fun ColumnScope.CodeOnPhoneBody(
    msg: ChatMessage
) = NoticeBody(
    msg = msg,
    icon = Icons.Rounded.PhoneAndroid,
    text = stringResource(R.string.code_on_phone_note)
)

@Composable
private fun ColumnScope.NoticeBody(
    msg: ChatMessage,
    icon: ImageVector,
    text: String
) {
    val colors = LocalWaColors.current
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    Row(
        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = colors.textSecondary,
            fontStyle = FontStyle.Italic,
            fontSize = WuppTextSize.Body,
            lineHeight = 18.sp
        )
    }
    Spacer(modifier = Modifier.height(3.dp))
    Row(modifier = Modifier.align(Alignment.End)) {
        MessageMetaCluster(
            timeText = formatMessageClock(msg.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
            isEdited = false,
            isEphemeral = msg.isEphemeral,
            isDeleted = msg.isDeletedBySender,
            deletedAtMs = msg.deletedAt,
            isFromMe = msg.isFromMe,
            deliveryStatus = msg.deliveryStatus,
            isPinned = msg.isPinned
        )
    }
}

/** Lies over buttons and players while messages are being picked, so a tap anywhere picks this one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.PickCover(msg: ChatMessage, actions: BubbleActions) {
    if (!actions.isPicking) return
    Box(
        modifier = Modifier
            .matchParentSize()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { actions.pick(msg) },
                onLongClick = { actions.pick(msg) }
            )
    )
}

/** The reactions, overlapping the bottom of the bubble. A tap shows who reacted. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReactionPill(
    msg: ChatMessage,
    resolvedReactionText: String,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val reactInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .offset(y = (-6).dp)
            .padding(horizontal = 8.dp)
            .clip(CircleShape)
            .background(if (colors.isDark) WuppChatColors.ReactionPillDark else colors.elevatedBar)
            .border(1.4.dp, colors.chatCanvas, CircleShape)
            .then(
                if (actions.canOpenReactions) {
                    Modifier.clickable(
                        interactionSource = reactInteraction,
                        indication = ripple(),
                        onClick = { if (actions.isPicking) actions.pick(msg) else actions.openReactions(msg) }
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = resolvedReactionText,
            color = colors.textPrimary,
            fontSize = WuppTextSize.BodyLarge
        )
    }
}

/** The round forward button beside a photo or video. */
@Composable
internal fun QuickForwardButton(onQuickForward: () -> Unit, modifier: Modifier) {
    val colors = LocalWaColors.current
    Box(
        modifier = modifier
            .size(QUICK_FORWARD_BUTTON_DP.dp)
            .clip(CircleShape)
            .clickable(onClick = onQuickForward),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(QUICK_FORWARD_CIRCLE_DP.dp)
                .background(
                    if (colors.isDark) WuppChatColors.ForwardButtonDark else WuppChatColors.ForwardButtonLight,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ChatIcons.Forward,
                contentDescription = appString(R.string.chat_forward_media),
                tint = if (colors.isDark) Color.White else colors.textPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

internal fun resolveCallMessageIsVideo(callBody: String): Boolean =
    callBody.substringBefore("|").contains("Video", ignoreCase = true)

/** Touch size of the forward button beside photos and videos. Its circle is smaller, see [QUICK_FORWARD_CIRCLE_DP]. */
internal const val QUICK_FORWARD_BUTTON_DP = 40
/** The circle you see, as big as WhatsApp's. */
internal const val QUICK_FORWARD_CIRCLE_DP = 32
/** Between the photo and the touch area, which leaves about 8 dp to the circle. */
internal const val QUICK_FORWARD_GAP_DP = 4

/**
 * How a photo, video or album meets its bubble. [flush]: it is the whole bubble, with no frame.
 * The tail is then part of the picture, so what sits on top moves in by [tailStart] or [tailEnd].
 */
internal data class MediaEdge(val flush: Boolean, val tailStart: Dp = 0.dp, val tailEnd: Dp = 0.dp) {
    val tail: Dp get() = tailStart + tailEnd

    companion object {
        val Framed = MediaEdge(flush = false)
    }
}

/**
 * Width and height to shape a photo or video bubble by (A6.1): the decoded file when there is
 * one, else the size the sender reported, else the small preview that came inside the message.
 * (0, 0) when none is known.
 */
internal fun inlineMediaShape(
    decodedW: Int,
    decodedH: Int,
    reportedW: Int,
    reportedH: Int,
    thumbW: Int,
    thumbH: Int
): Pair<Int, Int> = when {
    decodedW > 0 && decodedH > 0 -> decodedW to decodedH
    reportedW > 0 && reportedH > 0 -> reportedW to reportedH
    thumbW > 0 && thumbH > 0 -> thumbW to thumbH
    else -> 0 to 0
}

/**
 * A view-once message as one slim line, like WhatsApp: the "1" ring, a short label, and the time
 * on the same line. Used for "Opened" and for "Open in official WhatsApp".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ViewOnceSlimRow(
    text: String,
    iconTint: Color,
    textColor: Color,
    italic: Boolean,
    contentDescription: String,
    timeText: String,
    msg: ChatMessage,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(WuppRadius.Medium))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_view_once),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = textColor,
            fontSize = WuppTextSize.Body,
            fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.align(Alignment.Bottom)) {
            MessageMetaCluster(
                timeText = timeText,
                isEdited = false,
                isEphemeral = msg.isEphemeral,
                isDeleted = msg.isDeletedBySender,
                deletedAtMs = msg.deletedAt,
                isFromMe = msg.isFromMe,
                deliveryStatus = msg.deliveryStatus,
                isPinned = msg.isPinned
            )
        }
    }
}
