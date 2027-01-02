package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.canMentionAll
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.domain.stealth.ChatTextDirection
import com.wa.beastclient.ui.components.KeyboardImageReceiver
import com.wa.beastclient.ui.components.LinkPreviewCard
import com.wa.beastclient.ui.components.MentionHighlightTransformation
import com.wa.beastclient.ui.components.VoiceHoldStrip
import com.wa.beastclient.ui.components.WuppGlassField
import com.wa.beastclient.ui.components.WuppGlassPanel
import com.wa.beastclient.ui.components.clipboardImage
import com.wa.beastclient.ui.components.rememberLinkThumb
import com.wa.beastclient.ui.components.rememberRecordedSeconds
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** The message box: the message you reply to and a link's preview on top, then the text and its buttons. */
@Composable
internal fun MessageBox(c: OpenChat, actions: ChatActions, look: MessageBarLook, modifier: Modifier) {
    val ui = c.ui
    val reducedMotion by c.reducedMotion
    val voiceHold = c.voiceHold
    val fill = messageBoxColor(look)
    WuppGlassField(
        shape = RoundedCornerShape(if (ui.replyTarget != null) WuppRadius.XLarge else WuppRadius.XXLarge),
        flatColor = fill,
        backdropState = c.backdrop,
        classicMode = look.classic,
        modifier = modifier.onGloballyPositioned { box ->
            val bounds = box.boundsInRoot()
            ui.composerPillLeftPx = bounds.left
            ui.composerPillRightPx = bounds.right
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = ui.replyTarget != null,
                enter = WuppMotion.riseFromBottomEnter(WuppMotion.MEDIUM_MS, reducedMotion),
                exit = WuppMotion.sinkToBottomExit(WuppMotion.MEDIUM_MS, reducedMotion)
            ) {
                ui.replyTarget?.let { ReplyPreview(it, onClose = { ui.replyTarget = null }) }
            }
            AnimatedVisibility(
                visible = ui.shownLinkPreview != null,
                enter = WuppMotion.riseFromBottomEnter(WuppMotion.MEDIUM_MS, reducedMotion),
                exit = WuppMotion.sinkToBottomExit(WuppMotion.MEDIUM_MS, reducedMotion)
            ) {
                ui.shownLinkPreview?.let { link ->
                    LinkPreviewCard(
                        url = link.url,
                        title = link.title,
                        description = link.description,
                        thumbnail = rememberLinkThumb(link.thumbJpeg),
                        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                        onDismiss = { ui.dismissedLinkUrl = link.url }
                    )
                }
            }
            TextAndButtons(c, actions, look)
        }
        // While you hold the mic: timer and "Slide to cancel" over the box.
        if (voiceHold.isOnScreen) {
            RecordingStrip(c, Modifier.matchParentSize().background(fill))
        }
    }
}

@Composable
private fun RecordingStrip(c: OpenChat, modifier: Modifier) {
    val isPaused by remember(c) { derivedStateOf { c.recording.value?.isPaused != false } }
    val seconds by rememberRecordedSeconds(
        recordedMs = { c.viewModel.voiceRecordings.live(c.jid)?.recordedMs ?: 0L },
        isPaused = isPaused
    )
    VoiceHoldStrip(
        state = c.voiceHold,
        elapsedSec = seconds,
        isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl,
        cancelDistancePx = voiceHoldCancelPx(),
        modifier = modifier
    )
}

