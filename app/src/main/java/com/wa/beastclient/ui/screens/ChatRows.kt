package com.wa.beastclient.ui.screens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.structuralEqualityPolicy
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.UnreadDividerState
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.core.service.needsReadReceipt
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.db.MessageRow
import com.wa.beastclient.domain.contacts.DeviceContactFallbackResolver
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.QuotedSenderMeta
import com.wa.beastclient.ui.components.MediaAlbum
import com.wa.beastclient.ui.components.MentionNames
import com.wa.beastclient.ui.components.MessageTexts
import com.wa.beastclient.ui.components.PreparedText
import com.wa.beastclient.ui.components.TextLook
import com.wa.beastclient.ui.components.WordMeasurer
import com.wa.beastclient.ui.components.openedStepsOf
import java.util.TimeZone
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// What a chat's rows need, worked out before they are drawn. There are two parts:
// - RowPlan: how a row sits between the rows around it (date, tail, album). Worked out for all
//   loaded messages at once, in the same frame the messages change, so a row never shows a tail
//   that is already out of date.
// - BubbleFacts: names, pictures, files and the finished text. Worked out in the background for
//   every loaded message. A row that is needed sooner works out its own.

/** How one message is drawn because of the ones around it. */
@Immutable
internal data class RowPlan(
    val msg: ChatMessage,
    /** Kept in the list so paging can count it, but nothing is drawn. */
    val hidden: Boolean,
    /** Photos and videos sent together, oldest first. The newest one draws them all. */
    val album: List<ChatMessage> = emptyList(),
    val showsDate: Boolean = false,
    /** First or last of a run of messages from one person. */
    val startsRun: Boolean = false,
    val endsRun: Boolean = false,
    /** In groups: the sender's name and picture. On the first of a run, and again where photos or voice messages follow something else. */
    val showsSender: Boolean = startsRun,
    /** Above 0: the "N unread messages" line is drawn above this one. */
    val unreadLine: Int = 0,
    val isNewest: Boolean = false
) {
    /** What was looked up about the message. A plan that only got other neighbours takes it over. */
    var ready = ReadyFacts()
        private set

    fun takeOverFrom(old: RowPlan) {
        if (old.msg == msg && old.album == album) ready = old.ready
    }

    /** Messages that owe their sender a read receipt once they've been on screen. */
    val owedReceipts: List<ChatMessage> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (hidden) emptyList()
        else album.ifEmpty { listOf(msg) }.filter { needsReadReceipt(it.isFromMe, it.id, it.deliveryStatus, it.msgType) }
    }
}

/** The plans of all loaded messages, newest first, like the list. */
@Immutable
internal class RowPlans(val list: List<RowPlan?>) {
    private val indexById: Map<String, Int> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        HashMap<String, Int>(list.size * 2).apply { list.forEachIndexed { i, plan -> if (plan != null) put(plan.msg.id, i) } }
    }

    fun indexOf(id: String): Int = indexById[id] ?: -1

    fun planOf(id: String): RowPlan? = list.getOrNull(indexOf(id))

    companion object {
        val None = RowPlans(emptyList())
    }
}

/**
 * Plans every row in one pass over [rows] (newest first). A row that comes out the same as in
 * [previous] keeps its object, so the screen sees at once that there is nothing to redraw.
 */
