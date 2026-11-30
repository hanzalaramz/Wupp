package com.wa.beastclient.domain.stealth

/**
 * How text is laid out inside the message bubbles and the message box of one chat.
 * [AUTO] follows each message's own first strong letter. The other two force a direction.
 * Bubbles themselves stay on their usual side of the screen.
 */
enum class ChatTextDirection(val code: String) {
    AUTO("auto"),
    RTL("rtl"),
    LTR("ltr");

    companion object {
        fun fromCode(code: String?): ChatTextDirection =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: AUTO
    }
}

private val PER_CHAT_TEXT_DIRECTION_REGEX = Regex(""""((?:[^"\\]|\\.)*)":\s*"([^"]*)"""")

/** Reads the saved per-chat map. Unknown or broken entries are skipped; AUTO entries are not kept. */
internal fun parsePerChatTextDirection(rawJson: String?): Map<String, ChatTextDirection> {
    if (rawJson.isNullOrBlank()) return emptyMap()
    return runCatching {
        val out = LinkedHashMap<String, ChatTextDirection>()
        PER_CHAT_TEXT_DIRECTION_REGEX.findAll(rawJson).forEach { match ->
            val jid = match.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
            val mode = ChatTextDirection.fromCode(match.groupValues[2])
            if (jid.isNotBlank() && mode != ChatTextDirection.AUTO) out[jid] = mode
        }
        out
    }.getOrDefault(emptyMap())
}

internal fun encodePerChatTextDirection(map: Map<String, ChatTextDirection>): String {
    val entries = map.filterValues { it != ChatTextDirection.AUTO }
    if (entries.isEmpty()) return ""
    return entries.entries.joinToString(separator = ",", prefix = "{", postfix = "}") { (jid, mode) ->
        val escaped = jid.replace("\\", "\\\\").replace("\"", "\\\"")
        "\"$escaped\":\"${mode.code}\""
    }
}
