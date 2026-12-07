package com.wa.beastclient.core.service

import android.content.Context
import android.content.SharedPreferences
import com.wa.beastclient.domain.accounts.AccountManager

/**
 * Mutes of chats the user deleted (#569). Deleting a chat removes its row, and the mute lived
 * on that row, so the next message brought the chat back unmuted and ringing. WhatsApp keeps
 * the mute after a delete, so we remember it here and put it back when the chat returns.
 * Phone-only: nothing here talks to WhatsApp.
 */
object KeptChatMutes {
    private const val PREFS_BASE = "wupp_kept_chat_mutes"

    private fun prefs(context: Context): SharedPreferences =
        AccountManager.getScopedPreferences(context, PREFS_BASE)

    /**
     * A mute with no end (0, or negative for "always") lasts until the user unmutes; otherwise it
     * runs until [muteEnd]. Live mute changes come in milliseconds, history sync can hold seconds.
     */
    internal fun isActive(muteEnd: Long, now: Long): Boolean {
        if (muteEnd <= 0L) return true
        val endMs = if (muteEnd < SECONDS_CUTOFF) muteEnd * 1000L else muteEnd
        return endMs > now
    }

    /** Any end time below this is in seconds (it would be 1973 as milliseconds). */
    private const val SECONDS_CUTOFF = 100_000_000_000L

    /** Remembers the mute of a chat that is about to be deleted. */
    fun remember(context: Context, jid: String, muteEnd: Long, now: Long = System.currentTimeMillis()) {
        if (jid.isBlank() || !isActive(muteEnd, now)) return
        prefs(context).edit().putLong(jid, muteEnd).apply()
    }

    /**
     * The kept mute end for [jid] if it's still running, removing the entry either way.
     * Null when nothing was kept or it already ran out.
     */
    fun take(context: Context, jid: String, now: Long = System.currentTimeMillis()): Long? {
        val p = prefs(context)
        if (!p.contains(jid)) return null
        val end = p.getLong(jid, 0L)
        p.edit().remove(jid).apply()
        return end.takeIf { isActive(it, now) }
    }

    /** The user or the phone changed the mute, so the kept one no longer applies. */
    fun forget(context: Context, jid: String) {
        if (jid.isBlank()) return
        val p = prefs(context)
        if (p.contains(jid)) p.edit().remove(jid).apply()
    }
}
