package com.wa.beastclient.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.calling.OfficialWhatsAppHelper
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.MSG_TYPE_CODE_ON_PHONE
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.db.PollVoteEntity
import com.wa.beastclient.domain.stealth.ChatTextDirection
import com.wa.beastclient.ui.components.BusinessCardInset
import com.wa.beastclient.ui.components.CallMessageCard
import com.wa.beastclient.ui.components.InlineTimestampMessage
import com.wa.beastclient.ui.components.LocationMessageCard
import com.wa.beastclient.ui.components.MediaBubbleSizing
import com.wa.beastclient.ui.components.MessageMetaCluster
import com.wa.beastclient.ui.components.ParsedLocationPayload
import com.wa.beastclient.ui.components.VoiceSidePad
import com.wa.beastclient.ui.components.VoiceTopPad
import com.wa.beastclient.ui.components.clipBubble
import com.wa.beastclient.ui.components.formatMessageClock
import com.wa.beastclient.ui.components.openLocationInMaps
import com.wa.beastclient.ui.components.parseCallLog
import com.wa.beastclient.ui.components.styledBubbleShape
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppBubbleRadiusDp
import com.wa.beastclient.ui.theme.LocalWuppBubbleStyle
import com.wa.beastclient.ui.theme.LocalWuppChatTextDirection
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppStickerSizeDp
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WaColors
import com.wa.beastclient.ui.theme.WuppBubbleStyle
import com.wa.beastclient.ui.theme.WuppRadius

/** What taps on a bubble do. Without a chat behind it, as on the message info page, they do nothing. */
@Stable
internal interface BubbleActions {
    /**
     * Messages are being picked, so a tap picks one more. Read it at the moment of the tap. Only a
     * part that looks different while picking should read it while drawing.
     */
    val isPicking: Boolean get() = false
    val canForward: Boolean get() = false
    val canOpenReactions: Boolean get() = false
    val canTranscribe: Boolean get() = false
    val canVote: Boolean get() = false

    /** A long-press, or a tap while picking. */
    fun pick(msg: ChatMessage) {}
    fun pickAlbum(items: List<ChatMessage>) {}
    fun openSender(msg: ChatMessage, facts: BubbleFacts) {}
    fun openQuoted(id: String) {}
    fun openChat(jid: String) {}
    fun openMedia(msg: ChatMessage) {}
    fun openAlbum(items: List<ChatMessage>) {}
    fun openSticker(msg: ChatMessage) {}
    fun openDocument(msg: ChatMessage) {}
    fun openReactions(msg: ChatMessage) {}
    fun openEdits(msg: ChatMessage) {}
    fun saveDocument(msg: ChatMessage) {}

    /** [askedFor]: you tapped it. Otherwise it's Wupp getting a small file ready by itself. */
    fun download(msg: ChatMessage, askedFor: Boolean) {}
    fun askBeforeViewOnce(msg: ChatMessage) {}
    fun cancelUpload(msg: ChatMessage) {}
    fun retryUpload(msg: ChatMessage) {}
    fun forward(msg: ChatMessage, album: List<ChatMessage>) {}
    fun transcribe(msg: ChatMessage) {}
    fun markPlayed(msg: ChatMessage) {}
    fun callBack(isVideo: Boolean) {}
    fun openCallMenu(msg: ChatMessage) {}
    fun vote(msg: ChatMessage, picked: List<String>) {}

    /** Names can change while a poll is on screen, so this is read while drawing. */
    fun voterName(vote: PollVoteEntity): String = vote.voterJid.substringBefore("@")

    /** For bubbles that are only looked at. */
    object None : BubbleActions
}

/** What all bubbles of a chat have in common. */
@Immutable
internal data class BubbleLook(
    val isGroup: Boolean,
    val isChannel: Boolean = false,
    val channelName: String = "",
    val tails: Boolean = true,
    /** #481: the tail is on the first bubble of a run (WhatsApp's way), or on the last one. */
    val tailOnTop: Boolean = false,
    /** Only admins write here, so the shield goes beside every name. */
    val sendersAreAdmins: Boolean = false,
    val hidesNames: Boolean = false,
    val hidesPictures: Boolean = false,
    /** Playing a voice message doesn't tell the sender. */
    val playedReceiptsBlocked: Boolean = false
)

