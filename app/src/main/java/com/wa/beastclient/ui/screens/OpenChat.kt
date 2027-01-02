package com.wa.beastclient.ui.screens

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.wa.beastclient.R
import com.wa.beastclient.core.service.BridgeStatus
import com.wa.beastclient.core.service.BusinessInfo
import com.wa.beastclient.core.service.MetaAiJids
import com.wa.beastclient.core.service.UnreadDividerState
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.core.service.rememberBusinessInfoState
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.MessageRow
import com.wa.beastclient.data.media.VoiceRecordingState
import com.wa.beastclient.domain.appearance.HomeAppearanceManager
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.domain.mentions.UnreadMentionEntry
import com.wa.beastclient.domain.stealth.ChatTextDirection
import com.wa.beastclient.domain.stealth.ChatWallpaperOverride
import com.wa.beastclient.domain.stealth.EffectiveChatPrivacy
import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.GroupMembersUi
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.QuotedSenderMeta
import com.wa.beastclient.ui.ResolvedParticipantUi
import com.wa.beastclient.ui.components.ChatPresence
import com.wa.beastclient.ui.components.ReadMoreState
import com.wa.beastclient.ui.components.SentVoiceArrivals
import com.wa.beastclient.ui.components.TypingKind
import com.wa.beastclient.ui.components.VoiceHoldState
import com.wa.beastclient.ui.components.WuppBackdropState
import com.wa.beastclient.ui.components.rememberChatPresence
import com.wa.beastclient.ui.components.rememberWuppBackdropState
import com.wa.beastclient.ui.components.typingKindOf
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.flowOf

/** Your own two WhatsApp ids, without the rest of the connection status, which changes a lot more often. */
@Immutable
internal data class OwnIds(val jid: String, val lid: String)

/** What the chat's header and menu show of it. Its last message and unread count aren't here, so those don't redraw the header. */
@Immutable
internal data class ChatFace(
    val name: String,
    val avatarPath: String?,
    val isGroup: Boolean,
    val isMuted: Boolean,
    val isPinned: Boolean,
    val isFavorite: Boolean,
    val aboutText: String,
    val lastSeen: Long
)

/** The messages loaded right now, and what a row looks up in the others. */
@Immutable
internal class LoadedMessages(val list: List<ChatMessage>) {
    val byId: Map<String, ChatMessage> by lazy { list.associateBy { it.id } }

    /** The WhatsApp names people sent their messages under. */
    val pushNames: Map<String, String> by lazy {
        buildMap {
            for (m in list) {
                val jid = m.senderJid.trim()
                val name = m.senderName.trim()
                if (jid.isNotBlank() && isMeaningfulDisplayName(name, jid) && !containsKey(jid)) put(jid, name)
            }
        }
    }
}

/** Member replies in a community announcement group fold under the announcement (#395). */
@Immutable
internal data class AnnouncementRules(val active: Boolean, val admins: Set<String>, val youAreAdmin: Boolean) {
    private fun isAdmin(raw: String): Boolean {
        val jid = ParticipantDisplayResolver.stripDevice(raw)
        val alt = WaRealtimeService.persistedLidToPn[jid]
        return jid.isNotBlank() && admins.any { admin ->
            val a = ParticipantDisplayResolver.stripDevice(admin)
            a == jid || (alt != null && a == alt) || WaRealtimeService.persistedLidToPn[a] == jid
        }
    }

    /**
     * Only member replies to an admin's post fold away; a reply to a reply stays in the chat, so
     * nothing ends up hidden under a message that is itself hidden.
     */
    fun folds(m: ChatMessage): Boolean {
        if (!active || m.quotedId.isNullOrBlank()) return false
        val fromAdmin = if (m.isFromMe) youAreAdmin else isAdmin(m.senderJid)
        return !fromAdmin && isAdmin(m.quotedSender.orEmpty())
    }
}

