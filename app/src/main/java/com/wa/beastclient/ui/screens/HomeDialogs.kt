package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.logging.AppLogManager
import com.wa.beastclient.core.service.LocallySeenStatuses
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.StatusEntity
import com.wa.beastclient.domain.accounts.AccountManager
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.domain.lists.ChatList
import com.wa.beastclient.domain.security.AppLockManager
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.calling.CallingSetupDialog
import com.wa.beastclient.ui.components.AccountSwitcherSheet
import com.wa.beastclient.ui.components.ChatListEditorSheet
import com.wa.beastclient.ui.components.ChatPeekPopupOverlay
import com.wa.beastclient.ui.components.ContactQrCodeSheet
import com.wa.beastclient.ui.components.DiagnosticsLogsDialog
import com.wa.beastclient.ui.components.FullScreenStatusViewer
import com.wa.beastclient.ui.components.GitHubFeedbackDialog
import com.wa.beastclient.ui.components.HomeAppearanceSheet
import com.wa.beastclient.ui.components.MediaVaultSheet
import com.wa.beastclient.ui.components.MessageHistorySheet
import com.wa.beastclient.ui.components.MultiSendComposerDialog
import com.wa.beastclient.ui.components.NavBarEditorDialog
import com.wa.beastclient.ui.components.PerChatQuickControlsSheet
import com.wa.beastclient.ui.components.QuickContactDialog
import com.wa.beastclient.ui.components.ScheduleMessageDialog
import com.wa.beastclient.ui.components.ScheduledMessagesSheet
import com.wa.beastclient.ui.components.StatusComposerMode
import com.wa.beastclient.ui.components.StatusGroup
import com.wa.beastclient.ui.components.StatusMediaPosterHost
import com.wa.beastclient.ui.components.StatusViewerIdentity
import com.wa.beastclient.ui.components.StickerStudioDialog
import com.wa.beastclient.ui.components.TextStatusComposer
import com.wa.beastclient.ui.components.UsernameLookupDialog
import com.wa.beastclient.ui.components.WallpaperPickerDialog
import com.wa.beastclient.ui.components.buildContactStatusSummaries
import com.wa.beastclient.ui.components.isOwnStatusSender
import com.wa.beastclient.ui.components.partitionOwnAndContactStatuses
import com.wa.beastclient.ui.components.rememberStatusMediaPoster
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor

/**
 * Everything that opens on top of Home. Each one starts listening to its data when it opens and
 * stops when it closes, so a closed sheet costs nothing.
 */
@Composable
internal fun HomeDialogs(home: Home, tabs: HomeTabs) {
    val state = home.state
    state.quickContactTarget?.let { QuickContactHost(home, it) }
    if (state.showHomeAppearanceSheet) HomeAppearanceSheet(onDismiss = { state.showHomeAppearanceSheet = false })
    if (state.showLockedChatsPinPrompt) LockedChatsPinDialog(home)
    if (state.showMultiSendComposer) MultiSendHost(home)
    if (state.showPairingDialog) LinkedDevicesHost(home)
    if (state.showQuickContactPicker) NewChatHost(home)
    state.usernameLookupQuery?.let { UsernameLookupHost(home, it) }
    if (state.showHomeLogsViewer) {
        val context = LocalContext.current
        DiagnosticsLogsDialog(
            onDismiss = {
                AppLogManager.dismissCrashNotice(context)
                state.showHomeLogsViewer = false
            }
        )
    }
    if (state.showHomeCrashDialog) CrashNoticeDialog(home)
    if (state.showContactQrSheet) ContactQrHost(home)
    if (state.showMessageHistorySheet) MessageHistoryHost(home)
    state.chatListEditor?.let { (list, fromGroupsTab) -> ChatListEditorHost(home, tabs, list, fromGroupsTab) }
    if (state.showMediaVaultSheet) MediaVaultHost(home)
    if (state.showScheduledSheet) ScheduledMessagesHost(home)
    if (state.showScheduleDialog) ScheduleDialogHost(home)
    if (state.showStickerStudioDialog) {
        StickerStudioDialog(
            canSendNow = false,
            onSaveToPack = { bmp, label, soundUri -> home.viewModel.saveCustomSticker(bmp, label, soundUri) },
            onDismiss = { state.showStickerStudioDialog = false }
        )
    }
    if (state.showAccountSwitcherSheet) AccountSwitcherHost(home)
    state.quickControlsChatTarget?.let { QuickControlsHost(home, it) }
    state.quickControlsWallpaperChat?.let { QuickWallpaperHost(home, it) }
    StatusComposerHost(home)
    state.activeStatusViewer?.let { StatusViewerHost(home, it) }
    state.activeFeedbackType?.let { type ->
        GitHubFeedbackDialog(initialType = type, onDismiss = { state.activeFeedbackType = null })
    }
    if (state.pendingDeleteJids.isNotEmpty()) DeleteChatsDialog(home)
    if (state.showHomeCallingSetupDialog) CallingSetupHost(home)
}

