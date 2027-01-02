package com.wa.beastclient.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.ui.motion.LocalScreenSettled
import com.wa.beastclient.ui.motion.awaitScreenSettled
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Where the chat's list stands: on opening, when a message arrives, and after a jump. None of
// this draws anything, so it sits apart from the list.

/** Longest wait for a message that is being loaded to jump to it. */
private const val JUMP_LOAD_TIMEOUT_MS = 4_000L

/** A message opened from search lands this far above the message box, with some of what came after it below, like WhatsApp. */
private val OPEN_AT_MESSAGE_GAP = 200.dp

/** Closer than this many rows, a jump scrolls there; further away the list lands on it, like WhatsApp. */
private const val JUMP_ANIMATE_ROWS = 35

/** Jumps to a message, or back down to the newest one. */
@Stable
internal class ChatJumps(private val c: OpenChat, private val context: Context, private val scope: CoroutineScope) {
    private val ui = c.ui
    private val messages = c.messages
    private val listState = c.listState

    fun indexOf(id: String): Int = findLoadedQuotedItemIndex(messages.itemSnapshotList, id)

    // Keyset paging (Part A3.5): a message that isn't loaded yet is reached by loading the stretch
    // around it in one read, instead of paging through everything newer first.
    suspend fun waitUntilLoaded(id: String): Int =
        withTimeoutOrNull(JUMP_LOAD_TIMEOUT_MS) { snapshotFlow { indexOf(id) }.first { it >= 0 } } ?: -1

    suspend fun loadAroundAndFind(id: String): Int =
        if (c.viewModel.showChatAround(c.jid, id)) waitUntilLoaded(id) else -1

    /**
     * After a jump the list can hold an older stretch of the chat. Going to the newest message
     * then loads the newest page first; at the newest end it just scrolls.
     */
    suspend fun toNewest() {
        if (messages.itemCount == 0 || messages.loadState.prepend.endOfPaginationReached) {
            listState.animateScrollToItem(0)
            return
        }
        c.viewModel.showNewestMessages(c.jid)
        withTimeoutOrNull(JUMP_LOAD_TIMEOUT_MS) {
            snapshotFlow {
                messages.loadState.refresh is LoadState.NotLoading &&
                    messages.loadState.prepend.endOfPaginationReached
            }.first { it }
        }
        listState.scrollToItem(0)
    }

    fun goToNewest() {
        scope.launch { toNewest() }
    }

    fun toMessage(rawId: String) = jump(rawId.trim(), notFound = ::sayNotFound)

    fun toMention(rawId: String) {
        val id = rawId.trim()
        jump(id, done = { c.viewModel.markMentionSeen(c.jid, id) })
    }

    private fun jump(id: String, done: () -> Unit = {}, notFound: () -> Unit = {}) {
        if (id.isEmpty()) return
        ui.activeJumpJob?.cancel()
        ui.activeJumpJob = scope.launch {
            val near = indexOf(id)
            when {
                near < 0 -> {
                    val found = loadAroundAndFind(id)
                    if (found >= 0) listState.scrollToItem(found)
                    if (found >= 0) ui.highlightedMessageId = id else notFound()
                }
                abs(near - listState.firstVisibleItemIndex) <= JUMP_ANIMATE_ROWS -> {
                    listState.animateScrollToItem(near)
                    ui.highlightedMessageId = id
                }
                else -> {
                    listState.scrollToItem(near)
                    ui.highlightedMessageId = id
                }
            }
            done()
        }
    }

    /** Lands on the message the chat was opened at from a search result. */
    fun openAt(id: String, offsetPx: Int) {
        ui.activeJumpJob?.cancel()
        ui.activeJumpJob = scope.launch {
            var index = indexOf(id)
            if (index < 0) index = loadAroundAndFind(id)
            if (index >= 0) {
                listState.scrollToItem(index, offsetPx)
                ui.highlightedMessageId = id
            } else {
                sayNotFound()
            }
            c.viewModel.openedAtMessage(c.jid)
        }
    }

