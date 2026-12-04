package com.wa.beastclient.domain.storage

import com.wa.beastclient.data.db.MessageMediaRef

/** What "delete downloaded media" will clear (#464). */
internal data class DownloadedMediaCleanupPlan(
    /** Messages whose file goes; they show "tap to download" again afterwards. */
    val messageIds: List<String>,
    /** Files to remove from the phone. */
    val files: Set<String>
)

/**
 * Picks the downloaded chat media to remove, for one chat ([chatJid]) or every chat (null).
 *
 * The messages stay, so a file can be downloaded again while WhatsApp still keeps it.
 * Left alone: view-once media (it can't be downloaded twice), media from messages the sender
 * deleted for everyone (WhatsApp no longer has it, so the copy here is the last one) and
 * statuses (their saved copies live in Media Vault). A file that another, untouched message also points to is
 * kept, together with every message that uses it, so nothing outside the choice changes.
 */
internal fun planDownloadedMediaCleanup(refs: List<MessageMediaRef>, chatJid: String?): DownloadedMediaCleanupPlan {
    val candidates = refs.filter { ref ->
        !ref.isViewOnce &&
            !ref.isDeletedBySender &&
            ref.chatJid != STATUS_BROADCAST_JID &&
            (chatJid == null || ref.chatJid == chatJid)
    }
    val candidateIds = candidates.mapTo(HashSet()) { it.id }
    val pathsStillUsed = refs.asSequence()
        .filter { it.id !in candidateIds }
        .mapTo(HashSet()) { it.localMediaPath }
    val removable = candidates.filter { it.localMediaPath !in pathsStillUsed }
    return DownloadedMediaCleanupPlan(
        messageIds = removable.map { it.id },
        files = removable.mapTo(LinkedHashSet()) { it.localMediaPath }
    )
}

private const val STATUS_BROADCAST_JID = "status@broadcast"