/** What changes about a bubble while its message stays the same. */
@Immutable
internal data class BubbleNow(
    /** Of this message, or of the album's photos: which are coming in. */
    val downloading: Set<String> = emptySet(),
    val downloadError: String? = null,
    val reactions: String = ""
)

/** One message: the sender's picture, the bubble, its reactions and the forward button. */
@Composable
internal fun MessageBubble(
    plan: RowPlan,
    facts: BubbleFacts,
    look: BubbleLook,
    actions: BubbleActions,
    now: BubbleNow = BubbleNow(),
    spots: BubbleSpots? = null
) {
    val msg = plan.msg
    val frame = rememberBubbleFrame(plan, facts, look)
    val outgoing = msg.isFromMe && !look.isChannel
    val showGutter = look.isGroup && !outgoing
    PickableRow(
        msg = msg,
        actions = actions,
        canForward = facts.canForward && actions.canForward && !look.isChannel && frame.isMediaCard,
        // The forward button sits in the row's side margin; without this it was squeezed out on narrow phones.
        padding = { forwardRoom ->
            PaddingValues(
                start = when {
                    look.isChannel -> 0.5.dp
                    outgoing -> (48.5.dp - forwardRoom).coerceAtLeast(0.dp)
                    else -> frame.tailRoomStart
                },
                end = when {
                    look.isChannel -> 0.5.dp
                    outgoing -> frame.tailRoomEnd
                    showGutter -> (30.5.dp - forwardRoom).coerceAtLeast(0.dp)
                    else -> (44.5.dp - forwardRoom).coerceAtLeast(0.dp)
                }
            )
        },
        arrangement = when {
            look.isChannel -> Arrangement.Center
            outgoing -> Arrangement.End
            else -> Arrangement.Start
        }
    ) { showForward ->
        if (showGutter) {
            if (plan.showsSender && !look.isChannel) SenderPicture(msg, facts, look, actions)
            else Spacer(modifier = Modifier.width(34.dp))
        }
        if (outgoing && showForward) {
            QuickForwardButton(
                { actions.forward(msg, plan.album) },
                Modifier.align(Alignment.CenterVertically).padding(end = QUICK_FORWARD_GAP_DP.dp)
            )
        }
        Column(
            // Measured after the forward button, so the bubble narrows a little rather than
            // pushing the button off a narrow screen.
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start
        ) {
            BubbleCard(plan, facts, look, frame, now, actions, spots)
            // Overlaps the bottom of the bubble.
            val reactions = now.reactions.ifBlank { msg.reactionSummary }
            if (reactions.isNotBlank()) ReactionPill(msg, reactions, actions)
        }
        if (!outgoing && showForward) {
            QuickForwardButton(
                { actions.forward(msg, plan.album) },
                Modifier.align(Alignment.CenterVertically).padding(start = QUICK_FORWARD_GAP_DP.dp)
            )
        }
    }
}

/**
 * The row around a bubble. While messages are being picked, a tap beside the bubble picks it too
 * and the forward button is gone. Reads that by itself, so a long-press doesn't redraw every bubble.
 */
@Composable
private fun PickableRow(
    msg: ChatMessage,
    actions: BubbleActions,
    canForward: Boolean,
    padding: (forwardRoom: Dp) -> PaddingValues,
    arrangement: Arrangement.Horizontal,
    content: @Composable RowScope.(showForward: Boolean) -> Unit
) {
    val picking = actions.isPicking
    val showForward = canForward && !picking
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (picking) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { actions.pick(msg) }
                } else {
                    Modifier
                }
            )
            .padding(padding(if (showForward) QUICK_FORWARD_BUTTON_DP.dp + QUICK_FORWARD_GAP_DP.dp else 0.dp)),
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.Top
    ) { content(showForward) }
}

