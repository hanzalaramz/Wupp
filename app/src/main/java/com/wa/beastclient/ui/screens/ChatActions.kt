package com.wa.beastclient.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.content.ContextCompat
import com.wa.beastclient.R
import com.wa.beastclient.core.calling.CallStateManager
import com.wa.beastclient.core.calling.isColdCallBlocked
import com.wa.beastclient.core.calling.isMetaAiCallBlocked
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.media.VoiceTranscriptionManager
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.domain.stealth.CallBackendMode
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.calling.missingCallPermissions
import com.wa.beastclient.ui.calling.resolveCallPhoneDigits
import com.wa.beastclient.ui.camera.CapturedMedia
import com.wa.beastclient.ui.camera.WuppCameraLauncher
import com.wa.beastclient.ui.camera.rememberWuppCameraLauncher
import com.wa.beastclient.ui.components.buildDocumentExportFileName
import com.wa.beastclient.ui.components.openDocumentNatively
import com.wa.beastclient.ui.components.resolveDocumentDisplayName
import com.wa.beastclient.ui.components.resolveDocumentMimeType
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** System screens the chat opens and gets an answer from: pickers, the camera, permission questions. */
@Stable
internal class ChatLaunchers(
    val callPermissions: ActivityResultLauncher<Array<String>>,
    val photosAndVideos: ActivityResultLauncher<PickVisualMediaRequest>,
    val anyFile: ActivityResultLauncher<String>,
    val audio: ActivityResultLauncher<String>,
    val camera: WuppCameraLauncher,
    val contactsPermission: ActivityResultLauncher<String>,
    val stickerPhoto: ActivityResultLauncher<PickVisualMediaRequest>,
    val microphonePermission: ActivityResultLauncher<String>
)

/**
 * What the buttons, rows and menus of a chat do. Each one looks up the newest settings and
 * messages at the moment of the tap, so the screen doesn't have to listen to them just in case.
 */
