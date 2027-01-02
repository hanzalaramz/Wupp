package com.wa.beastclient.ui.screens

import androidx.compose.runtime.Stable
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.db.PollVoteEntity

/** What taps on the bubbles of an open chat do. One for the whole chat, so rows have nothing to compare. */
@Stable
internal class ChatBubbleActions(private val c: OpenChat, private val actions: ChatActions) : BubbleActions {
    private val ui = c.ui
    private val viewModel = c.viewModel

    override val isPicking: Boolean get() = c.picking.value
    override val canForward get() = true
    override val canOpenReactions get() = true
    override val canTranscribe get() = true
    override val canVote: Boolean get() = !c.isChannel

    override fun pick(msg: ChatMessage) = actions.toggleSelection(msg)

    fun reply(msg: ChatMessage) = actions.replyTo(msg)

    override fun pickAlbum(items: List<ChatMessage>) = actions.toggleAlbumSelection(items)

    override fun openSender(msg: ChatMessage, facts: BubbleFacts) {
        val sender = facts.sender ?: return
        if (!c.isGroup.value || c.isChannel || msg.isFromMe) {
            ui.participantAvatarTarget = Triple(msg.senderJid, sender.primary, facts.senderAvatarPath)
            return
        }
        ui.participantPopupTarget = ParticipantPopupTarget(
            jid = msg.senderJid,
            name = sender.primary.removePrefix("~ ").trim().ifBlank { msg.senderJid.substringBefore("@") },
            avatarPath = facts.senderAvatarPath,
            phoneDisplay = sender.secondaryPhone,
            altJid = facts.senderAltJid.ifBlank { sender.secondaryPhone },
            isAdmin = c.announceLocked.value || sender.keyForColor == "admin"
        )
    }

    override fun openQuoted(id: String) = actions.jumps.toMessage(id)

    override fun openChat(jid: String) = actions.onNavigateToChat(jid)

    override fun openMedia(msg: ChatMessage) {
        ui.mediaLightboxTarget = msg
    }

    override fun openAlbum(items: List<ChatMessage>) {
        ui.albumPageIds = items.map { it.id }
    }

    override fun openSticker(msg: ChatMessage) {
        ui.activeStickerActionMsg = msg
    }

    override fun openDocument(msg: ChatMessage) = actions.openDocument(msg)

    override fun saveDocument(msg: ChatMessage) = actions.saveDocument(msg)

    override fun openReactions(msg: ChatMessage) {
        ui.reactionDetailsTarget = msg
    }

    override fun openEdits(msg: ChatMessage) = actions.withWholeMessage(msg) { ui.editHistoryTarget = it }

    override fun download(msg: ChatMessage, askedFor: Boolean) = viewModel.requestMediaDownload(msg, userInitiated = askedFor)

    override fun askBeforeViewOnce(msg: ChatMessage) {
        ui.pendingViewOnceSheetTarget = msg
    }

    override fun cancelUpload(msg: ChatMessage) = viewModel.cancelUpload(msg.id)

    override fun retryUpload(msg: ChatMessage) = viewModel.retryUnsentMessage(msg.id)

    override fun forward(msg: ChatMessage, album: List<ChatMessage>) {
        if (album.isNotEmpty()) ui.forwardTargets = album else ui.forwardTarget = msg
    }

    override fun transcribe(msg: ChatMessage) = actions.transcribe(msg)

    override fun markPlayed(msg: ChatMessage) = viewModel.markAudioPlayedExplicitly(msg)

    override fun callBack(isVideo: Boolean) {
        ui.callBackConfirmIsVideo = isVideo
    }

    override fun openCallMenu(msg: ChatMessage) {
        ui.callMessageActionTarget = msg
    }

    override fun vote(msg: ChatMessage, picked: List<String>) = viewModel.votePoll(msg.id, picked)

    override fun voterName(vote: PollVoteEntity): String {
        if (vote.voter == PollVoteEntity.ME) return appString(R.string.ui_call_you)
        val names = c.rows.names.value
        val known = if (names.isGroup) mentionName(vote.voterJid, names) else names.face?.name?.takeIf { it.isNotBlank() }
        return known ?: vote.voterJid.substringBefore("@")
    }
}