/** The tab editor, from a long-press on the bottom bar or from Settings. */
@Composable
internal fun HomeTabEditor(home: Home, tabs: HomeTabs) {
    if (!home.state.showNavBarEditor) return
    val stealth by home.viewModel.stealthConfig.collectAsStateWithLifecycle()
    NavBarEditorDialog(
        separateGroupsAndChats = tabs.separateGroups,
        separateChannelsTab = stealth.separateChannelsTab,
        channelsAvailable = !stealth.hideChannels,
        onSetSeparateGroups = home.actions.setSeparateGroups,
        onSetSeparateChannels = home.actions.setSeparateChannels,
        onDismiss = { home.state.showNavBarEditor = false }
    )
}

/** The chat preview from a long press. */
@Composable
internal fun HomeChatPreview(home: Home, look: HomeLook) {
    val state = home.state
    val peekChat = state.peekChatTarget?.let { rememberLiveChat(home.viewModel, it) }
    var lastPeekChat by remember { mutableStateOf<ChatEntity?>(null) }
    LaunchedEffect(peekChat) {
        if (peekChat != null) lastPeekChat = peekChat
    }
    AnimatedVisibility(
        visible = peekChat != null,
        enter = fadeIn(animationSpec = WuppMotion.orNone(WuppMotion.fade(WuppMotion.MEDIUM_MS), look.reducedMotion)),
        exit = fadeOut(animationSpec = WuppMotion.orNone(WuppMotion.fade(WuppMotion.exitMs(WuppMotion.MEDIUM_MS)), look.reducedMotion))
    ) {
        lastPeekChat?.let { ChatPreviewHost(home, look, it) }
    }
}

@Composable
private fun AnimatedVisibilityScope.ChatPreviewHost(home: Home, look: HomeLook, chat: ChatEntity) {
    val viewModel = home.viewModel
    val state = home.state
    val messages by remember(chat.jid) { viewModel.observeRecentMessages(chat.jid, limit = 20) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val contactsByJid by viewModel.contactsByJid.collectAsStateWithLifecycle()
    val lidToPn by viewModel.lidToPnMap.collectAsStateWithLifecycle()
    ChatPeekPopupOverlay(
        chat = chat,
        recentMessagesDescending = messages,
        showSeconds = LocalWuppShowSeconds.current,
        backdropState = home.backdrop,
        classicMode = look.classic,
        contactsByJid = contactsByJid,
        lidToPn = lidToPn,
        onDismiss = { state.peekChatTarget = null },
        onOpenChat = {
            state.peekChatTarget = null
            home.actions.openChat(chat.jid)
        },
        onAction = { action -> home.actions.runChatMenuAction(chat, action) }
    )
}

/** Your own name as Wupp saved it for the account in use. */
@Composable
internal fun rememberOwnPushName(): String {
    val accounts by AccountManager.accounts.collectAsStateWithLifecycle()
    val activeId by AccountManager.activeAccountId.collectAsStateWithLifecycle()
    return accounts.firstOrNull { it.id == activeId }?.pushName.orEmpty()
}

@Composable
private fun QuickContactHost(home: Home, picked: ChatEntity) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val alwaysShowBio by viewModel.stealthConfig.collectPart { it.alwaysShowContactBio }
    val target = remember(picked, allChats) { allChats.firstOrNull { it.jid == picked.jid } ?: picked }
    val cachedBio = remember(target.jid, target.aboutText, allContacts) {
        target.aboutText.takeIf { it.isNotBlank() }
            ?: allContacts.firstOrNull { it.jid == target.jid }?.aboutText.orEmpty()
    }
    QuickContactDialog(
        chat = target,
        aboutOverride = if (alwaysShowBio) cachedBio else "",
        onDismiss = { state.quickContactTarget = null },
        onOpenChat = { actions.openChat(target.jid) },
        onOpenInfo = {
            val jid = target.jid
            state.quickContactTarget = null
            actions.openContactInfo(jid)
        },
        onAudioCall = {
            val safeTitle = target.name.ifBlank { target.jid.substringBefore("@") }
            state.quickContactTarget = null
            actions.startCall(target.jid, safeTitle, target.avatarPath, false)
        },
        onVideoCall = {
            val safeTitle = target.name.ifBlank { target.jid.substringBefore("@") }
            state.quickContactTarget = null
            actions.startCall(target.jid, safeTitle, target.avatarPath, true)
        },
        onRequestFullAvatar = { viewModel.requestFullProfilePicture(target.jid) },
        onSaveAvatar = {
            val safeName = target.name.ifBlank { target.jid.substringBefore("@") }
            viewModel.exportMediaToGallery(target.avatarPath, "${safeName}_avatar.jpg", "image/jpeg")
        }
    )
}

