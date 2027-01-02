package com.wa.beastclient.core.service

import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/**
 * Decides when an open chat asks WhatsApp for its contact's online and last seen: at most once per
 * contact every 10 minutes, and never twice within a minute, even after a reconnect.
 *
 * A request that couldn't go out (we weren't online yet) doesn't count, and is tried again shortly.
 * It used to count, so the chat then stayed without a last seen (#842).
 *
 * @param now a clock that never goes back, in milliseconds.
 * @param send asks for one contact; false when nothing was sent.
 */
internal class LastSeenRequests(private val now: () -> Long, private val send: suspend (String) -> Boolean) {
    /** Asked on this connection. The server forgets these when the connection drops. */
    private val askedAt = ConcurrentHashMap<String, Long>()

    /** Last real send per contact. Survives reconnects so a shaky network can't repeat it fast. */
    private val sentAt = ConcurrentHashMap<String, Long>()

    /** Runs while the chat is open; closing it cancels the wait. [allowed] is checked before each try. */
    suspend fun ask(jid: String, allowed: () -> Boolean) {
        repeat(MAX_TRIES) {
            while (true) {
                if (!allowed() || askedAt[jid]?.let { now() - it < REPEAT_MS } == true) return
                val wait = sentAt[jid]?.let { MIN_GAP_MS - (now() - it) } ?: 0L
                if (wait <= 0L) break
                delay(wait)
            }
            val at = now()
            val previous = sentAt.put(jid, at)
            askedAt[jid] = at
            var sent = false
            try {
                sent = send(jid)
            } finally {
                if (!sent) {
                    askedAt.remove(jid, at)
                    if (previous == null) sentAt.remove(jid, at) else sentAt.replace(jid, at, previous)
                }
            }
            if (sent) {
                if (sentAt.size > 500) sentAt.entries.removeIf { at - it.value > REPEAT_MS }
                return
            }
            delay(RETRY_MS)
        }
    }

    /** A new connection: open chats ask again. */
    fun onReconnected() = askedAt.clear()

    companion object {
        const val REPEAT_MS = 10 * 60_000L
        const val MIN_GAP_MS = 60_000L
        const val RETRY_MS = 3_000L
        const val MAX_TRIES = 4
    }
}
