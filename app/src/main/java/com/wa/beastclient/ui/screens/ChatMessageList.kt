package com.wa.beastclient.ui.screens

import androidx.compose.animation.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.LocalBackgroundTextMeasurementExecutor
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wa.beastclient.core.service.OutboxStatus
import com.wa.beastclient.core.service.READ_RECEIPT_MIN_VISIBLE_FRACTION
import com.wa.beastclient.core.service.READ_RECEIPT_MIN_VISIBLE_MS
import com.wa.beastclient.core.service.ReadReceiptBatcher
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.ui.components.ChatListWindow
import com.wa.beastclient.ui.components.DoodleBackground
import com.wa.beastclient.ui.components.HeaderFadeBelow
import com.wa.beastclient.ui.components.LoadOlderMessagesRow
import com.wa.beastclient.ui.components.LocalFullMessageText
import com.wa.beastclient.ui.components.LocalMessageMentionTap
import com.wa.beastclient.ui.components.LocalReadMore
import com.wa.beastclient.ui.components.SwipeToReplyBox
import com.wa.beastclient.ui.components.TypingBubble
import com.wa.beastclient.ui.components.rememberTextLook
import com.wa.beastclient.ui.components.rememberWordMeasurer
import com.wa.beastclient.ui.components.scrollEdgeFade
import com.wa.beastclient.ui.components.sentVoiceRises
import com.wa.beastclient.ui.components.wuppBackdropSource
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppSmoothMode
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.launch

/** The chat's background with the messages on it. */
@Composable
internal fun ChatMessages(c: OpenChat, actions: ChatActions, headerHeight: Dp) {
    val classic by c.settings.part { classicFlatLook }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (classic) Modifier else Modifier.wuppBackdropSource(c.backdrop))
    ) {
        ChatWallpaper(c) {
            CompositionLocalProvider(
                LocalReadMore provides c.readMore,
                LocalFullMessageText provides actions.loadWholeText,
                LocalMessageMentionTap provides actions.openMentionedPerson
            ) {
                MessageList(c, actions, headerHeight)
            }
        }
    }
}

/** While one message's menu is open, a tap beside the bubbles closes it. */
@Composable
private fun ChatWallpaper(c: OpenChat, content: @Composable () -> Unit) {
    val ui = c.ui
    val wallpaper by c.wallpaper
    val menuOpen by remember(ui) { derivedStateOf { ui.actionMenuTarget != null && ui.selectedMessages.isEmpty() } }
    DoodleBackground(
        wallpaperUriOverride = wallpaper.uri,
        wallpaperDimOverride = wallpaper.dim,
        showDoodleOverride = wallpaper.showDoodle,
        wallpaperScaleOverride = wallpaper.scale,
        wallpaperOffsetXOverride = wallpaper.offsetXFraction,
        wallpaperOffsetYOverride = wallpaper.offsetYFraction,
        backdropState = null,
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (menuOpen) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        ui.actionMenuTarget = null
                        ui.showMoreReactionEmojis = false
                        ui.showSelectionOverflow = false
                    }
                } else {
                    Modifier
                }
            ),
        content = content
    )
}

/**
 * Compose measures the words of a new text here while it is still setting up the row, so less is
 * left for the main thread. Most texts of a chat are measured even earlier, see [KeepRowsReady].
 */
private val TextExecutor: Executor = Dispatchers.Default.asExecutor()

@Composable
private fun MessageList(c: OpenChat, actions: ChatActions, headerHeight: Dp) {
    val barsFloat by c.barsFloat
    val classic by c.settings.part { classicFlatLook }
    val smoothMode = LocalWuppSmoothMode.current
    val messages = c.messages
    val placeKeeper = remember(c) { ReloadPlaceKeeper(c.listState, messages) { it.id } }
    val bubbleActions = remember(c, actions) { ChatBubbleActions(c, actions) }
    KeepRowsReady(c)
    CompositionLocalProvider(LocalBackgroundTextMeasurementExecutor provides TextExecutor) {
        LazyColumn(
            state = c.listState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding()
                .then(
                    if (barsFloat) {
                        // ChatGlassEdges blurs what runs on under the bars.
                        Modifier
                    } else {
                        // No blur: messages stop at the header's bottom edge and the message bar's
                        // top edge, so they never run behind the text.
                        Modifier.scrollEdgeFade(
                            topEdge = { headerHeight },
                            bottomEdge = { c.messageBar.height },
                            softEdges = !classic && !smoothMode
                        )
                    }
                )
                .keepPlaceOnReload(placeKeeper)
                .drawReadingShift(c.readingKeeper),
            reverseLayout = true,
            cacheWindow = ChatListWindow,
            // Clear of the fade, so the first message never starts half see-through.
            contentPadding = rememberChatListPadding(
                top = headerHeight + if (barsFloat) HeaderFadeBelow else 18.dp,
                messageBar = c.messageBar
            )
        ) {
            val plans = c.rows.plans.value.list
            items(
                count = plans.size,
                // Keyset pages never repeat a message (Part A3.5), so the id is the key.
                key = { index -> plans[index]?.msg?.id ?: "paged_slot_$index" },
                contentType = { index -> messageRowContentType(plans[index]?.msg) }
            ) { index ->
                // Tells paging where you are, so it loads more in time.
                Snapshot.withoutReadObservation { if (index < messages.itemCount) messages[index] }
                val plan = plans[index]
                if (plan != null && !plan.hidden) MessageRowItem(c, bubbleActions, plan)
            }
            // Top of the chat: ask the phone for older messages (#428).
            if (!c.isChannel && messages.itemCount > 0 && messages.loadState.append.endOfPaginationReached) {
                item(key = "load_older_messages", contentType = "load_older") {
                    LoadOlderMessagesRow(c.jid, userScrolled = c.ui.userScrolledChat)
                }
            }
        }
    }
}