    private fun sayNotFound() {
        Toast.makeText(context, appString(R.string.chat_quoted_not_found), Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun ChatListPosition(c: OpenChat, jumps: ChatJumps) {
    PlaceOnOpening(c, jumps)
    FollowNewestMessage(c, jumps)
    ScrollToUnreadLine(c, jumps)
    RememberUnreadCount(c)
    SeeMentions(c)
    val ui = c.ui
    LaunchedEffect(c) {
        c.listState.interactionSource.interactions.first { it is DragInteraction.Start }
        ui.userScrolledChat = true
    }
    LaunchedEffect(c) {
        snapshotFlow { ui.highlightedMessageId }.collectLatest { id ->
            if (id != null) {
                delay(1500L)
                ui.highlightedMessageId = null
            }
        }
    }
    LaunchedEffect(c.readingKeeper) {
        snapshotFlow { c.readingKeeper.shiftPx }.collect { shift ->
            if (shift != 0f) c.readingKeeper.settle()
        }
    }
    // Decode photo/video previews a few rows ahead of the scroll, so they appear instantly
    // and already at their real size instead of popping in.
    val screenSettled = LocalScreenSettled.current
    LaunchedEffect(c) {
        // Not during the slide-in: the slide comes first, read-ahead after.
        awaitScreenSettled(screenSettled)
        snapshotFlow {
            val visible = c.listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) -1L else (visible.first().index.toLong() shl 32) or visible.last().index.toLong()
        }.collectLatest { packed ->
            if (packed < 0L) return@collectLatest
            prefetchMediaPreviews(c.messages, (packed ushr 32).toInt(), (packed and 0xFFFFFFFFL).toInt())
        }
    }
}

@Composable
private fun openAtOffset(): Int = -with(LocalDensity.current) { OPEN_AT_MESSAGE_GAP.roundToPx() }

/**
 * Puts the list at the unread spot while the first frame with messages is being built, so the
 * chat never draws at the newest message and then jumps up a frame later (the blink when opening
 * a chat with unread messages). [FollowNewestMessage] still runs and lands on the same item, so
 * nothing moves twice.
 */
@Composable
private fun PlaceOnOpening(c: OpenChat, jumps: ChatJumps) {
    val placed = remember(c) { booleanArrayOf(false) }
    if (placed[0]) return
    if (c.ui.lastLatestMsgId != null || c.newest.value == null) return
    placed[0] = true
    val offset = openAtOffset()
    val openAtId = c.openAtId
    val line = c.unreadLine.value
    val target = when {
        openAtId != null -> jumps.indexOf(openAtId)
        c.unreadMentions.value.isNotEmpty() -> -1
        else -> initialOpenScrollTarget(
            hasUnreadDivider = line != null,
            dividerIndex = line?.let { jumps.indexOf(it.firstUnreadMessageId) } ?: -1,
            unreadCount = line?.unreadCount ?: c.chat.value?.unreadCount ?: 0,
            itemCount = c.messages.itemCount
        ) ?: -1
    }
    when {
        openAtId != null && target >= 0 -> c.listState.requestScrollToItem(target, offset)
        target > 0 -> c.listState.requestScrollToItem(target)
    }
}

/** Goes to the right message on opening, and down to a new one when you're near the end of the chat. */
@Composable
private fun FollowNewestMessage(c: OpenChat, jumps: ChatJumps) {
    val ui = c.ui
    val messages = c.messages
    val listState = c.listState
    // Whether the loaded stretch reached the newest message when the effect below last ran.
    val timelineWasAtNewest = remember(c) { booleanArrayOf(true) }
    val openAtOffset = openAtOffset()
    LaunchedEffect(c, c.newest.value?.id, messages.itemCount) {
        val newest = c.newest.value ?: return@LaunchedEffect
        val prevId = ui.lastLatestMsgId
        ui.lastLatestMsgId = newest.id
        val atNewest = messages.loadState.prepend.endOfPaginationReached
        val wasAtNewest = timelineWasAtNewest[0]
        timelineWasAtNewest[0] = atNewest
        if (prevId == null) {
            val line = c.unreadLine.value
            val firstUnreadMention = c.unreadMentions.value.firstOrNull()
            val unread = line?.unreadCount ?: ui.initialUnreadCount ?: c.chat.value?.unreadCount ?: 0
            if (c.openAtId != null) {
                jumps.openAt(c.openAtId, openAtOffset)
            } else if (firstUnreadMention != null && messages.itemCount > 0) {
                jumps.toMention(firstUnreadMention.messageId)
            } else if (line != null && messages.itemCount > 0) {
                val index = jumps.indexOf(line.firstUnreadMessageId)
                if (index >= 0) {
                    ui.didScrollToUnreadDivider = true
                    listState.scrollToItem(index)
                }
            } else if (unread > 1 && messages.itemCount > 0) {
                listState.scrollToItem((unread - 1).coerceIn(0, messages.itemCount - 1))
            } else if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(0)
            }
            ui.scrollToBottomPending = false
        } else if (newest.id != prevId && atNewest && wasAtNewest) {
            // Only a message landing at the newest end counts. After a jump the list holds an
            // older stretch, and newer pages loading in below it aren't new messages (Part A3.5).
            // Near the newest messages, and not reading inside a long one: someone who scrolled
            // up into a long Meta AI answer isn't pulled back down when another message lands.
            val nearBottom = isNearNewestMessages(
                firstIndex = listState.firstVisibleItemIndex,
                firstOffset = listState.firstVisibleItemScrollOffset,
                viewportHeight = listState.layoutInfo.viewportSize.height
            )
            if (ui.scrollToBottomPending || newest.isFromMe || nearBottom) {
                ui.scrollToBottomPending = false
                listState.animateScrollToItem(0)
            }
        }
    }
}

@Composable
private fun ScrollToUnreadLine(c: OpenChat, jumps: ChatJumps) {
    val ui = c.ui
    val aroundRequested = remember(c) { booleanArrayOf(false) }
    if (ui.didScrollToUnreadDivider) return
    LaunchedEffect(c, c.unreadLine.value?.firstUnreadMessageId, c.messages.itemCount) {
        val targetId = c.unreadLine.value?.firstUnreadMessageId ?: return@LaunchedEffect
        if (ui.didScrollToUnreadDivider || c.messages.itemCount <= 0) return@LaunchedEffect
        if (c.openAtId != null || c.unreadMentions.value.isNotEmpty()) {
            ui.didScrollToUnreadDivider = true
            return@LaunchedEffect
        }
        var index = jumps.indexOf(targetId)
        if (index < 0) {
            // More unread than the first page holds: load around the first unread message
            // (Part A3.5). Asked once; if this effect restarts meanwhile it just waits for it.
            index = if (aroundRequested[0]) {
                jumps.waitUntilLoaded(targetId)
            } else {
                aroundRequested[0] = true
                jumps.loadAroundAndFind(targetId)
            }
        }
        if (index >= 0) c.listState.scrollToItem(index)
        ui.didScrollToUnreadDivider = true
    }
}

@Composable
private fun RememberUnreadCount(c: OpenChat) {
    LaunchedEffect(c) {
        val chat = snapshotFlow { c.chat.value }.first { it != null }
        if (c.ui.initialUnreadCount == null) c.ui.initialUnreadCount = chat?.unreadCount ?: 0
    }
}

/** An unread @mention of you counts as seen once it's on screen. */
@Composable
private fun SeeMentions(c: OpenChat) {
    val unread by c.unreadMentions
    LaunchedEffect(c, unread) {
        if (unread.isEmpty()) return@LaunchedEffect
        val pendingIds = unread.mapTo(HashSet()) { it.messageId }
        snapshotFlow {
            c.listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
        }.collect { visibleKeys ->
            val seen = visibleKeys.filter { it in pendingIds }
            if (seen.isNotEmpty()) c.viewModel.markMentionsSeen(c.jid, seen)
        }
    }
}

internal fun findLoadedQuotedItemIndex(
    items: List<ChatMessage?>,
    quotedId: String
): Int {
    val cleanId = quotedId.trim()
    if (cleanId.isEmpty()) return -1
    return items.indexOfFirst { it != null && it.id == cleanId }
}

/**
 * Where a chat should open: the unread divider when it's loaded, else enough rows up to show
 * the unread messages, else the newest message (0). Null means "leave it", for a divider
 * that isn't loaded yet (the slower search after the first frame handles that one).
 */
internal fun initialOpenScrollTarget(
    hasUnreadDivider: Boolean,
    dividerIndex: Int,
    unreadCount: Int,
    itemCount: Int
): Int? = when {
    itemCount <= 0 -> null
    hasUnreadDivider -> dividerIndex.takeIf { it in 0 until itemCount }
    unreadCount > 1 -> (unreadCount - 1).coerceIn(0, itemCount - 1)
    else -> 0
}