@Stable
internal class ChatActions(
    private val c: OpenChat,
    private val context: Context,
    private val scope: CoroutineScope,
    private val clipboard: ClipboardManager
) {
    private val ui = c.ui
    private val viewModel = c.viewModel
    private val chatJid = c.jid

    val jumps = ChatJumps(c, context, scope)

    lateinit var launchers: ChatLaunchers
    var keyboard: SoftwareKeyboardController? = null
    var window: WindowInfo? = null
    var onBack: () -> Unit = {}
    var onOpenContactInfo: (String) -> Unit = {}
    var onNavigateToChat: (String) -> Unit = {}

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    // Sending, with the questions that can come first

    fun withGhostGuard(action: () -> Unit) {
        val settings = c.settings.value
        if (settings.ghostPresence && settings.ghostOutboundGuardPrompt) {
            ui.pendingGhostGuardAction = action
        } else {
            action()
        }
    }

    fun withSendGuards(action: () -> Unit) = withGhostGuard {
        if (c.coldStartWarning.value) ui.pendingColdStartAction = action else action()
    }

    fun sendSticker(
        file: File,
        soundPath: String = "",
        soundMimeType: String = "",
        soundDurationSec: Int = 0,
        source: ChatMessage? = null
    ) {
        if (c.settings.value.confirmStickerSend) {
            ui.pendingStickerConfirm = PendingStickerConfirm(file, soundPath, soundMimeType, soundDurationSec, source)
            return
        }
        withSendGuards {
            viewModel.sendSticker(
                chatJid,
                file,
                allowUnsavedColdStart = c.allowUnsavedColdStart,
                quoted = ui.replyTarget,
                soundPath = soundPath,
                soundMimeType = soundMimeType,
                soundDurationSec = soundDurationSec,
                source = source
            )
            ui.replyTarget = null
        }
    }

    /** Sends what's in the message box, with its link preview and the people picked with @. */
    fun sendDraft() {
        if (ui.draftValue.text.isBlank()) return
        withSendGuards {
            ui.scrollToBottomPending = true
            val (text, mentionsCsv) = buildOutboundMentionPayload(ui.draftValue.text, c.pendingMentions)
            viewModel.sendText(
                chatJid = chatJid,
                text = text,
                quoted = ui.replyTarget,
                ghostMentionEveryone = ui.ghostMentionEveryone,
                allowUnsavedColdStart = c.allowUnsavedColdStart,
                explicitMentionsCsv = mentionsCsv,
                linkPreview = ui.shownLinkPreview
            )
            ui.draftValue = TextFieldValue("")
            ui.draftLinkPreview = null
            ui.dismissedLinkUrl = null
            c.pendingMentions.clear()
            viewModel.saveChatDraft(chatJid, "")
            ui.replyTarget = null
            ui.ghostMentionEveryone = false
            jumps.goToNewest()
        }
    }

    /** Hold on the send button: pick a day and time on wheels. Channel posts can't be scheduled from Wupp. */
    fun scheduleDraft() {
        if (c.isChannel) return
        ui.editingScheduledMessage = null
        if (ui.draftValue.text.isNotBlank()) ui.showQuickSchedule = true else ui.showScheduleDialog = true
    }

    fun sendGif(gif: ChatMessage) = withSendGuards {
        viewModel.sendGifMessage(
            chatJid,
            File(gif.localMediaPath.orEmpty()),
            durationSec = gif.durationSec,
            allowUnsavedColdStart = c.allowUnsavedColdStart,
            quoted = ui.replyTarget,
            source = gif
        )
        ui.replyTarget = null
    }

    /** A sticker from the recent or favorite ones, with its sound. */
    fun sendSavedSticker(sticker: ChatMessage) {
        val file = sticker.localMediaPath?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        if (!file.exists() || file.length() <= 0L) return
        val (soundPath, soundMime, soundSeconds) = viewModel.resolveStickerSoundForSend(sticker)
        sendSticker(
            file = file,
            soundPath = soundPath.orEmpty(),
            soundMimeType = soundMime.orEmpty(),
            soundDurationSec = soundSeconds,
            source = sticker
        )
    }

    // The attach tray and the emoji panel take the keyboard's place

    fun toggleAttachTray() {
        if (ui.showAttachTray) {
            ui.showAttachTray = false
            focusDraft()
        } else {
            ui.showEmojiPicker = false
            ui.holdDockForIme = false
            keyboard?.hide()
            ui.showAttachTray = true
        }
    }

    fun toggleEmojiPanel() {
        if (ui.showEmojiPicker) {
            ui.holdDockForIme = true
            ui.showEmojiPicker = false
            focusDraft()
        } else {
            ui.showAttachTray = false
            ui.holdDockForIme = false
            ui.showEmojiPicker = true
            keyboard?.hide()
        }
    }

    private fun focusDraft() {
        c.kept.draftFocus.requestFocus()
        keyboard?.show()
    }

    // Calls

    fun call(isVideo: Boolean, person: ParticipantPopupTarget? = null) {
        val targetJid = person?.jid ?: chatJid
        val settings = c.settings.value
        when {
            isMetaAiCallBlocked(targetJid) -> toast(appString(R.string.chat_this_chat_doesn_t_support_whatsapp))
            settings.offlineMode -> toast(appString(R.string.chat_disable_offline_mode_to_place_calls))
            settings.callBackendMode == CallBackendMode.OFF -> scope.launch {
                ui.pendingSetupOfficialFallbackDigits =
                    if (targetJid.endsWith("@g.us")) "" else resolveCallPhoneDigits(targetJid)
                ui.showCallingSetupDialog = true
            }
            else -> {
                ui.pendingParticipantCall = person?.let { it to isVideo }
                val missing = missingCallPermissions(context, isVideo)
                if (missing.isEmpty()) {
                    callAfterPermissions(isVideo)
                } else {
                    ui.pendingPermissionCallIsVideo = isVideo
                    launchers.callPermissions.launch(missing.toTypedArray())
                }
            }
        }
    }

    fun onCallPermissions(grants: Map<String, Boolean>) {
        val isVideo = ui.pendingPermissionCallIsVideo ?: ui.pendingParticipantCall?.second ?: false
        ui.pendingPermissionCallIsVideo = null
        fun granted(permission: String) = grants[permission] == true ||
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (granted(Manifest.permission.RECORD_AUDIO) && (!isVideo || granted(Manifest.permission.CAMERA))) {
            callAfterPermissions(isVideo)
        } else {
            ui.pendingParticipantCall = null
            toast(
                if (isVideo) appString(R.string.chat_microphone_amp_camera_permissions_are_required)
                else appString(R.string.chat_microphone_permission_is_required_for_voice)
            )
        }
    }

    private fun callAfterPermissions(isVideo: Boolean) {
        val participantCall = ui.pendingParticipantCall
        if (participantCall != null) {
            ui.pendingParticipantCall = null
            withGhostGuard {
                val (person, video) = participantCall
                callPeer(person.jid, person.name, person.avatarPath, isGroup = false, isVideo = video)
            }
        } else {
            withGhostGuard {
                if (isColdCallBlocked(c.contact.value?.isSaved == true, c.messages.itemCount, chatJid.endsWith("@g.us"))) {
                    ui.pendingColdCallVideo = isVideo
                } else {
                    callThisChat(isVideo)
                }
            }
        }
    }

    fun callThisChat(isVideo: Boolean) {
        val chat = c.chat.value
        val title = chat?.name?.ifBlank { chatJid.substringBefore("@") } ?: chatJid.substringBefore("@")
        callPeer(chatJid, title, chat?.avatarPath, isGroup = chatJid.endsWith("@g.us"), isVideo = isVideo)
    }

    private fun callPeer(jid: String, name: String, avatarPath: String?, isGroup: Boolean, isVideo: Boolean) {
        scope.launch {
            val digits = if (isGroup) "" else resolveCallPhoneDigits(jid)
            val settings = c.settings.value
            if (settings.offlineMode) {
                toast(appString(R.string.chat_disable_offline_mode_to_place_calls))
                return@launch
            }
            if (settings.callBackendMode == CallBackendMode.OFF) {
                ui.pendingSetupOfficialFallbackDigits = digits
                ui.showCallingSetupDialog = true
                return@launch
            }
            if (!isGroup && digits.isEmpty()) {
                toast(appString(R.string.chat_unable_to_resolve_contact_phone_number))
                return@launch
            }
            CallStateManager.startOutgoingCall(
                context = context,
                peerJid = jid,
                peerName = name,
                peerAvatarPath = avatarPath,
                phoneDigits = digits,
                isVideo = isVideo,
                isGroup = isGroup
            )
        }
    }

    // Picking messages

    fun toggleSelection(tapped: ChatMessage) {
        ui.showMoreReactionEmojis = false
        ui.showSelectionOverflow = false
        val single = ui.actionMenuTarget
        when {
            ui.selectedMessages.isNotEmpty() -> keepSelection(
                if (ui.selectedMessages.containsKey(tapped.id)) ui.selectedMessages - tapped.id
                else ui.selectedMessages + (tapped.id to tapped)
            )
            single == null -> {
                // Look up where the bubble is now, so the menu is in the right place on its first frame.
                c.spots.follow(tapped.id)
                ui.actionMenuTarget = tapped
            }
            single.id == tapped.id -> ui.actionMenuTarget = null
            else -> {
                ui.selectedMessages = linkedMapOf(single.id to single, tapped.id to tapped)
                ui.actionMenuTarget = null
            }
        }
    }

    /** Long-press on an album selects all of it, like WhatsApp; again clears it. */
    fun toggleAlbumSelection(items: List<ChatMessage>) {
        ui.showMoreReactionEmojis = false
        ui.showSelectionOverflow = false
        if (items.all { ui.selectedMessages.containsKey(it.id) }) {
            keepSelection(ui.selectedMessages - items.map { it.id }.toSet())
        } else {
            val base = LinkedHashMap(ui.selectedMessages)
            ui.actionMenuTarget?.let { base[it.id] = it }
            ui.actionMenuTarget = null
            items.forEach { base[it.id] = it }
            ui.selectedMessages = base
        }
    }

    /** One message left: back to its own menu. */
    private fun keepSelection(next: Map<String, ChatMessage>) {
        if (next.size == 1) {
            val left = next.values.first()
            c.spots.follow(left.id)
            ui.actionMenuTarget = left
            ui.selectedMessages = emptyMap()
        } else {
            ui.selectedMessages = next
        }
    }

    fun closeMessageMenu() {
        ui.actionMenuTarget = null
        ui.showMoreReactionEmojis = false
    }

    // Attachments

    fun sendPicked(uri: Uri, fallbackMime: String) {
        val mime = context.contentResolver.getType(uri) ?: fallbackMime
        ui.showAttachTray = false
        if (mime.startsWith("image/", ignoreCase = true) || mime.startsWith("video/", ignoreCase = true)) {
            scope.launch {
                viewModel.stageMediaForPreview(uri, mime)?.let { ui.pendingOutboundPreviews = listOf(it) }
            }
            return
        }
        withSendGuards {
            ui.scrollToBottomPending = true
            viewModel.sendPickedMedia(
                chatJid = chatJid,
                uri = uri,
                mimeType = mime,
                caption = ui.draftValue.text.trim(),
                qualityMode = ui.qualityMode,
                allowUnsavedColdStart = c.allowUnsavedColdStart,
                quoted = ui.replyTarget
            )
            ui.replyTarget = null
            ui.draftValue = TextFieldValue("")
            viewModel.saveChatDraft(chatJid, "")
            scope.launch { jumps.toNewest() }
        }
    }

    fun previewPicked(uris: List<Uri>) {
        ui.showAttachTray = false
        scope.launch {
            val batch = viewModel.stageMultipleMediaForPreview(uris, "image/jpeg")
            if (batch.isNotEmpty()) ui.pendingOutboundPreviews = batch
        }
    }

    /** Issue #305: images pasted or inserted from the keyboard open the same preview as gallery picks. */
    fun sendKeyboardImage(uri: Uri, mime: String, release: () -> Unit) {
        ui.showAttachTray = false
        scope.launch {
            try {
                when {
                    // Keyboard stickers come as WebP: send them as real stickers (#300).
                    mime.equals("image/webp", ignoreCase = true) -> {
                        viewModel.sendKeyboardSticker(chatJid, uri, quoted = ui.replyTarget)
                        ui.replyTarget = null
                    }
                    // Keyboard GIFs offered as MP4 go out as real looping GIFs.
                    mime.equals("video/mp4", ignoreCase = true) -> {
                        viewModel.sendKeyboardGifMp4(chatJid, uri, quoted = ui.replyTarget)
                        ui.replyTarget = null
                    }
                    else -> viewModel.stageMediaForPreview(uri, mime)?.let { ui.pendingOutboundPreviews = listOf(it) }
                }
            } finally {
                release()
            }
        }
    }

    /** What the camera took or picked. Results go to the usual preview (editor, caption, HD). */
    fun onCameraResult(media: List<CapturedMedia>) {
        // Opened from the preview's add-more button: what was taken or picked joins the photos
        // already in the preview, to go out together.
        if (ui.addingToPreview && ui.pendingOutboundPreviews.isNotEmpty()) {
            ui.addingToPreview = false
            if (media.isNotEmpty()) {
                scope.launch {
                    val more = media.mapNotNull { viewModel.stageMediaForPreview(it.uri, it.mimeType) }
                    if (more.isNotEmpty() && ui.pendingOutboundPreviews.isNotEmpty()) {
                        ui.pendingOutboundPreviews = ui.pendingOutboundPreviews + more
                    }
                }
            }
            return
        }
        ui.addingToPreview = false
        when (media.size) {
            0 -> Unit
            1 -> sendPicked(media.first().uri, media.first().mimeType)
            else -> previewPicked(media.map { it.uri })
        }
    }

    /** Camera (#294): tap for a photo, hold the camera button or tile for a video. */
    fun openCamera(video: Boolean = false) {
        ui.showAttachTray = false
        // Only the phone's camera app needs the "hold for video" tip; Wupp's camera shows its own.
        if (!video && !StealthMatrixManager.config.value.useInAppCamera) maybeShowHoldForVideoHint(context)
        launchers.camera.open(startWithVideo = video)
    }

    fun sendStickerPhoto(uri: Uri) = withSendGuards {
        viewModel.sendStickerFromUri(chatJid, uri, allowUnsavedColdStart = c.allowUnsavedColdStart)
    }

    fun onMicrophonePermission(granted: Boolean) {
        if (!granted) {
            toast(appString(R.string.chat_microphone_permission_required_to_record_voice))
        } else if (ui.micPermStartsHandsFree) {
            withSendGuards { viewModel.startVoiceRecording(chatJid) }
        } else {
            // Permission was asked for by a hold; now hold again to record.
            c.voiceHold.tipVisible = true
        }
        ui.micPermStartsHandsFree = false
    }

    // Messages

    /** Replying puts the cursor in the message box and brings up the keyboard. */
    fun replyTo(target: ChatMessage) {
        ui.replyTarget = target
        if (c.isRecording.value) return
        ui.holdDockForIme = ui.showEmojiPicker || ui.showAttachTray
        ui.showAttachTray = false
        ui.showEmojiPicker = false
        scope.launch {
            // Replying from the full-screen viewer: wait until it is closed and the chat
            // window has focus again, otherwise the keyboard request is dropped.
            withTimeoutOrNull(1500L) {
                snapshotFlow { ui.mediaLightboxTarget == null && window?.isWindowFocused != false }.first { it }
            }
            withFrameNanos { }
            runCatching { c.kept.draftFocus.requestFocus() }
            keyboard?.show()
        }
    }

    /**
     * Chat rows carry only the start of very long texts (Part A3.4). Anything that uses the text
     * itself (copy, select, edit, edit history) gets the whole stored message first.
     */
    fun withWholeMessage(m: ChatMessage, block: (ChatMessage) -> Unit) {
        if (!m.isBodyCut) block(m) else scope.launch { block(viewModel.loadFullMessage(m) ?: m) }
    }

    fun withWholeMessages(ms: List<ChatMessage>, block: (List<ChatMessage>) -> Unit) {
        if (ms.none { it.isBodyCut }) {
            block(ms)
        } else {
            scope.launch { block(ms.map { m -> if (m.isBodyCut) viewModel.loadFullMessage(m) ?: m else m }) }
        }
    }

    val loadWholeText: suspend (String) -> String? = { id -> viewModel.loadFullMessageText(id) }

    /**
     * #795: a tap on an @mention in a group opens that person's sheet (message, call, info),
     * the same sheet a tap on a sender's name opens, like WhatsApp. While picking messages the
     * tap stays a pick, and your own mention opens nothing; then it returns false.
     */
    val openMentionedPerson: (String) -> Boolean = { mentionJid -> openPersonSheet(mentionJid) }

    private fun openPersonSheet(mentionJid: String): Boolean {
        val picking = ui.actionMenuTarget != null || ui.selectedMessages.isNotEmpty()
        if (picking || !c.isGroup.value || c.isChannel) return false
        val (ownJid, ownLid) = c.own.value
        val people = c.people.value
        val info = ParticipantDisplayResolver.resolve(
            rawJidOrText = mentionJid,
            ownJid = ownJid,
            ownLid = ownLid,
            participantMeta = people.participantMeta,
            chatsByJid = people.chatsByJid,
            contactsByJid = people.contactsByJid,
            senderPushByJid = people.senderPushByJid,
            lidToPn = WaRealtimeService.persistedLidToPn,
            prefixPushWithTilde = false
        )
        if (info.isSelf || StealthMatrixManager.isSelfChatJid(mentionJid, ownJid)) return false
        ui.participantPopupTarget = ParticipantPopupTarget(
            jid = info.canonicalJid.ifBlank { mentionJid },
            name = info.primary.removePrefix("~ ").trim().ifBlank { mentionJid.substringBefore("@") },
            avatarPath = info.avatarPath?.takeIf { it.isNotBlank() },
            phoneDisplay = info.secondaryPhone,
            altJid = info.altJid
        )
        return true
    }

    fun copyMessages(msgs: List<ChatMessage>) = withWholeMessages(msgs) { whole ->
        clipboard.setText(AnnotatedString(whole.sortedBy { it.timestamp }.joinToString("\n") { it.body }))
        toast(
            if (whole.size == 1) appString(R.string.chat_one_message_copied)
            else appString(R.string.chat_messages_copied, whole.size)
        )
    }

    fun copyText(text: String) {
        clipboard.setText(AnnotatedString(text))
        toast(appString(R.string.chat_message_copied))
    }

    fun transcribe(target: ChatMessage) {
        if (!VoiceTranscriptionManager.state.value.isModelDownloaded) {
            ui.pendingTranscribeSetupTarget = target
        } else if (!transcribeNow(target)) {
            toast(appString(R.string.voice_note_bubble_downloading_voice_message))
            viewModel.requestMediaDownload(target, userInitiated = true)
        }
    }

    fun transcribeAfterSetup(target: ChatMessage) {
        if (!transcribeNow(target)) viewModel.requestMediaDownload(target, userInitiated = true)
        ui.pendingTranscribeSetupTarget = null
    }

    /** False when the voice message isn't on the phone yet. */
    private fun transcribeNow(target: ChatMessage): Boolean {
        val path = target.localMediaPath
        if (path.isNullOrBlank() || !File(path).let { it.exists() && it.length() > 0L }) return false
        VoiceTranscriptionManager.transcribeMessage(
            context = context,
            messageId = target.id,
            localMediaPath = path,
            names = listOf(c.chat.value?.name.orEmpty(), target.senderName)
        )
        return true
    }

    fun openDocument(msg: ChatMessage) {
        val path = msg.localMediaPath
        val file = path?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (file == null) viewModel.requestMediaDownload(msg, userInitiated = true) else openStoredDocument(msg, file)
    }

    fun saveDocument(msg: ChatMessage) {
        val file = msg.localMediaPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (file == null) {
            viewModel.requestMediaDownload(msg, userInitiated = true)
        } else {
            viewModel.exportMediaToGallery(
                localPath = file.absolutePath,
                displayName = buildDocumentExportFileName(msg, file),
                mimeType = resolveDocumentMimeType(msg, file)
            )
        }
    }

    private fun openStoredDocument(msg: ChatMessage, file: File) {
        openDocumentNatively(context, msg, file) { pdfFile ->
            ui.pdfViewerTarget = pdfFile to
                resolveDocumentDisplayName(msg, resolveDocumentMimeType(msg, pdfFile), pdfFile)
        }
    }

    /** One message's menu: the row of buttons above it and the list under it. */
    fun run(action: SelectionBarAction, msg: ChatMessage, isDocument: Boolean) {
        ui.showSelectionOverflow = false
        when (action) {
            SelectionBarAction.REPLY -> replyTo(msg)
            SelectionBarAction.FORWARD -> {
                val ready = msg.msgType.uppercase() == "TEXT" || msg.localMediaPath
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::File)
                    ?.let { it.exists() && it.length() > 0L } == true
                if (ready) {
                    ui.forwardTarget = msg
                } else {
                    toast(appString(R.string.chat_downloading_media_before_forwarding))
                    viewModel.requestMediaDownload(msg, userInitiated = true)
                }
            }
            SelectionBarAction.PIN_UNPIN ->
                if (msg.isPinned) viewModel.unpinMessage(chatJid, msg) else ui.pinDurationDialogTarget = msg
            SelectionBarAction.EDIT -> withWholeMessage(msg) { ui.editMessageDialogTarget = it }
            SelectionBarAction.COPY -> withWholeMessage(msg) { copyText(it.body.ifBlank { it.audioTranscript.orEmpty() }) }
            SelectionBarAction.TRANSCRIBE -> transcribe(msg)
            SelectionBarAction.SAVE_MEDIA -> saveMedia(msg, isDocument)
            SelectionBarAction.MESSAGE_INFO -> withWholeMessage(msg) { ui.groupReceiptsTarget = it }
            SelectionBarAction.EDIT_HISTORY -> withWholeMessage(msg) { ui.editHistoryTarget = it }
            SelectionBarAction.OPEN_DOCUMENT -> msg.localMediaPath?.takeIf { it.isNotBlank() }?.let { path ->
                val file = File(path)
                if (file.exists()) openStoredDocument(msg, file)
                else viewModel.requestMediaDownload(msg, userInitiated = true)
            }
            SelectionBarAction.SELECT_TEXT -> withWholeMessage(msg) { ui.selectTextTarget = it }
            SelectionBarAction.MARK_READ_UP_TO -> viewModel.markReadUpToExplicitly(msg)
            SelectionBarAction.DELETE -> ui.deleteConfirmTarget = msg
        }
        closeMessageMenu()
    }

    private fun saveMedia(msg: ChatMessage, isDocument: Boolean) {
        val path = msg.localMediaPath?.takeIf { it.isNotBlank() } ?: return
        val file = File(path)
        viewModel.exportMediaToGallery(
            path,
            if (isDocument) buildDocumentExportFileName(msg, file)
            else "WA_${msg.msgType}_${msg.id}.${file.extension.ifBlank { "bin" }}",
            if (isDocument) resolveDocumentMimeType(msg, file) else msg.mimeType
        )
    }
}