/** The message you are replying to, with a picture when it has one. */
@Composable
private fun ReplyPreview(target: ChatMessage, onClose: () -> Unit) {
    val colors = LocalWaColors.current
    val type = target.msgType.uppercase()
    val path = target.localMediaPath?.takeIf {
        it.isNotBlank() && (type == "IMAGE" || type == "VIDEO" || type == "GIF" || type == "STICKER")
    }
    val picture by produceState<ImageBitmap?>(initialValue = null, path, type) {
        value = path?.let { withContext(Dispatchers.IO) { decodeQuotedThumbnailBitmap(it, type == "VIDEO") } }
    }
    val preview = target.body.ifBlank {
        when (type) {
            "IMAGE" -> appString(R.string.chat_photo)
            "VIDEO" -> appString(R.string.contact_info_video_cd)
            "PTT", "AUDIO" -> appString(R.string.full_screen_media_viewer_voice_message)
            "DOCUMENT" -> appString(R.string.contact_info_document)
            "STICKER" -> appString(R.string.ui_chat_sticker)
            "GIF" -> "GIF"
            else -> target.msgType
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(WuppRadius.Medium))
                .background(colors.quotedBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(colors.brightGreen)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp, end = 28.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (target.isFromMe) appString(R.string.ui_call_you) else target.senderName.ifBlank { target.senderJid.substringBefore("@") },
                    color = colors.brightGreen,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = WuppTextSize.Label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preview,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (picture != null) {
                Image(
                    bitmap = picture!!,
                    contentDescription = preview,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(50.dp)
                        .fillMaxHeight()
                        .sizeIn(minHeight = 50.dp)
                )
            }
        }
        // Top-right translucent circular close badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(21.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = appString(R.string.chat_cancel_reply),
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

/**
 * Glass: the text, then stickers at the end. Classic: stickers, the text, then attach and the
 * camera, like WhatsApp.
 */
@Composable
private fun TextAndButtons(c: OpenChat, actions: ChatActions, look: MessageBarLook) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (look.classic) 48.dp else 40.dp)
            .padding(
                when {
                    look.classic && c.isChannel -> PaddingValues(start = 16.dp)
                    look.classic -> PaddingValues(0.dp)
                    else -> PaddingValues(start = 14.dp, end = 5.dp, top = 2.dp, bottom = 2.dp)
                }
            ),
        // With more than one line, Classic's buttons stay down beside the last one.
        verticalAlignment = if (look.classic) Alignment.Bottom else Alignment.CenterVertically
    ) {
        if (look.classic) StickerButton(c, actions, look)
        if (c.ui.ghostMentionEveryone && c.isGroup.value) MentionsEveryoneMark(Modifier.align(Alignment.CenterVertically))
        Box(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically)
                .padding(vertical = if (look.classic) 12.dp else 5.dp)
        ) {
            DraftHint(c, look)
            DraftField(c, actions, look)
        }
        when {
            !look.classic -> {
                if (look.attachInBox && !c.isChannel) AttachButton(c, actions, look, insideBox = true)
                StickerButton(c, actions, look)
            }
            look.swapsCamera -> {
                CameraInBox(c, actions, look)
                AttachButton(c, actions, look, insideBox = true)
            }
            else -> {
                AttachButton(c, actions, look, insideBox = true)
                CameraInBox(c, actions, look)
            }
        }
    }
}

/** The camera makes room for what you type, like WhatsApp. */
@Composable
private fun RowScope.CameraInBox(c: OpenChat, actions: ChatActions, look: MessageBarLook) {
    val typing by rememberHasDraftText(c.ui)
    val reducedMotion by c.reducedMotion
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = !typing && !c.isChannel,
        enter = if (reducedMotion) EnterTransition.None
        else fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.fastSpatialSpec()),
        exit = if (reducedMotion) ExitTransition.None
        else fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastSpatialSpec())
    ) { CameraButton(c, actions, look) }
}

@Composable
private fun MentionsEveryoneMark(modifier: Modifier) {
    val colors = LocalWaColors.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.pillActiveBg)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            stringResource(R.string.ui_chat_all),
            color = colors.pillActiveText,
            fontSize = WuppTextSize.Caption,
            fontWeight = FontWeight.Bold
        )
    }
    Spacer(modifier = Modifier.width(6.dp))
}

/** Picks left-to-right or right-to-left from the first letter, so Arabic, Hebrew, Persian, Urdu and others type from the right. */
private fun ChatTextDirection.toCompose(): TextDirection = when (this) {
    ChatTextDirection.RTL -> TextDirection.Rtl
    ChatTextDirection.LTR -> TextDirection.Ltr
    else -> TextDirection.Content
}

