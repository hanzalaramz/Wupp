package com.wa.beastclient.core.groups

import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.bridge.whatsbridge.Whatsbridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Groups in common" on a contact's info, like WhatsApp: the groups on this phone whose member
 * list has this contact, by phone number or LID.
 *
 * The engine only keeps member lists of groups you sent to, so the lists of all groups come from
 * one batch request, kept in memory for [TTL_MS]. Offline or on an error, the lists saved on the
 * phone are used instead.
 */
object CommonGroups {

    private const val TTL_MS = 30 * 60 * 1000L

    private val lock = Mutex()
    @Volatile private var members: Map<String, Set<String>> = emptyMap()
    @Volatile private var loadedAt = 0L
    @Volatile private var loadedFor: Set<String> = emptySet()

    private fun userOf(jid: String) = jid.substringBefore("@").substringBefore(":")

    private suspend fun ensureMembers(groupJids: List<String>) = lock.withLock {
        val wanted = groupJids.toSet()
        val fresh = System.currentTimeMillis() - loadedAt < TTL_MS
        if (fresh && loadedFor.containsAll(wanted)) return@withLock
        val raw = runCatching { Whatsbridge.groupMembersJson(groupJids.joinToString(",")) }.getOrNull() ?: return@withLock
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@withLock
        if (!obj.optBoolean("ok")) return@withLock
        val groups = obj.optJSONObject("groups") ?: return@withLock
        val map = HashMap<String, Set<String>>()
        groups.keys().forEach { g ->
            val arr = groups.optJSONArray(g) ?: return@forEach
            map[g] = (0 until arr.length()).map { userOf(arr.optString(it)) }.filter { it.isNotBlank() }.toSet()
        }
        members = map
        loadedAt = System.currentTimeMillis()
        loadedFor = wanted
    }

    private fun savedMembers(groupJid: String): Set<String> {
        val raw = runCatching { Whatsbridge.getCachedGroupParticipantsJson(groupJid) }.getOrNull() ?: return emptySet()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptySet()
        return (0 until arr.length()).map { userOf(arr.optString(it)) }.filter { it.isNotBlank() }.toSet()
    }

    /** The JIDs from [groupJids] that [contactJid] is a member of. */
    suspend fun find(contactJid: String, groupJids: List<String>): List<String> = withContext(Dispatchers.IO) {
        if (userOf(contactJid).isBlank() || groupJids.isEmpty()) return@withContext emptyList()
        val lidToPn = WaRealtimeService.persistedLidToPn
        // Every form this contact can have in a member list: phone number and LID(s).
        val forms = HashSet<String>()
        forms += contactJid
        lidToPn[contactJid]?.let { forms += it }
        lidToPn.entries.forEach { (lid, pn) -> if (pn == contactJid) forms += lid }
        val users = forms.map { userOf(it) }.filter { it.isNotBlank() }.toSet()
        ensureMembers(groupJids)
        val fromServer = members
        groupJids.filter { g -> (fromServer[g] ?: savedMembers(g)).any { it in users } }
    }
}