/** The small round picture beside the first message of someone in a group. */
@Composable
private fun SenderPicture(msg: ChatMessage, facts: BubbleFacts, look: BubbleLook, actions: BubbleActions) {
    val name = facts.sender?.primary ?: msg.senderName
    val showInitials = !look.hidesPictures && !look.hidesNames && name != "~ Member" && name != "Group Admin"
    Box(
        modifier = Modifier
            .padding(top = 1.dp, end = 6.dp)
            .then(
                if (look.hidesPictures) {
                    Modifier
                } else {
                    Modifier.clickable {
                        if (actions.isPicking) actions.pick(msg) else actions.openSender(msg, facts)
                    }
                }
            )
    ) {
        ContactAvatar(
            jid = msg.senderJid,
            avatarPath = if (look.hidesPictures) null else facts.senderAvatarPath,
            isGroup = false,
            size = 28.dp,
            initialChar = if (showInitials) extractAvatarInitialChar(name) else null,
            hideAvatar = look.hidesPictures
        )
    }
}

/** How a bubble is cut and colored: shape, colors, room inside and width. */
@Immutable
private class BubbleFrame(
    val isMediaCard: Boolean,
    val isVoiceCard: Boolean,
    val isBusinessCard: Boolean,
    val isBigEmoji: Boolean,
    val color: Color,
    val borderColor: Color?,
    val shape: Shape,
    val padding: PaddingValues,
    val maxWidth: Dp,
    val mediaEdge: MediaEdge,
    /** A bubble without a tail lines up with the ones that have one. */
    val tailRoomStart: Dp,
    val tailRoomEnd: Dp
)

@Composable
private fun rememberBubbleFrame(plan: RowPlan, facts: BubbleFacts, look: BubbleLook): BubbleFrame {
    val colors = LocalWaColors.current
    val style = LocalWuppBubbleStyle.current
    val cornerRadius = LocalWuppBubbleRadiusDp.current
    val stickerSize = LocalWuppStickerSizeDp.current
    return remember(plan, facts, look, colors, style, cornerRadius, stickerSize) {
        bubbleFrame(plan, facts, look, colors, style, cornerRadius, stickerSize)
    }
}

private val TailWidth = 5.5.dp

