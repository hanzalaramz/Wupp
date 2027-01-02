package com.wa.beastclient.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.wa.beastclient.core.linkpreview.LinkPreviewFetcher
import com.wa.beastclient.core.service.CHAT_STATE_RESEND_MS
import com.wa.beastclient.core.service.CHAT_STATE_TYPING_IDLE_MS
import com.wa.beastclient.core.service.ChatStateActivity
import com.wa.beastclient.core.service.ChatStatePacer
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// What a chat does while it's open, apart from drawing. Each effect reads what it needs by itself,
// so none of them makes the screen redraw.

@Composable
internal fun ChatEffects(c: OpenChat, actions: ChatActions) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAppLocked by c.viewModel.isAppLocked.collectAsStateWithLifecycle()
    OpenChatEffect(c.jid, c.viewModel, isAppLocked, lifecycleOwner)
    GroupMembersEffect(c)
    PresenceEffect(c, lifecycleOwner)
    ReadPopupEffect(c)
    NamesInViewEffect(c)
    SaveDraftEffect(c.jid, c.viewModel, c.ui, lifecycleOwner)
    ComposerEffects(c, actions)
    DraftLinkPreviewEffect(c.ui)
    TypingStateEffects(c)
    VoiceRecordingEffects(c.jid, c.viewModel, c.ui)
    ChatBackHandlers(c.ui)
    SearchInChatEffect(c)
}

/** Asks WhatsApp for the group's members when the saved list is missing, stale or old. */
@Composable
private fun GroupMembersEffect(c: OpenChat) {
    val isGroup = c.isGroupThread.value
    if (!isGroup) return
    if (c.jid.endsWith("@g.us")) {
        LaunchedEffect(c, c.connection.value) { c.viewModel.refreshGroupMembers(c.jid) }
    }
    val members = c.members.value.members
    LaunchedEffect(members) {
        if (members.isNotEmpty()) c.viewModel.resolveParticipantsLocally(members)
    }
}

/**
 * Asks for this contact's online / last seen while the chat is on screen (#289), also after
 * coming back to Wupp or turning Ghost Mode off.
 */
@Composable
private fun PresenceEffect(c: OpenChat, lifecycleOwner: LifecycleOwner) {
    val ghostPresence by c.settings.part { ghostPresence }
    LaunchedEffect(c, c.connection.value, ghostPresence) {
        if (c.connection.value == "CONNECTED" && !ghostPresence) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                WaRealtimeService.subscribePresenceForChat(c.jid, c.own.value.jid)
            }
        }
    }
}

@Composable
private fun SearchInChatEffect(c: OpenChat) {
    val ui = c.ui
    LaunchedEffect(ui.inChatQuery, ui.showSearchInChat) {
        ui.inChatMatches = if (ui.showSearchInChat && ui.inChatQuery.trim().length >= 2) {
            c.viewModel.searchInChat(c.jid, ui.inChatQuery)
        } else emptyList()
    }
}

@Composable
private fun ComposerEffects(c: OpenChat, actions: ChatActions) {
    val ui = c.ui
    LaunchedEffect(ui.showEmojiPicker) {
        if (!ui.showEmojiPicker) ui.isDockExpanded = false
    }
    DockEffects(
        ui = ui,
        isGroupComposerBlocked = c.cantWrite.value,
        isRecordingVoice = c.isRecording.value,
        showKeyboard = { actions.keyboard?.show() },
        draftInteractionSource = c.kept.draftTouches,
        keyboard = c.keyboard
    )
}

/** Tells the app which chat is on screen, and clears the unread line on leaving. */
@Composable
private fun OpenChatEffect(
    chatJid: String,
    viewModel: MainViewModel,
    isAppLocked: Boolean,
    lifecycleOwner: LifecycleOwner
) {
    DisposableEffect(chatJid, lifecycleOwner, isAppLocked) {
        fun syncActiveVisibility() {
            val isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (isResumed && !isAppLocked) {
                viewModel.setActiveChat(chatJid)
            } else {
                viewModel.setActiveChat(null)
            }
        }
        syncActiveVisibility()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!isAppLocked) viewModel.setActiveChat(chatJid)
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> viewModel.setActiveChat(null)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setActiveChat(null)
        }
    }
    DisposableEffect(chatJid) {
        onDispose {
            viewModel.clearUnreadDivider(chatJid)
        }
    }
}

