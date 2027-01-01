package com.wa.beastclient.core.service

import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.domain.mentions.UnreadMentionManager

/**
 * Marks [chatJids] read up to [upTo], the last message you had read on your phone. After a long
 * time offline that can be old news: messages that came later stay unread.
 * Returns the chats with nothing unread left, so only their notifications go away.
 */
internal suspend fun applyPhoneRead(
    dao: WaDao,
    chatJids: List<String>,
    upTo: Long,
    readTs: Long
): List<String> = chatJids.filter { jid ->
    val unreadLeft = dao.markChatReadUpTo(jid, upTo, readTs)
    UnreadMentionManager.markMentionsSeenUpTo(jid, upTo)
    unreadLeft == 0
}

/**
 * True for a receipt worth keeping until its message is saved: you read or played it on another
 * device, or it moves the ticks of a message you sent from there. Statuses and channels keep
 * their own state.
 */
internal fun receiptWaitsForMessage(receiptType: String, chatJid: String): Boolean =
    receiptType in WAITING_RECEIPT_TYPES &&
        chatJid.isNotBlank() &&
        !chatJid.endsWith("@broadcast") &&
        !chatJid.endsWith("@newsletter")

private val WAITING_RECEIPT_TYPES = setOf("READ_SELF", "PLAYED_SELF", "DELIVERED", "READ", "PLAYED")
