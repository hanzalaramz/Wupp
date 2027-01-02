package com.wa.beastclient.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.components.SelectMessageTextSheet
import com.wa.beastclient.ui.components.VoiceTranscriptSetupDialog
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppChatTextDirection

/**
 * One chat. This only puts the parts on the screen: each of them listens to its own data through
 * [OpenChat], so a new message, a typed letter or an opened menu redraws that part and nothing else.
 *
 * What changes while the chat is open belongs in the part that shows it, not here.
 */
@Composable
internal fun ChatScreen(
    chatJid: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenContactInfo: (String) -> Unit = {},
    onNavigateToChat: (String) -> Unit = {},
    ui: ChatScreenState = rememberChatScreenState(chatJid, viewModel)
) {
    key(chatJid) {
        val c = rememberOpenChat(chatJid, viewModel, ui)
        val actions = rememberChatActions(c, onBack, onOpenContactInfo, onNavigateToChat)
        ChatEffects(c, actions)
        ChatListPosition(c, actions.jumps)
        ChatTextDirectionProvider(c) { ChatLayout(c, actions) }
        ChatPopups(c, actions)
    }
}

@Composable
private fun ChatTextDirectionProvider(c: OpenChat, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWuppChatTextDirection provides c.textDirection.value, content = content)
}

@Composable
private fun ChatLayout(c: OpenChat, actions: ChatActions) {
    Scaffold(
        containerColor = LocalWaColors.current.chatCanvas,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = { ChatTopBar(c, actions) }
    ) { innerPadding ->
        val headerHeight = innerPadding.calculateTopPadding()
        Box(modifier = Modifier.fillMaxSize()) {
            ChatMessages(c, actions, headerHeight)
            ChatGlassEdges(c, headerHeight)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Spacer(modifier = Modifier.height(headerHeight))
                ChatOverlays(c, actions)
                ChatBottomBar(c, actions)
            }
        }
    }
}

/** Sheets and dialogs. Each one reads its data only while it is open. */
@Composable
private fun ChatPopups(c: OpenChat, actions: ChatActions) {
    ChatSettingsPopups(c, actions)
    ChatSchedulePopups(c)
    ShareContactPopups(c, actions)
    AnnouncementThreadPopup(c)
    CallBackPopup(c, actions)
    ReactionDetailsPopup(c, actions)
    MessageDetailsPopups(c)
    ChatAttachPopups(c, actions)
    CallMessagePopups(c, actions)
    GroupPersonPopups(c, actions)
    ChatMediaPopups(c, actions)
    OutgoingMediaPopups(c, actions)
    SendGuardPopups(c, actions)
    MessageActionPopups(c)
    MessageTextPopups(c, actions)
}

/** A message's text to select from, and the setup for voice message transcripts. */
@Composable
private fun MessageTextPopups(c: OpenChat, actions: ChatActions) {
    val ui = c.ui
    ui.selectTextTarget?.let { target ->
        val text = target.body.ifBlank { target.audioTranscript.orEmpty() }
        SelectMessageTextSheet(
            text = text,
            onCopyAll = {
                actions.copyText(text)
                ui.selectTextTarget = null
            },
            onDismiss = { ui.selectTextTarget = null }
        )
    }
    ui.pendingTranscribeSetupTarget?.let { target ->
        VoiceTranscriptSetupDialog(
            onDismiss = { ui.pendingTranscribeSetupTarget = null },
            onSetupReady = { actions.transcribeAfterSetup(target) }
        )
    }
}
