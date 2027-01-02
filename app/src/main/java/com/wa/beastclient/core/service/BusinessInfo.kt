package com.wa.beastclient.core.service

import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.bridge.whatsbridge.Whatsbridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** A chat with a business. */
data class BusinessInfo(
    /** WhatsApp checked it and shows a blue tick by its name. */
    val verified: Boolean,
    /** False for big businesses that only send messages; WhatsApp shows no call buttons for them. */
    val callable: Boolean
)

/** What the bridge saved about businesses, kept here so a chat opens with the right header. */
object BusinessInfoStore {
    private class Answer(val known: Boolean, val info: BusinessInfo?)

    private val cache = ConcurrentHashMap<String, BusinessInfo>()

    private val _changes = MutableStateFlow(0)

    /** Goes up when WhatsApp says a contact became a business or stopped being one. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun cached(jid: String): BusinessInfo? = cache[jid]

    /** The bridge has saved something new about these ids (one contact), so open screens read it again. */
    fun onChanged(vararg jids: String) {
        jids.forEach { cache.remove(it) }
        _changes.update { it + 1 }
    }

    /**
     * Reads what's saved on the phone. With [askIfNeeded], a chat that has business messages but
     * nothing saved (they arrived in an older version) is looked up once; the answer is kept.
     */
    suspend fun load(jid: String, askIfNeeded: Boolean, hasBusinessMessage: suspend () -> Boolean): BusinessInfo? {
        if (!jid.endsWith("@s.whatsapp.net") && !jid.endsWith("@lid")) return null
        var answer = read(jid, mayAsk = false) ?: return cached(jid)
        if (!answer.known && askIfNeeded && !StealthMatrixManager.config.value.offlineMode && hasBusinessMessage()) {
            answer = read(jid, mayAsk = true) ?: answer
        }
        remember(jid, answer.info)
        return answer.info
    }

    @VisibleForTesting
    internal fun remember(jid: String, info: BusinessInfo?) {
        if (info == null) cache.remove(jid) else cache[jid] = info
    }

    /** Null when the bridge isn't there. */
    private fun read(jid: String, mayAsk: Boolean): Answer? =
        runCatching { Whatsbridge.businessInfoJson(jid, mayAsk) }.getOrNull()?.let { json ->
            Answer(known = runCatching { JSONObject(json).optBoolean("known") }.getOrDefault(false), info = parse(json))
        }

    internal fun parse(json: String): BusinessInfo? {
        val o = runCatching { JSONObject(json) }.getOrNull()?.takeIf { it.optBoolean("business") } ?: return null
        return BusinessInfo(verified = o.optBoolean("verified"), callable = o.optBoolean("callable", true))
    }
}

/** The business behind this chat, or null for everyone else. */
@Composable
fun rememberBusinessInfo(jid: String, askIfNeeded: Boolean = false): BusinessInfo? =
    rememberBusinessInfoState(jid, askIfNeeded).value

/** [rememberBusinessInfo] as a state, so only what shows it is redrawn when it arrives. */
@Composable
fun rememberBusinessInfoState(jid: String, askIfNeeded: Boolean = false): State<BusinessInfo?> {
    val context = LocalContext.current.applicationContext
    return produceState(BusinessInfoStore.cached(jid), jid, askIfNeeded) {
        BusinessInfoStore.changes.collectLatest {
            value = BusinessInfoStore.cached(jid)
            value = withContext(Dispatchers.IO) {
                BusinessInfoStore.load(jid, askIfNeeded) {
                    runCatching { WaUiDatabase.getInstance(context).waDao().hasRecentBusinessMessage(jid) }.getOrDefault(false)
                }
            }
        }
    }
}