/** Looks up names and files and prepares the texts of the loaded messages on a background thread. */
@Composable
private fun KeepRowsReady(c: OpenChat) {
    val look = rememberTextLook()
    val words = rememberWordMeasurer(LocalTextStyle.current)
    LaunchedEffect(c, look, words) { c.rows.keepReady(look, words) }
}

/** One message with what stands above and under it: the day, the unread line, its bubble and send state. */
@Composable
private fun LazyItemScope.MessageRowItem(c: OpenChat, actions: ChatBubbleActions, plan: RowPlan) {
    val msg = plan.msg
    val context = LocalContext.current
    val reducedMotion by c.reducedMotion
    Column(
        modifier = Modifier
            .reportRowHeight(c.readingKeeper, msg.id) { c.rows.indexNow(msg.id) }
            // Someone else's message not read yet owes a read receipt. It goes out once the row
            // has been on screen a moment with the app in front (Part A5).
            .then(
                if (plan.owedReceipts.isEmpty()) Modifier
                else Modifier.onVisibilityChanged(
                    minDurationMs = READ_RECEIPT_MIN_VISIBLE_MS,
                    minFractionVisible = READ_RECEIPT_MIN_VISIBLE_FRACTION
                ) { visible ->
                    if (visible) {
                        plan.owedReceipts.forEach { ReadReceiptBatcher.onMessageSeen(context, c.jid, it.id, it.senderJid) }
                    }
                }
            )
            // Lists animate placement only: no per-item fade-ins while scrolling (Part C2.7).
            .then(
                if (reducedMotion) Modifier
                else Modifier.animateItem(
                    fadeInSpec = null,
                    placementSpec = WuppMotion.springLayout(IntOffset.VisibilityThreshold),
                    fadeOutSpec = null
                )
            )
            .sentVoiceRises(
                !reducedMotion && c.kept.sentVoices.rises(
                    id = msg.id,
                    isOwnVoice = msg.isFromMe && msg.msgType == "PTT",
                    sentAt = msg.timestamp,
                    now = System.currentTimeMillis()
                )
            )
            .fillMaxWidth()
            .rowTint(c.ui, msg.id, plan.album, LocalWaColors.current.brightGreen)
    ) {
        if (plan.showsDate && msg.timestamp > 0L) DateHeaderPill(timestamp = msg.timestamp)
        if (plan.unreadLine > 0) UnreadMessagesDividerPill(unreadCount = plan.unreadLine)
        Spacer(modifier = Modifier.height(if (plan.startsRun || plan.showsDate || plan.unreadLine > 0) 11.dp else 3.dp))
        if (msg.msgType == "SYSTEM") {
            SystemNoticePill(text = msg.body)
        } else {
            SwipeableBubble(c, actions, plan)
            if (msg.isFromMe) SendState(c, msg)
            AnnouncementReplies(c, msg)
        }
        // Three dots under the newest message while they type.
        if (plan.isNewest && !c.isChannel) Typing(c)
    }
}

@Composable
private fun SwipeableBubble(c: OpenChat, actions: ChatBubbleActions, plan: RowPlan) {
    val cantWrite by c.cantWrite
    if (c.isChannel || cantWrite) {
        LiveBubble(c, actions, plan)
    } else {
        SwipeToReplyBox(onReply = { actions.reply(plan.msg) }) { LiveBubble(c, actions, plan) }
    }
}

/** The bubble, with what can change about it while its message stays the same. */
@Composable
private fun LiveBubble(c: OpenChat, actions: ChatBubbleActions, plan: RowPlan) {
    val facts by remember(c, plan) { c.rows.factsOf(plan) }
    val look by c.bubbleLook
    val now by remember(c, plan) { derivedStateOf(structuralEqualityPolicy()) { bubbleNow(c, plan) } }
    MessageBubble(plan = plan, facts = facts, look = look, actions = actions, now = now, spots = c.spots)
}