@Composable
internal fun rememberChatActions(
    c: OpenChat,
    onBack: () -> Unit,
    onOpenContactInfo: (String) -> Unit,
    onNavigateToChat: (String) -> Unit
): ChatActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val actions = remember(c, context, clipboard) { ChatActions(c, context, scope, clipboard) }
    actions.launchers = rememberChatLaunchers(actions)
    val keyboard = LocalSoftwareKeyboardController.current
    val window = LocalWindowInfo.current
    SideEffect {
        actions.keyboard = keyboard
        actions.window = window
        actions.onBack = onBack
        actions.onOpenContactInfo = onOpenContactInfo
        actions.onNavigateToChat = onNavigateToChat
    }
    return actions
}

@Composable
private fun rememberChatLaunchers(actions: ChatActions): ChatLaunchers {
    val callPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { actions.onCallPermissions(it) }
    val photosAndVideos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.size == 1) actions.sendPicked(uris.first(), "image/jpeg")
        else if (uris.size > 1) actions.previewPicked(uris)
    }
    val anyFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) actions.sendPicked(uri, "application/octet-stream")
    }
    val audio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) actions.sendPicked(uri, "audio/mpeg")
    }
    // Wupp's own camera opens unless it's turned off in Settings.
    val camera = rememberWuppCameraLauncher(allowVideo = true, maxPickItems = 10) { media ->
        actions.onCameraResult(media)
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Permission state automatically updates InAppContactPickerSheet
    }
    val stickerPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) actions.sendStickerPhoto(uri)
    }
    // Hold the mic to record (Part D4.6). A tap only shows the tip, like WhatsApp. TalkBack's
    // double-tap still starts hands-free recording, since holding and sliding is hard there.
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        actions.onMicrophonePermission(it)
    }
    return remember(
        callPermissions, photosAndVideos, anyFile, audio, camera, contactsPermission, stickerPhoto, microphonePermission
    ) {
        ChatLaunchers(
            callPermissions, photosAndVideos, anyFile, audio, camera, contactsPermission, stickerPhoto, microphonePermission
        )
    }
}

/** Shows "hold for video" the first two times someone takes a photo, so the gesture is findable. */
private fun maybeShowHoldForVideoHint(context: android.content.Context) {
    val prefs = context.getSharedPreferences("wupp_hints", android.content.Context.MODE_PRIVATE)
    val shown = prefs.getInt("camera_hold_video_hint", 0)
    if (shown >= 2) return
    prefs.edit().putInt("camera_hold_video_hint", shown + 1).apply()
    Toast.makeText(context, appString(R.string.chat_camera_hold_for_video_hint), Toast.LENGTH_SHORT).show()
}
