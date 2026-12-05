package com.wa.beastclient.core.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Saves Meta AI's answer while it is being typed (#415, #473).
 *
 * Meta AI sends its answer as a quick run of edits, each with the whole text so far. Saving
 * every one made the chat redraw the long bubble many times a second. This keeps the newest
 * text in memory and saves it at most once every [intervalMs]; the last step is saved at once.
 * A step that would make the text shorter (an older step arriving late) is skipped, so the
 * answer never jumps back while it grows.
 *
 * Only local work: nothing here talks to WhatsApp.
 */
internal class BotAnswerStream(
    private val scope: CoroutineScope,
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val now: () -> Long,
    private val save: suspend (messageId: String, text: String) -> Unit
) {
    private val mutex = Mutex()
    private val shown = HashMap<String, String>()
    private val pending = HashMap<String, String>()
    private val lastSaveAt = HashMap<String, Long>()
    private val flushJobs = HashMap<String, Job>()

    /** A step of the answer. [final] is Meta AI's last step, or an edit with no step marked. */
    suspend fun offer(messageId: String, text: String, final: Boolean) {
        if (messageId.isBlank()) return
        mutex.withLock {
            val newest = pending[messageId] ?: shown[messageId]
            if (!final && newest != null && isStaleStep(newest, text)) return
            if (final) {
                flushJobs.remove(messageId)?.cancel()
                pending.remove(messageId)
                save(messageId, text)
                forget(messageId)
                return
            }
            val since = now() - (lastSaveAt[messageId] ?: Long.MIN_VALUE / 2)
            if (since >= intervalMs && flushJobs[messageId] == null) {
                saveLocked(messageId, text)
                return
            }
            pending[messageId] = text
            if (flushJobs[messageId] == null) {
                val wait = (intervalMs - since).coerceIn(0L, intervalMs)
                flushJobs[messageId] = scope.launch {
                    delay(wait)
                    flush(messageId)
                }
            }
        }
    }

    private suspend fun flush(messageId: String) {
        mutex.withLock {
            flushJobs.remove(messageId)
            val text = pending.remove(messageId) ?: return
            saveLocked(messageId, text)
        }
    }

    private suspend fun saveLocked(messageId: String, text: String) {
        save(messageId, text)
        shown[messageId] = text
        lastSaveAt[messageId] = now()
        if (shown.size > MAX_TRACKED) {
            shown.keys.filter { it != messageId && it !in pending }.forEach(::forget)
        }
    }

    private fun forget(messageId: String) {
        shown.remove(messageId)
        lastSaveAt.remove(messageId)
    }

    internal companion object {
        const val DEFAULT_INTERVAL_MS = 120L
        private const val MAX_TRACKED = 16

        /** True when [next] is an older, shorter copy of the text already kept. */
        fun isStaleStep(current: String, next: String): Boolean =
            next.length < current.length && current.startsWith(next)
    }
}
