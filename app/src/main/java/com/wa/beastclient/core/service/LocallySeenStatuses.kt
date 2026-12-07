package com.wa.beastclient.core.service

import android.content.Context
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Statuses you've watched in Wupp (#568), so their ring turns grey like WhatsApp. Phone-only:
 * this never sends a "seen" receipt; that still only happens through "Mark as viewed".
 */
object LocallySeenStatuses {
    private const val PREFS_BASE = "wupp_locally_seen_statuses"
    private const val KEY_IDS = "ids"
    /** Statuses expire after a day, so a few thousand ids cover anyone. Oldest go first. */
    internal const val MAX_IDS = 3000

    private val lock = Any()
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()
    @Volatile private var loadedFor: String? = null

    private fun prefs(context: Context) =
        AccountManager.getScopedPreferences(context.applicationContext, PREFS_BASE)

    /** Loads the set for the active account; cheap when it's already loaded. */
    fun ensureLoaded(context: Context) {
        val account = AccountManager.activeAccountId.value
        if (loadedFor == account) return
        synchronized(lock) {
            if (loadedFor == account) return
            val raw = prefs(context).getString(KEY_IDS, null).orEmpty()
            _ids.value = decode(raw)
            loadedFor = account
        }
    }

    fun markSeen(context: Context, statusId: String) {
        if (statusId.isBlank()) return
        ensureLoaded(context)
        synchronized(lock) {
            if (statusId in _ids.value) return
            val next = withAdded(_ids.value, statusId)
            _ids.value = next
            prefs(context).edit().putString(KEY_IDS, encode(next)).apply()
        }
    }

    /** Keeps insertion order so trimming drops the oldest ids first. */
    internal fun withAdded(current: Set<String>, id: String, max: Int = MAX_IDS): Set<String> {
        val out = LinkedHashSet<String>(current)
        out.add(id)
        while (out.size > max) out.remove(out.first())
        return out
    }

    internal fun encode(ids: Set<String>): String = ids.joinToString("\n")

    internal fun decode(raw: String): Set<String> =
        raw.split('\n').filterTo(LinkedHashSet()) { it.isNotBlank() }
}