@Composable
private fun LockedChatsPinDialog(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    var pinAttempt by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }
    val wrongMsg = stringResource(R.string.applock_wrong_pin)
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = { state.showLockedChatsPinPrompt = false },
        containerColor = colors.elevatedBar,
        title = {
            Text(
                text = stringResource(R.string.applock_prompt_title),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pinAttempt,
                    onValueChange = { raw ->
                        pinErr = null
                        val clean = raw.filter { it.isDigit() }.take(8)
                        pinAttempt = clean
                        if (clean.length >= 4 && AppLockManager.verifyCustomPin(clean)) {
                            viewModel.setLockedChatsRevealed(true)
                            state.showLockedChatsPinPrompt = false
                        }
                    },
                    label = { Text(stringResource(R.string.applock_pin_enter_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!pinErr.isNullOrBlank()) {
                    Text(pinErr.orEmpty(), color = colors.antiDeleteRed, fontSize = WuppTextSize.Label)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { state.showLockedChatsPinPrompt = false }) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (AppLockManager.verifyCustomPin(pinAttempt)) {
                        viewModel.setLockedChatsRevealed(true)
                        state.showLockedChatsPinPrompt = false
                    } else {
                        pinErr = wrongMsg
                        pinAttempt = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen)
            ) {
                Text(stringResource(R.string.applock_unlock_button), color = colors.accentGreen.contrastingContentColor())
            }
        }
    )
}

@Composable
private fun MultiSendHost(home: Home) {
    val viewModel = home.viewModel
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val lockedAnnounce by WaRealtimeService.announceLockedGroups.collectAsStateWithLifecycle()
    val hiddenLocked by viewModel.hiddenLockedJids.collectAsStateWithLifecycle()
    MultiSendComposerDialog(
        allChats = remember(allChats, hiddenLocked) { allChats.filter { it.jid !in hiddenLocked } },
        announceLockedGroups = lockedAnnounce,
        colors = LocalWaColors.current,
        onDismiss = { home.state.showMultiSendComposer = false },
        onSend = { targets, text -> viewModel.sendTextToMany(targets, text) }
    )
}

@Composable
private fun LinkedDevicesHost(home: Home) {
    val viewModel = home.viewModel
    val bridgeStatus by viewModel.bridgeStatus.collectAsStateWithLifecycle()
    LinkCompanionDialog(
        bridgeStatus = bridgeStatus,
        onDismiss = { home.state.showPairingDialog = false },
        onPairPhone = { digits, cb -> viewModel.pairWithPhoneNumber(digits, cb) },
        onReconnect = { viewModel.reconnectSocket() }
    )
}

@Composable
private fun NewChatHost(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    // Your own name comes from what Wupp already saved for this account; nothing is fetched for it.
    val ownPushName = rememberOwnPushName()
    SelectContactPage(
        ownJid = ownJid,
        ownName = ownPushName,
        chats = allChats,
        contacts = allContacts,
        onDismiss = { state.showQuickContactPicker = false },
        onSelectChat = { jid ->
            state.showQuickContactPicker = false
            actions.openChat(jid)
        },
        onOpenLinkedDevices = {
            state.showQuickContactPicker = false
            state.showPairingDialog = true
        },
        onOpenQrScanner = {
            state.showQuickContactPicker = false
            state.openContactQr(tab = 1)
        },
        onFindUsername = { initial ->
            state.showQuickContactPicker = false
            state.usernameLookupQuery = initial
        }
    )
}

@Composable
private fun UsernameLookupHost(home: Home, initial: String) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    UsernameLookupDialog(
        initialQuery = initial,
        onLookup = { username, key -> viewModel.findByUsername(username, key) },
        onOpenChat = { jid ->
            state.usernameLookupQuery = null
            actions.openChat(jid)
        },
        onDismiss = { state.usernameLookupQuery = null }
    )
}

@Composable
private fun CrashNoticeDialog(home: Home) {
    val state = home.state
    val context = LocalContext.current
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = {
            AppLogManager.dismissCrashNotice(context)
            state.showHomeCrashDialog = false
        },
        containerColor = colors.elevatedBar,
        title = {
            Text(
                text = stringResource(R.string.ui_home_crash_log_captured),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.ui_home_wupp_saved_a_crash_report),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Body
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    AppLogManager.dismissCrashNotice(context)
                    state.showHomeCrashDialog = false
                    state.showHomeLogsViewer = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.brightGreen,
                    contentColor = colors.brightGreen.contrastingContentColor()
                )
            ) {
                Text(stringResource(R.string.ui_home_view_share_logs))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    AppLogManager.dismissCrashNotice(context)
                    state.showHomeCrashDialog = false
                }
            ) {
                Text(stringResource(R.string.ui_home_dismiss))
            }
        }
    )
}

@Composable
private fun ContactQrHost(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    val ownAvatarPath = remember(ownJid, allChats) {
        val ownUser = ownJid.substringBefore("@").substringBefore(":")
        allChats.firstOrNull { ch ->
            !ch.avatarPath.isNullOrBlank() &&
                ownUser.isNotBlank() &&
                ch.jid.substringBefore("@").substringBefore(":") == ownUser
        }?.avatarPath
    }
    val ownDisplayChat = remember(ownJid, allChats) {
        val ownUser = ownJid.substringBefore("@").substringBefore(":")
        allChats.firstOrNull { ch ->
            ownUser.isNotBlank() && ch.jid.substringBefore("@").substringBefore(":") == ownUser
        }
    }
    ContactQrCodeSheet(
        ownJid = ownJid,
        ownName = ownDisplayChat?.name.orEmpty(),
        ownPhone = "",
        ownAvatarPath = ownAvatarPath,
        colors = LocalWaColors.current,
        initialTab = state.contactQrInitialTab,
        onDismiss = { state.showContactQrSheet = false },
        onStartChat = { jid ->
            state.showContactQrSheet = false
            actions.openChat(jid)
        }
    )
}

