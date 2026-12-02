package com.wa.beastclient.core.service

import android.content.Context
import android.content.SharedPreferences
import com.wa.beastclient.domain.accounts.AccountManager

/**
 * The newest pin choice we know for one chat, wherever it came from (this app or the phone).
 *
 * [needsApply]: the phone pinned/unpinned a chat that has no row here yet, so the choice is
 * waiting to be written once the chat shows up.
 * [needsUpload]: the user changed the pin in Wupp but WhatsApp has not accepted it yet.
 */
data class PinRecord(
    val pinned: Boolean,
    val at: Long,
    val needsApply: Boolean = false,
    val needsUpload: Boolean = false,
    val uploadTries: Int = 0,
    /** True when the user made this pin change in Wupp (not on the phone). */
    val fromWupp: Boolean = false
) {
    fun encode(): String =
        listOf(
            if (pinned) 1 else 0, at, if (needsApply) 1 else 0, if (needsUpload) 1 else 0, uploadTries,
            if (fromWupp) 1 else 0
        ).joinToString("|")

    companion object {
        fun decode(raw: String?): PinRecord? {
            val parts = raw?.split("|") ?: return null
            // 5 parts: records saved before fromWupp existed.
            if (parts.size != 5 && parts.size != 6) return null
            return runCatching {
                PinRecord(
                    pinned = parts[0] == "1",
                    at = parts[1].toLong(),
                    needsApply = parts[2] == "1",
                    needsUpload = parts[3] == "1",
                    uploadTries = parts[4].toInt(),
                    fromWupp = parts.getOrNull(5) == "1"
                )
            }.getOrNull()
        }
    }
}

/** Pure decisions for pin sync, kept apart from storage so they are easy to test. */
object ChatPinRules {
    /** Give up re-sending a Wupp pin change after this many failed tries. */
    const val MAX_UPLOAD_TRIES = 3

    /** Keep at most this many records; the oldest finished ones are dropped first. */
    const val MAX_RECORDS = 400

    /**
     * A pin change from the phone wins unless Wupp holds a newer change of its own that
     * has not reached WhatsApp yet (that one will be sent and becomes the newest).
     */
    fun acceptRemote(existing: PinRecord?, remoteAt: Long): Boolean =
        existing == null || !existing.needsUpload || remoteAt >= existing.at

    /**
     * History sync only says when a chat was pinned (0 when it isn't). It is a snapshot,
     * so it must never undo a newer pin choice we already know about.
     *
     * Returns the pin state to keep, or null when history should decide on its own.
     */
    fun overrideHistory(record: PinRecord?, historyPinnedAt: Long): PinRecord? {
        if (record == null) return null
        return if (historyPinnedAt > record.at) null else record
    }

    /** A phone pin waiting for its chat is dropped after this long (the chat never showed up). */
    const val APPLY_WAIT_MS = 30L * 24 * 60 * 60 * 1000

    fun applyExpired(record: PinRecord, now: Long): Boolean = now - record.at > APPLY_WAIT_MS

    /** How soon after a Wupp pin an unpin from the phone counts as the phone refusing it. */
    const val PHONE_REJECT_WINDOW_MS = 2L * 60 * 1000

    /**
     * The phone keeps only 3 pins. When Wupp pins a chat and the phone answers with an unpin
     * right away, the phone was full: keep the chat pinned in Wupp only instead of losing it.
     */
    fun phoneRejectedWuppPin(existing: PinRecord?, remotePinned: Boolean, remoteAt: Long): Boolean =
        existing != null && existing.fromWupp && existing.pinned && !remotePinned &&
            remoteAt - existing.at in -30_000L..PHONE_REJECT_WINDOW_MS

    fun pinOrderFor(record: PinRecord): Long = if (record.pinned) record.at.coerceAtLeast(1L) else 0L

    /** Keys to drop when the store grows past [MAX_RECORDS]. Pending work is never dropped. */
    fun keysToPrune(records: Map<String, PinRecord>): List<String> {
        if (records.size <= MAX_RECORDS) return emptyList()
        return records.entries
            .filter { !it.value.needsApply && !it.value.needsUpload }
            .sortedBy { it.value.at }
            .take(records.size - MAX_RECORDS)
            .map { it.key }
    }
}

