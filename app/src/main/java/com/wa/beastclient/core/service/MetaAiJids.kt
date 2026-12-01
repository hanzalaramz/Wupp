package com.wa.beastclient.core.service

/**
 * Pure helpers for recognising the Meta AI contact. Meta AI can show up under several
 * addresses (old phone-style id, old @bot id, newer @bot id). Only one of them works at a
 * time, so everything is merged into the one the phone itself has used most recently.
 */
object MetaAiJids {
    const val LEGACY_USER = "13135550002"
    const val LEGACY_BOT_JID = "$LEGACY_USER@bot"
    const val PREFS_KEY_ACTIVE = "meta_ai_active_jid"
    private const val NAME = "Meta AI"

    private fun userOf(rawJid: String): String =
        rawJid.trim().substringBefore("@").substringBefore(":")

    private fun serverOf(rawJid: String): String = rawJid.trim().substringAfter("@", "")

    fun isLegacy(rawJid: String): Boolean = userOf(rawJid) == LEGACY_USER

    private fun isBotServer(rawJid: String): Boolean = serverOf(rawJid) == "bot"

    private fun isNamedMetaAi(displayName: String?): Boolean =
        displayName?.trim().equals(NAME, ignoreCase = true)

    /**
     * True when the jid is a Meta AI address: the legacy id on any server, or a bot-server id
     * that is the known active one or is named "Meta AI". A plain LID never matches.
     */
    fun isMetaAi(rawJid: String, displayName: String? = null, activeJid: String? = null): Boolean {
        if (isLegacy(rawJid)) return true
        if (!isBotServer(rawJid)) return false
        if (!activeJid.isNullOrBlank() && normalizeBot(rawJid) == normalizeBot(activeJid)) return true
        return isNamedMetaAi(displayName)
    }

    /** A bot-server id other than the legacy one: evidence of a Meta AI address that works now. */
    fun isFreshBotJid(rawJid: String): Boolean = isBotServer(rawJid) && !isLegacy(rawJid)

    /**
     * True when a live message from this jid may promote it to the active Meta AI id:
     * a non-legacy @bot jid with at least one known name equal to "Meta AI".
     */
    fun canPromote(rawJid: String, names: Collection<String?>): Boolean =
        isFreshBotJid(rawJid) && names.any { isNamedMetaAi(it) }

    fun normalizeBot(rawJid: String): String = "${userOf(rawJid)}@bot"

    /**
     * Picks which Meta AI jid to keep. A saved choice wins, otherwise a local @bot chat named
     * "Meta AI" (other than the legacy one), otherwise the legacy one.
     */
    fun pickActive(persisted: String?, localChats: Collection<Pair<String, String?>>): String {
        // A saved choice wins only if it is itself a working @bot id. The legacy address is a dead
        // endpoint, so a fresh @bot named "Meta AI" always outranks a persisted legacy value —
        // otherwise a stale legacy id keeps winning and the working chat is merged into the dead one.
        if (!persisted.isNullOrBlank() && !isLegacy(persisted)) return persisted
        val freshLocal = localChats.firstOrNull { (jid, name) -> isFreshBotJid(jid) && isNamedMetaAi(name) }
            ?.first?.let(::normalizeBot)
        return freshLocal ?: persisted?.takeIf { it.isNotBlank() } ?: LEGACY_BOT_JID
    }

    /** Where outgoing messages to a Meta AI address should go, or the input when unknown. */
    fun resolveOutbound(rawJid: String, activeJid: String?): String =
        if (!activeJid.isNullOrBlank() && isMetaAi(rawJid, null, activeJid)) activeJid else rawJid
}
