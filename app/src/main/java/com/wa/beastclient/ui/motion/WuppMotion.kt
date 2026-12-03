package com.wa.beastclient.ui.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/**
 * Screen-to-screen motion, kept short and plain like a stock Android app:
 * the new screen slides in from the side over the old one, the old one shifts
 * back a little, and nothing bounces, scales or fades.
 *
 * No fade on purpose: fading a screen that has live glass blur makes the phone
 * draw it twice per frame, which is what made opening chats stutter on slower phones.
 */
object WuppMotion {

    /** How long a screen change takes. */
    const val SCREEN_MS = 280

    /** Quick start, long gentle stop (no overshoot). */
    val ScreenEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** The screen underneath moves this fraction of its width. */
    const val PARALLAX_FRACTION = 0.25f

    /** Reduced motion: a short cross-fade instead of sliding. */
    const val REDUCED_FADE_MS = 150

    fun <T> screenSpec(): FiniteAnimationSpec<T> = tween(SCREEN_MS, easing = ScreenEasing)

    private val screenOffsetSpec: FiniteAnimationSpec<IntOffset> = tween(SCREEN_MS, easing = ScreenEasing)

    /**
     * Where the new screen starts when opening it: off the trailing edge
     * (right in left-to-right languages, left in Arabic).
     */
    fun pushEnterOffset(fullWidth: Int, isRtl: Boolean): Int = if (isRtl) -fullWidth else fullWidth

    /** Where the old screen ends up when a new one opens over it. */
    fun pushExitOffset(fullWidth: Int, isRtl: Boolean): Int =
        (if (isRtl) fullWidth else -fullWidth).times(PARALLAX_FRACTION).toInt()

    /** Opening a screen. */
    fun push(isRtl: Boolean, reducedMotion: Boolean): ContentTransform =
        if (reducedMotion) {
            fadeIn(tween(REDUCED_FADE_MS)) togetherWith fadeOut(tween(REDUCED_FADE_MS))
        } else {
            slideInHorizontally(screenOffsetSpec) { w -> pushEnterOffset(w, isRtl) } togetherWith
                slideOutHorizontally(screenOffsetSpec) { w -> pushExitOffset(w, isRtl) }
        }

    /** Going back: the reverse of [push]. Also used while the back gesture is dragged. */
    fun pop(isRtl: Boolean, reducedMotion: Boolean): ContentTransform =
        if (reducedMotion) {
            fadeIn(tween(REDUCED_FADE_MS)) togetherWith fadeOut(tween(REDUCED_FADE_MS))
        } else {
            slideInHorizontally(screenOffsetSpec) { w -> pushExitOffset(w, isRtl) } togetherWith
                slideOutHorizontally(screenOffsetSpec) { w -> pushEnterOffset(w, isRtl) }
        }
}
