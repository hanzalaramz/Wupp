package com.wa.beastclient.domain.contacts

import android.content.Context
import android.content.SharedPreferences
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Group member labels (the short tag a member sets under their name in a group, #403).
 * WhatsApp sends the label with each group message, so the newest one per member wins.
 * Kept per account on this phone only; nothing is fetched for it.
 */
object MemberLabelStore {
    private const val PREFS_BASE = "wupp_member_labels"
    private const val MAX_LABELS = 3000

    private val labels = ConcurrentHashMap<String, String>()
    @Volatile private var loadedFor: String? = null

    /** Bumped on every change so screens redraw. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun key(groupJid: String, memberJid: String) = "${groupJid.trim()}|${memberJid.trim()}"

    private fun prefs(context: Context): SharedPreferences =
        AccountManager.getScopedPreferences(context.applicationContext, PREFS_BASE)

    private fun ensureLoaded(context: Context) {
        val account = AccountManager.activeAccountId.value
        if (loadedFor == account) return
        synchronized(this) {
            if (loadedFor == account) return
            labels.clear()
            prefs(context).all.forEach { (k, v) -> (v as? String)?.let { labels[k] = it } }
            loadedFor = account
        }
    }

    /** Saves the label sent with a group message. A blank label from a live message clears it. */
    fun record(context: Context, groupJid: String, memberJids: List<String>, label: String, fromHistory: Boolean) {
        if (!groupJid.endsWith("@g.us")) return
        val clean = label.trim().take(60)
        if (clean.isEmpty() && fromHistory) return
        ensureLoaded(context)
        val editor = prefs(context).edit()
        var changed = false
        for (member in memberJids.filter { it.isNotBlank() }.distinct()) {
            val k = key(groupJid, member)
            if (clean.isEmpty()) {
                if (labels.remove(k) != null) {
                    editor.remove(k)
                    changed = true
                }
            } else if (labels[k] != clean && (labels.containsKey(k) || labels.size < MAX_LABELS)) {
                labels[k] = clean
                editor.putString(k, clean)
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            _version.value = _version.value + 1
        }
    }

    /** The label for a member, trying each of their ids (phone number and @lid). */
    fun labelFor(context: Context, groupJid: String, memberJids: List<String>): String {
        if (!groupJid.endsWith("@g.us")) return ""
        ensureLoaded(context)
        for (member in memberJids) {
            if (member.isBlank()) continue
            labels[key(groupJid, member)]?.let { return it }
        }
        return ""
    }
}
