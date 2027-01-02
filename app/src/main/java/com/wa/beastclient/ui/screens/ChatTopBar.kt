package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.ui.ResolvedParticipantUi
import com.wa.beastclient.ui.components.GlassCapsuleAction
import com.wa.beastclient.ui.components.PinnedMessageBanner
import com.wa.beastclient.ui.components.TypingDots
import com.wa.beastclient.ui.components.WuppGlassBackButton
import com.wa.beastclient.ui.components.WuppGlassCapsule
import com.wa.beastclient.ui.components.WuppGlassMenu
import com.wa.beastclient.ui.components.WuppGlassPanel
import com.wa.beastclient.ui.components.WuppGlassTopBar
import com.wa.beastclient.ui.components.formatLastSeenWhen
import com.wa.beastclient.ui.components.headerStatusColor
import com.wa.beastclient.ui.components.typingStatusLabel
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WuppTextSize
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The chat's header, or the bar for picked messages, with the search box and pinned messages under it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChatTopBar(c: OpenChat, actions: ChatActions) {
    Column {
        ChatHeaderOrSelection(c, actions)
        ChatSearchBox(c, actions)
        ChatPinnedMessages(c, actions)
    }
}

private enum class ChatTopBarState { Header, OnePicked, ManyPicked }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChatHeaderOrSelection(c: OpenChat, actions: ChatActions) {
    val topMotion = MaterialTheme.motionScheme
    val ui = c.ui
    val showing by remember(c) {
        derivedStateOf {
            when {
                ui.selectedMessages.isNotEmpty() -> ChatTopBarState.ManyPicked
                ui.actionMenuTarget != null -> ChatTopBarState.OnePicked
                else -> ChatTopBarState.Header
            }
        }
    }
    AnimatedContent(
        targetState = showing,
        transitionSpec = {
            (fadeIn(topMotion.fastEffectsSpec()) + slideInVertically(topMotion.fastSpatialSpec()) { -it / 4 }) togetherWith
                (fadeOut(topMotion.fastEffectsSpec()) + slideOutVertically(topMotion.fastSpatialSpec()) { -it / 4 }) using
                // The header's blur and the buttons' shadows reach past its bounds.
                SizeTransform(clip = false)
        },
        contentKey = { it },
        label = "chat_topbar_transition"
    ) { state ->
        when (state) {
            ChatTopBarState.Header -> ChatHeader(c, actions)
            ChatTopBarState.OnePicked -> OnePickedBar(c)
            ChatTopBarState.ManyPicked -> ManyPickedBar(c, actions)
        }
    }
}