/** Streams of the app that one chat listens to. Collected in [rememberOpenChat], read by whoever draws them. */
internal class ChatStreams(
    val chat: State<ChatEntity?>,
    val contact: State<ContactEntity?>,
    val pinned: State<List<MessageEntity>>,
    val channelsYouPostIn: State<Set<String>>,
    val presence: State<ChatPresence>,
    val bridge: State<BridgeStatus>,
    val announceLocked: State<Boolean>,
    val members: State<GroupMembersUi>,
    val quotedReplies: State<List<ChatMessage>>,
    val privacy: State<EffectiveChatPrivacy?>,
    val settings: State<GlobalStealthConfig>,
    val reducedMotion: State<Boolean>,
    val isKnown: State<Boolean>,
    val recordings: State<Map<String, VoiceRecordingState>>,
    val downloading: State<Set<String>>,
    val failedDownloads: State<Map<String, String>>,
    val reactionCounts: State<Map<String, List<Pair<String, Int>>>>,
    val unreadMentions: State<Map<String, List<UnreadMentionEntry>>>,
    val unreadDivider: State<UnreadDividerState?>,
    val participants: State<Map<String, ResolvedParticipantUi>>,
    val quotedSenders: State<Map<String, QuotedSenderMeta>>,
    val chatsByJid: State<Map<String, ChatEntity>>,
    val contactsByJid: State<Map<String, ContactEntity>>,
    val lidToPn: State<Map<String, String>>,
    val business: State<BusinessInfo?>
)

/** What stays for as long as the chat is open, also when the screen's size or the font size changes. */
@Stable
internal class OpenChatKept {
    val listState = LazyListState()
    val voiceHold = VoiceHoldState()
    val sentVoices = SentVoiceArrivals()
    val spots = BubbleSpots()
    val draftFocus = FocusRequester()
    val draftTouches = MutableInteractionSource()

    /** People picked with @ while writing: what's in the text, and who it is. */
    val pendingMentions: MutableMap<String, String> = mutableMapOf()

    /** How often "Read more" was tapped, by message. */
    val openedTexts = mutableStateMapOf<String, Int>()
}

/**
 * One open chat: what its parts need, each thing in its own [State]. A part is redrawn only when
 * something it reads changes. Everything used to be read at the top of [ChatScreen], so a message
 * in another chat redrew this one, every bubble included.
 *
 * It's the same object while the chat is up, so passing it on redraws nothing.
 */
