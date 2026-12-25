package com.wa.beastclient.core.service

import androidx.core.app.Person
import com.wa.beastclient.core.shortcuts.AppShortcutManager

/** One message in a chat's notification. */
internal data class NotificationHistoryEntry(
    val senderName: String,
    val text: String,
    val timestamp: Long,
    val isSelf: Boolean,
    val senderJid: String = "",
    /** File of the sender's picture, once this phone has it. */
    val senderPicture: String? = null
) {
    val senderKey: String get() = senderJid.ifBlank { senderName }
}

/**
 * The people in a group's notification, each with their own picture (#804), by
 * [NotificationHistoryEntry.senderKey]. Someone without a picture gets a coloured initial, the same
 * as in one-to-one chats.
 */
internal fun notificationSenders(entries: List<NotificationHistoryEntry>, fallbackName: String): Map<String, Person> =
    entries.filterNot { it.isSelf }.groupBy { it.senderKey }.mapValues { (key, sent) ->
        val name = sent.last().senderName.ifBlank { fallbackName }
        // Older messages may be from before the picture arrived.
        val picture = sent.lastOrNull { !it.senderPicture.isNullOrBlank() }?.senderPicture
        Person.Builder()
            .setName(name)
            .setKey(key)
            .setIcon(AppShortcutManager.buildChatShortcutIcon(name, key, picture))
            .build()
    }

/** These messages with [picture] on everything [senderJids] sent, or null if that changes nothing. */
internal fun List<NotificationHistoryEntry>.withSenderPicture(
    senderJids: Set<String>,
    picture: String
): List<NotificationHistoryEntry>? {
    fun needsIt(entry: NotificationHistoryEntry) =
        !entry.isSelf && entry.senderJid in senderJids && entry.senderPicture != picture
    if (none(::needsIt)) return null
    return map { if (needsIt(it)) it.copy(senderPicture = picture) else it }
}