/** Multi-select bar: back on its own glass, the actions share another. */
@Composable
private fun ManyPickedBar(c: OpenChat, actions: ChatActions) {
    val colors = LocalWaColors.current
    val ui = c.ui
    val settings by c.settings
    val selCount = ui.selectedMessages.size
    WuppGlassTopBar(
        backdropState = c.backdrop,
        classicMode = settings.classicFlatLook,
        showBottomDivider = false,
        floating = c.barsFloat.value,
        height = 56.dp,
        leading = {
            WuppGlassBackButton(
                onClick = { ui.selectedMessages = emptyMap() },
                contentDescription = appString(R.string.chat_clear_selection),
                backdropState = c.backdrop,
                classicMode = settings.classicFlatLook
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = appString(R.string.chat_selected, selCount),
                fontSize = WuppTextSize.TitleLarge,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
        },
        trailing = {
            val msgs = ui.selectedMessages.values.toList()
            val hasText = msgs.any { it.body.isNotBlank() }
            val canFwd = msgs.all { com.wa.beastclient.core.service.WaRealtimeService.isForwardableMessageType(it) }
            WuppGlassCapsule(
                backdropState = c.backdrop,
                classicMode = settings.classicFlatLook
            ) {
                if (hasText) {
                    GlassCapsuleAction(
                        onClick = {
                            actions.copyMessages(msgs)
                            ui.selectedMessages = emptyMap()
                        },
                        contentDescription = appString(R.string.ui_git_hub_copy),
                        imageVector = Icons.Rounded.ContentCopy,
                        iconSize = 21.dp
                    )
                }
                if (canFwd) {
                    GlassCapsuleAction(
                        onClick = {
                            ui.forwardTargets = msgs.sortedBy { it.timestamp }
                            ui.selectedMessages = emptyMap()
                        },
                        contentDescription = appString(R.string.chat_forward),
                        imageVector = ChatIcons.Forward
                    )
                }
                GlassCapsuleAction(
                    onClick = {
                        ui.deleteConfirmTargets = msgs.sortedBy { it.timestamp }
                        ui.selectedMessages = emptyMap()
                    },
                    contentDescription = appString(R.string.chat_peek_delete),
                    imageVector = Icons.Rounded.Delete,
                    tint = colors.antiDeleteRed
                )
            }
        }
    )
}

@Composable
private fun OnePickedBar(c: OpenChat) {
    val colors = LocalWaColors.current
    val ui = c.ui
    val settings by c.settings
    WuppGlassTopBar(
        backdropState = c.backdrop,
        classicMode = settings.classicFlatLook,
        showBottomDivider = false,
        floating = c.barsFloat.value,
        height = 56.dp,
        leading = {
            WuppGlassBackButton(
                onClick = {
                    ui.actionMenuTarget = null
                    ui.showMoreReactionEmojis = false
                    ui.showSelectionOverflow = false
                },
                contentDescription = appString(R.string.chat_clear_selection),
                backdropState = c.backdrop,
                classicMode = settings.classicFlatLook
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.ui_chat_1_selected),
                fontSize = WuppTextSize.Headline,
                fontWeight = FontWeight.Normal,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    )
}

@Composable
private fun ChatHeader(c: OpenChat, actions: ChatActions) {
    val settings by c.settings
    val classicChat = settings.classicFlatLook
    val takesCalls by c.canBeCalled
    val showCallButtons = takesCalls && !c.isChannel
    WuppGlassTopBar(
        backdropState = c.backdrop,
        classicMode = classicChat,
        // Classic: the same places and sizes as WhatsApp's own bar.
        showBottomDivider = classicChat,
        floating = c.barsFloat.value,
        height = 56.dp,
        sidePadding = if (classicChat) 4.dp else 12.dp,
        leading = {
            ChatBackButton(c, actions, classicChat)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = if (classicChat) 2.dp else 4.dp,
                    // Clear of the glass on the right: three buttons, two in a
                    // channel, one for bots and shops that take no calls.
                    end = when {
                        c.isChannel -> 88.dp
                        showCallButtons -> if (classicChat) 136.dp else 125.dp
                        else -> if (classicChat) 40.dp else 52.dp
                    }
                )
            ) {
                ChatHeaderPhoto(c, actions, classicChat)
                Spacer(modifier = Modifier.width(if (classicChat) 12.dp else 10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clickable { actions.onOpenContactInfo(c.jid) }
                ) {
                    ChatTitleLine(c, classicChat)
                    ChatStatusLine(c)
                    ChatAboutLine(c)
                }
            }
        },
        trailing = {
            val barActionWidth = if (classicChat) 48.dp else 37.dp
            WuppGlassCapsule(
                backdropState = c.backdrop,
                classicMode = classicChat
            ) {
                if (c.isChannel) {
                    val isMuted = c.face.value?.isMuted == true
                    GlassCapsuleAction(
                        onClick = { c.viewModel.toggleChannelMute(c.jid, isMuted) },
                        contentDescription = if (isMuted) appString(R.string.chat_unmute_channel) else appString(R.string.chat_mute_channel),
                        imageVector = if (isMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
                        width = barActionWidth
                    )
                } else if (showCallButtons) {
                    GlassCapsuleAction(
                        onClick = { actions.call(isVideo = true) },
                        contentDescription = appString(R.string.chat_video_call),
                        imageVector = if (classicChat) ChatIcons.Videocam else Icons.Rounded.Videocam,
                        iconSize = 24.dp,
                        width = barActionWidth
                    )
                    GlassCapsuleAction(
                        onClick = { actions.call(isVideo = false) },
                        contentDescription = appString(R.string.chat_voice_call),
                        imageVector = if (classicChat) ChatIcons.Call else Icons.Rounded.Call,
                        iconSize = if (classicChat) 24.dp else 22.dp,
                        width = barActionWidth
                    )
                }
                Box {
                    GlassCapsuleAction(
                        onClick = { c.ui.showOverflow = true },
                        contentDescription = appString(R.string.full_screen_status_viewer_more),
                        imageVector = Icons.Rounded.MoreVert,
                        iconSize = if (classicChat) 24.dp else 22.dp,
                        width = if (classicChat) 36.dp else 37.dp
                    )
                    ChatOverflowMenu(c, actions)
                }
            }
        }
    )
}

/** Back, with how many other chats have unread messages. */
@Composable
private fun ChatBackButton(c: OpenChat, actions: ChatActions, classicChat: Boolean) {
    val unreadChats by remember(c) { c.viewModel.unreadChatsBesides(c.jid) }
        .collectAsStateWithLifecycle(initialValue = remember(c) { c.viewModel.unreadChatsBesidesNow(c.jid) })
    WuppGlassBackButton(
        onClick = { actions.onBack() },
        contentDescription = appString(R.string.full_screen_status_viewer_back),
        imageVector = if (classicChat) Icons.AutoMirrored.Rounded.ArrowBack else Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
        iconSize = if (classicChat) 24.dp else 28.dp,
        badge = when {
            classicChat -> ""
            unreadChats > 99 -> "99+"
            unreadChats > 0 -> unreadChats.toString()
            else -> ""
        },
        backdropState = c.backdrop,
        classicMode = classicChat
    )
}

@Composable
private fun ChatHeaderPhoto(c: OpenChat, actions: ChatActions, classicChat: Boolean) {
    val face by c.face
    val hidesPhoto by c.settings.part { hidesDpsIn(c.jid) }
    val hidesName by c.settings.part { hidesNamesIn(c.jid) }
    Box(
        modifier = Modifier.clickable {
            if (hidesPhoto) {
                actions.toast(appString(R.string.chat_profile_pictures_hidden_in_privacy_mode))
            } else {
                c.ui.showProfilePhotoLightbox = true
            }
        }
    ) {
        ContactAvatar(
            jid = c.jid,
            avatarPath = if (hidesPhoto) null else face?.avatarPath,
            isGroup = face?.isGroup == true,
            size = if (classicChat) 36.dp else 38.dp,
            initialChar = if (hidesPhoto || hidesName) null else extractAvatarInitialChar(face?.name.orEmpty()),
            hideAvatar = hidesPhoto
        )
    }
}

@Composable
private fun ChatTitleLine(c: OpenChat, classicChat: Boolean) {
    val colors = LocalWaColors.current
    val title by c.title
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = if (classicChat) WuppTextSize.ChatName else WuppTextSize.Title,
            fontWeight = if (classicChat) FontWeight.Normal else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        // Same small verified mark as on Home (Wupp's own Material icon).
        if (c.isMetaAi.value || c.business.value?.verified == true) {
            Icon(
                imageVector = Icons.Rounded.Verified,
                contentDescription = appString(R.string.home_verified_badge),
                tint = colors.blueTick,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(16.dp)
            )
        }
    }
}

/** Typing, online, last seen, or a group's members. */
@Composable
private fun ChatStatusLine(c: OpenChat) {
    val colors = LocalWaColors.current
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val onGlass by c.barsFloat
    val statusColor = headerStatusColor(colors, onGlass = onGlass)
    val activeColor = headerStatusColor(colors, onGlass = onGlass, active = true)
    val face by c.face
    val isGroup = face?.isGroup == true
    val ghostPresence by c.settings.part { ghostPresence }
    val membersLine by rememberGroupMembersLine(c)
    // Groups and channels always have a second line. Keep its space from the
    // first frame so the name doesn't sit centred and then jump up.
    val reserveLine = c.isChannel || c.jid.endsWith("@g.us")
    Row(verticalAlignment = Alignment.CenterVertically) {
        val live = c.presence.value
        val lastSeen = live.lastSeenOr(face?.lastSeen ?: 0L)
        val sub = when {
            live.typing.isNotBlank() -> ""
            c.isChannel -> appString(R.string.chat_public_channel)
            isGroup && membersLine.isNotBlank() -> membersLine
            live.isOnline -> stringResource(R.string.chat_status_online)
            c.business.value != null && (ghostPresence || lastSeen <= 0L) ->
                stringResource(R.string.chat_business_account)
            // #789: WhatsApp only sends online / last seen to people who show as
            // online themselves, so with Ghost Mode on nothing ever arrives. Say
            // why instead of an old last seen or a blank line.
            showsGhostLastSeenHint(
                ghostModeOn = ghostPresence,
                chatJid = c.jid,
                ownJid = c.own.value.jid
            ) -> stringResource(R.string.chat_last_seen_hidden_ghost)
            lastSeen > 0L -> appString(
                R.string.chat_last_seen,
                formatLastSeenWhen(lastSeen, includeSeconds = showSeconds, use24Hour = use24Hour)
            )
            else -> aboutTextOf(c)
        }
        if (live.typing.isNotBlank()) {
            TypingDots(
                color = activeColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = typingStatusLabel(live.typing, live.typingSender),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = WuppTextSize.BodySmall,
                color = activeColor
            )
        } else if (sub.isBlank() && reserveLine) {
            Text(
                text = " ",
                fontSize = WuppTextSize.BodySmall,
                maxLines = 1
            )
        } else if (sub.isNotBlank()) {
            ScrollingStatus(sub, color = if (live.isOnline && !c.isChannel && !isGroup) activeColor else statusColor)
        }
    }
}

/**
 * Too long for the space next to the call buttons (e.g. "last seen today at 9:12 AM"): scroll
 * sideways like WhatsApp instead of cutting it off, and keep going (the default stops after 3
 * passes) with a pause between passes. Short text that fits doesn't move.
 */
@Composable
private fun ScrollingStatus(text: String, color: Color) {
    // Soft edges only when it really scrolls, so short text isn't faded.
    var boxWidthPx by remember { mutableIntStateOf(0) }
    var textWidthPx by remember { mutableIntStateOf(0) }
    val scrolls by remember { derivedStateOf { boxWidthPx > 0 && textWidthPx > boxWidthPx } }
    Text(
        text = text,
        fontSize = WuppTextSize.BodySmall,
        color = color,
        maxLines = 1,
        onTextLayout = { textWidthPx = it.size.width },
        modifier = Modifier
            .onSizeChanged { boxWidthPx = it.width }
            .marqueeEdgeFade(enabled = scrolls)
            .basicMarquee(
                iterations = Int.MAX_VALUE,
                initialDelayMillis = 1_200,
                repeatDelayMillis = 2_000,
                // The default gap is a third of the space, which read as a blank hole.
                spacing = MarqueeSpacing(28.dp)
            )
    )
}

private fun aboutTextOf(c: OpenChat): String =
    c.face.value?.aboutText?.takeIf { it.isNotBlank() } ?: c.contact.value?.aboutText.orEmpty()

/** The contact's "about" under their last seen, for people who turned that on. */
@Composable
private fun ChatAboutLine(c: OpenChat) {
    val colors = LocalWaColors.current
    val shown by c.settings.part { alwaysShowContactBio && !hidesNamesIn(c.jid) }
    if (!shown || c.isChannel || c.jid.endsWith("@g.us")) return
    val about = aboutTextOf(c)
    val live = c.presence.value
    val hasStatus = live.isOnline || live.lastSeenOr(c.face.value?.lastSeen ?: 0L) > 0L || live.typing.isNotBlank()
    if (about.isBlank() || !hasStatus) return
    Text(
        text = about,
        fontSize = WuppTextSize.Caption,
        color = headerStatusColor(colors, onGlass = c.barsFloat.value).copy(alpha = 0.85f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** What a group's member line is built from. */
private class MembersLineInput(
    val isGroup: Boolean,
    val hidesNames: Boolean,
    val members: List<String>,
    val people: ChatPeople,
    val own: OwnIds
)

/**
 * The names of a group's members. Built off the UI thread: big groups have hundreds of members,
 * and it runs again whenever a name changes. The old text stays shown meanwhile.
 */
@Composable
private fun rememberGroupMembersLine(c: OpenChat): State<String> {
    // Last built line for this group, so reopening it shows the names at once.
    val line = remember(c) { mutableStateOf(GroupSubtitleCache.get(c.jid).orEmpty()) }
    if (!c.isGroupThread.value || c.isChannel) return line
    LaunchedEffect(c) {
        snapshotFlow {
            MembersLineInput(
                isGroup = c.isGroup.value,
                hidesNames = c.settings.value.hidesNamesIn(c.jid),
                members = c.members.value.members,
                people = c.people.value,
                own = c.own.value
            )
        }.collectLatest { input ->
            val built = withContext(Dispatchers.Default) { groupMembersLine(input) }
            // Don't swap a known line for a blank one while members are still loading.
            if (built.isNotBlank() || line.value.isBlank()) line.value = built
            if (built.isNotBlank()) GroupSubtitleCache.put(c.jid, built)
        }
    }
    return line
}

private fun groupMembersLine(input: MembersLineInput): String {
    val people = input.people
    // Only this group's own members. participantMeta is a cache shared by every chat
    // you open, so listing all of it showed people from other groups and from
    // private chats you had visited.
    val members = input.members
        .map { ParticipantDisplayResolver.stripDevice(it) }
        .filter { it.isNotBlank() }
        .distinct()
    if (!input.isGroup || members.isEmpty()) return ""
    if (input.hidesNames) return appString(R.string.chat_participants, members.size)
    // Index members' alternate ids once instead of scanning participantMeta per member.
    val metaByAlt = HashMap<String, ResolvedParticipantUi>()
    people.participantMeta.values.forEach { m ->
        if (m.altJid.isNotEmpty()) metaByAlt.putIfAbsent(m.altJid, m)
    }
    fun metaFor(jid: String): ResolvedParticipantUi? = people.participantMeta[jid] ?: metaByAlt[jid]
    fun isSelfMember(jid: String): Boolean {
        val meta = metaFor(jid)
        return meta?.isSelf == true ||
            ParticipantDisplayResolver.isSelfParticipant(
                rawJid = jid,
                altJid = meta?.altJid.orEmpty(),
                ownJid = input.own.jid,
                ownLid = input.own.lid,
                lidToPn = WaRealtimeService.persistedLidToPn
            )
    }
    val others = members
        .asSequence()
        .filter { !isSelfMember(it) }
        .map { jid ->
            val p = metaFor(jid)
            resolveSenderDisplayInfo(
                rawJidOrText = jid,
                explicitName = p?.let { it.savedName.ifBlank { it.pushName } }.orEmpty(),
                isSelf = false,
                participantMeta = people.participantMeta,
                chatsByJid = people.chatsByJid,
                contactsByJid = people.contactsByJid,
                lidToPn = people.lidToPnMap,
                senderPushByJid = people.senderPushByJid
            ).primary.trim()
        }
        // Full names, one per member: two people can share a first
        // name or even a whole name, so names are never merged. The
        // header scrolls, so every member is listed.
        // Like WhatsApp: saved contacts first, then unsaved people
        // by their WhatsApp name ("~ Name"), then bare numbers.
        .filter { it.isNotBlank() && !it.startsWith("~ User") }
        .sortedWith(
            compareBy<String>(
                { name ->
                    when {
                        name.startsWith("~") -> 1
                        name.startsWith("+") -> 2
                        else -> 0
                    }
                },
                { it.lowercase(Locale.getDefault()) }
            )
        )
        .toList()
    val hasSelf = members.any { isSelfMember(it) }
    val allNames = if (hasSelf) others + appString(R.string.ui_call_you) else others
    return allNames.joinToString(", ")
}

/** The three-dot menu. What it shows is looked up only once it opens. */
@Composable
private fun ChatOverflowMenu(c: OpenChat, actions: ChatActions) {
    val ui = c.ui
    val viewModel = c.viewModel
    val chatJid = c.jid
    WuppGlassMenu(
        expanded = ui.showOverflow,
        onDismissRequest = { ui.showOverflow = false },
        backdropState = c.backdrop,
        classicMode = c.settings.value.classicFlatLook
    ) {
        val settings by c.settings
        val face by c.face
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_chat_quick_controls_privacy)) },
            leadingIcon = { Icon(Icons.Rounded.Shield, null) },
            onClick = {
                ui.showOverflow = false
                ui.showGhostOverrideSheet = true
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_chat_view_contact_info)) },
            leadingIcon = { Icon(Icons.Rounded.Person, null) },
            onClick = {
                ui.showOverflow = false
                actions.onOpenContactInfo(chatJid)
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_home_appearance_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            onClick = {
                ui.showOverflow = false
                ui.showSearchInChat = !ui.showSearchInChat
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_peek_mark_read)) },
            leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
            onClick = {
                ui.showOverflow = false
                viewModel.markChatReadExplicitly(chatJid)
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (face?.isPinned == true) stringResource(R.string.chat_action_unpin)
                    else stringResource(R.string.chat_action_pin)
                )
            },
            leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
            onClick = {
                ui.showOverflow = false
                c.chat.value?.let { viewModel.togglePinChat(it) }
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (face?.isMuted == true) stringResource(R.string.chat_action_unmute)
                    else stringResource(R.string.chat_action_mute)
                )
            },
            leadingIcon = { Icon(if (face?.isMuted == true) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff, null) },
            onClick = {
                ui.showOverflow = false
                viewModel.muteChats(listOf(chatJid), face?.isMuted != true)
            }
        )
        DropdownMenuItem(
            text = { Text(if (face?.isFavorite == true) appString(R.string.chat_peek_remove_favorite) else appString(R.string.chat_peek_add_favorite)) },
            leadingIcon = { Icon(if (face?.isFavorite == true) Icons.Rounded.Star else Icons.Rounded.StarBorder, null) },
            onClick = {
                ui.showOverflow = false
                c.chat.value?.let { viewModel.toggleFavoriteChat(it) }
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_chat_chat_wallpaper)) },
            leadingIcon = { Icon(Icons.Rounded.Image, null) },
            onClick = {
                ui.showOverflow = false
                ui.showWallpaperDialog = true
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ui_chat_scheduled_messages)) },
            leadingIcon = { Icon(Icons.Rounded.Schedule, null) },
            onClick = {
                ui.showOverflow = false
                ui.showScheduledSheet = true
            }
        )
        val privacyModeBothActive = settings.hidesNamesIn(chatJid) &&
            settings.hidesDpsIn(chatJid)
        DropdownMenuItem(
            text = {
                Text(
                    if (privacyModeBothActive) appString(R.string.chat_show_names_amp_dps)
                    else appString(R.string.chat_hide_names_amp_dps)
                )
            },
            leadingIcon = {
                Icon(
                    if (privacyModeBothActive) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    null
                )
            },
            onClick = {
                ui.showOverflow = false
                val next = !privacyModeBothActive
                // Only this chat (#388). If the global switch is what hides
                // them, showing them here turns that switch off.
                viewModel.setChatHideNamesAndDps(chatJid, next)
            }
        )
    }
}

