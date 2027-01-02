package com.wa.beastclient.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.ContextCompat
import com.wa.beastclient.R
import com.wa.beastclient.core.calling.CallStateManager
import com.wa.beastclient.core.calling.isMetaAiCallBlocked
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.domain.security.AppLockMode
import com.wa.beastclient.domain.stealth.CallBackendMode
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.HomeFilterChip
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.calling.missingCallPermissions
import com.wa.beastclient.ui.calling.resolveCallPhoneDigits
import com.wa.beastclient.ui.components.ChatContextMenuAction
import com.wa.beastclient.ui.components.ChatLongPressBehavior
import com.wa.beastclient.ui.components.ChatSelectionState
import com.wa.beastclient.ui.components.applyChatLongPress
import com.wa.beastclient.ui.components.applyChatTapInSelection
import com.wa.beastclient.ui.components.findFragmentActivity
import com.wa.beastclient.ui.components.launchDeviceAuthPrompt
import com.wa.beastclient.ui.components.resolveChatLongPressBehavior
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the buttons, rows and menus of Home do. Each one looks up the newest settings and chats at
 * the moment of the tap, so Home doesn't have to keep listening to them just in case.
 */
@Stable
internal class HomeActions(
    private val context: Context,
    private val viewModel: MainViewModel,
    private val state: HomeScreenState,
    private val snackbar: SnackbarHostState,
    private val haptics: HapticFeedback,
    private val scope: CoroutineScope
) {
    // Set by [rememberHomeActions] and kept up to date there.
    var currentTab: Int = 0
    var onOpenChat: (String) -> Unit = {}
    var onOpenContactInfo: (String) -> Unit = {}
    var onSelectTab: (Int) -> Unit = {}
    var onOpenCamera: () -> Unit = {}
    var askCallPermissions: (Array<String>) -> Unit = {}
    var confirmDeviceLock: (Intent) -> Unit = {}

    private var pendingCall: HomeCallRequest? = null

    val openChat: (String) -> Unit = { onOpenChat(it) }
    val openContactInfo: (String) -> Unit = { onOpenContactInfo(it) }
    val selectTab: (Int) -> Unit = { onSelectTab(it) }
    val openCamera: () -> Unit = { onOpenCamera() }
    val openContactPicker: () -> Unit = { state.showQuickContactPicker = true }
    val clearSelection: () -> Unit = { state.clearSelection() }

    /** #560: open the Meta AI chat Wupp already talks to, like the official button. */
    val openMetaAi: () -> Unit = {
        onOpenChat(resolveHomeMetaAiChatJid(viewModel.allChats.value, WaRealtimeService.savedActiveMetaAiJid(context)))
    }

    // The tab editor (and hiding a tab from the bar) is where Groups and Channels get their own tabs.
    val setSeparateGroups: (Boolean) -> Unit = { split ->
        viewModel.updateGlobalStealth { it.copy(separateGroupsAndChats = split) }
    }
    val setSeparateChannels: (Boolean) -> Unit = { on ->
        viewModel.updateGlobalStealth { it.copy(separateChannelsTab = on, hideChannels = if (on) false else it.hideChannels) }
    }

    /** "1 chat archived · Undo" at the bottom after archiving or unarchiving, like WhatsApp (Part C3 H5). */
    fun archiveWithUndo(jids: List<String>, archive: Boolean) {
        if (jids.isEmpty()) return
        viewModel.archiveChats(jids, archive)
        val message = context.resources.getQuantityString(
            if (archive) R.plurals.home_chats_archived else R.plurals.home_chats_unarchived,
            jids.size,
            jids.size
        )
        val undoLabel = appString(R.string.home_archive_undo)
        scope.launch {
            // A newer archive replaces the bar instead of queueing behind it.
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message = message, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoArchiveChats(jids, archive)
        }
    }

    val runChatMenuAction: (ChatEntity, ChatContextMenuAction) -> Unit = { chat, action ->
        when (action) {
            ChatContextMenuAction.PIN_UNPIN -> viewModel.togglePinChat(chat)
            ChatContextMenuAction.MUTE_UNMUTE -> viewModel.muteChats(listOf(chat.jid), !chat.isMuted)
            ChatContextMenuAction.MARK_UNREAD_READ ->
                viewModel.setChatsUnreadLocal(listOf(chat.jid), chat.unreadCount == 0)
            ChatContextMenuAction.ARCHIVE_UNARCHIVE -> archiveWithUndo(listOf(chat.jid), !chat.isArchived)
            ChatContextMenuAction.FAVORITE_UNFAVORITE -> viewModel.toggleFavoriteChat(chat)
            ChatContextMenuAction.QUICK_CONTROLS -> state.quickControlsChatTarget = chat
            // Straight to the top bar: a single target would open this same menu again on the row.
            ChatContextMenuAction.SELECT -> state.selection = ChatSelectionState(multiSelectedJids = setOf(chat.jid))
            ChatContextMenuAction.INFO -> openInfoOf(chat)
            ChatContextMenuAction.DELETE -> state.pendingDeleteJids = listOf(chat.jid)
        }
    }

    fun openInfoOf(chat: ChatEntity) {
        if (chat.jid.endsWith("@newsletter", ignoreCase = true)) {
            onOpenContactInfo(chat.jid)
        } else {
            state.quickContactTarget = chat
        }
    }

    // Chat rows

    val onChatClick: (ChatEntity) -> Unit = { chat ->
        if (state.selection.hasAnySelection) {
            toggleSelection(chat)
        } else {
            // At its usual place, even if a search result for it was left unopened.
            viewModel.openedAtMessage(chat.jid)
            // Names start loading while the chat slides in, not after it has opened.
            viewModel.prewarmChatNames(chat.jid)
            onOpenChat(chat.jid)
        }
    }

    val onAvatarClick: (ChatEntity) -> Unit = { chat ->
        if (state.selection.hasAnySelection) toggleSelection(chat) else state.quickContactTarget = chat
    }

    val onChatLongClick: (ChatEntity) -> Unit = { chat ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val previewOn = viewModel.stealthConfig.value.chatPreviewOnLongPress
        when (resolveChatLongPressBehavior(previewOn, state.selection.hasAnySelection)) {
            ChatLongPressBehavior.PREVIEW -> state.peekChatTarget = chat
            ChatLongPressBehavior.SELECT ->
                state.selection = applyChatLongPress(state = state.selection, target = chat, allChatsByJid = knownChats())
        }
        state.selectionOverflowExpanded = false
    }

    private fun toggleSelection(chat: ChatEntity) {
        state.selection = applyChatTapInSelection(state = state.selection, target = chat, allChatsByJid = knownChats())
        state.selectionOverflowExpanded = false
    }

    private fun knownChats(): Map<String, ChatEntity> = with(viewModel) {
        (allChats.value + filteredChats.value + filteredGroups.value + allArchivedThreads.value).associateBy { it.jid }
    }

    /** "Select all" on [tab]. */
    fun selectAll(tab: Int) {
        val visible = when (tab) {
            1, 6 -> viewModel.channels.value
            4 -> viewModel.filteredGroups.value
            2 -> viewModel.allChats.value.filter { it.isGroup && !it.isCommunityParent }
            else -> viewModel.filteredChats.value
        }
        state.selection = when {
            visible.size > 1 -> ChatSelectionState(multiSelectedJids = visible.map { it.jid }.toSet())
            visible.size == 1 -> ChatSelectionState(singleTarget = visible.first())
            else -> ChatSelectionState()
        }
    }

    // Locked chats

    fun requestRevealLockedChats() {
        val lock = viewModel.appLockConfig.value
        if (!lock.hideLockedChatsBehindLock || viewModel.lockedChatsRevealed.value) {
            viewModel.setLockedChatsRevealed(true)
            return
        }
        when (lock.mode) {
            AppLockMode.DEVICE -> {
                val host = context.findFragmentActivity()
                if (host != null) {
                    launchDeviceAuthPrompt(
                        activity = host,
                        title = context.getString(R.string.applock_prompt_title),
                        subtitle = context.getString(R.string.applock_prompt_subtitle),
                        cancelText = context.getString(R.string.applock_no_device_lock),
                        keyguardFallbackLauncher = { intent -> confirmDeviceLock(intent) },
                        onAuthenticated = { viewModel.setLockedChatsRevealed(true) },
                        onErrorMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                    )
                } else {
                    viewModel.setLockedChatsRevealed(true)
                }
            }
            AppLockMode.CUSTOM_PIN -> state.showLockedChatsPinPrompt = true
            AppLockMode.OFF -> viewModel.setLockedChatsRevealed(true)
        }
    }

    /**
     * #468: long-press on New chat jumps to Locked chats (after the usual unlock). Not when a
     * secret code hides them, since a long-press would give away that they exist.
     */
    val openLockedChatsFromNewChat: () -> Unit = {
        if (!viewModel.appLockConfig.value.hasSecretCode) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            requestRevealLockedChats()
            if (currentTab == 4 && viewModel.stealthConfig.value.separateGroupsAndChats) {
                viewModel.selectGroupsFilter(HomeFilterChip.LOCKED)
            } else {
                viewModel.selectFilter(HomeFilterChip.LOCKED)
            }
        }
    }

    fun selectChip(chip: HomeFilterChip, isGroupsTab: Boolean) {
        if (chip == HomeFilterChip.LOCKED &&
            viewModel.appLockConfig.value.hideLockedChatsBehindLock &&
            !viewModel.lockedChatsRevealed.value
        ) {
            requestRevealLockedChats()
        }
        if (isGroupsTab) viewModel.selectGroupsFilter(chip) else viewModel.selectFilter(chip)
    }

    // Calls

    fun startCall(peerJid: String, peerName: String, avatarPath: String?, isVideo: Boolean) {
        val stealth = viewModel.stealthConfig.value
        if (isMetaAiCallBlocked(peerJid)) {
            toast(R.string.chat_this_chat_doesn_t_support_whatsapp)
        } else if (stealth.offlineMode) {
            toast(R.string.chat_disable_offline_mode_to_place_calls)
        } else if (stealth.callBackendMode == CallBackendMode.OFF) {
            state.showHomeCallingSetupDialog = true
        } else {
            val missing = missingCallPermissions(context, isVideo)
            val request = HomeCallRequest(peerJid, peerName, avatarPath, isVideo)
            if (missing.isEmpty()) {
                placeCall(request)
            } else {
                pendingCall = request
                askCallPermissions(missing.toTypedArray())
            }
        }
    }

    fun onCallPermissionAnswer(grants: Map<String, Boolean>) {
        val request = pendingCall ?: return
        pendingCall = null
        fun granted(permission: String) = grants[permission] == true ||
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (granted(Manifest.permission.RECORD_AUDIO) && (!request.isVideo || granted(Manifest.permission.CAMERA))) {
            placeCall(request)
        } else {
            toast(
                if (request.isVideo) R.string.chat_microphone_amp_camera_permissions_are_required
                else R.string.chat_microphone_permission_is_required_for_voice
            )
        }
    }

    private fun placeCall(request: HomeCallRequest) {
        val isGroup = request.peerJid.endsWith("@g.us")
        scope.launch {
            val digits = if (isGroup) "" else resolveCallPhoneDigits(request.peerJid)
            val stealth = viewModel.stealthConfig.value
            if (stealth.offlineMode) {
                toast(R.string.chat_disable_offline_mode_to_place_calls)
                return@launch
            }
            if (stealth.callBackendMode == CallBackendMode.OFF) {
                state.showHomeCallingSetupDialog = true
                return@launch
            }
            if (!isGroup && digits.isEmpty()) {
                toast(R.string.chat_unable_to_resolve_contact_phone_number)
                return@launch
            }
            CallStateManager.startOutgoingCall(
                context = context,
                peerJid = request.peerJid,
                peerName = request.peerName,
                peerAvatarPath = request.avatarPath,
                phoneDigits = digits,
                isVideo = request.isVideo,
                isGroup = isGroup
            )
        }
    }

    // Statuses

    fun toggleStatusMute(rawSenderJid: String, currentlyMuted: Boolean) {
        val lidToPn = viewModel.lidToPnMap.value
        val canonKey = ParticipantDisplayResolver.resolveCanonicalJid(rawSenderJid, lidToPn = lidToPn)
            .ifBlank { normalizeStatusSenderJid(rawSenderJid) }
        StealthMatrixManager.setStatusSenderMuted(canonKey, !currentlyMuted)
        StealthMatrixManager.setStatusSenderMuted(normalizeStatusSenderJid(rawSenderJid), !currentlyMuted)
        if (currentlyMuted) {
            val (byJid, byUser) = buildStatusChatLookup(viewModel.allChats.value)
            val matchedChat = resolveStatusSenderChat(rawSenderJid, byJid, byUser, lidToPn)
            if (matchedChat?.isMuted == true) viewModel.muteChats(listOf(matchedChat.jid), false)
        }
    }

    private fun toast(textRes: Int) = Toast.makeText(context, appString(textRes), Toast.LENGTH_SHORT).show()
}

private class HomeCallRequest(
    val peerJid: String,
    val peerName: String,
    val avatarPath: String?,
    val isVideo: Boolean
)

@Composable
internal fun rememberHomeActions(
    viewModel: MainViewModel,
    state: HomeScreenState,
    snackbar: SnackbarHostState,
    currentTab: Int,
    onOpenChat: (String) -> Unit,
    onOpenContactInfo: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onOpenCamera: () -> Unit
): HomeActions {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val actions = remember(context, viewModel, state, snackbar, haptics, scope) {
        HomeActions(context, viewModel, state, snackbar, haptics, scope)
    }
    val callPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        actions.onCallPermissionAnswer(grants)
    }
    val deviceLock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.setLockedChatsRevealed(true)
    }
    SideEffect {
        actions.currentTab = currentTab
        actions.onOpenChat = onOpenChat
        actions.onOpenContactInfo = onOpenContactInfo
        actions.onSelectTab = onSelectTab
        actions.onOpenCamera = onOpenCamera
        actions.askCallPermissions = { callPermissions.launch(it) }
        actions.confirmDeviceLock = { deviceLock.launch(it) }
    }
    return actions
}
