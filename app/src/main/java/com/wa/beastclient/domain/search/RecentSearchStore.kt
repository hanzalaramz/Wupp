package com.wa.beastclient.domain.search

import android.content.Context
import android.content.SharedPreferences
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray

/**
 * The chats you opened from search, newest first, for the "Recent searches" row.
 *
 * Only chat ids are kept, never what was typed, so a secret code can't end up in here. Kept per
 * account on this phone; nothing is sent to WhatsApp.
 */
object RecentSearchStore {
    internal const val PREFS_BASE = "wupp_recent_searches"
    private const val KEY_CHATS = "chats_v1"

    /** Three rows of four. */
    const val MAX_RECENTS = 12

    private val recents = MutableStateFlow<List<String>>(emptyList())
    @Volatile private var loadedFor: String? = null

    private fun prefs(context: Context): SharedPreferences =
        AccountManager.getScopedPreferences(context.applicationContext, PREFS_BASE)

    internal fun withNewest(items: List<String>, jid: String): List<String> {
        val clean = jid.trim()
        if (clean.isEmpty()) return items
        return (listOf(clean) + items.filter { it != clean }).take(MAX_RECENTS)
    }

    /** Broken data just means no recents. */
    internal fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).map { arr.optString(it).trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENTS)
    }

    private fun ensureLoaded(context: Context) {
        AccountManager.init(context.applicationContext)
        val account = AccountManager.activeAccountId.value
        if (loadedFor == account) return
        synchronized(this) {
            if (loadedFor == account) return
            recents.value = decode(prefs(context).getString(KEY_CHATS, null))
            loadedFor = account
        }
    }

    private fun save(context: Context, next: List<String>) {
        recents.value = next
        prefs(context).edit().putString(KEY_CHATS, JSONArray(next).toString()).apply()
    }

    /** The recents of whichever account is active, updated live. */
    fun observe(context: Context): Flow<List<String>> =
        combine(AccountManager.activeAccountId, recents) { _, _ ->
            ensureLoaded(context)
            recents.value
        }

    fun add(context: Context, jid: String) {
        ensureLoaded(context)
        synchronized(this) { save(context, withNewest(recents.value, jid)) }
    }

    fun clear(context: Context) {
        ensureLoaded(context)
        synchronized(this) { save(context, emptyList()) }
    }
}