@Stable
internal class OpenChat(
    val jid: String,
    val viewModel: MainViewModel,
    val ui: ChatScreenState,
    val messages: LazyPagingItems<MessageRow>,
    val kept: OpenChatKept,
    val backdrop: WuppBackdropState,
    val messageBar: MessageBarSpace,
    val keyboard: KeyboardSpace,
    val readingKeeper: ReadingPositionKeeper,
    streams: ChatStreams
) {
    val isChannel = jid.endsWith("@newsletter")
    private val hasGroupJid = jid.endsWith("@g.us")

    /** Meta AI's own chats. Its answers arrive as a run of edits and show whole. */
    val isBotChat = jid.endsWith("@bot", ignoreCase = true) || MetaAiJids.isLegacy(jid)

    val listState = kept.listState
    val voiceHold = kept.voiceHold
    val spots = kept.spots
    val pendingMentions = kept.pendingMentions

    /** Set when the chat was opened from a search result: land there instead of at the unread line. */
    val openAtId: String? = viewModel.openAtMessageFor(jid)

    // The chat itself
    val chat = streams.chat
    val contact = streams.contact
    val pinned = streams.pinned
    val presence = streams.presence
    val settings = streams.settings
    val privacy = streams.privacy
    val reducedMotion = streams.reducedMotion
    val business = streams.business
    val face: State<ChatFace?> = derivedStateOf(structuralEqualityPolicy()) {
        chat.value?.run {
            ChatFace(name, avatarPath, isGroup, isMuted, isPinned, isFavorite, aboutText.orEmpty(), lastSeen)
        }
    }
    val isGroup: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) { chat.value?.isGroup == true }
    val isGroupThread: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) { isGroup.value || hasGroupJid }
    val isMetaAi: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) { isBotChat || MetaAiJids.isMetaAi(jid, chat.value?.name) }
    val canBeCalled: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) {
        !isBotChat && !isChannel && business.value?.callable != false
    }

    /** Typing and who it is, for the bubble under the newest message. */
    val typingKind: State<TypingKind> = derivedStateOf(structuralEqualityPolicy()) { typingKindOf(presence.value.typing) }
    val typingName: State<String> = derivedStateOf(structuralEqualityPolicy()) { presence.value.typingSender }

    /** The chat's name as the header shows it. */
    val title: State<String> = derivedStateOf(structuralEqualityPolicy()) {
        val isGroup = isGroup.value
        val name = ParticipantDisplayResolver.resolveDisplayName(
            jid = jid,
            explicitName = face.value?.name.orEmpty(),
            chatsByJid = chatsByJid.value,
            contactsByJid = contactsByJid.value,
            lidToPn = lidToPn.value,
            isGroup = isGroup
        )
        StealthMatrixManager.maskChatTitleIfHidden(
            rawTitle = if (StealthMatrixManager.isSelfChatJid(jid, own.value.jid)) withYouSuffix(name) else name,
            isGroup = isGroup,
            isChannel = isChannel,
            hideNames = settings.value.hidesNamesIn(jid)
        )
    }

    /** One message's menu is open, or several are picked. Taps then pick messages. */
    val picking: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) {
        ui.actionMenuTarget != null || ui.selectedMessages.isNotEmpty()
    }

    // Connection
    val bridge = streams.bridge
    val own: State<OwnIds> = derivedStateOf(structuralEqualityPolicy()) { OwnIds(bridge.value.ownJid, bridge.value.ownLid) }
    val connection: State<String> = derivedStateOf(structuralEqualityPolicy()) { bridge.value.connectionState }

    // Groups and channels
    val members = streams.members
    val announceLocked = streams.announceLocked
    private val channelsYouPostIn = streams.channelsYouPostIn

    /**
     * Channels you own or admin get a message box for text posts and polls. Photos, videos, voice
     * notes and stickers can't be posted to a channel from Wupp yet.
     */
    val canPostInChannel: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) { isChannel && jid in channelsYouPostIn.value }
    val youAreAdmin: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) {
        val (ownJid, ownLid) = own.value
        isSelfInGroupAdminSet(members.value.admins, ownJid) ||
            (ownLid.isNotBlank() && isSelfInGroupAdminSet(members.value.admins, ownLid))
    }

    /** Only admins can write here. Waits for the saved member list, so admins never see that bar flash. */
    val cantWrite: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) {
        announceLocked.value && members.value.loaded && !youAreAdmin.value
    }
    val announcements: State<AnnouncementRules> = derivedStateOf(structuralEqualityPolicy()) {
        val admins = members.value.admins
        AnnouncementRules(
            active = foldsReplies(jid, announceLocked.value, chat.value, admins),
            admins = admins,
            youAreAdmin = youAreAdmin.value
        )
    }
    private val quotedReplies = streams.quotedReplies
    val announcementReplies: State<Map<String, List<ChatMessage>>> = derivedStateOf(structuralEqualityPolicy()) {
        val rules = announcements.value
        if (!rules.active) emptyMap() else quotedReplies.value.filter { rules.folds(it) }.groupBy { it.quotedId.orEmpty() }
    }

    // Look
    val textDirection: State<ChatTextDirection> = derivedStateOf(structuralEqualityPolicy()) {
        settings.value.perChatTextDirection[jid] ?: ChatTextDirection.AUTO
    }
    val wallpaper: State<ChatWallpaperOverride> = derivedStateOf(structuralEqualityPolicy()) {
        StealthMatrixManager.resolveChatWallpaper(jid, cfg = settings.value)
    }

    /** Header and message bar float over the messages with a blur behind them (the glass look). */
    val barsFloat: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) { backdrop.live && !settings.value.classicFlatLook }

    val bubbleLook: State<BubbleLook> = derivedStateOf(structuralEqualityPolicy()) {
        val cfg = settings.value
        val isGroup = isGroup.value && !isChannel
        BubbleLook(
            isGroup = isGroup,
            isChannel = isChannel,
            channelName = face.value?.name.orEmpty().ifBlank { jid.substringBefore("@") },
            tails = cfg.bubbleTails,
            tailOnTop = cfg.bubbleTailOnTop,
            sendersAreAdmins = isGroup && cantWrite.value,
            hidesNames = cfg.hidesNamesIn(jid),
            hidesPictures = cfg.hidesDpsIn(jid),
            playedReceiptsBlocked = playedReceiptsBlocked(privacy.value?.sendPlayedReceipts)
        )
    }

    // Sending to someone new
    val isKnown = streams.isKnown
    val coldStartWarning: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) {
        !isChannel && !cantWrite.value && !isKnown.value && !ui.coldStartConfirmed
    }
    val allowUnsavedColdStart: Boolean get() = !isKnown.value || ui.coldStartConfirmed

    // Voice message being recorded
    private val recordings = streams.recordings
    val recording: State<VoiceRecordingState?> = derivedStateOf(structuralEqualityPolicy()) { recordings.value[jid] }
    val isRecording: State<Boolean> = derivedStateOf(structuralEqualityPolicy()) { recording.value != null }

    // Messages
    val downloading = streams.downloading
    val failedDownloads = streams.failedDownloads
    val reactionCounts = streams.reactionCounts
    val loaded: State<LoadedMessages> = derivedStateOf { LoadedMessages(messages.itemSnapshotList.items) }

    /** The newest message that is drawn. Looks at the first few rows only. */
    val newest: State<ChatMessage?> = derivedStateOf {
        (0 until minOf(messages.itemCount, 8)).firstNotNullOfOrNull { index ->
            messages.peek(index)?.takeUnless { isHiddenPlaceholderMessage(it) }
        }
    }
    private val allUnreadMentions = streams.unreadMentions
    val unreadMentions: State<List<UnreadMentionEntry>> = derivedStateOf(structuralEqualityPolicy()) {
        allUnreadMentions.value[jid].orEmpty()
    }

    // The "N unread messages" line. The service works it out with a database query after the chat
    // opens, which landed a moment after the messages and pushed them down. The first page of
    // messages already holds the answer (same rule), so it's there on the first frame, and the
    // service's copy takes over once it arrives.
    private val serviceUnreadDivider = streams.unreadDivider
    private val unreadBeforeOpen = viewModel.cachedChat(jid)?.unreadCount ?: 0
    private var unreadFromFirstPage: UnreadDividerState? = null
    val unreadLine: State<UnreadDividerState?> = derivedStateOf(structuralEqualityPolicy()) {
        serviceUnreadDivider.value?.takeIf { it.chatJid == jid } ?: run {
            if (unreadFromFirstPage == null && unreadBeforeOpen > 0 && messages.itemCount > 0) {
                unreadFromFirstPage = localUnreadDividerFrom(jid, unreadBeforeOpen, loaded.value.list)
            }
            unreadFromFirstPage
        }
    }

    // People
    val quotedSenders = streams.quotedSenders
    private val participants = streams.participants
    private val chatsByJid = streams.chatsByJid
    private val contactsByJid = streams.contactsByJid
    private val lidToPn = streams.lidToPn
    private val pushNames = derivedStateOf(structuralEqualityPolicy()) { loaded.value.pushNames }
    val people: State<ChatPeople> = derivedStateOf {
        val chats = chatsByJid.value
        // Your own picture, for the voice notes you send.
        val ownJid = ParticipantDisplayResolver.stripDevice(own.value.jid)
        ChatPeople(
            participantMeta = participants.value,
            chatsByJid = chats,
            contactsByJid = contactsByJid.value,
            senderPushByJid = pushNames.value,
            lidToPnMap = lidToPn.value,
            ownAvatarJid = ownJid,
            ownAvatarPath = ownJid.takeIf { it.isNotBlank() }?.let { chats[it]?.avatarPath?.takeIf { p -> p.isNotBlank() } }
        )
    }

    /**
     * Long texts open in place with "Read more"; the message's top stays where you were reading.
     * Meta AI's own answers show whole, like WhatsApp, so you can read them as typed. A very long
     * text opens step by step: each "Read more" shows the next part (#581).
     */
    val readMore = ReadMoreState(
        openedSteps = { id -> kept.openedTexts[id] ?: 0 },
        expand = { id ->
            readingKeeper.keepTopOf(id)
            kept.openedTexts[id] = (kept.openedTexts[id] ?: 0) + 1
        },
        canCollapse = { m -> !(isBotChat && !m.isFromMe) }
    )

    val rows = ChatRows(this)
}

