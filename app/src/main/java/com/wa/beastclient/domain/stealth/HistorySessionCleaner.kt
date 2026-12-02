package com.wa.beastclient.domain.stealth

import android.content.Context
import android.util.Log
import com.wa.beastclient.core.service.WaRealtimeService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * "Clear history when I close Wupp" (#272).
 *
 * Wupp notes the time its screen was last closed. The next time it is opened fresh (after you
 * backed out, swiped it away, or the phone restarted), everything Message History logged up to
 * that time is cleared. Things deleted or edited while Wupp was closed stay for that one visit,
 * so you always get one chance to see them. Turning the screen or switching apps for a moment
 * does not count as closing.
 */
object HistorySessionCleaner {
    private const val PREFS = "wupp_history_session"
    private const val KEY_LAST_UI_STOP_MS = "last_ui_stop_ms"

    /** Called whenever Wupp's screen goes out of view. */
    fun markUiStopped(context: Context, nowMs: Long = System.currentTimeMillis()) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_LAST_UI_STOP_MS, nowMs).apply()
    }

    /** The cutoff to clear up to, or 0 when there is nothing to do. */
    internal fun cutoffFor(enabled: Boolean, freshStart: Boolean, lastUiStopMs: Long, nowMs: Long): Long =
        if (enabled && freshStart && lastUiStopMs in 1..nowMs) lastUiStopMs else 0L

    /** Called when Wupp's main screen is created. [freshStart] is false for rotations and the like. */
    fun onUiCreated(context: Context, freshStart: Boolean, scope: CoroutineScope) {
        val appCtx = context.applicationContext
        StealthMatrixManager.init(appCtx)
        val lastStop = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_UI_STOP_MS, 0L)
        val cutoff = cutoffFor(
            enabled = StealthMatrixManager.config.value.historyClearOnClose,
            freshStart = freshStart,
            lastUiStopMs = lastStop,
            nowMs = System.currentTimeMillis()
        )
        if (cutoff <= 0L) return
        scope.launch(Dispatchers.IO) {
            runCatching { WaRealtimeService.clearHistoryLoggedBefore(appCtx, cutoff) }
                .onSuccess { removed -> if (removed > 0) Log.i("HistorySessionCleaner", "Cleared $removed history entries") }
                .onFailure { Log.w("HistorySessionCleaner", "Clearing history failed", it) }
        }
    }
}