private fun bubbleFrame(
    plan: RowPlan,
    facts: BubbleFacts,
    look: BubbleLook,
    colors: WaColors,
    style: WuppBubbleStyle,
    cornerRadius: Int,
    stickerSize: Int
): BubbleFrame {
    val msg = plan.msg
    val album = plan.album
    val outgoing = msg.isFromMe && !look.isChannel
    val isSticker = msg.msgType == "STICKER" && !msg.isDeletedBySender
    val isBigEmoji = facts.isBigEmoji && !look.isChannel
    val isBare = isSticker || isBigEmoji
    val isMediaCard = (msg.msgType == "IMAGE" || msg.msgType == "VIDEO" || msg.msgType == "GIF") &&
        !msg.isViewOnce &&
        !msg.isDeletedBySender
    // A photo/video with nothing else in the bubble (no caption, reply or group sender name).
    // It is drawn without a frame: no outline, and its corners follow the bubble.
    val isBareMedia = isMediaCard && !look.isChannel &&
        (if (album.isNotEmpty()) facts.albumCaption.isBlank() else msg.body.isBlank()) &&
        msg.quotedId.isNullOrBlank() &&
        !(look.isGroup && !outgoing && plan.showsSender)
    val classic = style == WuppBubbleStyle.CLASSIC || style == WuppBubbleStyle.AUTO
    val outlined = style == WuppBubbleStyle.OUTLINE && !isBare && !look.isChannel
    val isTailRow = !look.isChannel && look.tails && if (look.tailOnTop) plan.startsRun else plan.endsRun
    // Only the classic style draws a tail; the others keep the same footprint without one.
    val drawTail = isTailRow && classic
    // Such a photo is the bubble: it reaches every edge, the tail included, like WhatsApp.
    val isFlushMedia = isBareMedia && !msg.isForwarded && !(msg.isBroadcast && !msg.isFromMe)

    val isLocation = facts.location != null
    val isBusinessCard = msg.msgType == "INTERACTIVE" && !msg.isDeletedBySender
    val isVoiceCard = (msg.msgType == "PTT" || msg.msgType == "AUDIO") &&
        !msg.isViewOnce && !(isViewOnceOpened(msg) && facts.localPath == null)
    val isCard = facts.isDocument || facts.isContact

    val color = when {
        isBare -> Color.Transparent
        // An album shows the bubble between its tiles; a single photo leaves none of it to see.
        (isFlushMedia && album.isEmpty()) || (outlined && isBareMedia) -> Color.Transparent
        outlined -> colors.chatCanvas.copy(alpha = 0.88f)
        outgoing -> colors.outgoingBubble
        else -> colors.incomingBubble
    }
    val shape = when {
        isBare -> RoundedCornerShape(0.dp)
        look.isChannel -> RoundedCornerShape(WuppRadius.Medium)
        else -> styledBubbleShape(
            style = style,
            isFromMe = outgoing,
            showTail = drawTail,
            isFirstInCluster = plan.startsRun,
            isLastInCluster = plan.endsRun,
            cornerRadiusDp = cornerRadius,
            tailOnTop = look.tailOnTop
        )
    }
    val side = when {
        isSticker || isFlushMedia -> 0.dp
        isBigEmoji -> 2.dp
        isMediaCard || isLocation -> 3.dp
        isBusinessCard -> BusinessCardInset
        isCard -> 6.dp
        isVoiceCard -> VoiceSidePad
        else -> 10.dp
    }
    val tail = if (drawTail && !isBare && !isFlushMedia) TailWidth else 0.dp
    val topBottom = when {
        isSticker || isFlushMedia -> 0.dp
        isBigEmoji -> 2.dp
        isMediaCard || isLocation -> 3.dp
        isBusinessCard -> BusinessCardInset
        isCard -> 5.dp
        isVoiceCard -> VoiceTopPad
        else -> 6.dp
    }
    val linesUp = classic && !look.isChannel && !isBare && !isTailRow
    return BubbleFrame(
        isMediaCard = isMediaCard,
        isVoiceCard = isVoiceCard,
        isBusinessCard = isBusinessCard,
        isBigEmoji = isBigEmoji,
        color = color,
        borderColor = when {
            !outlined || isBareMedia -> null
            outgoing -> colors.accentGreen.copy(alpha = 0.75f)
            else -> colors.textSecondary.copy(alpha = 0.38f)
        },
        shape = shape,
        padding = PaddingValues(
            start = side + if (outgoing) 0.dp else tail,
            end = side + if (outgoing) tail else 0.dp,
            top = topBottom,
            // A business message's last button reaches the bottom of the bubble, and so does
            // a voice message's Transcribe.
            bottom = if (isBusinessCard || isVoiceCard) 0.dp else topBottom
        ),
        maxWidth = when {
            isSticker -> (stickerSize + 10).dp
            isMediaCard -> (MediaBubbleSizing.MAX_WIDTH_DP + 8f).dp
            isLocation -> 276.dp
            facts.isContact -> 270.dp
            facts.isDocument -> 285.dp
            isVoiceCard -> 322.dp
            else -> 305.dp
        },
        mediaEdge = when {
            !isFlushMedia -> MediaEdge.Framed
            drawTail && outgoing -> MediaEdge(flush = true, tailEnd = TailWidth)
            drawTail -> MediaEdge(flush = true, tailStart = TailWidth)
            else -> MediaEdge(flush = true)
        },
        tailRoomStart = if (linesUp && !outgoing) TailWidth else 0.dp,
        tailRoomEnd = if (linesUp && outgoing) TailWidth else 0.dp
    )
}

