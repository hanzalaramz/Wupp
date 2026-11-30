package com.wa.beastclient.ui.components

import com.wa.beastclient.data.db.GroupReceiptEntity

/** One person who viewed the user's own status. */
data class StatusViewer(
    val jid: String,
    val storedName: String,
    /** Latest time this person viewed the status. */
    val viewedAt: Long
)

/**
 * Turns raw status receipts into a clean viewer list: only read/played receipts, one row per
 * person (LID and phone ids are merged), the user's own ids removed, newest view first.
 */
internal fun buildStatusViewers(
    receipts: List<GroupReceiptEntity>,
    lidToPn: Map<String, String> = emptyMap(),
    ownJids: Set<String> = emptySet()
): List<StatusViewer> {
    fun clean(raw: String): String {
        val trimmed = raw.trim()
        val at = trimmed.indexOf('@')
        if (at <= 0) return trimmed
        val user = trimmed.substring(0, at).substringBefore(':')
        return "$user@${trimmed.substring(at + 1)}"
    }
    val own = ownJids.map(::clean).filter { it.isNotBlank() }.toSet()
    val byPerson = LinkedHashMap<String, StatusViewer>()
    for (r in receipts) {
        val status = r.status.uppercase()
        if (status != "READ" && status != "PLAYED") continue
        val raw = clean(r.participantJid)
        if (raw.isBlank()) continue
        val jid = lidToPn[raw] ?: raw
        if (jid in own || raw in own) continue
        val existing = byPerson[jid]
        val name = r.participantName.trim()
        if (existing == null) {
            byPerson[jid] = StatusViewer(jid, name, r.timestamp)
        } else {
            // Keep the latest view time and any real name.
            byPerson[jid] = StatusViewer(
                jid = jid,
                storedName = existing.storedName.ifBlank { name },
                viewedAt = maxOf(existing.viewedAt, r.timestamp)
            )
        }
    }
    return byPerson.values.sortedByDescending { it.viewedAt }
}