internal fun planRows(
    rows: List<MessageRow?>,
    isBotChat: Boolean,
    announcements: AnnouncementRules,
    unreadLine: UnreadDividerState?,
    previous: RowPlans = RowPlans.None
): RowPlans {
    val zone = TimeZone.getDefault()
    // Worked out once each: a row is compared with the one above and the one under it.
    val days = LongArray(rows.size) { i ->
        rows[i]?.timestamp?.takeIf { it > 0L }?.let { Math.floorDiv(it + zone.getOffset(it), 86_400_000L) } ?: NO_DAY
    }
    fun sameDay(a: Int, b: Int) = days[a] != NO_DAY && days[a] == days[b]
    val senders = arrayOfNulls<String>(rows.size)
    fun senderAt(i: Int, m: ChatMessage): String = senders[i] ?: runKeyOf(m).also { senders[i] = it }
    val hidden = BooleanArray(rows.size) { i ->
        rows[i].let { it != null && (isHiddenPlaceholderMessage(it) || announcements.folds(it)) }
    }
    val plans = ArrayList<RowPlan?>(rows.size)
    // The album being passed over: rows up to this one are drawn by its newest item.
    var albumEnd = -1
    var belowIndex = -1
    for (index in rows.indices) {
        val row = rows[index]
        val plan = when {
            row == null -> null
            hidden[index] || index <= albumEnd -> RowPlan(row, hidden = true)
            else -> {
                // Photos and videos sent together: the newest one draws the whole album, the others
                // draw nothing. Everything newer already has its place, so only older rows can join.
                val album = if (!MediaAlbum.canJoin(row)) null else MediaAlbum.runAt(
                    index = index,
                    count = rows.size,
                    peek = { i -> if (i < index) null else rows.getOrNull(i) },
                    skip = { isHiddenPlaceholderMessage(it) || announcements.folds(it) }
                )
                if (album != null) albumEnd = album.oldestIndex
                // The list runs upward: a higher index is further up (for an album, above its oldest item).
                var aboveIndex = (album?.oldestIndex ?: index) + 1
                while (aboveIndex < rows.size && rows[aboveIndex] != null && hidden[aboveIndex]) aboveIndex++
                val above = rows.getOrNull(aboveIndex)
                // The message above isn't loaded yet. Then we can't tell the day, so no date is
                // drawn (it used to show a wrong extra one mid-day).
                val aboveNotLoaded = aboveIndex < rows.size && above == null
                val showsDate = !aboveNotLoaded && (above == null || !sameDay(index, aboveIndex))
                val sender = senderAt(index, row)
                val under = rows.getOrNull(belowIndex)
                val startsRun = above == null || showsDate || above.isFromMe != row.isFromMe ||
                    senderAt(aboveIndex, above) != sender
                RowPlan(
                    // Meta AI types its answer as a run of edits; that isn't an "Edited" message.
                    // Answers saved before that was fixed still carry the flag.
                    msg = if (isBotChat && row.isEdited && !row.isFromMe) row.copy(isEdited = false) else row,
                    hidden = false,
                    album = album?.items.orEmpty(),
                    showsDate = showsDate,
                    startsRun = startsRun,
                    endsRun = under == null || !sameDay(index, belowIndex) || under.msgType == "SYSTEM" ||
                        under.isFromMe != row.isFromMe || senderAt(belowIndex, under) != sender,
                    showsSender = startsRun ||
                        (!row.isFromMe && row.msgType in KINDS_WITH_OWN_NAME && above.msgType != row.msgType),
                    unreadLine = unreadLine?.takeIf { it.firstUnreadMessageId == row.id }?.unreadCount ?: 0,
                    isNewest = index == 0
                )
            }
        }
        if (row != null && !hidden[index]) belowIndex = index
        val old = plan?.let { previous.planOf(it.msg.id) }
        if (old != null && old != plan) plan.takeOverFrom(old)
        plans += if (old == plan) old else plan
    }
    val unchanged = plans.size == previous.list.size && plans.indices.all { plans[it] === previous.list[it] }
    return if (unchanged) previous else RowPlans(plans)
}

private const val NO_DAY = Long.MIN_VALUE
private val KINDS_WITH_OWN_NAME = setOf("PTT", "AUDIO", "IMAGE", "VIDEO", "GIF")

/** Who sent it, for telling where a run of messages from one person starts and ends. */
private fun runKeyOf(m: ChatMessage): String = m.senderJid.takeIf {
    it.isNotBlank() && !DeviceContactFallbackResolver.isGroupJidLikeIdentifier(it, m.chatJid)
} ?: m.senderName.trim()

/** Chat-wide things the names in a bubble depend on. */
@Immutable
internal class NamesInput(
    val people: ChatPeople,
    val own: OwnIds,
    val quotedSenders: Map<String, QuotedSenderMeta>,
    val face: ChatFace?,
    val chatJid: String,
    val isChannel: Boolean,
    val cantWrite: Boolean
) {
    val isGroup = face?.isGroup == true && !isChannel
    val chatName = face?.name?.takeIf { it.isNotBlank() } ?: chatJid.substringBefore("@")
}

@Stable
internal class ChatRows(private val c: OpenChat) {
    private var lastPlans = RowPlans.None

    val plans: State<RowPlans> = derivedStateOf {
        planRows(c.messages.itemSnapshotList, c.isBotChat, c.announcements.value, c.unreadLine.value, lastPlans)
            .also { lastPlans = it }
    }

    /** Where a message is right now, without listening for changes. */
    fun indexNow(id: String): Int = Snapshot.withoutReadObservation { plans.value.indexOf(id) }

    val names: State<NamesInput> = derivedStateOf {
        NamesInput(
            people = c.people.value,
            own = c.own.value,
            quotedSenders = c.quotedSenders.value,
            face = c.face.value,
            chatJid = c.jid,
            isChannel = c.isChannel,
            cantWrite = c.cantWrite.value
        )
    }

    /** What a row shows. Mostly ready; otherwise worked out here, for this row alone. Main thread only. */
    fun factsOf(plan: RowPlan): State<BubbleFacts> =
        plan.ready.onScreen { Snapshot.withoutReadObservation { make(plan, names.value, c.loaded.value) } }