private val MessageBarLook.textSize get() = if (classic) WuppTextSize.TitleLarge else WuppTextSize.Title
private val MessageBarLook.lineHeight get() = if (classic) 22.sp else 20.5.sp

/** "Message", until you type. */
@Composable
private fun DraftHint(c: OpenChat, look: MessageBarLook) {
    val isEmpty by rememberDraftIsEmpty(c.ui)
    if (!isEmpty) return
    Text(
        text = stringResource(R.string.chat_input_placeholder),
        color = LocalWaColors.current.textSecondary,
        fontSize = look.textSize,
        lineHeight = if (look.classic) look.lineHeight else TextUnit.Unspecified,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // Follow the chat's text direction (right edge for RTL).
        style = TextStyle(textDirection = c.textDirection.value.toCompose()),
        modifier = Modifier.fillMaxWidth()
    )
}

/** The text field. The only part of the chat that is redrawn for every letter. */
@Composable
private fun DraftField(c: OpenChat, actions: ChatActions, look: MessageBarLook) {
    val ui = c.ui
    val context = LocalContext.current
    val colors = LocalWaColors.current
    val enterSends by c.settings.part { enterIsSend }
    val canMentionAll by remember(c) {
        derivedStateOf { c.jid.endsWith("@g.us") && canMentionAll(c.members.value.members.size, c.youAreAdmin.value) }
    }
    KeyboardImageReceiver(
        enabled = !c.isChannel,
        onImage = actions::sendKeyboardImage
    ) {
        BasicTextField(
            value = ui.draftValue,
            onValueChange = { ui.draftValue = it },
            interactionSource = c.kept.draftTouches,
            textStyle = TextStyle(
                color = colors.textPrimary,
                fontSize = look.textSize,
                lineHeight = look.lineHeight,
                textDirection = c.textDirection.value.toCompose()
            ),
            cursorBrush = SolidColor(colors.brightGreen),
            // #724: picked people show in color while you type, like WhatsApp.
            visualTransformation = MentionHighlightTransformation(
                tokens = composerMentionTokens(picked = c.pendingMentions.keys, allowMentionAll = canMentionAll),
                color = colors.accentGreen
            ),
            maxLines = 6,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (enterSends) ImeAction.Send else ImeAction.Default
            ),
            keyboardActions = KeyboardActions(onSend = { actions.sendDraft() }),
            modifier = Modifier
                .fillMaxWidth()
                .appendTextContextMenuComponents {
                    if (clipboardImage(context) != null) {
                        item(key = "wupp_paste_image", label = context.getString(R.string.chat_paste_image)) {
                            clipboardImage(context)?.let { (uri, mime) -> actions.sendKeyboardImage(uri, mime) {} }
                            close()
                        }
                    }
                }
                .focusRequester(c.kept.draftFocus)
        )
    }
}

/**
 * Stickers and emoji, a keyboard while that panel is open. Stickers and GIFs can't go to a channel;
 * the keyboard's emoji still can.
 */
@Composable
private fun StickerButton(c: OpenChat, actions: ChatActions, look: MessageBarLook) {
    if (c.isChannel) return
    val colors = LocalWaColors.current
    IconButton(
        onClick = actions::toggleEmojiPanel,
        modifier = Modifier.size(if (look.classic) look.buttonSize else 34.dp)
    ) {
        if (c.ui.showEmojiPicker) {
            Icon(
                imageVector = Icons.Rounded.Keyboard,
                contentDescription = stringResource(R.string.chat_switch_to_keyboard),
                tint = if (look.classic) colors.textSecondary else colors.brightGreen,
                modifier = Modifier.size(if (look.classic) 24.dp else 21.dp)
            )
        } else if (look.classic) {
            Icon(
                imageVector = ChatIcons.Mood,
                contentDescription = stringResource(R.string.ui_chat_sticker),
                tint = colors.textSecondary,
                modifier = Modifier.size(24.dp)
            )
        } else {
            val label = stringResource(R.string.ui_chat_sticker)
            ComposerStickerIcon(
                tint = colors.textPrimary.copy(alpha = 0.86f),
                modifier = Modifier.size(21.dp).semantics { contentDescription = label }
            )
        }
    }
}