@Composable
private fun MessageHistoryHost(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val deletedHistory by viewModel.deletedMessagesHistory.collectAsStateWithLifecycle()
    val editedHistory by viewModel.editedMessagesHistory.collectAsStateWithLifecycle()
    val allEditsHistory by viewModel.allMessageEdits.collectAsStateWithLifecycle()
    val participantMeta by viewModel.participantMeta.collectAsStateWithLifecycle()
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    val ownLid by viewModel.bridgeStatus.collectPart { it.ownLid }
    LaunchedEffect(deletedHistory, editedHistory) {
        val histJids = (deletedHistory + editedHistory)
            .asSequence()
            .filter { !it.isFromMe }
            .map { it.senderJid }
            .filter { it.contains("@") }
            .distinct()
            .toList()
        if (histJids.isNotEmpty()) viewModel.resolveParticipantsLocally(histJids)
    }
    MessageHistorySheet(
        deletedMessages = deletedHistory,
        editedMessages = editedHistory,
        allEdits = allEditsHistory,
        chats = allChats,
        initialChatJid = state.messageHistoryChatFilter,
        onJumpToChat = actions.openChat,
        onDeleteEntry = { viewModel.deleteMessageHistoryItem(it) },
        onClearAll = { scoped -> viewModel.clearAllMessageHistory(scoped) },
        onDismiss = {
            state.showMessageHistorySheet = false
            state.messageHistoryChatFilter = null
        },
        participantMeta = participantMeta,
        contacts = allContacts,
        ownJid = ownJid,
        ownLid = ownLid
    )
}

@Composable
private fun ChatListEditorHost(home: Home, tabs: HomeTabs, editing: ChatList?, fromGroupsTab: Boolean) {
    val viewModel = home.viewModel
    val state = home.state
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val tabGroupMode = tabs.groupFilterFor(fromGroupsTab)
    val pickable = remember(allChats, tabGroupMode) {
        allChats.filter {
            !it.jid.endsWith("@newsletter") &&
                !it.jid.endsWith("@broadcast") &&
                !it.isCommunityParent &&
                !it.isPhantomEmptyDm() &&
                (tabGroupMode == null || it.isGroup == tabGroupMode)
        }
    }
    ChatListEditorSheet(
        existing = editing,
        chats = pickable,
        titleFor = { chatListTitle(it) },
        avatar = { chat ->
            ContactAvatar(
                jid = chat.jid,
                avatarPath = chat.avatarPath,
                isGroup = chat.isGroup,
                size = 40.dp,
                hideAvatar = stealth.hidesDpsIn(chat.jid)
            )
        },
        onSave = { name, jids ->
            if (editing == null) {
                viewModel.createChatList(name, jids, groupsTab = fromGroupsTab && tabs.separateGroups)
            } else {
                viewModel.updateChatList(editing.id, name, jids)
            }
            state.chatListEditor = null
        },
        onDelete = {
            editing?.let { viewModel.deleteChatList(it.id) }
            state.chatListEditor = null
        },
        onDismiss = { state.chatListEditor = null },
        onMuteAll = editing?.let { list ->
            { muted -> viewModel.muteChatList(list.chatJids, muted) }
        }
    )
}

