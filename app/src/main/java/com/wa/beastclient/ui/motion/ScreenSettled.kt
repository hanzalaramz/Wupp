package com.wa.beastclient.ui.motion

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Transition
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Answers "has this screen finished sliding in?". Work the user can't see yet
 * (decoding photos, reading ahead) waits for it, so the slide gets the phone's
 * full attention and doesn't stutter halfway.
 *
 * Screens shown without a slide (tests, previews, dialogs) are always settled.
 */
val LocalScreenSettled = compositionLocalOf<() -> Boolean> { { true } }

/** Max wait, so nothing stays blank if a slide is cut short or never reports done. */
const val SCREEN_SETTLE_TIMEOUT_MS = 1_000L

/** Settled = fully on screen and not on its way out. */
fun Transition<EnterExitState>.isSettledOnScreen(): Boolean =
    currentState == EnterExitState.Visible && targetState == EnterExitState.Visible

/** Suspends until [settled] is true (or [SCREEN_SETTLE_TIMEOUT_MS] passes). Returns at once when already settled. */
suspend fun awaitScreenSettled(settled: () -> Boolean) {
    if (settled()) return
    withTimeoutOrNull(SCREEN_SETTLE_TIMEOUT_MS) {
        snapshotFlow { settled() }.first { it }
    }
}