/** Shows the "read" pop-up when a recent message of yours gets read, and hides it again. */
@Composable
private fun ReadPopupEffect(c: OpenChat) {
    val ui = c.ui
    LaunchedEffect(c) {
        if (c.isChannel) return@LaunchedEffect
        var statusById: Map<String, String>? = null
        snapshotFlow { c.loaded.value.list }.collect { loaded ->
            if (loaded.isEmpty()) return@collect
            val before = statusById
            val nowMs = System.currentTimeMillis()
            val newlyRead = withContext(Dispatchers.Default) {
                val outgoing = loaded.filter { it.isFromMe }
                statusById = before.orEmpty() + outgoing.associate { it.id to it.deliveryStatus }
                before != null && outgoing.any { m ->
                    val prev = before[m.id]
                    prev != null &&
                        !prev.equals("READ", ignoreCase = true) &&
                        !prev.equals("PLAYED", ignoreCase = true) &&
                        m.deliveryStatus.equals("READ", ignoreCase = true) &&
                        (nowMs - m.timestamp) <= 7_200_000L
                }
            }
            // Settings → Notifications → Read Pop-up: chats, groups, both or off.
            if (newlyRead &&
                c.settings.value.readPopupScope.allows(isGroup = c.isGroupThread.value) &&
                (nowMs - ui.lastReadToastAtMs) >= 12_000L
            ) {
                ui.lastReadToastAtMs = nowMs
                ui.readReceiptBannerTitle = c.chat.value?.name?.takeIf { it.isNotBlank() } ?: c.jid.substringBefore("@")
            }
        }
    }

    LaunchedEffect(ui.readReceiptBannerTitle) {
        if (ui.readReceiptBannerTitle != null) {
            delay(2600L)
            ui.readReceiptBannerTitle = null
        }
    }
}

/** Looks up the names of the people in the loaded messages, on the phone only. */
@Composable
private fun NamesInViewEffect(c: OpenChat) {
    LaunchedEffect(c, c.messages.itemCount) {
        val loaded = c.loaded.value
        val jids = linkedSetOf<String>()
        val quotedIds = linkedSetOf<String>()
        withContext(Dispatchers.Default) {
            for (m in loaded.list) {
                if (m.senderJid.contains("@")) jids += m.senderJid
                val q = m.quotedSender?.trim().orEmpty()
                if (q.contains("@")) jids += q
                if (m.mentionsCsv.isNotBlank()) {
                    m.mentionsCsv.split(',').forEach { mj ->
                        val cleanM = mj.trim()
                        if (cleanM.contains("@")) jids += cleanM
                    }
                }
                val qid = m.quotedId?.trim().orEmpty()
                if (qid.isNotBlank() && !loaded.byId.containsKey(qid)) quotedIds += qid
            }
        }
        if (jids.isNotEmpty()) c.viewModel.resolveParticipantsLocally(jids)
        if (quotedIds.isNotEmpty()) c.viewModel.resolveQuotedSendersLocally(quotedIds)
    }
}

/** Keeps the unsent text, also when the app goes to the background. */
@Composable
private fun SaveDraftEffect(
    chatJid: String,
    viewModel: MainViewModel,
    ui: ChatScreenState,
    lifecycleOwner: LifecycleOwner
) {
    val latestDraftText by rememberUpdatedState(ui.draftValue.text)
    LaunchedEffect(chatJid, ui.draftValue.text) {
        viewModel.saveChatDraft(chatJid, ui.draftValue.text)
    }
    DisposableEffect(chatJid, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.saveChatDraft(chatJid, latestDraftText)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.saveChatDraft(chatJid, latestDraftText)
        }
    }
}

/**
 * Link preview for the first link in the draft. Fetched from the website itself after a short pause
 * in typing; the user can remove it before sending.
 */
@Composable
private fun DraftLinkPreviewEffect(ui: ChatScreenState) {
    LaunchedEffect(ui.draftLinkUrl, ui.dismissedLinkUrl) {
        val url = ui.draftLinkUrl
        if (ui.draftLinkPreview?.url != url) ui.draftLinkPreview = null
        if (url == null || url == ui.dismissedLinkUrl) {
            ui.draftLinkPreview = null
            return@LaunchedEffect
        }
        delay(700)
        ui.draftLinkPreview = LinkPreviewFetcher.fetch(url)
    }
}

/** Longest the emoji panel waits for the keyboard to finish opening over it. */
private const val KEYBOARD_RISE_TIMEOUT_MS = 1_000L

/** Closes the emoji and attachment panels when the keyboard comes up or you record. */
@Composable
internal fun DockEffects(
    ui: ChatScreenState,
    isGroupComposerBlocked: Boolean,
    isRecordingVoice: Boolean,
    showKeyboard: () -> Unit,
    draftInteractionSource: MutableInteractionSource,
    keyboard: KeyboardSpace
) {
    LaunchedEffect(ui.holdDockForIme) {
        if (!ui.holdDockForIme) return@LaunchedEffect
        // Wait for the keyboard to start, then keep the panel's space under it until it's all the
        // way up. Letting go on its first frame dropped the message box and lifted it again.
        val started = withTimeoutOrNull(320L) { snapshotFlow { keyboard.px > 0 }.first { it } } != null
        if (started) {
            withTimeoutOrNull(KEYBOARD_RISE_TIMEOUT_MS) { snapshotFlow { keyboard.settled }.first { it } }
        }
        ui.holdDockForIme = false
    }
    LaunchedEffect(draftInteractionSource) {
        draftInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                if (ui.showAttachTray) {
                    ui.showAttachTray = false
                }
                if (ui.showEmojiPicker) {
                    ui.holdDockForIme = true
                    ui.showEmojiPicker = false
                    showKeyboard()
                }
            }
        }
    }
    LaunchedEffect(isRecordingVoice, isGroupComposerBlocked) {
        if (isRecordingVoice || isGroupComposerBlocked) {
            ui.showAttachTray = false
            ui.showEmojiPicker = false
            ui.holdDockForIme = false
        }
    }
}

