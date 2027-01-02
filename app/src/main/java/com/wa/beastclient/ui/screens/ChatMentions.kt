package com.wa.beastclient.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize

internal data class ActiveMentionQuery(
    val startIndex: Int,
    val query: String
)

internal fun extractActiveMentionQuery(text: String, cursorIndex: Int): ActiveMentionQuery? {
    val safeCursor = cursorIndex.coerceIn(0, text.length)
    var i = safeCursor - 1
    while (i >= 0) {
        val ch = text[i]
        if (ch == '\n') return null
        if (ch == '@') {
            val prevOk = i == 0 || text[i - 1].isWhitespace()
            if (!prevOk) return null
            val q = text.substring(i + 1, safeCursor)
            return if (q.length <= 30) ActiveMentionQuery(i, q) else null
        }
        if (safeCursor - i > 32) return null
        i--
    }
    return null
}

/** What the "all" row puts in the message: WhatsApp's own "@all" token (#766). */
internal const val MENTION_ALL_TOKEN = "all"
/** Sizes measured from WhatsApp's list: 40dp pictures in 56dp rows. */
internal val MENTION_ROW_AVATAR = 40.dp
internal val MENTION_ALL_ICON = 24.dp
/** About five and a half rows, as in WhatsApp; the rest scroll. */
internal val MENTION_LIST_MAX_HEIGHT = 320.dp

/** One person in the @mention list. */
internal data class MentionCandidate(
    val jid: String,
    val display: String,
    val phone: String,
    val about: String
)

/** A to Z, ignoring case; entries that are only a number come after named people. */
internal val mentionCandidateOrder: Comparator<MentionCandidate> = compareBy<MentionCandidate>(
    { m -> m.display.none { it.isLetter() } },
    { m -> m.display.lowercase() }
).thenBy { it.jid }

/** One row of the @mention list: picture or icon, name, and a line under it (About, number). */
@Composable
internal fun MentionPickerRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = WuppTextSize.BodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

internal fun applyMentionSelection(
    text: String,
    startIndex: Int,
    cursorIndex: Int,
    displayName: String
): Pair<String, Int> {
    val safeStart = startIndex.coerceIn(0, text.length)
    val safeEnd = cursorIndex.coerceIn(safeStart, text.length)
    val insertion = "@${displayName.trim()} "
    val updated = buildString {
        append(text.substring(0, safeStart))
        append(insertion)
        append(text.substring(safeEnd))
    }
    return updated to (safeStart + insertion.length)
}

/** `@Name` tokens to color in the message box: the people picked from the list, and "@all" where allowed. */
internal fun composerMentionTokens(picked: Collection<String>, allowMentionAll: Boolean): List<String> {
    val tokens = picked.map { it.trim() }.filter { it.length > 1 }.toMutableList()
    if (allowMentionAll) tokens += "@$MENTION_ALL_TOKEN"
    return tokens.distinct().sortedByDescending { it.length }
}

internal fun buildOutboundMentionPayload(
    text: String,
    selectedMentions: Map<String, String>
): Pair<String, String> {
    if (selectedMentions.isEmpty() || !text.contains('@')) return text to ""
    var wireText = text
    val mentionedJids = linkedSetOf<String>()
    // Longest name first, and only where no letter or digit follows, so "@Ali" never eats the
    // start of "@Alina" and "@John" never cuts "@John Smith" short (#724).
    val ordered = selectedMentions.entries
        .map { (token, jid) -> token.trim() to jid.trim() }
        .filter { (token, jid) -> token.length > 1 && jid.isNotBlank() }
        .sortedByDescending { (token, _) -> token.length }
    for ((token, jid) in ordered) {
        val bareUser = jid.substringBefore("@").substringBefore(":")
        if (bareUser.isBlank()) continue
        val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(token)}(?![\p{L}\p{N}])""")
        if (!pattern.containsMatchIn(wireText)) continue
        wireText = pattern.replace(wireText) { "@$bareUser" }
        mentionedJids.add(jid)
    }
    return wireText to mentionedJids.joinToString(",")
}