/** The bubble itself. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BubbleCard(
    plan: RowPlan,
    facts: BubbleFacts,
    look: BubbleLook,
    frame: BubbleFrame,
    now: BubbleNow,
    actions: BubbleActions,
    spots: BubbleSpots?
) {
    val msg = plan.msg
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .then(
                if (look.isChannel) Modifier.fillMaxWidth().widthIn(max = 390.dp)
                else Modifier.widthIn(max = frame.maxWidth)
            )
            .bubbleSpot(spots, msg.id, frame.shape)
            // Not clip(shape): touches far down a tall bubble with a tail or uneven corners missed (#559).
            .clipBubble(frame.shape)
            .background(frame.color)
            .then(if (frame.borderColor != null) Modifier.border(1.2.dp, frame.borderColor, frame.shape) else Modifier)
            .combinedClickable(
                onClick = { if (actions.isPicking) actions.pick(msg) else openBubble(context, msg, facts, now, actions) },
                onLongClick = { if (plan.album.isNotEmpty()) actions.pickAlbum(plan.album) else actions.pick(msg) }
            )
            .padding(frame.padding)
    ) {
        val isVoice = msg.msgType == "PTT" || msg.msgType == "AUDIO"
        val tightWidth = !msg.quotedId.isNullOrBlank() &&
            !look.isChannel && !frame.isMediaCard && !facts.isDocument && !facts.isContact && !isVoice
        // Forced right-to-left text needs the bubble to size itself first so short text can
        // sit on the right edge of a wider bubble (media, quotes, headers).
        val rightToLeftWidth = !facts.isContact && !isVoice &&
            LocalWuppChatTextDirection.current == ChatTextDirection.RTL
        Column(modifier = if (tightWidth || rightToLeftWidth) Modifier.width(IntrinsicSize.Max) else Modifier) {
            BubbleHeading(plan, facts, look, frame, actions)
            BubbleBody(plan, facts, look, frame, now, actions)
        }
    }
}

/** A tap on the bubble, outside its own buttons. */
private fun openBubble(context: Context, msg: ChatMessage, facts: BubbleFacts, now: BubbleNow, actions: BubbleActions) {
    val isVoice = msg.msgType == "PTT" || msg.msgType == "AUDIO"
    when {
        msg.isEdited -> actions.openEdits(msg)
        msg.isViewOnce || msg.msgType == "VIEW_ONCE_STRIPPED" || msg.viewOnceState == "STRIPPED" ->
            openViewOnce(context, msg, facts, now, actions)
        facts.isDocument -> if (facts.localPath != null) actions.openDocument(msg) else actions.download(msg, askedFor = true)
        // A business message opens its picture only from the picture itself.
        !msg.localMediaPath.isNullOrBlank() && !isVoice && msg.msgType != "INTERACTIVE" -> actions.openMedia(msg)
        msg.msgType == "IMAGE" || msg.msgType == "VIDEO" || msg.msgType == "GIF" -> actions.download(msg, askedFor = true)
    }
}

/** What's above the message itself: who sent it, "Forwarded", and the message it replies to. */
@Composable
private fun ColumnScope.BubbleHeading(
    plan: RowPlan,
    facts: BubbleFacts,
    look: BubbleLook,
    frame: BubbleFrame,
    actions: BubbleActions
) {
    val msg = plan.msg
    val outgoing = msg.isFromMe && !look.isChannel
    val isWide = frame.isMediaCard || frame.isBusinessCard
    val isCard = facts.isDocument || frame.isVoiceCard
    if (look.isGroup && !look.isChannel && !outgoing && plan.showsSender && facts.senderName.isNotBlank()) {
        BubbleSenderLine(
            msg = msg,
            facts = facts,
            isSenderAdmin = look.sendersAreAdmins,
            isMediaCard = isWide,
            isDocCard = isCard,
            hideContactNames = look.hidesNames,
            hideProfilePictures = look.hidesPictures,
            actions = actions
        )
    }
    val tagModifier = when {
        isWide -> Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        isCard -> Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
        else -> Modifier.padding(top = 1.dp, bottom = 4.dp)
    }
    // "Broadcast" on a message the sender sent through their broadcast list.
    if (msg.isBroadcast && !msg.isFromMe && !msg.isDeletedBySender) {
        MessageTagLabel(
            icon = Icons.Rounded.Campaign,
            text = stringResource(R.string.chat_broadcast_message),
            modifier = tagModifier
        )
    }
    // "Forwarded" above the message, like WhatsApp; 5 forwards or more reads "Forwarded many times"
    // and gets the double arrow.
    if (msg.isForwarded && !msg.isDeletedBySender) {
        val manyTimes = WaRealtimeService.isFrequentlyForwarded(msg)
        MessageTagLabel(
            icon = if (manyTimes) ChatIcons.Forward else ChatIcons.ForwardedOnce,
            text = stringResource(if (manyTimes) R.string.chat_forwarded_many_times else R.string.chat_forwarded),
            modifier = tagModifier
        )
    }
    if (!msg.quotedId.isNullOrBlank()) {
        BubbleQuote(
            msg = msg,
            quote = facts.quote ?: NoQuote,
            isChannel = look.isChannel,
            channelDisplayName = look.channelName,
            mentionDisplayResolver = facts.mentions,
            isMediaCard = isWide,
            hideContactNames = look.hidesNames,
            actions = actions
        )
    }
}