    private fun make(plan: RowPlan, names: NamesInput, loaded: LoadedMessages): ReadyFacts.Made {
        val quoted = quotedBy(plan.msg, loaded)
        return ReadyFacts.Made(factsFor(plan, quoted, names), quoted, names)
    }

    private fun quotedBy(msg: ChatMessage, loaded: LoadedMessages): ChatMessage? =
        msg.quotedId?.takeIf { it.isNotBlank() }?.let { loaded.byId[it] }

    /**
     * Keeps the facts and the texts of the loaded messages ready, the ones near the screen first.
     * Runs as long as the chat is open, on a background thread.
     */
    suspend fun keepReady(look: TextLook, words: WordMeasurer) {
        snapshotFlow { Triple(plans.value, c.loaded.value, names.value) }.collectLatest { (plans, loaded, names) ->
            val onScreen = c.listState.firstVisibleItemIndex
            withContext(Dispatchers.Default) {
                val news = ArrayList<Pair<ReadyFacts, ReadyFacts.Made>>()
                for (index in plans.list.indices.sortedBy { abs(it - onScreen) }) {
                    ensureActive()
                    val plan = plans.list[index]?.takeUnless { it.hidden } ?: continue
                    val ready = plan.ready
                    val before = ready.made ?: ready.first(make(plan, names, loaded))
                    val now = if (before.names === names && before.quoted == quotedBy(plan.msg, loaded)) before
                    else make(plan, names, loaded).also { news += ready to it }
                    if (abs(index - onScreen) <= TEXTS_EACH_WAY) {
                        ready.measureWords(textOf(plan, now.facts, look), words)
                    }
                    if (news.size >= NAMES_AT_ONCE) show(news)
                }
                show(news)
            }
        }
    }

    private fun textOf(plan: RowPlan, facts: BubbleFacts, look: TextLook) = MessageTexts.of(
        msg = plan.msg,
        text = if (plan.album.isEmpty()) plan.msg.body else facts.albumCaption,
        names = facts.mentions,
        openedSteps = c.readMore.openedStepsOf(plan.msg),
        look = look
    )

    private suspend fun show(news: MutableList<Pair<ReadyFacts, ReadyFacts.Made>>) {
        if (news.isEmpty()) return
        withContext(Dispatchers.Main.immediate) { news.forEach { (ready, made) -> ready.replace(made) } }
        news.clear()
    }

    private companion object {
        /** New names go on screen in groups of this many, the nearest first. */
        const val NAMES_AT_ONCE = 24

        /** Texts are made this many messages ahead, in both directions. */
        const val TEXTS_EACH_WAY = 200
    }
}

/** What was looked up about one message, and what that was based on. */
internal class ReadyFacts {
    class Made(val facts: BubbleFacts, val quoted: ChatMessage?, val names: NamesInput)

    @Volatile
    var made: Made? = null
        private set

    /** Listened to by the row. Made on the main thread, when the row is first drawn. */
    private var shown: MutableState<BubbleFacts>? = null

    private var measured: PreparedText? = null
    private var measuredWith: WordMeasurer? = null

    /** Keeps [new] if there was nothing yet. The screen and the background can both get here first. */
    @Synchronized
    fun first(new: Made): Made = made ?: new.also { made = it }

    fun onScreen(make: () -> Made): State<BubbleFacts> =
        shown ?: mutableStateOf((made ?: first(make())).facts, structuralEqualityPolicy()).also { shown = it }

    /** Main thread only. */
    fun replace(new: Made) {
        made = new
        shown?.value = new.facts
    }

    fun measureWords(text: PreparedText, words: WordMeasurer) {
        if (measured === text && measuredWith === words) return
        words.measure(text)
        measured = text
        measuredWith = words
    }
}

