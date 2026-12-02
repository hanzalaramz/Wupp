package com.wa.beastclient.core.links

import java.net.URI
import java.net.URLDecoder

/** What Wupp should do with a WhatsApp web link or `whatsapp://` URI (#138). */
sealed interface WhatsAppLink {
    /** Click-to-chat link: open (or start) the chat, prefilling [text] as a draft. */
    data class OpenChat(val jid: String, val text: String) : WhatsAppLink

    /** Text-only share link (`wa.me/?text=…`): let the user pick a chat to send it to. */
    data class ShareText(val text: String) : WhatsAppLink

    /** Group invites, channels, call links and business short links: Wupp can't do these yet. */
    data class HandOff(val url: String) : WhatsAppLink
}

object WhatsAppLinks {

    /** Hosts declared in the manifest. Keep the two lists in sync. */
    val HOSTS = setOf(
        "wa.me", "www.wa.me",
        "whatsapp.com", "www.whatsapp.com",
        "api.whatsapp.com", "chat.whatsapp.com", "call.whatsapp.com",
        "b.whatsapp.com", "v.whatsapp.com", "event.whatsapp.com"
    )

    fun parse(raw: String?): WhatsAppLink? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        val query = parseQuery(uri.rawQuery)

        if (scheme == "whatsapp") {
            // whatsapp://send?phone=…&text=…  (authority is "send")
            if (host != "send") return WhatsAppLink.HandOff(text)
            return chatOrShare(query["phone"], query["text"].orEmpty()) ?: WhatsAppLink.HandOff(text)
        }
        if (scheme != "https" && scheme != "http") return null
        if (host !in HOSTS) return null

        val path = uri.rawPath.orEmpty().trim('/')
        return when {
            host == "wa.me" || host == "www.wa.me" -> when {
                path.isEmpty() -> query["text"]?.takeIf { it.isNotBlank() }?.let { WhatsAppLink.ShareText(it) }
                path.all { it.isDigit() || it == '+' } -> chatOrShare(path, query["text"].orEmpty())
                else -> null // wa.me/message/…, wa.me/c/… need WhatsApp's servers to resolve
            } ?: WhatsAppLink.HandOff(text)

            path == "send" || path == "send/" -> chatOrShare(query["phone"], query["text"].orEmpty()) ?: WhatsAppLink.HandOff(text)

            else -> WhatsAppLink.HandOff(text)
        }
    }

    private fun chatOrShare(phone: String?, message: String): WhatsAppLink? {
        val digits = phone.orEmpty().filter { it.isDigit() }
        return when {
            digits.length in 7..15 -> WhatsAppLink.OpenChat("$digits@s.whatsapp.net", message)
            message.isNotBlank() -> WhatsAppLink.ShareText(message)
            else -> null
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = part.substring(0, idx).lowercase()
            val value = runCatching { URLDecoder.decode(part.substring(idx + 1), "UTF-8") }.getOrNull()
                ?: return@mapNotNull null
            key to value
        }.toMap()
    }
}