@Composable
private fun ComposerStickerIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pad = w * 0.12f
        val left = pad
        val top = pad
        val right = w - pad
        val bottom = h - pad
        val r = (right - left) * 0.26f
        val fold = (right - left) * 0.34f
        val stroke = Stroke(
            width = (w * 0.085f).coerceAtLeast(1.5f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val outline = Path().apply {
            moveTo(left + r, top)
            lineTo(right - r, top)
            quadraticTo(right, top, right, top + r)
            lineTo(right, bottom - fold)
            lineTo(right - fold, bottom)
            lineTo(left + r, bottom)
            quadraticTo(left, bottom, left, bottom - r)
            lineTo(left, top + r)
            quadraticTo(left, top, left + r, top)
            close()
        }
        drawPath(path = outline, color = tint, style = stroke)
        val curl = Path().apply {
            moveTo(right - fold, bottom)
            lineTo(right - fold, bottom - fold * 0.72f)
            quadraticTo(right - fold, bottom - fold, right - fold * 0.72f, bottom - fold)
            lineTo(right, bottom - fold)
        }
        drawPath(path = curl, color = tint, style = stroke)
    }
}

/** The people the "@name" being typed can mean. */
@Immutable
private class MentionMatches(val query: ActiveMentionQuery, val showsAll: Boolean, val people: List<MentionCandidate>)

/**
 * Looks up the matches in the background: a group can have a thousand members, and each letter
 * searches them all again.
 */
@Composable
private fun rememberMentionMatches(c: OpenChat): State<MentionMatches?> {
    val query = rememberActiveMentionQuery(c.ui, c.isGroupThread.value)
    val matches = remember(c) { mutableStateOf<MentionMatches?>(null) }
    LaunchedEffect(c, query) {
        snapshotFlow { query.value?.let { Triple(it, c.members.value, c.people.value) } }.collectLatest { input ->
            matches.value = input?.let { (typed, members, people) ->
                val own = c.own.value.jid
                val admin = c.youAreAdmin.value
                withContext(Dispatchers.Default) { mentionMatches(typed, members.members, admin, own, people) }
            }
        }
    }
    return matches
}

private fun mentionMatches(
    query: ActiveMentionQuery,
    members: Collection<String>,
    youAreAdmin: Boolean,
    ownJid: String,
    people: ChatPeople
): MentionMatches? {
    val typed = query.query.trim().lowercase()
    fun bare(jid: String) = jid.substringBefore("@").substringBefore(":")
    val you = bare(ownJid)
    val found = members.asSequence()
        .distinct()
        .filter { you.isBlank() || bare(it) != you }
        .map { mentionCandidate(it, people) }
        .filter { m ->
            typed.isEmpty() ||
                m.display.lowercase().contains(typed) ||
                m.phone.lowercase().contains(typed) ||
                m.jid.substringBefore("@").contains(typed)
        }
        // A to Z like WhatsApp; bare numbers go after named people.
        .sortedWith(mentionCandidateOrder)
        .take(20)
        .toList()
    // #766: WhatsApp's "@all". Anyone up to 32 members, admins above that.
    val showsAll = "all".startsWith(typed) && canMentionAll(members.size, youAreAdmin)
    return if (showsAll || found.isNotEmpty()) MentionMatches(query, showsAll, found) else null
}