private fun factsFor(plan: RowPlan, quoted: ChatMessage?, input: NamesInput): BubbleFacts {
    val msg = plan.msg
    val people = input.people
    val meta = people.participantMeta[msg.senderJid]
    val altJid = meta?.altJid.orEmpty()
    val sender = resolveSenderDisplayInfo(
        rawJidOrText = msg.senderJid,
        explicitName = msg.senderName,
        isSelf = msg.isFromMe || meta?.isSelf == true,
        participantMeta = people.participantMeta,
        chatsByJid = people.chatsByJid,
        contactsByJid = people.contactsByJid,
        lidToPn = people.lidToPnMap,
        senderPushByJid = people.senderPushByJid,
        isGroupAnnounceLocked = input.cantWrite
    )
    val avatarPath = meta?.avatarPath?.takeIf { it.isNotBlank() }
        ?: people.chatsByJid[msg.senderJid]?.avatarPath?.takeIf { it.isNotBlank() }
        ?: altJid.takeIf { it.isNotBlank() }?.let { people.chatsByJid[it]?.avatarPath?.takeIf { p -> p.isNotBlank() } }
        ?: if (!input.isGroup && !msg.isFromMe) input.face?.avatarPath?.takeIf { it.isNotBlank() } else null
    val quote = if (msg.quotedId.isNullOrBlank()) null else QuoteFacts(
        sender = resolveQuotedBannerSender(
            msg = msg,
            isChannel = input.isChannel,
            channelDisplayName = input.chatName,
            quoted = quoted,
            quotedMeta = input.quotedSenders[msg.quotedId.orEmpty()],
            participantMeta = people.participantMeta,
            chatsByJid = people.chatsByJid,
            contactsByJid = people.contactsByJid,
            lidToPn = people.lidToPnMap,
            senderPushByJid = people.senderPushByJid
        ),
        mentionsCsv = quoted?.mentionsCsv.orEmpty(),
        mediaPath = quoted?.localMediaPath,
        msgType = quoted?.msgType,
        isViewOnce = quoted?.isViewOnce == true,
        durationSec = quoted?.durationSec ?: 0
    )
    val isOwnVoice = msg.isFromMe && (msg.msgType == "PTT" || msg.msgType == "AUDIO")
    return bubbleFacts(
        msg = msg,
        album = plan.album,
        sender = sender,
        senderAvatarPath = avatarPath,
        senderAltJid = altJid,
        ownAvatarJid = if (isOwnVoice) people.ownAvatarJid else "",
        ownAvatarPath = if (isOwnVoice) people.ownAvatarPath else null,
        quote = quote,
        mentions = if (input.isGroup) mentionNames(msg.mentionsCsv, quote?.mentionsCsv.orEmpty(), input) else null
    )
}

/** The names of everyone mentioned in a message and in the one it replies to. Null when nobody is. */
private fun mentionNames(mentionsCsv: String, quotedMentionsCsv: String, input: NamesInput): MentionNames? {
    val jids = "$mentionsCsv,$quotedMentionsCsv".split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    return if (jids.isEmpty()) null else MentionNames(jids.associateWith { mentionName(it, input) })
}

/** The name an @mention shows, or null to leave the number as it is. */
internal fun mentionName(mentionJid: String, input: NamesInput): String? {
    val jid = mentionJid.trim()
    if (jid.endsWith("@g.us", ignoreCase = true)) return "everyone"
    val people = input.people
    val (ownJid, ownLid) = input.own
    val bareDigits = jid.substringBefore("@").substringBefore(":")
    val meta = people.participantMeta[jid]
        ?: people.participantMeta["$bareDigits@s.whatsapp.net"]
        ?: people.participantMeta["$bareDigits@lid"]
        ?: people.participantMeta.values.firstOrNull { it.altJid.substringBefore("@").substringBefore(":") == bareDigits }
    val isYou = meta?.isSelf == true ||
        ParticipantDisplayResolver.isSelfParticipant(
            rawJid = jid,
            altJid = meta?.altJid.orEmpty(),
            ownJid = ownJid,
            ownLid = ownLid,
            lidToPn = WaRealtimeService.persistedLidToPn
        ) ||
        StealthMatrixManager.isSelfChatJid(jid, ownJid) ||
        (meta?.altJid?.let { StealthMatrixManager.isSelfChatJid(it, ownJid) } == true)
    if (isYou) return appString(R.string.ui_call_you)
    val name = ParticipantDisplayResolver.resolve(
        rawJidOrText = meta?.jid ?: jid,
        explicitName = "",
        isSelf = false,
        ownJid = ownJid,
        ownLid = ownLid,
        participantMeta = people.participantMeta,
        chatsByJid = people.chatsByJid,
        contactsByJid = people.contactsByJid,
        senderPushByJid = people.senderPushByJid,
        lidToPn = WaRealtimeService.persistedLidToPn,
        prefixPushWithTilde = false
    ).primary.removePrefix("~ ").trim()
    return name.takeIf {
        it.isNotBlank() &&
            !it.startsWith("User ·") &&
            it != bareDigits &&
            !DeviceContactFallbackResolver.isGroupJidLikeIdentifier(it)
    }
        ?: people.chatsByJid[jid]?.name?.takeIf { it.isNotBlank() && it != bareDigits }
        ?: people.senderPushByJid[jid]?.takeIf { it.isNotBlank() && it != bareDigits }
}

internal fun isHiddenPlaceholderMessage(msg: ChatMessage): Boolean {
    return msg.msgType == "UNKNOWN" &&
        msg.body.isBlank() &&
        msg.localMediaPath.isNullOrBlank() &&
        !msg.isViewOnce &&
        !msg.isDeletedBySender
}