/** Community announcement groups: members can only reply, and WhatsApp shows those as a thread (#395). */
private fun foldsReplies(jid: String, announceLocked: Boolean, chat: ChatEntity?, admins: Set<String>): Boolean =
    jid.endsWith("@g.us") && announceLocked && chat?.isDefaultSubgroup == true && admins.isNotEmpty()

@Composable
internal fun rememberOpenChat(jid: String, viewModel: MainViewModel, ui: ChatScreenState): OpenChat {
    val messages = remember { viewModel.pagedMessages(jid) }.collectAsLazyPagingItems()
    val streams = rememberChatStreams(jid, viewModel)
    val backdrop = rememberWuppBackdropState()
    val keyboard = rememberKeyboardSpace()
    val density = LocalDensity.current
    val kept = remember { OpenChatKept() }
    val messageBar = remember(ui, density) { MessageBarSpace(ui, density) }
    // Keep the reading position while a message changes height, e.g. Meta AI typing a long answer
    // (#415, #473). At the newest line the list follows the answer; scrolled up even a little, what
    // you're reading stays still. Rows report their height while being measured and the correction
    // is drawn in that same frame, then scrolled in [ChatEffects]. Purely local.
    val readingKeeper = remember(density) {
        ReadingPositionKeeper(kept.listState, pinnedSlopPx = with(density) { 4.dp.roundToPx() })
    }
    return remember(ui, messages, backdrop, keyboard, messageBar, readingKeeper) {
        OpenChat(jid, viewModel, ui, messages, kept, backdrop, messageBar, keyboard, readingKeeper, streams)
    }
}