@Composable
private fun MediaVaultHost(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    val context = LocalContext.current
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val contactsByJid by viewModel.contactsByJid.collectAsStateWithLifecycle()
    val lidToPnMap by viewModel.lidToPnMap.collectAsStateWithLifecycle()
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val viewOnceMessages by viewModel.viewOnceVault.collectAsStateWithLifecycle()
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val appLockConfig by viewModel.appLockConfig.collectAsStateWithLifecycle()
    val avatarFetchProgress by WaRealtimeService.avatarVaultFetchProgress.collectAsStateWithLifecycle()
    val vaultContacts = remember(allChats, allContacts, contactsByJid, lidToPnMap) {
        val byCanon = LinkedHashMap<String, String>()
        val chatsByCleanJid = allChats.associateBy { ParticipantDisplayResolver.stripDevice(it.jid) }
        allChats.filter { !it.isGroup && !it.jid.endsWith("@newsletter") && !it.jid.endsWith("@broadcast") }
            .forEach { ch ->
                val canon = ParticipantDisplayResolver.resolveCanonicalJid(ch.jid, lidToPn = lidToPnMap)
                val title = ParticipantDisplayResolver.resolveDisplayName(
                    jid = canon,
                    explicitName = ch.name,
                    chatsByJid = chatsByCleanJid,
                    contactsByJid = contactsByJid,
                    lidToPn = lidToPnMap
                )
                if (canon.isNotBlank()) byCanon.putIfAbsent(canon, title)
            }
        allContacts.forEach { ct ->
            val canon = ParticipantDisplayResolver.resolveCanonicalJid(ct.jid, lidToPn = lidToPnMap)
            if (canon.isNotBlank() && !canon.endsWith("@g.us") && !canon.endsWith("@newsletter") && !canon.endsWith("@broadcast")) {
                val title = ParticipantDisplayResolver.resolveDisplayName(
                    jid = canon,
                    chatsByJid = chatsByCleanJid,
                    contactsByJid = contactsByJid,
                    lidToPn = lidToPnMap
                )
                byCanon.putIfAbsent(canon, title)
            }
        }
        byCanon.entries.map { it.key to it.value }.sortedBy { it.second.lowercase() }
    }
    MediaVaultSheet(
        viewOnceMessages = viewOnceMessages,
        statuses = statuses,
        vaultLockEnabled = stealth.vaultLockEnabled,
        appLockConfig = appLockConfig,
        onToggleVaultLock = { viewModel.setVaultLockEnabled(it) },
        onExportFileToGallery = { file, name, mime ->
            viewModel.exportMediaToGallery(file.absolutePath, name, mime)
        },
        onDismiss = { state.showMediaVaultSheet = false },
        availableContacts = vaultContacts,
        avatarAutoFetchEnabled = stealth.avatarVaultAutoFetchEnabled,
        avatarSelectedOnly = stealth.avatarVaultSelectedOnly,
        avatarSelectedJids = stealth.avatarVaultSelectedJids,
        avatarExcludedJids = stealth.avatarVaultExcludedJids,
        avatarFetchProgress = avatarFetchProgress,
        onToggleAvatarAutoFetch = { StealthMatrixManager.setAvatarVaultAutoFetchEnabled(it) },
        onSetAvatarSelectedOnly = { StealthMatrixManager.setAvatarVaultSelectedOnly(it) },
        onUpdateAvatarSelectedJids = { StealthMatrixManager.setAvatarVaultSelectedJids(it) },
        onUpdateAvatarExcludedJids = { StealthMatrixManager.setAvatarVaultExcludedJids(it) },
        onFetchAvatarsNow = {
            WaRealtimeService.triggerAppOpenAvatarVaultFetch(
                context = context,
                force = true
            )
        }
    )
}

@Composable
private fun ScheduledMessagesHost(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    ScheduledMessagesSheet(
        colors = LocalWaColors.current,
        onDismiss = { state.showScheduledSheet = false },
        onOpenComposer = { jid, title -> state.openScheduleDialog(jid, title) },
        onEditMessage = { msg -> state.openScheduleDialog(msg.chatJid, msg.chatTitle, editing = msg) },
        onPauseMessage = { viewModel.pauseScheduledMessage(it) },
        onResumeMessage = { viewModel.resumeScheduledMessage(it) },
        onDeleteMessage = { viewModel.deleteScheduledMessage(it) },
        onRetryMessage = { viewModel.retryScheduledMessage(it) }
    )
}

@Composable
private fun ScheduleDialogHost(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    ScheduleMessageDialog(
        chatJid = state.scheduleDialogChatJid,
        chatTitle = state.scheduleDialogChatTitle,
        initialMessage = state.editingScheduledMessage,
        colors = LocalWaColors.current,
        onDismiss = {
            state.showScheduleDialog = false
            state.editingScheduledMessage = null
        },
        onSave = { msg ->
            if (state.editingScheduledMessage != null) {
                viewModel.updateScheduledMessage(msg)
            } else {
                viewModel.scheduleMessage(msg)
            }
            state.showScheduleDialog = false
            state.editingScheduledMessage = null
        }
    )
}

@Composable
private fun AccountSwitcherHost(home: Home) {
    val viewModel = home.viewModel
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val isSwitchingAccount by viewModel.isSwitchingAccount.collectAsStateWithLifecycle()
    AccountSwitcherSheet(
        accounts = accounts,
        activeAccountId = activeAccountId,
        isSwitching = isSwitchingAccount,
        onSelectAccount = { viewModel.switchAccount(it) },
        onAddAccount = { viewModel.addAndSwitchAccount(it) },
        onRenameAccount = { id, label -> viewModel.renameAccount(id, label) },
        onRemoveAccount = { viewModel.removeInactiveAccount(it) },
        onDismiss = { home.state.showAccountSwitcherSheet = false }
    )
}