private fun bubbleNow(c: OpenChat, plan: RowPlan): BubbleNow {
    val msg = plan.msg
    val downloading = c.downloading.value
    return BubbleNow(
        downloading = when {
            downloading.isEmpty() -> emptySet()
            plan.album.isNotEmpty() -> plan.album.mapNotNullTo(HashSet()) { m -> m.id.takeIf { it in downloading } }
            msg.id in downloading -> setOf(msg.id)
            else -> emptySet()
        },
        downloadError = c.failedDownloads.value[msg.id],
        reactions = formatReactionBadgeSummary(msg.reactionSummary, c.reactionCounts.value[msg.id].orEmpty())
    )
}

/** Under a message of yours that isn't sent: "Tap to retry", or that it waits for a connection. */
@Composable
private fun SendState(c: OpenChat, msg: ChatMessage) {
    when (msg.deliveryStatus) {
        OutboxStatus.FAILED -> NotSentRetryPill(onClick = { c.viewModel.retryUnsentMessage(msg.id) })
        OutboxStatus.PENDING -> {
            val connection by c.connection
            val offline by c.settings.part { offlineMode }
            if (connection != "CONNECTED" || offline) WaitingForConnectionPill()
        }
    }
}

/** Member replies to a community announcement fold under it (#395). */
@Composable
private fun AnnouncementReplies(c: OpenChat, msg: ChatMessage) {
    val replies by remember(c, msg.id) {
        derivedStateOf(structuralEqualityPolicy()) { c.announcementReplies.value[msg.id].orEmpty() }
    }
    if (replies.isEmpty()) return
    val isGroup by c.isGroup
    AnnouncementRepliesPill(
        replies = replies,
        alignEnd = msg.isFromMe,
        // Line up with the bubble, past the sender avatar column.
        startInset = if (!msg.isFromMe && isGroup) 34.dp else 0.dp,
        onClick = { c.ui.announcementThreadTarget = msg }
    )
}

@Composable
private fun Typing(c: OpenChat) {
    val kind by c.typingKind
    val name by c.typingName
    TypingBubble(kind = kind, senderName = name)
}

/**
 * The green behind a picked message, or one you just jumped to. It is drawn straight from the
 * state, so picking a message redraws this color and composes nothing.
 */
private fun Modifier.rowTint(ui: ChatScreenState, id: String, album: List<ChatMessage>, color: Color): Modifier =
    this then RowTintElement(ui, id, album, color)

private data class RowTintElement(
    val ui: ChatScreenState,
    val id: String,
    val album: List<ChatMessage>,
    val color: Color
) : ModifierNodeElement<RowTintNode>() {
    override fun create() = RowTintNode(this)
    override fun update(node: RowTintNode) = node.update(this)
}

private class RowTintNode(private var row: RowTintElement) : Modifier.Node(), DrawModifierNode, ObserverModifierNode {
    private var wanted = Color.Transparent
    private var shown = Animatable(Color.Transparent)

    override fun onAttach() = showNow()

    override fun onReset() {
        shown = Animatable(Color.Transparent)
    }

    fun update(row: RowTintElement) {
        val sameRow = row.id == this.row.id
        this.row = row
        if (sameRow) fadeTo(tint()) else showNow()
    }

    override fun onObservedReadsChanged() {
        if (isAttached) fadeTo(tint())
    }

    private fun showNow() {
        wanted = tint()
        shown = Animatable(wanted)
        invalidateDraw()
    }

    private fun fadeTo(color: Color) {
        if (color == wanted) return
        wanted = color
        coroutineScope.launch { shown.animateTo(color, WuppMotion.fade(WuppMotion.LONG_MS)) }
    }

    private fun tint(): Color {
        var color = Color.Transparent
        observeReads {
            val (ui, id, album, green) = row
            val picked = ui.actionMenuTarget?.id == id || ui.selectedMessages.let { all ->
                all.isNotEmpty() && (id in all || album.any { it.id in all })
            }
            color = when {
                ui.highlightedMessageId == id -> green.copy(alpha = 0.24f)
                picked -> green.copy(alpha = 0.16f)
                else -> Color.Transparent
            }
        }
        return color
    }

    override fun ContentDrawScope.draw() {
        val color = shown.value
        if (color.alpha > 0f) drawRect(color)
        drawContent()
    }
}

internal fun formatReactionBadgeSummary(
    legacySummary: String,
    counts: List<Pair<String, Int>>
): String {
    if (counts.isEmpty()) return legacySummary
    val emojis = counts.map { it.first }.filter { it.isNotBlank() }.distinct()
    if (emojis.isEmpty()) return legacySummary
    val total = counts.sumOf { it.second }
    return if (total > 1) "${emojis.joinToString("")} $total" else emojis.joinToString(" ")
}
