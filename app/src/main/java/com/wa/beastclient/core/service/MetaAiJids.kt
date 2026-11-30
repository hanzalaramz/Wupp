package com.wa.beastclient.core.service

/**
 * Pure helpers for recognising the Meta AI contact. Meta AI can show up under several
 * addresses (old phone-style id, old @bot id, newer @bot id). Only one of them works at a
 * time, so everything is merged into the one the server most recently used.
 */
object MetaAiJids {
    const val LEGACY_USER = "13135550002"
    const val LEGACY_BOT_JID = "$LEGACY_USER@bot"
    const val PREFS_KEY_ACTIVE = "meta_ai_active_jid"

    /** Known Meta AI user ids. The legacy one is stale for many accounts. */
    private val KNOWN_USERS = setOf(LEGACY_USER, "867051314767696")

    private fun userOf(rawJid: String): String =
        rawJid.trim().substringBefore("@").substringBefore(":")

    private fun serverOf(rawJid: String): String = rawJid.trim().substringAfter("@", "")

    fun isLegacy(rawJid: String): Boolean = userOf(rawJid) == LEGACY_USER

    /** True when the jid (any device suffix) is a Meta AI address. */
    fun isMetaAi(rawJid: String, displayName: String? = null): Boolean {
        val user = userOf(rawJid)
        if (user in KNOWN_USERS) return true
        return serverOf(rawJid) == "bot" && displayName?.trim().equals("Meta AI", ignoreCase = true)
    }

    /** A Meta AI address that is a live bot id (not the legacy one): proof it works now. */
    fun isFreshBotJid(rawJid: String, displayName: String? = null): Boolean =
        serverOf(rawJid) == "bot" && !isLegacy(rawJid) && isMetaAi(rawJid, displayName)

    fun normalizeBot(rawJid: String): String = "${userOf(rawJid)}@bot"

    /**
     * Picks which Meta AI jid to keep. A persisted choice wins, otherwise a fresh bot jid
     * found among local chats, otherwise the legacy one.
     */
    fun pickActive(persisted: String?, localMetaAiJids: Collection<String>): String {
        if (!persisted.isNullOrBlank()) return persisted
        return localMetaAiJids.firstOrNull { isFreshBotJid(it) }?.let(::normalizeBot) ?: LEGACY_BOT_JID
    }
}