@Composable
private fun QuickControlsHost(home: Home, target: ChatEntity) {
    val viewModel = home.viewModel
    val state = home.state
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val contactsByJid by viewModel.contactsByJid.collectAsStateWithLifecycle()
    val lidToPnMap by viewModel.lidToPnMap.collectAsStateWithLifecycle()
    val deletedHistory by viewModel.deletedMessagesHistory.collectAsStateWithLifecycle()
    val editedHistory by viewModel.editedMessagesHistory.collectAsStateWithLifecycle()
    val liveTarget = rememberLiveChat(viewModel, target)
    val effectivePrivacy by remember(liveTarget.jid) {
        viewModel.observeEffectivePrivacy(liveTarget.jid)
    }.collectAsStateWithLifecycle(initialValue = null)
    val chatSavedCount = remember(deletedHistory, editedHistory, liveTarget.jid) {
        (deletedHistory.asSequence().filter { it.chatJid == liveTarget.jid }.map { it.id } +
            editedHistory.asSequence().filter { it.chatJid == liveTarget.jid }.map { it.id }).toSet().size
    }
    PerChatQuickControlsSheet(
        chat = liveTarget,
        chatJid = liveTarget.jid,
        effectivePrivacy = effectivePrivacy,
        stealthConfig = stealth,
        savedHistoryCount = chatSavedCount,
        onSavePrivacyOverride = { r, p, t -> viewModel.saveChatPrivacyOverride(liveTarget.jid, r, p, t) },
        onClearPrivacyOverride = { viewModel.clearChatPrivacyOverride(liveTarget.jid) },
        onSetGalleryVisibility = { viewModel.setChatMediaVisibility(liveTarget.jid, it) },
        onTogglePin = { viewModel.togglePinChat(liveTarget) },
        onToggleMute = { viewModel.muteChats(listOf(liveTarget.jid), !liveTarget.isMuted) },
        onToggleFavorite = { viewModel.toggleFavoriteChat(liveTarget) },
        onToggleLock = { viewModel.setChatLock(liveTarget.jid, !liveTarget.isLocked) },
        onOpenWallpaper = { state.quickControlsWallpaperChat = liveTarget },
        onOpenChatHistory = {
            state.openMessageHistory(liveTarget.jid)
        },
        onSetHideChatNames = { enabled -> viewModel.setChatHideNames(liveTarget.jid, enabled) },
        onSetHideChatDps = { enabled -> viewModel.setChatHideDps(liveTarget.jid, enabled) },
        onSetTextDirection = { mode -> viewModel.setPerChatTextDirection(liveTarget.jid, mode) },
        onSetHideChatNamesAndDps = { enabled -> viewModel.setChatHideNamesAndDps(liveTarget.jid, enabled) },
        onSetKeepHistory = { keep -> viewModel.setChatKeepsHistory(liveTarget.jid, keep) },
        contactsByJid = contactsByJid,
        lidToPn = lidToPnMap,
        onDismiss = { state.quickControlsChatTarget = null }
    )
}

@Composable
private fun QuickWallpaperHost(home: Home, target: ChatEntity) {
    val viewModel = home.viewModel
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val effectiveWp = remember(target.jid, stealth) {
        StealthMatrixManager.resolveChatWallpaper(target.jid, cfg = stealth)
    }
    val hasWpOverride = remember(target.jid, stealth) {
        StealthMatrixManager.hasChatWallpaperOverride(target.jid, cfg = stealth)
    }
    WallpaperPickerDialog(
        currentUri = stealth.chatWallpaperUri,
        currentDim = stealth.chatWallpaperDim,
        showDoodleOnPresets = stealth.chatWallpaperShowDoodle,
        currentScale = stealth.chatWallpaperScale,
        currentOffsetX = stealth.chatWallpaperOffsetX,
        currentOffsetY = stealth.chatWallpaperOffsetY,
        onSelectUri = { viewModel.setChatWallpaper(it) },
        onPickCustomImage = { viewModel.importChatWallpaperFromUri(it) },
        onDimChange = { viewModel.setChatWallpaperDim(it) },
        onToggleDoodle = { viewModel.setChatWallpaperShowDoodle(it) },
        onPositionChange = { s, ox, oy -> viewModel.setChatWallpaperPosition(s, ox, oy) },
        onDismiss = { home.state.quickControlsWallpaperChat = null },
        chatTitle = target.name.ifBlank { target.jid.substringBefore("@") },
        hasChatOverride = hasWpOverride,
        chatUri = effectiveWp.uri,
        chatDim = effectiveWp.dim,
        chatShowDoodle = effectiveWp.showDoodle,
        chatScale = effectiveWp.scale,
        chatOffsetX = effectiveWp.offsetXFraction,
        chatOffsetY = effectiveWp.offsetYFraction,
        onSelectChatUri = { viewModel.setPerChatWallpaper(target.jid, it) },
        onPickChatCustomImage = { viewModel.importPerChatWallpaperFromUri(target.jid, it) },
        onChatDimChange = { viewModel.setPerChatWallpaperDim(target.jid, it) },
        onToggleChatDoodle = { viewModel.setPerChatWallpaperShowDoodle(target.jid, it) },
        onChatPositionChange = { s, ox, oy -> viewModel.setPerChatWallpaperPosition(target.jid, s, ox, oy) },
        onResetChatToGlobal = { viewModel.clearPerChatWallpaper(target.jid) }
    )
}

/** Like WhatsApp: the camera button opens the camera, the pencil opens a full-screen text canvas. */
@Composable
private fun StatusComposerHost(home: Home) {
    val state = home.state
    val statusMediaPoster = rememberStatusMediaPoster { uri, mime -> home.viewModel.stageMediaForPreview(uri, mime) }
    StatusMediaPosterHost(statusMediaPoster)
    LaunchedEffect(state.statusComposerInitialMode) {
        if (state.statusComposerInitialMode == StatusComposerMode.MEDIA) {
            state.statusComposerInitialMode = null
            statusMediaPoster.open()
        }
    }
    if (state.statusComposerInitialMode == StatusComposerMode.TEXT) {
        TextStatusComposer(onDismiss = { state.statusComposerInitialMode = null })
    }
}