/**
 * Saved, per-account pin records so pins stay in step with official WhatsApp both ways:
 * phone pins that arrive before their chat exists are kept until the chat appears, history
 * sync can't undo a newer pin, and Wupp pins that couldn't be sent are retried on reconnect.
 */
object ChatPinSync {
    const val PREFS_BASE = "wupp_chat_pin_sync"
    private const val RECORD_PREFIX = "r:"
    private val lock = Any()

    private fun prefs(context: Context): SharedPreferences =
        AccountManager.getScopedPreferences(context, PREFS_BASE)

    private fun readAll(p: SharedPreferences): Map<String, PinRecord> =
        p.all.mapNotNull { (k, v) ->
            if (!k.startsWith(RECORD_PREFIX)) return@mapNotNull null
            PinRecord.decode(v as? String)?.let { k.removePrefix(RECORD_PREFIX) to it }
        }.toMap()

    fun get(context: Context, jid: String): PinRecord? =
        PinRecord.decode(prefs(context).getString(RECORD_PREFIX + jid, null))

    private fun write(context: Context, updates: Map<String, PinRecord?>) {
        val p = prefs(context)
        val editor = p.edit()
        updates.forEach { (jid, rec) ->
            if (rec == null) editor.remove(RECORD_PREFIX + jid) else editor.putString(RECORD_PREFIX + jid, rec.encode())
        }
        editor.apply()
        val pruned = ChatPinRules.keysToPrune(readAll(p))
        if (pruned.isNotEmpty()) {
            p.edit().apply { pruned.forEach { remove(RECORD_PREFIX + it) } }.apply()
        }
    }

    /** The user pinned/unpinned in Wupp; remember it until WhatsApp accepts it. */
    fun recordLocal(context: Context, jid: String, pinned: Boolean, at: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            write(context, mapOf(jid to PinRecord(pinned = pinned, at = at, needsUpload = true, fromWupp = true)))
        }
    }

    fun markUploaded(context: Context, jid: String) {
        synchronized(lock) {
            val rec = get(context, jid) ?: return
            write(context, mapOf(jid to rec.copy(needsUpload = false, uploadTries = 0)))
        }
    }

    /** Counts a failed send. Returns false once the change is given up on. */
    fun markUploadFailed(context: Context, jid: String): Boolean = synchronized(lock) {
        val rec = get(context, jid) ?: return@synchronized false
        val tries = rec.uploadTries + 1
        val keep = tries < ChatPinRules.MAX_UPLOAD_TRIES
        write(context, mapOf(jid to rec.copy(needsUpload = keep, uploadTries = if (keep) tries else 0)))
        keep
    }

    /**
     * The phone pinned/unpinned a chat. Returns false when a newer unsent Wupp change wins.
     * The record starts as "needs apply"; [markApplied] clears that once the row is written.
     */
    fun recordRemote(context: Context, jid: String, pinned: Boolean, at: Long): Boolean =
        synchronized(lock) {
            if (jid.isBlank()) return@synchronized false
            if (!ChatPinRules.acceptRemote(get(context, jid), at)) return@synchronized false
            write(context, mapOf(jid to PinRecord(pinned = pinned, at = at, needsApply = true)))
            applyMaybePending = true
            true
        }

    fun markApplied(context: Context, jid: String) {
        synchronized(lock) {
            val rec = get(context, jid) ?: return
            if (rec.needsApply) write(context, mapOf(jid to rec.copy(needsApply = false)))
        }
    }

    // Skips the prefs read on every message when nothing waits. Re-checked after an account switch.
    @Volatile private var applyMaybePending = true
    @Volatile private var applyFlagAccount: String? = null

    fun pendingApply(context: Context): Map<String, PinRecord> = synchronized(lock) {
        val account = AccountManager.activeAccountId.value
        if (account != applyFlagAccount) {
            applyFlagAccount = account
            applyMaybePending = true
        }
        if (!applyMaybePending) return@synchronized emptyMap()
        val pending = readAll(prefs(context)).filterValues { it.needsApply }
        if (pending.isEmpty()) applyMaybePending = false
        pending
    }

    fun pendingUpload(context: Context): Map<String, PinRecord> =
        readAll(prefs(context)).filterValues { it.needsUpload }
}