private fun mentionCandidate(jid: String, people: ChatPeople): MentionCandidate {
    val info = resolveSenderDisplayInfo(
        rawJidOrText = jid,
        explicitName = "",
        isSelf = false,
        participantMeta = people.participantMeta,
        chatsByJid = people.chatsByJid,
        senderPushByJid = people.senderPushByJid
    )
    // WhatsApp shows each member's About under the name. Only what's already saved on the phone;
    // nothing is fetched.
    val phoneJid = info.secondaryPhone.filter { it.isDigit() }.takeIf { it.isNotEmpty() }?.let { "$it@s.whatsapp.net" }
    val about = listOfNotNull(
        people.chatsByJid[jid]?.aboutText,
        people.contactsByJid[ParticipantDisplayResolver.stripDevice(jid)]?.aboutText,
        phoneJid?.let { people.chatsByJid[it]?.aboutText },
        phoneJid?.let { people.contactsByJid[it]?.aboutText }
    ).map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    return MentionCandidate(
        jid = jid,
        display = info.primary.removePrefix("~ ").trim().ifBlank { jid.substringBefore("@") },
        phone = info.secondaryPhone,
        about = about
    )
}

/** Who to mention, over the message box and as wide as it, like WhatsApp. */
@Composable
internal fun ColumnScope.MentionList(c: OpenChat) {
    val ui = c.ui
    val reducedMotion by c.reducedMotion
    val matches by rememberMentionMatches(c)
    // Kept while the list slides away.
    val last = remember { arrayOfNulls<MentionMatches>(1) }
    matches?.let { last[0] = it }
    DisposableEffect(Unit) { onDispose { ui.mentionListPx = 0 } }
    AnimatedVisibility(
        visible = matches != null,
        modifier = Modifier.onSizeChanged { ui.mentionListPx = it.height },
        enter = WuppMotion.riseFromBottomEnter(WuppMotion.MEDIUM_MS, reducedMotion),
        exit = WuppMotion.sinkToBottomExit(WuppMotion.MEDIUM_MS, reducedMotion)
    ) {
        last[0]?.let { MentionRows(c, it) }
    }
}

@Composable
private fun MentionRows(c: OpenChat, matches: MentionMatches) {
    val ui = c.ui
    val colors = LocalWaColors.current
    val classic by c.settings.part { classicFlatLook }
    var left by remember { mutableFloatStateOf(0f) }
    var right by remember { mutableFloatStateOf(0f) }
    val anchored = ui.composerPillRightPx > ui.composerPillLeftPx && right > left
    val (start, end) = with(LocalDensity.current) {
        if (anchored) {
            (ui.composerPillLeftPx - left).coerceAtLeast(0f).toDp() to (right - ui.composerPillRightPx).coerceAtLeast(0f).toDp()
        } else {
            8.dp to 52.dp
        }
    }
    fun pick(name: String) {
        val (text, cursor) = applyMentionSelection(
            text = ui.draftValue.text,
            startIndex = matches.query.startIndex,
            cursorIndex = ui.draftValue.selection.end,
            displayName = name
        )
        ui.draftValue = TextFieldValue(text, TextRange(cursor))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { box ->
                val bounds = box.boundsInRoot()
                left = bounds.left
                right = bounds.right
            }
            .padding(start = start, end = end, bottom = 6.dp)
    ) {
        WuppGlassPanel(
            backdropState = c.backdrop,
            classicMode = classic,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = MENTION_LIST_MAX_HEIGHT)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                if (matches.showsAll) {
                    item(key = "mention_all") {
                        MentionPickerRow(
                            title = stringResource(R.string.chat_mention_all_title),
                            subtitle = stringResource(R.string.chat_mention_all_subtitle),
                            onClick = { pick(MENTION_ALL_TOKEN) }
                        ) {
                            Box(
                                modifier = Modifier.size(MENTION_ROW_AVATAR),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Group,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(MENTION_ALL_ICON)
                                )
                            }
                        }
                    }
                }
                items(matches.people, key = { it.jid }) { member ->
                    MentionPickerRow(
                        title = member.display,
                        subtitle = member.about.ifBlank { member.phone },
                        onClick = {
                            c.pendingMentions["@${member.display}"] = member.jid
                            pick(member.display)
                        }
                    ) {
                        ContactAvatar(
                            jid = member.jid,
                            avatarPath = c.people.value.chatsByJid[member.jid]?.avatarPath,
                            isGroup = false,
                            size = MENTION_ROW_AVATAR
                        )
                    }
                }
            }
        }
    }
}