@Composable
private fun StatusViewerHost(home: Home, st: StatusEntity) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val lidToPnMap by viewModel.lidToPnMap.collectAsStateWithLifecycle()
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    val downloadingMediaIds by viewModel.downloadingMediaIds.collectAsStateWithLifecycle()
    val failedMediaIds by viewModel.failedMediaIds.collectAsStateWithLifecycle()
    val myStatusLabel = stringResource(R.string.status_my_status)
    val lockedSenderOrder = remember(st.id) {
        val (_, initialContacts) = partitionOwnAndContactStatuses(statuses, ownJid, filterExpired = true, keepWindowMs = StealthMatrixManager.statusKeepWindowMs(stealth.statusKeepHours))
        buildContactStatusSummaries(initialContacts, LocallySeenStatuses.ids.value).map { it.senderKey }
    }
    val preferPhonebookStatusNames = stealth.preferPhonebookContactNames
    val statusGroups = remember(
        statuses,
        allChats,
        allContacts,
        preferPhonebookStatusNames,
        stealth.hideMutedStatuses,
        lidToPnMap,
        ownJid,
        myStatusLabel,
        st.id,
        lockedSenderOrder
    ) {
        val (chatsByJid, chatsByUser) = buildStatusChatLookup(allChats)
        val (contactsByJid, contactsByUser) = buildStatusContactLookup(allContacts)
        val (ownStatuses, contactStatuses) = partitionOwnAndContactStatuses(statuses, ownJid, filterExpired = true, keepWindowMs = StealthMatrixManager.statusKeepWindowMs(stealth.statusKeepHours))
        val viewedOwn = isOwnStatusSender(st.senderJid, ownJid)

        fun toStatusGroup(senderJid: String, items: List<StatusEntity>, isOwn: Boolean): StatusGroup {
            val sortedItems = items.sortedBy { it.timestamp }
            val senderChat = resolveStatusSenderChat(senderJid, chatsByJid, chatsByUser, lidToPnMap)
            val firstItem = sortedItems.firstOrNull()
            return StatusGroup(
                senderJid = senderJid,
                senderName = if (isOwn) {
                    myStatusLabel
                } else {
                    // #568: the same saved contact name the status list shows.
                    val nameJid = firstItem?.senderJid ?: senderJid
                    val norm = normalizeStatusSenderJid(nameJid)
                    resolveStatusDisplayName(
                        senderJid = nameJid,
                        storedName = firstItem?.senderName.orEmpty(),
                        senderChat = senderChat,
                        senderContact = contactsByJid[nameJid] ?: contactsByJid[norm]
                            ?: contactsByUser[norm.substringBefore("@").trim()],
                        preferPhonebookNames = preferPhonebookStatusNames
                    )
                },
                senderAvatarPath = senderChat?.avatarPath,
                items = sortedItems,
                isOwn = isOwn
            )
        }

        if (viewedOwn) {
            val ownItems = ownStatuses.ifEmpty { listOf(st) }
            listOf(toStatusGroup(normalizeStatusSenderJid(st.senderJid), ownItems, isOwn = true))
        } else {
            val targetSenderNorm = normalizeStatusSenderJid(st.senderJid)
            val visibleContactStatuses = if (stealth.hideMutedStatuses) {
                contactStatuses.filter { item ->
                    normalizeStatusSenderJid(item.senderJid) == targetSenderNorm ||
                        !isStatusSenderMuted(item.senderJid, chatsByJid, chatsByUser, lidToPnMap, stealth.mutedStatusJids)
                }
            } else {
                contactStatuses
            }
            val bySender = visibleContactStatuses.groupBy { normalizeStatusSenderJid(it.senderJid) }
            val rankBySender = lockedSenderOrder.withIndex().associate { it.value to it.index }
            val groupsList = bySender.entries
                .sortedBy { (senderJid, _) -> rankBySender[senderJid] ?: Int.MAX_VALUE }
                .map { (senderJid, items) ->
                    toStatusGroup(senderJid, items, isOwn = false)
                }
            groupsList.ifEmpty {
                listOf(toStatusGroup(targetSenderNorm, listOf(st), isOwn = false))
            }
        }
    }
    val initialGroupIdx = remember(statusGroups, st.senderJid) {
        val targetSender = normalizeStatusSenderJid(st.senderJid)
        statusGroups.indexOfFirst { it.senderJid == targetSender || it.senderJid == st.senderJid }.coerceAtLeast(0)
    }
    val initialStoryIdx = remember(statusGroups, initialGroupIdx, st.id) {
        statusGroups.getOrNull(initialGroupIdx)?.items?.indexOfFirst { it.id == st.id }?.coerceAtLeast(0) ?: 0
    }
    val viewerChatLookup = remember(allChats) { buildStatusChatLookup(allChats) }
    FullScreenStatusViewer(
        groups = statusGroups,
        initialGroupIndex = initialGroupIdx,
        initialStoryIndex = initialStoryIdx,
        downloadingStatusIds = downloadingMediaIds,
        failedStatusIds = failedMediaIds,
        onRequestDownload = { target ->
            viewModel.requestStatusMediaDownload(target, userInitiated = true)
        },
        onStatusViewed = { viewed ->
            viewModel.markStatusViewed(viewed)
        },
        onDismiss = { state.activeStatusViewer = null },
        onOpenSenderProfile = { senderJid ->
            if (senderJid.isNotBlank() && !isOwnStatusSender(senderJid, ownJid)) {
                val resolved = allChats.firstOrNull { it.jid == senderJid }
                    ?: statusGroups.firstOrNull { it.senderJid == senderJid }?.let { g ->
                        ChatEntity(jid = senderJid, name = g.senderName, avatarPath = g.senderAvatarPath)
                    }
                if (resolved != null) {
                    state.activeStatusViewer = null
                    state.quickContactTarget = resolved
                }
            }
        },
        onSaveToGallery = { target ->
            val ext = if (target.mimeType.contains("mp4", ignoreCase = true)) "mp4" else "png"
            viewModel.exportMediaToGallery(
                target.localMediaPath,
                "WA_Status_${target.id}.$ext",
                target.mimeType.ifBlank { "image/png" }
            )
        },
        onReply = { target ->
            if (target.senderJid.isNotBlank() && !isOwnStatusSender(target.senderJid, ownJid)) {
                actions.openChat(target.senderJid)
            }
        },
        onSendReply = { target, text ->
            if (target.senderJid.isNotBlank() && !isOwnStatusSender(target.senderJid, ownJid)) {
                viewModel.sendStatusReply(target, text)
            }
        },
        onSendReaction = { target, emoji ->
            if (target.senderJid.isNotBlank() && !isOwnStatusSender(target.senderJid, ownJid)) {
                viewModel.sendStatusReaction(target, emoji)
            }
        },
        onAddStatus = { state.statusComposerInitialMode = StatusComposerMode.MEDIA },
        viewersFor = { statusId -> viewModel.observeStatusViewers(statusId) },
        viewerIdentityFor = { viewer ->
            val (byJid, byUser) = viewerChatLookup
            val chat = resolveStatusSenderChat(viewer.jid, byJid, byUser)
            val contact = allContacts.firstOrNull { it.jid == viewer.jid }
            StatusViewerIdentity(
                name = resolveStatusDisplayName(
                    senderJid = viewer.jid,
                    storedName = viewer.storedName,
                    senderChat = chat,
                    senderContact = contact
                ),
                avatarPath = chat?.avatarPath
            )
        },
        isSenderMuted = { rawSenderJid ->
            val (byJid, byUser) = viewerChatLookup
            isStatusSenderMuted(rawSenderJid, byJid, byUser, lidToPnMap, stealth.mutedStatusJids)
        },
        onToggleMuteSender = { rawSenderJid, currentlyMuted -> actions.toggleStatusMute(rawSenderJid, currentlyMuted) }
    )
}