private val NoQuote = QuoteFacts()

/** The message itself, by kind. */
@Composable
private fun ColumnScope.BubbleBody(
    plan: RowPlan,
    facts: BubbleFacts,
    look: BubbleLook,
    frame: BubbleFrame,
    now: BubbleNow,
    actions: BubbleActions
) {
    val msg = plan.msg
    val outgoing = msg.isFromMe && !look.isChannel
    val isDownloading = msg.id in now.downloading
    val isDeleted = msg.isDeletedBySender
    when {
        msg.isViewOnce || (isViewOnceOpened(msg) && facts.localPath == null) ->
            ViewOnceMessage(msg, outgoing, facts, now, actions)

        msg.msgType == "PTT" || msg.msgType == "AUDIO" -> VoiceBody(
            msg = msg,
            isGroup = look.isGroup,
            facts = facts,
            ghostPlayedActive = look.playedReceiptsBlocked,
            isDownloadingMedia = isDownloading,
            mediaDownloadError = now.downloadError,
            hideProfilePictures = look.hidesPictures,
            actions = actions
        )

        msg.msgType == "CALL" -> CallBody(msg, actions)

        plan.album.isNotEmpty() -> AlbumBody(
            msg = msg,
            album = plan.album,
            albumCaption = facts.albumCaption,
            edge = frame.mediaEdge,
            mentionDisplayResolver = facts.mentions,
            downloading = now.downloading,
            actions = actions
        )

        // Photos and GIFs download by themselves; videos wait for a tap.
        msg.msgType == "IMAGE" || msg.msgType == "VIDEO" || msg.msgType == "GIF" -> PhotoOrVideoBody(
            msg = msg,
            isChannel = look.isChannel,
            edge = frame.mediaEdge,
            localPath = facts.localPath,
            mentionDisplayResolver = facts.mentions,
            isDownloadingMedia = isDownloading,
            mediaDownloadError = now.downloadError,
            actions = actions
        )

        facts.location != null -> LocationBody(msg, facts.location, actions)

        // Poll (#443): options with live vote counts; tap to vote.
        msg.msgType == "POLL" && !isDeleted -> PollBody(msg = msg, effectiveOutgoing = outgoing, actions = actions)

        // Business message with buttons, a list or cards (banks, shops, deliveries).
        msg.msgType == "INTERACTIVE" && !isDeleted -> BusinessBody(
            msg = msg,
            isDownloadingMedia = isDownloading,
            mediaDownloadError = now.downloadError,
            actions = actions
        )

        facts.isContact -> ContactBody(msg = msg, actions = actions)

        facts.isDocument -> DocumentBody(
            msg = msg,
            localPath = facts.localPath,
            isDownloadingMedia = isDownloading,
            mediaDownloadError = now.downloadError,
            actions = actions
        )

        msg.msgType == "STICKER" -> StickerBody(
            msg = msg,
            localPath = facts.localPath,
            isDownloadingMedia = isDownloading,
            mediaDownloadError = now.downloadError,
            actions = actions
        )

        // Only shown when asking the sender and the phone again both came to nothing.
        msg.msgType == "UNDECRYPTABLE" && !isDeleted -> WaitingBody(msg = msg)

        msg.msgType == MSG_TYPE_CODE_ON_PHONE && !isDeleted -> CodeOnPhoneBody(msg = msg)

        else -> InlineTimestampMessage(
            msg = msg,
            mentionDisplayResolver = facts.mentions,
            bareEmoji = frame.isBigEmoji
        )
    }
}

private fun isViewOnceOpened(msg: ChatMessage): Boolean = msg.viewOnceState == "STRIPPED" ||
    (msg.msgType == "VIEW_ONCE_STRIPPED" && msg.viewOnceState != "AVAILABLE")