/** Tells the other person you are typing or recording (Part A5). */
@Composable
private fun TypingStateEffects(c: OpenChat) {
    val chatJid = c.jid
    val viewModel = c.viewModel
    val ui = c.ui
    val isRecordingVoice by c.isRecording
    val isVoiceRecordingPaused by remember(c) { derivedStateOf { c.recording.value?.isPaused == true } }
    val canSendChatState by remember(c) {
        derivedStateOf {
            val settings = c.settings.value
            !settings.offlineMode &&
                !settings.ghostPresence &&
                (c.privacy.value?.sendChatPresence ?: !settings.hideTypingRecording)
        }
    }
    // Typing / recording state for the other person (Part A5): "typing" on the first keystroke,
    // again every 5 s while you keep going, "paused" 2.5 s after the last key, on send and on leave.
    val chatStatePacer = remember(chatJid) { ChatStatePacer() }
    // A saved draft shown when the chat opens isn't typing; only a real change to it is.
    val draftAtOpen = remember(chatJid) { ui.draftValue.text }
    if (!ui.typedThisVisit && ui.draftValue.text != draftAtOpen) ui.typedThisVisit = true
    val chatStateActivity = when {
        isRecordingVoice && !isVoiceRecordingPaused -> ChatStateActivity.RECORDING
        !isRecordingVoice && ui.typedThisVisit && ui.draftValue.text.isNotEmpty() -> ChatStateActivity.TYPING
        else -> ChatStateActivity.IDLE
    }
    val sendChatState: (ChatStateActivity?) -> Unit = { state ->
        when (state) {
            null -> Unit
            ChatStateActivity.IDLE -> viewModel.sendChatPresence(chatJid, isComposing = false, isAudio = false)
            ChatStateActivity.TYPING -> viewModel.sendChatPresence(chatJid, isComposing = true, isAudio = false)
            ChatStateActivity.RECORDING -> viewModel.sendChatPresence(chatJid, isComposing = true, isAudio = true)
        }
    }
    LaunchedEffect(chatJid, ui.draftValue.text, chatStateActivity, canSendChatState) {
        if (!canSendChatState) {
            chatStatePacer.reset()
            return@LaunchedEffect
        }
        sendChatState(chatStatePacer.onActivity(chatStateActivity, System.currentTimeMillis()))
        when (chatStateActivity) {
            // Each keystroke restarts this wait, so "paused" goes out 2.5 s after the last one.
            ChatStateActivity.TYPING -> {
                delay(CHAT_STATE_TYPING_IDLE_MS)
                sendChatState(chatStatePacer.onActivity(ChatStateActivity.IDLE, System.currentTimeMillis()))
            }
            // A long recording keeps "recording audio" showing.
            ChatStateActivity.RECORDING -> while (isActive) {
                delay(CHAT_STATE_RESEND_MS)
                sendChatState(chatStatePacer.onActivity(ChatStateActivity.RECORDING, System.currentTimeMillis()))
            }
            ChatStateActivity.IDLE -> Unit
        }
    }
    // Leaving the chat clears "typing" for the other person right away.
    DisposableEffect(chatJid) {
        onDispose {
            sendChatState(chatStatePacer.onActivity(ChatStateActivity.IDLE, System.currentTimeMillis()))
        }
    }
}

/**
 * Leaving the chat or the app pauses the recording: Android mutes the mic of an app you can't see.
 * It waits here, with the message it replies to, until you come back.
 */
@Composable
private fun VoiceRecordingEffects(chatJid: String, viewModel: MainViewModel, ui: ChatScreenState) {
    LaunchedEffect(chatJid) {
        if (ui.replyTarget == null) ui.replyTarget = viewModel.voiceRecordings.replyTo(chatJid)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.leaveVoiceRecording(chatJid) }
    DisposableEffect(chatJid) {
        onDispose {
            viewModel.voiceRecordings.keepReply(chatJid, ui.replyTarget)
            viewModel.leaveVoiceRecording(chatJid)
        }
    }
}

/** What the back button closes first. */
@Composable
private fun ChatBackHandlers(ui: ChatScreenState) {
    BackHandler(enabled = ui.showAttachTray) {
        ui.showAttachTray = false
    }

    BackHandler(enabled = ui.showEmojiPicker) {
        if (ui.isDockExpanded) {
            ui.isDockExpanded = false
        } else {
            ui.showEmojiPicker = false
            ui.holdDockForIme = false
        }
    }

    BackHandler(enabled = ui.showSearchInChat) {
        ui.showSearchInChat = false
        ui.inChatQuery = ""
    }

    BackHandler(enabled = ui.selectedMessages.isNotEmpty()) {
        ui.selectedMessages = emptyMap()
    }

    BackHandler(enabled = ui.actionMenuTarget != null) {
        ui.actionMenuTarget = null
        ui.showMoreReactionEmojis = false
        ui.showSelectionOverflow = false
    }
}