@Composable
private fun DeleteChatsDialog(home: Home) {
    val viewModel = home.viewModel
    val state = home.state
    val colors = LocalWaColors.current
    val count = state.pendingDeleteJids.size
    val hasSyncableChats = state.pendingDeleteJids.any { !it.endsWith("@newsletter") && !it.endsWith("@broadcast") }
    var alsoDeleteOnWhatsApp by remember(state.pendingDeleteJids) { mutableStateOf(hasSyncableChats) }
    AlertDialog(
        onDismissRequest = { state.pendingDeleteJids = emptyList() },
        title = { Text(if (count == 1) appString(R.string.home_delete_this_chat) else appString(R.string.home_delete_chats, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (alsoDeleteOnWhatsApp && hasSyncableChats) {
                        if (count == 1) appString(R.string.home_delete_chat_sync_one) else appString(R.string.home_delete_chat_sync_many)
                    } else {
                        if (count == 1) appString(R.string.home_delete_chat_local_one) else appString(R.string.home_delete_chat_local_many)
                    }
                )
                if (hasSyncableChats) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { alsoDeleteOnWhatsApp = !alsoDeleteOnWhatsApp },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alsoDeleteOnWhatsApp,
                            onCheckedChange = { alsoDeleteOnWhatsApp = it }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.ui_home_also_delete_on_whatsapp),
                            fontSize = WuppTextSize.Body,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.deleteChats(state.pendingDeleteJids, syncToWhatsApp = alsoDeleteOnWhatsApp && hasSyncableChats)
                    state.pendingDeleteJids = emptyList()
                    state.clearSelection()
                }
            ) {
                Text(stringResource(R.string.chat_peek_delete), color = colors.antiDeleteRed, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { state.pendingDeleteJids = emptyList() }) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
private fun CallingSetupHost(home: Home) {
    val viewModel = home.viewModel
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    CallingSetupDialog(
        ownJid = ownJid,
        stealth = stealth,
        onDismiss = { home.state.showHomeCallingSetupDialog = false }
    )
}
