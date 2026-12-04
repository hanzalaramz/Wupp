package com.wa.beastclient.ui.components

/** Messages with up to this many emoji (and nothing else) are drawn big, like WhatsApp. */
internal const val JUMBO_EMOJI_MAX = 3

/**
 * How many emoji [text] holds when it is only emoji (spaces and line breaks allowed),
 * or 0 when it has any other character or more than [max] emoji.
 *
 * One emoji is one visible glyph: 👍🏽, 👨‍👩‍👧, 🇸🇦, 1️⃣ and ❤️ each count once.
 */
internal fun jumboEmojiCount(text: String, max: Int = JUMBO_EMOJI_MAX): Int {
    if (text.isBlank() || text.length > max * 32) return 0
    var count = 0
    var i = 0
    val n = text.length
    while (i < n) {
        val cp = text.codePointAt(i)
        if (Character.isWhitespace(cp)) {
            i += Character.charCount(cp)
            continue
        }
        when {
            // Keycaps: 0-9, # or *, an optional variation selector, then U+20E3.
            cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code -> {
                var j = i + 1
                if (j < n && text[j] == '️') j++
                if (j >= n || text[j] != '⃣') return 0
                i = j + 1
            }
            // Flags are two regional indicators.
            isRegionalIndicator(cp) -> {
                val next = i + Character.charCount(cp)
                if (next >= n || !isRegionalIndicator(text.codePointAt(next))) return 0
                i = next + Character.charCount(text.codePointAt(next))
            }
            isEmojiBase(cp) -> i += Character.charCount(cp)
            else -> return 0
        }
        // Skin tones, variation selectors, subdivision-flag tags and ZWJ joins stay part of this emoji.
        while (i < n) {
            val next = text.codePointAt(i)
            when {
                next == 0xFE0F || next == 0xFE0E || next == 0x20E3 ||
                    next in 0x1F3FB..0x1F3FF || next in 0xE0020..0xE007F -> i += Character.charCount(next)
                next == 0x200D -> {
                    val joined = i + 1
                    if (joined >= n || !isEmojiBase(text.codePointAt(joined))) return 0
                    i = joined + Character.charCount(text.codePointAt(joined))
                }
                else -> break
            }
        }
        count++
        if (count > max) return 0
    }
    return count
}

/**
 * Where the emoji sit in [text], as char ranges (end exclusive), so a chosen emoji font can be
 * applied to just those characters (#497). Same grammar as [jumboEmojiCount]. Symbols below
 * U+1F000 (© ™ ↔ ☀ ❤ …) only count when an emoji selector (U+FE0F) follows; without it they're
 * text symbols and keep the text font.
 */
internal fun emojiRanges(text: String): List<IntRange> {
    if (text.isEmpty()) return emptyList()
    val ranges = ArrayList<IntRange>()
    val n = text.length
    var i = 0
    while (i < n) {
        val start = i
        val cp = text.codePointAt(i)
        val next = i + Character.charCount(cp)
        var end = when {
            (cp in '0'.code..'9'.code || cp == '#'.code || cp == '*'.code) -> {
                var j = next
                if (j < n && text[j] == '️') j++
                if (j < n && text[j] == '⃣') j + 1 else -1
            }
            isRegionalIndicator(cp) ->
                if (next < n && isRegionalIndicator(text.codePointAt(next))) {
                    next + Character.charCount(text.codePointAt(next))
                } else {
                    -1
                }
            isEmojiBase(cp) && (cp >= 0x1F000 || (next < n && text[next] == '️')) -> next
            else -> -1
        }
        if (end < 0) {
            i = next
            continue
        }
        while (end < n) {
            val mod = text.codePointAt(end)
            when {
                mod == 0xFE0F || mod == 0x20E3 || mod in 0x1F3FB..0x1F3FF || mod in 0xE0020..0xE007F ->
                    end += Character.charCount(mod)
                mod == 0x200D && end + 1 < n && isEmojiBase(text.codePointAt(end + 1)) ->
                    end += 1 + Character.charCount(text.codePointAt(end + 1))
                else -> break
            }
        }
        val last = ranges.lastOrNull()
        if (last != null && last.last + 1 == start) ranges[ranges.size - 1] = last.first until end
        else ranges.add(start until end)
        i = end
    }
    return ranges
}

private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

private fun isEmojiBase(cp: Int): Boolean = when (cp) {
    in 0x1F000..0x1FAFF -> !isRegionalIndicator(cp) && cp !in 0x1F3FB..0x1F3FF
    in 0x2600..0x27BF, // Misc symbols and dingbats: ☀ ❤ ✅ ✈
    in 0x2300..0x23FF, // ⌚ ⏰ ⏳
    in 0x2B00..0x2BFF, // ⭐ ⬛ ⬆
    in 0x2190..0x21FF, // ↔ ↩
    in 0x25AA..0x25FE, // ▶ ◀ ◻
    in 0x2934..0x2935 -> true
    0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x24C2,
    0x3030, 0x303D, 0x3297, 0x3299 -> true
    else -> false
}

/** Font size in sp for a message of [count] big emoji, before the chat font scale. */
internal fun jumboEmojiFontSizeSp(count: Int): Float = when (count) {
    1 -> 48f
    2 -> 40f
    else -> 34f
}

/** [this] with [family] on every emoji (#497); unchanged when no emoji style is picked. */
internal fun androidx.compose.ui.text.AnnotatedString.withEmojiFont(
    family: androidx.compose.ui.text.font.FontFamily?
): androidx.compose.ui.text.AnnotatedString {
    if (family == null) return this
    val ranges = emojiRanges(text)
    if (ranges.isEmpty()) return this
    val source = this
    return androidx.compose.ui.text.buildAnnotatedString {
        append(source)
        val style = androidx.compose.ui.text.SpanStyle(fontFamily = family)
        ranges.forEach { addStyle(style, it.first, it.last + 1) }
    }
}