/** A view-once photo, video or voice message: waiting, kept on this phone, or already opened. */
@Composable
private fun ColumnScope.ViewOnceMessage(
    msg: ChatMessage,
    outgoing: Boolean,
    facts: BubbleFacts,
    now: BubbleNow,
    actions: BubbleActions
) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val isOpened = isViewOnceOpened(msg)
    // Standard mode never downloads view-once media; it's opened in the official app instead.
    val canDownload by WaRealtimeService.bridgeStatus.collectPart {
        WaRealtimeService.isViewOnceDownloadAllowed(it.isAndroidCompanion)
    }
    val onClick = { if (actions.isPicking) actions.pick(msg) else openViewOnce(context, msg, facts, now, actions) }
    val onLongClick = { actions.pick(msg) }
    when {
        // One slim line, like WhatsApp.
        isOpened && facts.localPath == null -> ViewOnceSlimRow(
            text = appString(R.string.chat_opened, ""),
            iconTint = colors.textSecondary,
            textColor = colors.textSecondary,
            italic = true,
            contentDescription = appString(R.string.chat_view_once_opened),
            timeText = messageClock(msg),
            msg = msg,
            onClick = onClick,
            onLongClick = onLongClick
        )

        !canDownload && facts.localPath == null -> ViewOnceSlimRow(
            text = appString(R.string.chat_view_once_open_in_official_whatsapp),
            iconTint = if (outgoing) colors.textPrimary else colors.brightGreen,
            textColor = colors.textPrimary,
            italic = false,
            contentDescription = appString(
                R.string.chat_view_once,
                when (msg.msgType.uppercase()) {
                    "VIDEO" -> appString(R.string.chat_video)
                    "PTT", "AUDIO" -> appString(R.string.chat_voice_message)
                    "IMAGE" -> appString(R.string.chat_photo)
                    else -> ""
                }
            ),
            timeText = messageClock(msg),
            msg = msg,
            onClick = onClick,
            onLongClick = onLongClick
        )

        else -> ViewOnceBody(
            msg = msg,
            effectiveOutgoing = outgoing,
            hasVaultFile = facts.localPath != null,
            isViewOnceOpened = isOpened,
            isDownloadingMedia = msg.id in now.downloading,
            mediaDownloadError = now.downloadError,
            onClick = onClick,
            onLongClick = onLongClick
        )
    }
}

private fun openViewOnce(context: Context, msg: ChatMessage, facts: BubbleFacts, now: BubbleNow, actions: BubbleActions) {
    fun say(text: Int) = Toast.makeText(context, appString(text), Toast.LENGTH_SHORT).show()
    val canDownload = WaRealtimeService.isViewOnceDownloadAllowed(WaRealtimeService.bridgeStatus.value.isAndroidCompanion)
    when {
        facts.localPath != null -> actions.openMedia(msg)
        isViewOnceOpened(msg) -> say(R.string.chat_already_opened_on_phone)
        !canDownload -> if (!OfficialWhatsAppHelper.openChat(context, msg.chatJid)) {
            say(R.string.chat_official_whatsapp_not_installed)
        }
        msg.id in now.downloading -> say(R.string.chat_downloading_view_once_media)
        else -> actions.askBeforeViewOnce(msg)
    }
}

/** What happened in a call. A tap calls back the same way. */
@Composable
private fun CallBody(msg: ChatMessage, actions: BubbleActions) {
    val call = remember(msg.id, msg.body, msg.durationSec, msg.isFromMe) { parseCallLog(msg) }
    // One layer with the time inline, and no ticks: a call isn't a delivered message.
    Box(modifier = Modifier.widthIn(min = 210.dp, max = 260.dp)) {
        CallMessageCard(
            info = call,
            timeText = messageClock(msg),
            onClick = { if (actions.isPicking) actions.pick(msg) else actions.callBack(call.isVideo) },
            onLongClick = { if (actions.isPicking) actions.pick(msg) else actions.openCallMenu(msg) }
        )
    }
}

/** A map picture with the place's name and address. A tap opens the maps app. */
@Composable
private fun LocationBody(msg: ChatMessage, place: ParsedLocationPayload, actions: BubbleActions) {
    val context = LocalContext.current
    LocationMessageCard(
        msg = msg,
        payload = place,
        colors = LocalWaColors.current,
        onClick = { if (actions.isPicking) actions.pick(msg) else openLocationInMaps(context, place) },
        onLongClick = { actions.pick(msg) },
        metaCluster = {
            MessageMetaCluster(
                timeText = messageClock(msg),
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

@Composable
private fun messageClock(msg: ChatMessage): String = formatMessageClock(
    msg.timestamp,
    includeSeconds = LocalWuppShowSeconds.current,
    use24Hour = LocalWuppUse24Hour.current
)