@Composable
private fun rememberChatStreams(jid: String, viewModel: MainViewModel): ChatStreams {
    val context = LocalContext.current
    // Start from the copy the chat list already has, so the header shows the real name and
    // status on the first frame (no blank-then-jump while the database answers).
    val chat = remember { viewModel.observeChat(jid) }
        .collectAsStateWithLifecycle(initialValue = remember { viewModel.cachedChat(jid) })
    val contact = remember { viewModel.observeContact(jid) }.collectAsStateWithLifecycle(initialValue = null)
    val pinned = remember { viewModel.observePinnedMessages(jid) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val channelsYouPostIn = remember { WaRealtimeService.channelsYouPostIn(context.applicationContext) }
        .collectAsStateWithLifecycle()
    // Typing, online and last seen for this chat only, from memory (Part A3.6).
    val presence = rememberChatPresence(jid, jid.endsWith("@g.us"))
    val bridge = viewModel.bridgeStatus.collectAsStateWithLifecycle()
    // Both start from what's already known, so an admin-only group opens with "Only admins can
    // send messages" on its first frame. It used to open with a working message bar and swap it
    // out half a second later.
    val announceLocked = remember { viewModel.isGroupAnnounceLocked(jid) }
        .collectAsStateWithLifecycle(initialValue = remember { viewModel.isGroupAnnounceLockedNow(jid) })
    // Members and admins come from Room (Part A3.11); opening the group only asks WhatsApp when
    // the saved list is missing, stale or old.
    val members = remember { viewModel.groupMembers(jid) }.collectAsStateWithLifecycle(initialValue = GroupMembersUi())
    val foldsReplies = remember {
        derivedStateOf(structuralEqualityPolicy()) { foldsReplies(jid, announceLocked.value, chat.value, members.value.admins) }
    }.value
    val quotedReplies = remember(foldsReplies) {
        if (foldsReplies) viewModel.observeQuotedReplies(jid) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val privacy = remember { viewModel.observeEffectivePrivacy(jid) }.collectAsStateWithLifecycle(initialValue = null)
    val settings = viewModel.stealthConfig.collectAsStateWithLifecycle()
    val reducedMotion = HomeAppearanceManager.config.collectPart { HomeAppearanceManager.isReducedMotionEffective(context, it) }
    val isKnown = remember { viewModel.canInitiateOutbound(jid) }.collectAsStateWithLifecycle(initialValue = true)
    val recordings = viewModel.voiceRecordings.states.collectAsStateWithLifecycle()
    val downloading = viewModel.downloadingMediaIds.collectAsStateWithLifecycle()
    val failedDownloads = viewModel.failedMediaIds.collectAsStateWithLifecycle()
    val reactionCounts = remember { viewModel.observeChatReactionCounts(jid) }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val unreadMentions = viewModel.unreadMentionsByChat.collectAsStateWithLifecycle()
    val unreadDivider = viewModel.activeUnreadDivider.collectAsStateWithLifecycle()
    val participants = viewModel.participantMeta.collectAsStateWithLifecycle()
    val quotedSenders = viewModel.quotedMsgMeta.collectAsStateWithLifecycle()
    // The maps are built in the background. Until that has run once, the first frame builds its own,
    // so names never start out as numbers.
    val chatsByJid = remember { viewModel.chatsByJid.dropWhile { it.isEmpty() } }
        .collectAsStateWithLifecycle(initialValue = remember { viewModel.chatsByJidNow() })
    val contactsByJid = remember { viewModel.contactsByJid.dropWhile { it.isEmpty() } }
        .collectAsStateWithLifecycle(initialValue = remember { viewModel.contactsByJidNow() })
    val lidToPn = viewModel.lidToPnMap.collectAsStateWithLifecycle()
    // The header of a shop or bank: its blue tick, "Business Account", and whether it takes calls.
    val business = rememberBusinessInfoState(jid, askIfNeeded = true)
    return ChatStreams(
        chat = chat,
        contact = contact,
        pinned = pinned,
        channelsYouPostIn = channelsYouPostIn,
        presence = presence,
        bridge = bridge,
        announceLocked = announceLocked,
        members = members,
        quotedReplies = quotedReplies,
        privacy = privacy,
        settings = settings,
        reducedMotion = reducedMotion,
        isKnown = isKnown,
        recordings = recordings,
        downloading = downloading,
        failedDownloads = failedDownloads,
        reactionCounts = reactionCounts,
        unreadMentions = unreadMentions,
        unreadDivider = unreadDivider,
        participants = participants,
        quotedSenders = quotedSenders,
        chatsByJid = chatsByJid,
        contactsByJid = contactsByJid,
        lidToPn = lidToPn,
        business = business
    )
}

/** One part of a state. What reads it is redrawn only when that part changes. [part] must use nothing that changes. */
@Composable
internal fun <T, R> State<T>.part(part: T.() -> R): State<R> =
    remember(this) { derivedStateOf(structuralEqualityPolicy()) { value.part() } }

/**
 * The unread line worked out from the loaded messages ([newestFirst], as the chat list holds
 * them), with the same rule as the service's database query. Null when not enough messages are
 * loaded yet to tell; the service's answer is used then.
 */
internal fun localUnreadDividerFrom(
    chatJid: String,
    unreadCount: Int,
    newestFirst: List<ChatMessage>
): com.wa.beastclient.core.service.UnreadDividerState? {
    if (unreadCount <= 0) return null
    val needed = unreadCount.coerceAtMost(500)
    val ids = newestFirst.asSequence()
        .filter { countsTowardUnreadDivider(it) }
        .map { it.id }
        .distinct()
        .take(needed)
        .toList()
    if (ids.size < needed) return null
    return WaRealtimeService.resolveUnreadDividerState(chatJid, unreadCount, ids)
}

/** Mirrors the filter of WaDao.getRecentVisibleIncomingIds. */
internal fun countsTowardUnreadDivider(m: ChatMessage): Boolean =
    !m.isFromMe &&
        m.msgType != "SYSTEM" &&
        !(m.msgType == "UNKNOWN" &&
            m.body.isEmpty() &&
            m.localMediaPath.isNullOrEmpty() &&
            !m.isViewOnce &&
            !m.isDeletedBySender)

internal fun isSelfInGroupAdminSet(adminJids: Set<String>, ownJid: String): Boolean {
    val cleanOwn = ownJid.trim().substringBefore("@").substringBefore(":")
    if (cleanOwn.isBlank() || adminJids.isEmpty()) return false
    return adminJids.any { admin ->
        val cleanAdmin = admin.trim().substringBefore("@").substringBefore(":")
        admin.equals(ownJid, ignoreCase = true) || (cleanAdmin.isNotBlank() && cleanAdmin == cleanOwn)
    }
}

/**
 * True when a played receipt must not go out. While the chat's privacy settings are still
 * loading ([sendPlayed] is null) it stays blocked, so a voice note started in that first
 * moment can never send a played receipt you turned off.
 */
internal fun playedReceiptsBlocked(sendPlayed: Boolean?): Boolean = sendPlayed != true
