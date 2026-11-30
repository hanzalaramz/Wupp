package com.wa.beastclient.domain.settings

import android.content.Context
import com.wa.beastclient.domain.accounts.AccountManager
import org.json.JSONObject

/** Plain rules for the pending store. No Android classes, so they are unit-tested on the JVM. */
internal object SettingsBackupPendingRules {
    /** Entries that never found their chat are dropped after this long. */
    const val MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000

    fun isExpired(createdAtMs: Long, nowMs: Long): Boolean =
        createdAtMs <= 0L || nowMs - createdAtMs > MAX_AGE_MS

    /** An entry from a known, different account must never be applied. */
    fun belongsToOtherAccount(entryAccount: String, currentAccount: String): Boolean =
        !SettingsBackupFormat.shouldApplyChats(entryAccount, currentAccount)

    /** Remove a stored entry only if it is still the one we loaded. */
    fun shouldRemove(storedCreatedAtMs: Long?, expectedCreatedAtMs: Long): Boolean =
        storedCreatedAtMs != null && storedCreatedAtMs == expectedCreatedAtMs

    fun isDmJid(jid: String): Boolean = jid.endsWith("@lid") || jid.endsWith("@s.whatsapp.net")

    /** Privacy, auto-download and gallery choices must be copied when the chat row has another JID. */
    fun needsRekey(backupJid: String, rowJid: String): Boolean = backupJid != rowJid

    /**
     * The alias lookup is only worth running when a one-to-one chat we have not checked yet has
     * appeared, or when the known LID/phone alias map has changed since the last lookup.
     */
    fun shouldRunAliasPass(
        chatDmJids: Set<String>,
        alreadyChecked: Set<String>,
        aliasCount: Int,
        lastAliasCount: Int?
    ): Boolean = lastAliasCount == null || aliasCount != lastAliasCount || chatDmJids.any { it !in alreadyChecked }}

/**
 * Chat settings from a restored backup for chats that are not in the database yet. Typical case:
 * the user cleared storage, restored the backup, and chat history is still syncing. Entries are
 * kept per account and removed once they are applied, dropped after 14 days, and cleared on logout.
 */
internal object SettingsBackupPending {
    const val PREFS_BASE = "wupp_settings_backup_pending"
    private const val KEY_JSON = "pending_json"

    data class Pending(
        val entry: ChatBackupEntry,
        /** User part of the account the backup came from, "" if unknown. */
        val account: String,
        val createdAtMs: Long
    )

    private val lock = Any()

    fun hasAny(context: Context, accountId: String = AccountManager.activeAccountId.value): Boolean =
        synchronized(lock) {
            prefs(context, accountId).getString(KEY_JSON, null).let { !it.isNullOrBlank() && it != "{}" }
        }

    fun load(context: Context, accountId: String = AccountManager.activeAccountId.value): Map<String, Pending> =
        synchronized(lock) { readLocked(context, accountId) }

    /** Adds or replaces entries. */
    fun putAll(context: Context, accountId: String, entries: Map<String, Pending>) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            val merged = readLocked(context, accountId).toMutableMap()
            entries.forEach { (jid, p) -> if (!p.entry.isEmpty) merged[jid] = p }
            writeLocked(context, accountId, merged)
        }
    }

    /**
     * Removes entries, but only those whose stored `createdAtMs` still equals the value in
     * [expected] (jid -> createdAtMs as loaded). A newer entry written meanwhile is kept.
     */
    fun removeAll(context: Context, accountId: String, expected: Map<String, Long>) {
        if (expected.isEmpty()) return
        synchronized(lock) {
            val current = readLocked(context, accountId).toMutableMap()
            val before = current.size
            expected.forEach { (jid, createdAt) ->
                if (SettingsBackupPendingRules.shouldRemove(current[jid]?.createdAtMs, createdAt)) current.remove(jid)
            }
            if (current.size != before) writeLocked(context, accountId, current)
        }
    }

    fun clear(context: Context, accountId: String = AccountManager.activeAccountId.value) {
        synchronized(lock) { prefs(context, accountId).edit().remove(KEY_JSON).apply() }
    }

    private fun prefs(context: Context, accountId: String) =
        AccountManager.getScopedPreferences(context, PREFS_BASE, accountId)

    private fun readLocked(context: Context, accountId: String): Map<String, Pending> {
        val raw = prefs(context, accountId).getString(KEY_JSON, null)
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val out = LinkedHashMap<String, Pending>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val jid = keys.next()
                val o = root.optJSONObject(jid) ?: continue
                fun bool(k: String): Boolean? = if (o.has(k)) o.optBoolean(k) else null
                fun int(k: String): Int? = if (o.has(k)) o.optInt(k) else null
                val entry = ChatBackupEntry(
                    favorite = bool("favorite"),
                    locked = bool("locked"),
                    archiveOverride = int("archiveOverride"),
                    readReceipts = bool("readReceipts"),
                    playedReceipts = bool("playedReceipts"),
                    presence = bool("presence"),
                    autoDownload = int("autoDownload"),
                    gallery = if (o.has("gallery")) o.optString("gallery") else null
                )
                if (!entry.isEmpty) out[jid] = Pending(entry, o.optString("acct"), o.optLong("ts", 0L))
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun writeLocked(context: Context, accountId: String, entries: Map<String, Pending>) {
        val editor = prefs(context, accountId).edit()
        if (entries.isEmpty()) {
            editor.remove(KEY_JSON)
        } else {
            val root = JSONObject()
            entries.forEach { (jid, p) ->
                val e = p.entry
                root.put(jid, JSONObject().apply {
                    e.favorite?.let { put("favorite", it) }
                    e.locked?.let { put("locked", it) }
                    e.archiveOverride?.let { put("archiveOverride", it) }
                    e.readReceipts?.let { put("readReceipts", it) }
                    e.playedReceipts?.let { put("playedReceipts", it) }
                    e.presence?.let { put("presence", it) }
                    e.autoDownload?.let { put("autoDownload", it) }
                    e.gallery?.let { put("gallery", it) }
                    put("acct", p.account)
                    put("ts", p.createdAtMs)
                })
            }
            editor.putString(KEY_JSON, root.toString())
        }
        editor.apply()
    }
}
