package com.wa.beastclient.ui.search

import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.ui.searchNameRank
import java.util.Locale

/** What the chips under the search bar narrow a search to. */
enum class SearchFilter(val types: List<String>) {
    UNREAD(emptyList()),
    PHOTOS(listOf("IMAGE")),
    VIDEOS(listOf("VIDEO")),
    LINKS(emptyList()),
    GIFS(listOf("GIF")),
    AUDIO(listOf("AUDIO", "PTT")),
    DOCUMENTS(listOf("DOCUMENT")),
    POLLS(listOf("POLL"));

    /** Shown as a grid of pictures instead of a list. */
    val isGrid: Boolean get() = this == PHOTOS || this == VIDEOS || this == GIFS
}

data class SearchRequest(val query: String = "", val filter: SearchFilter? = null) {
    val isBlank: Boolean get() = query.isBlank() && filter == null
}

/** The same words in the three spellings the word index has to be asked for. "" where not needed. */
internal data class FtsQuery(val asTyped: String, val lower: String, val title: String)

/**
 * The words the message index would see in [query]. It breaks text at every ASCII character that
 * isn't a letter or a digit, so the same is done here and nothing typed can act as a search
 * command (quotes, a leading minus, OR).
 */
internal fun searchWords(query: String): List<String> =
    query.split(Regex("[\\x00-\\x2F\\x3A-\\x40\\x5B-\\x60\\x7B-\\x7F]+")).filter { it.isNotEmpty() }

/** Null when there's no word in [query]. One letter is enough, like in WhatsApp. */
internal fun buildFtsQuery(query: String, locale: Locale = Locale.getDefault()): FtsQuery? {
    val words = searchWords(query)
    if (words.isEmpty()) return null
    fun build(change: (String) -> String) = words.joinToString(" ") { change(asciiLower(it)) + "*" }
    val typed = build { it }
    val lower = build { it.lowercase(locale) }
    val title = build { w -> w.lowercase(locale).replaceFirstChar { it.titlecase(locale) }.let(::asciiLower) }
    return FtsQuery(
        asTyped = typed,
        lower = lower.takeIf { it != typed }.orEmpty(),
        title = title.takeIf { it != typed && it != lower }.orEmpty()
    )
}

/** Lower case for A to Z only, like the index does; also keeps OR and NOT from being commands. */
private fun asciiLower(text: String): String =
    String(CharArray(text.length) { i -> if (text[i] in 'A'..'Z') text[i] + 32 else text[i] })

/** One line of a message starting a little before the first match, and where the matches are in it. */
internal data class SearchSnippet(val text: String, val matches: List<IntRange>)

private const val SNIPPET_LEAD_CHARS = 24
private const val SNIPPET_MAX_CHARS = 200

internal fun searchSnippet(body: String, query: String): SearchSnippet {
    val flat = body.replace(Regex("\\s+"), " ").trim()
    val first = matchRanges(flat, query, limit = 1).firstOrNull()?.first ?: 0
    val cut = if (first <= SNIPPET_LEAD_CHARS + 8) {
        flat.take(SNIPPET_MAX_CHARS)
    } else {
        // Start at a whole word, so the line doesn't open with half of one.
        val from = first - SNIPPET_LEAD_CHARS
        val start = flat.indexOf(' ', from).let { if (it in from until first) it + 1 else from }
        "…" + flat.substring(start).take(SNIPPET_MAX_CHARS)
    }
    return SearchSnippet(cut, matchRanges(cut, query))
}

/** Where words of [text] start with one of the words typed. */
internal fun matchRanges(text: String, query: String, limit: Int = 20): List<IntRange> {
    val words = searchWords(query)
    if (words.isEmpty() || text.isEmpty()) return emptyList()
    val out = ArrayList<IntRange>()
    var i = 0
    while (i < text.length && out.size < limit) {
        val atWordStart = text[i].isLetterOrDigit() && (i == 0 || !text[i - 1].isLetterOrDigit())
        val hit = if (atWordStart) {
            words.filter { text.regionMatches(i, it, 0, it.length, ignoreCase = true) }.maxOfOrNull { it.length }
        } else {
            null
        }
        if (hit != null) {
            out += i until i + hit
            i += hit
        } else {
            i++
        }
    }
    return out
}

/**
 * Chats whose name or number matches, best first. Archived chats count, like in WhatsApp; the
 * filter picked on Home doesn't. Messages have their own section, so a chat isn't listed just for
 * its last message.
 */
internal fun searchHomeChats(
    chats: List<ChatEntity>,
    request: SearchRequest,
    hiddenJids: Set<String>,
    contactsByJid: Map<String, ContactEntity>,
    lidToPn: Map<String, String>
): List<ChatEntity> {
    if (request.isBlank) return emptyList()
    if (request.filter != null && request.filter != SearchFilter.UNREAD) return emptyList()
    val q = request.query.trim().lowercase()
    val digits = q.filter { it.isDigit() }.takeIf { it.length >= 3 && q.none { c -> c.isLetter() } }.orEmpty()
    return chats.asSequence()
        .filter { c ->
            !c.isCommunityParent && !c.jid.endsWith("@newsletter") && !c.jid.endsWith("@broadcast") &&
                !c.isPhantomEmptyDm() && !(c.name.startsWith("@") && c.lastMessagePreview.isBlank()) &&
                !isHiddenChat(c.jid, hiddenJids) &&
                (request.filter != SearchFilter.UNREAD || c.unreadCount > 0)
        }
        .mapNotNull { c ->
            val phoneJid = lidToPn[c.jid] ?: c.jid
            val saved = if (c.isGroup) null else {
                contactsByJid[ParticipantDisplayResolver.stripDevice(c.jid)]?.name
                    ?: contactsByJid[ParticipantDisplayResolver.stripDevice(phoneJid)]?.name
            }
            val rank = when {
                q.isEmpty() -> 0
                else -> minOf(
                    searchNameRank(c.name, "", q),
                    if (saved.isNullOrBlank()) NO_MATCH else searchNameRank(saved, "", q),
                    if (digits.isNotEmpty() && !c.isGroup && phoneJid.substringBefore("@").contains(digits)) 3 else NO_MATCH
                )
            }
            if (rank >= NO_MATCH) null else rank to c
        }
        .sortedWith(
            compareBy<Pair<Int, ChatEntity>> { it.first }
                .thenByDescending { it.second.isPinned }
                .thenByDescending { it.second.lastMessageTimestamp }
        )
        .map { it.second }
        .toList()
}

/** [searchNameRank]'s "the name doesn't match". */
private const val NO_MATCH = 4

internal fun isHiddenChat(jid: String, hiddenJids: Set<String>): Boolean =
    hiddenJids.isNotEmpty() && (jid in hiddenJids || jid.substringBefore("@").substringBefore(":") in hiddenJids)