@Composable
private fun ChatSearchBox(c: OpenChat, actions: ChatActions) {
    val colors = LocalWaColors.current
    val ui = c.ui
    val classic by c.settings.part { classicFlatLook }
    AnimatedVisibility(visible = ui.showSearchInChat && ui.actionMenuTarget == null) {
        var inChatMatchIndex by remember(ui.inChatMatches) { mutableStateOf(0) }
        LaunchedEffect(ui.inChatMatches, inChatMatchIndex) {
            ui.inChatMatches.getOrNull(inChatMatchIndex)?.let { match ->
                actions.jumps.toMessage(match.id)
            }
        }
        WuppGlassPanel(
            backdropState = c.backdrop,
            classicMode = classic,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                OutlinedTextField(
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    value = ui.inChatQuery,
                    onValueChange = { ui.inChatQuery = it },
                    placeholder = { Text(stringResource(R.string.ui_chat_search_messages_or_voice_transcripts)) },
                    singleLine = true,
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (ui.inChatMatches.isNotEmpty()) {
                                IconButton(
                                    enabled = inChatMatchIndex < ui.inChatMatches.lastIndex,
                                    onClick = {
                                        if (inChatMatchIndex < ui.inChatMatches.lastIndex) {
                                            inChatMatchIndex += 1
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, appString(R.string.chat_older_match))
                                }
                                IconButton(
                                    enabled = inChatMatchIndex > 0,
                                    onClick = {
                                        if (inChatMatchIndex > 0) {
                                            inChatMatchIndex -= 1
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, appString(R.string.chat_newer_match))
                                }
                            }
                            IconButton(onClick = { ui.showSearchInChat = false; ui.inChatQuery = "" }) {
                                Icon(Icons.Rounded.Close, appString(R.string.common_close))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (ui.inChatMatches.isNotEmpty()) {
                    val currentMatch = ui.inChatMatches.getOrElse(inChatMatchIndex) { ui.inChatMatches.first() }
                    val snippet = currentMatch.body.ifBlank { currentMatch.audioTranscript.orEmpty() }
                    Text(
                        text = "${inChatMatchIndex + 1} / ${ui.inChatMatches.size} · \"$snippet\"",
                        fontSize = WuppTextSize.Label,
                        color = colors.accentGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                    )
                } else if (ui.inChatQuery.trim().length >= 2) {
                    Text(
                        text = stringResource(R.string.ui_chat_no_matches_found),
                        fontSize = WuppTextSize.Label,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChatPinnedMessages(c: OpenChat, actions: ChatActions) {
    val topMotion = MaterialTheme.motionScheme
    val colors = LocalWaColors.current
    val pinnedMessages by c.pinned
    val classic by c.settings.part { classicFlatLook }
    val menuOpen by remember(c) { derivedStateOf { c.ui.actionMenuTarget != null } }
    AnimatedVisibility(
        visible = pinnedMessages.isNotEmpty() && !menuOpen,
        enter = fadeIn(topMotion.fastEffectsSpec()) + expandVertically(topMotion.fastSpatialSpec()),
        exit = fadeOut(topMotion.fastEffectsSpec()) + shrinkVertically(topMotion.fastSpatialSpec())
    ) {
        PinnedMessageBanner(
            pinnedMessages = pinnedMessages,
            colors = colors,
            backdropState = c.backdrop,
            classicMode = classic,
            onMessageClick = { targetMsg ->
                actions.jumps.toMessage(targetMsg.id)
            },
            onUnpinClick = { targetMsg ->
                c.viewModel.unpinMessage(c.jid, targetMsg)
            }
        )
    }
}

/**
 * Soft edges for a sideways-scrolling line: names fade out before the call buttons instead of
 * being cut off, and fade in from the avatar side. The start fade never goes fully clear, so the
 * first letter is still readable while the line rests at its start.
 */
private fun Modifier.marqueeEdgeFade(enabled: Boolean): Modifier = if (!enabled) this else this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        val startFade = 10.dp.toPx().coerceAtMost(size.width / 4f)
        val endFade = 18.dp.toPx().coerceAtMost(size.width / 4f)
        val leftWidth = if (rtl) endFade else startFade
        val rightWidth = if (rtl) startFade else endFade
        val leftFrom = if (rtl) 0f else 0.25f
        val rightTo = if (rtl) 0.25f else 0f
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = leftFrom), Color.Black),
                startX = 0f,
                endX = leftWidth
            ),
            size = androidx.compose.ui.geometry.Size(leftWidth, size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
        )
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Black, Color.Black.copy(alpha = rightTo)),
                startX = size.width - rightWidth,
                endX = size.width
            ),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - rightWidth, 0f),
            size = androidx.compose.ui.geometry.Size(rightWidth, size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
        )
    }

/** A group's member line ("Ali, Sara, You"), kept while the app runs so reopening the group shows it at once. */
internal object GroupSubtitleCache {
    private val cache = android.util.LruCache<String, String>(64)
    fun get(chatJid: String): String? = cache.get(chatJid)
    fun put(chatJid: String, line: String) {
        cache.put(chatJid, line)
    }
}

/**
 * The chat header says "Last seen hidden in Ghost Mode" for a person's chat while Ghost Mode is on
 * (#789). WhatsApp sends someone's online and last seen only to people who show as online
 * themselves, and Ghost Mode never does. Not for groups, channels or your own chat.
 */
internal fun showsGhostLastSeenHint(ghostModeOn: Boolean, chatJid: String, ownJid: String): Boolean =
    ghostModeOn && com.wa.beastclient.core.service.isPresenceSubscribable(chatJid, ownJid)
