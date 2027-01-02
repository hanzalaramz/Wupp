package com.wa.beastclient.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/*
 * Hold the mic to record, like WhatsApp (Part D4.6, K6-K8):
 * - hold: recording starts, the mic grows under your finger, a lock pill rises above it
 * - let go: the voice message is sent
 * - slide toward the start edge: cancelled (the recording is thrown away)
 * - slide up: locked, so you can let go and keep talking (the hands-free card takes over)
 * - a quick tap only shows "Hold to record, release to send"
 */

/** How long the finger has to stay down before recording starts. Shorter is a tap. */
internal const val VOICE_HOLD_START_MS = 180L

/** A hold shorter than this is thrown away instead of sent, with the tip shown. */
internal const val VOICE_HOLD_MIN_SEND_MS = 700L

/** How long the "Hold to record" tip stays up after a tap. */
internal const val VOICE_HOLD_TIP_MS = 1_800L

/** How far you slide up to lock the recording. */
internal val VoiceHoldLockDistance: Dp = 80.dp

/** What a drag during a hold has done so far. */
internal enum class VoiceHoldDrag { NONE, CANCEL, LOCK }

/** How a hold ended. */
internal enum class VoiceHoldEnd {
    /** The finger came up: send it (if it was long enough). */
    RELEASE,
    /** Slid toward the start edge far enough: throw it away. */
    CANCEL,
    /** Slid up far enough: keep recording hands-free. */
    LOCK,
    /** Something got in the way mid-hold (the chat closed, a call came in): keep it, paused. */
    ABORT
}

/** Distance slid toward the start edge (left, or right in right-to-left languages), never negative. */
internal fun voiceHoldStartwardPx(dx: Float, isRtl: Boolean): Float = if (isRtl) max(0f, dx) else max(0f, -dx)

/** Distance slid up, never negative. */
internal fun voiceHoldUpwardPx(dy: Float): Float = max(0f, -dy)

/** Slide-to-cancel distance: about a third of the screen, kept between 100 and 180 dp. */
internal fun voiceHoldCancelDistancePx(screenWidthPx: Float, density: Float): Float =
    (screenWidthPx * 0.35f).coerceIn(100f * density, 180f * density)

/**
 * Lock wins when you've slid up more than sideways; cancel needs the full sideways distance.
 * Only one can happen, so a diagonal slide can't both lock and cancel.
 */
internal fun resolveVoiceHoldDrag(dx: Float, dy: Float, isRtl: Boolean, cancelPx: Float, lockPx: Float): VoiceHoldDrag {
    val up = voiceHoldUpwardPx(dy)
    val side = voiceHoldStartwardPx(dx, isRtl)
    return when {
        up >= lockPx && up >= side -> VoiceHoldDrag.LOCK
        side >= cancelPx -> VoiceHoldDrag.CANCEL
        up >= lockPx -> VoiceHoldDrag.LOCK
        else -> VoiceHoldDrag.NONE
    }
}

/** A hold this long gets sent; anything shorter was probably a slip. */
internal fun shouldSendHeldVoice(heldMs: Long): Boolean = heldMs >= VOICE_HOLD_MIN_SEND_MS

/** What the screen does at each step of a hold. Built fresh each composition, so it never goes stale. */
internal class VoiceHoldHandlers(
    /** A quick tap. */
    val onTap: () -> Unit,
    /** The hold began. Return false if recording couldn't start (no mic permission, a guard dialog). */
    val onHoldStart: () -> Boolean,
    /** The hold ended; [heldMs] is how long recording ran. */
    val onHoldEnd: (end: VoiceHoldEnd, heldMs: Long) -> Unit
)

/** Where the finger is during a hold, and whether the tip is up. */
@Stable
internal class VoiceHoldState {
    /** The finger is down and recording. */
    var holding by mutableStateOf(false)
        private set

    /**
     * Let go or cancelled, and the recording is stopping. Keeps the hands-free card from
     * flashing for a frame while the "recording" flag catches up.
     */
    var settling by mutableStateOf(false)

    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    var tipVisible by mutableStateOf(false)
    internal var startedAtMs: Long = 0L
        private set

    /** How the last hold ended, while its closing motion still plays. */
    var end by mutableStateOf<VoiceHoldEnd?>(null)
        private set

    /** How far the finger had moved at the end: the mic glides back from there. */
    internal var endDx = 0f
        private set
    internal var endDy = 0f
        private set

    /** 0 = the normal message bar, 1 = the big mic and "Slide to cancel". */
    internal val presence = Animatable(0f)

    /** 0 to 1 through throwing the red mic in the bin. */
    internal val toss = Animatable(0f)

    /** Where the red mic and the mic button are, so one can be drawn from the other. */
    internal var redMicAt = Offset.Unspecified
    internal var buttonAt = Offset.Unspecified

    val isTossing: Boolean by derivedStateOf { end == VoiceHoldEnd.CANCEL && toss.value < 1f }

    /** True from the moment you hold until everything is back in its place. */
    val isOnScreen: Boolean by derivedStateOf { holding || presence.value > 0f || isTossing }

    /** How much of the message bar is covered. Stays covered until the bin is gone. */
    fun cover(): Float =
        if (isTossing) ((1f - toss.value) / TOSS_LEAVES).coerceIn(0f, 1f) else presence.value.coerceIn(0f, 1f)

    fun begin(nowMs: Long) {
        holding = true
        settling = false
        end = null
        dx = 0f
        dy = 0f
        startedAtMs = nowMs
    }

    fun finish(keepsRecording: Boolean, how: VoiceHoldEnd = VoiceHoldEnd.RELEASE) {
        endDx = dx
        endDy = dy
        end = how
        holding = false
        settling = !keepsRecording
        dx = 0f
        dy = 0f
    }
}

/**
 * The mic's touch handling: tap, hold, slide to cancel, slide up to lock. Pointer positions are
 * physical pixels, so [isRtl] flips which way "toward the start" is.
 */
internal fun Modifier.voiceHoldGesture(
    state: VoiceHoldState,
    enabled: Boolean,
    isRtl: Boolean,
    cancelDistancePx: Float,
    lockDistancePx: Float,
    interactionSource: MutableInteractionSource,
    handlers: () -> VoiceHoldHandlers
): Modifier = if (!enabled) this else pointerInput(state, isRtl, cancelDistancePx, lockDistancePx) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        val press = PressInteraction.Press(down.position)
        interactionSource.tryEmit(press)

        // A quick tap, or the start of a hold.
        var tapped = false
        var lost = false
        withTimeoutOrNull(VOICE_HOLD_START_MS) {
            while (!tapped && !lost) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                when {
                    change == null -> lost = true
                    change.changedToUp() -> {
                        change.consume()
                        tapped = true
                    }
                    else -> change.consume()
                }
            }
        }
        if (tapped || lost) {
            interactionSource.tryEmit(PressInteraction.Release(press))
            if (tapped) handlers().onTap()
            return@awaitEachGesture
        }

        state.begin(System.currentTimeMillis())
        if (!handlers().onHoldStart()) {
            state.finish(keepsRecording = false)
            state.settling = false
            interactionSource.tryEmit(PressInteraction.Release(press))
            return@awaitEachGesture
        }

        var end = VoiceHoldEnd.RELEASE
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change != null && !change.pressed && change.isConsumed) {
                    // Android took the touch away; the finger didn't let go. That must not send it.
                    end = VoiceHoldEnd.ABORT
                    break
                }
                if (change == null || change.changedToUp() || !change.pressed) {
                    change?.consume()
                    end = VoiceHoldEnd.RELEASE
                    break
                }
                change.consume()
                val delta = change.position - down.position
                state.dx = delta.x
                state.dy = delta.y
                when (resolveVoiceHoldDrag(delta.x, delta.y, isRtl, cancelDistancePx, lockDistancePx)) {
                    VoiceHoldDrag.CANCEL -> {
                        end = VoiceHoldEnd.CANCEL
                        break
                    }
                    VoiceHoldDrag.LOCK -> {
                        end = VoiceHoldEnd.LOCK
                        break
                    }
                    VoiceHoldDrag.NONE -> Unit
                }
            }
        } catch (e: CancellationException) {
            end = VoiceHoldEnd.ABORT
            throw e
        } finally {
            val heldMs = System.currentTimeMillis() - state.startedAtMs
            state.finish(
                keepsRecording = end == VoiceHoldEnd.LOCK || (end == VoiceHoldEnd.ABORT && shouldSendHeldVoice(heldMs)),
                how = end
            )
            interactionSource.tryEmit(PressInteraction.Release(press))
            handlers().onHoldEnd(end, heldMs)
        }
    }
}

/** The last part of the toss, when the bin sinks away and the message field comes back. */
private const val TOSS_LEAVES = 0.22f

/** The mic is in the air until here, then the bin has it. */
private const val TOSS_LANDS = 0.56f

/** Runs the motion of a hold: growing in, gliding back, and the mic going in the bin. */
@Composable
internal fun VoiceHoldMotion(state: VoiceHoldState, reducedMotion: Boolean) {
    LaunchedEffect(state, state.holding) {
        if (state.holding) {
            state.toss.snapTo(0f)
            if (reducedMotion) state.presence.snapTo(1f) else state.presence.animateTo(1f, WuppMotion.springPop())
            return@LaunchedEffect
        }
        if (state.end == null) return@LaunchedEffect
        if (reducedMotion) {
            state.toss.snapTo(1f)
            state.presence.snapTo(0f)
            return@LaunchedEffect
        }
        if (state.end == VoiceHoldEnd.CANCEL) {
            launch { state.toss.animateTo(1f, tween(durationMillis = WuppMotion.VOICE_TOSS_MS, easing = LinearEasing)) }
        }
        state.presence.animateTo(0f, WuppMotion.move(WuppMotion.MEDIUM_MS))
    }
}

/** The red mic flying into a bin. Drawn from the mic button, so the message field can't cut it off. */
@Composable
private fun VoiceHoldToss(state: VoiceHoldState) {
    val colors = LocalWaColors.current
    val density = LocalDensity.current
    val jumpPx = with(density) { 64.dp.toPx() }
    val stepPx = with(density) { 14.dp.toPx() }
    fun GraphicsLayerScope.toField() {
        if (state.redMicAt.isSpecified && state.buttonAt.isSpecified) {
            translationX = state.redMicAt.x - state.buttonAt.x
            translationY = state.redMicAt.y - state.buttonAt.y
        }
    }
    Icon(
        imageVector = Icons.Rounded.Delete,
        contentDescription = null,
        tint = colors.textSecondary,
        modifier = Modifier.requiredSize(24.dp).graphicsLayer {
            toField()
            val t = state.toss.value
            val comes = (t / 0.3f).coerceIn(0f, 1f)
            val goes = ((t - (1f - TOSS_LEAVES)) / TOSS_LEAVES).coerceIn(0f, 1f)
            // A little squeeze as the mic lands in it.
            val hit = ((t - TOSS_LANDS) / 0.16f).coerceIn(0f, 1f)
            val squeeze = sin(hit * PI).toFloat() * 0.18f
            alpha = comes * (1f - goes)
            translationY += stepPx * ((1f - comes) + goes)
            scaleX = 1f + squeeze
            scaleY = 1f - squeeze
        }
    )
    Icon(
        imageVector = Icons.Rounded.Mic,
        contentDescription = null,
        tint = colors.antiDeleteRed,
        modifier = Modifier.requiredSize(22.dp).graphicsLayer {
            toField()
            val t = (state.toss.value / TOSS_LANDS).coerceIn(0f, 1f)
            // Thrown up, turning over, and down into the bin.
            translationY -= jumpPx * 4f * t * (1f - t)
            rotationZ = 360f * t
            val small = 1f - 0.45f * ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
            scaleX = small
            scaleY = small
            alpha = ((1f - t) / 0.08f).coerceIn(0f, 1f)
        }
    )
}

/**
 * Covers the message field while you hold: blinking mic, timer, and "Slide to cancel" that drifts
 * toward the start edge with your finger and fades as you get close to cancelling.
 */
@Composable
internal fun VoiceHoldStrip(
    state: VoiceHoldState,
    elapsedSec: Int,
    isRtl: Boolean,
    cancelDistancePx: Float,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaColors.current
    val loops = rememberInfiniteTransition(label = "voice_hold_strip")
    val dotAlpha by loops.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = WuppMotion.RECORDING_DOT_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_hold_dot"
    )
    val nudge by loops.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = WuppMotion.HINT_LOOP_MS, easing = WuppMotion.StandardEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_hold_nudge"
    )
    val nudgePx = with(LocalDensity.current) { 6.dp.toPx() }
    // -1 moves toward the start edge in physical pixels.
    val startward = if (isRtl) 1f else -1f
    val enterPx = with(LocalDensity.current) { 28.dp.toPx() }
    // Stays as it was while it fades out: the recording itself is already over by then.
    val shownSec = remember { intArrayOf(0) }
    if (state.holding) shownSec[0] = elapsedSec
    Row(
        modifier = Modifier.graphicsLayer { alpha = state.cover() }.then(modifier).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = null,
            tint = colors.antiDeleteRed,
            modifier = Modifier
                .size(22.dp)
                .onGloballyPositioned { state.redMicAt = it.boundsInRoot().center }
                .graphicsLayer { alpha = if (state.isTossing) 0f else dotAlpha }
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "%d:%02d".format(shownSec[0] / 60, shownSec[0] % 60),
            color = colors.textPrimary,
            style = TextStyle(fontSize = WuppTextSize.TitleLarge, fontFeatureSettings = "tnum"),
            modifier = Modifier.graphicsLayer { if (state.end == VoiceHoldEnd.CANCEL) alpha = state.presence.value.coerceIn(0f, 1f) }
        )
        Spacer(modifier = Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                val dx = if (state.holding) state.dx else state.endDx
                val progress = (voiceHoldStartwardPx(dx, isRtl) / cancelDistancePx).coerceIn(0f, 1f)
                val presence = state.presence.value.coerceIn(0f, 1f)
                alpha = (1f - progress) * presence
                // Slides in from the mic, then follows your finger.
                translationX = startward * (
                    progress * cancelDistancePx * 0.5f + nudge * nudgePx * (1f - progress) - (1f - presence) * enterPx
                )
            }
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.voice_hold_slide_to_cancel),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
    }
}

/**
 * Drawn inside the mic button while you hold, spilling outside it: the big mic that follows your
 * finger, and the lock pill above it. Takes no room of its own, so nothing else moves.
 */
@Composable
internal fun VoiceHoldMicOverlay(
    state: VoiceHoldState,
    isRtl: Boolean,
    cancelDistancePx: Float,
    lockDistancePx: Float,
    /** The size and icon size of the mic button this grows out of and shrinks back into. */
    buttonSize: Dp,
    buttonIconSize: Dp
) {
    val colors = LocalWaColors.current
    Box(Modifier.requiredSize(1.dp).onGloballyPositioned { state.buttonAt = it.boundsInRoot().center })
    if (state.isTossing) VoiceHoldToss(state)
    val bob = rememberInfiniteTransition(label = "voice_hold_lock")
    val bobFraction by bob.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = WuppMotion.HINT_LOOP_MS, easing = WuppMotion.StandardEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_hold_lock_bob"
    )
    val density = LocalDensity.current
    val bobPx = with(density) { 5.dp.toPx() }
    val pillLiftPx = with(density) { 96.dp.toPx() }
    val startward = if (isRtl) 1f else -1f
    // After the hold the mic glides back from where your finger left it.
    val sideOf = {
        val dx = if (state.holding) state.dx else state.endDx * state.presence.value
        voiceHoldStartwardPx(dx, isRtl).coerceAtMost(cancelDistancePx)
    }
    val upOf = {
        val dy = if (state.holding) state.dy else state.endDy * state.presence.value
        voiceHoldUpwardPx(dy).coerceAtMost(lockDistancePx)
    }

    // The lock pill: rises a little as you slide up, fades as you slide toward cancel.
    Box(
        modifier = Modifier
            .requiredSize(width = 42.dp, height = 96.dp)
            .graphicsLayer {
                val up = upOf()
                val side = sideOf()
                // Rises out of the mic, and sinks back into it.
                val presence = state.presence.value.coerceIn(0f, 1f)
                translationY = -pillLiftPx * (0.45f + 0.55f * presence) - up * 0.35f
                alpha = (1f - side / cancelDistancePx * 1.6f).coerceIn(0f, 1f) * presence
                scaleX = 0.6f + 0.4f * presence
                scaleY = scaleX
            }
            .clip(RoundedCornerShape(WuppRadius.XLarge))
            .background(colors.elevatedBar)
            .border(1.dp, colors.textSecondary.copy(alpha = 0.2f), RoundedCornerShape(WuppRadius.XLarge)),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            val nearLock = state.end == VoiceHoldEnd.LOCK || voiceHoldUpwardPx(state.dy) >= lockDistancePx * 0.8f
            Icon(
                imageVector = if (nearLock) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = stringResource(R.string.voice_hold_slide_up_to_lock),
                tint = if (nearLock) colors.brightGreen else colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        val upFraction = upOf() / lockDistancePx
                        translationY = -bobFraction * bobPx
                        alpha = 1f - upFraction
                    }
            )
        }
    }

    // The big mic under the finger: follows a sideways slide or an upward slide, whichever is bigger.
    Box(
        modifier = Modifier
            .requiredSize(BigMicSize)
            .graphicsLayer {
                val side = sideOf()
                val up = upOf()
                if (side >= up) {
                    translationX = startward * side
                } else {
                    translationY = -up
                }
                val small = buttonSize / BigMicSize
                scaleX = small + (1f - small) * state.presence.value
                scaleY = scaleX
            }
            .clip(CircleShape)
            .background(colors.brightGreen),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = null,
            tint = colors.brightGreen.contrastingContentColor(),
            modifier = Modifier.size(BigMicIconSize).graphicsLayer {
                // Ends at exactly the size of the button's own icon, so the swap can't be seen.
                val atButton = (buttonIconSize / BigMicIconSize) / (buttonSize / BigMicSize)
                scaleX = atButton + (1f - atButton) * state.presence.value.coerceIn(0f, 1f)
                scaleY = scaleX
            }
        )
    }
}

private val BigMicSize = 76.dp
private val BigMicIconSize = 30.dp

/** Your own voice message coming in: it rises from the message bar while the others move up. */
internal fun Modifier.sentVoiceRises(rises: Boolean): Modifier = if (!rises) this else composed {
    val away = remember { Animatable(1f) }
    LaunchedEffect(Unit) { away.animateTo(0f, WuppMotion.springLayout()) }
    graphicsLayer {
        translationY = size.height * away.value
        alpha = (1f - away.value * 0.7f).coerceIn(0f, 1f)
    }
}

/** True the first time a voice message you just sent shows up, never when it scrolls back in. */
internal class SentVoiceArrivals {
    private var risen = ""
    private var lastAt = 0L

    fun rises(id: String, isOwnVoice: Boolean, sentAt: Long, now: Long): Boolean {
        if (!isOwnVoice) return false
        if (now - sentAt !in 0..FRESH_MS) return false
        if (id == risen) return true
        // The same message can come back under its final id, a moment later.
        if (sentAt <= lastAt) return false
        lastAt = sentAt
        risen = id
        return true
    }

    private companion object {
        const val FRESH_MS = 2_500L
    }
}

/**
 * The "Hold to record, release to send" bubble above the mic after a tap. Its end lines up with
 * the mic's end and it grows toward the start edge. Takes no room of its own.
 */
@Composable
internal fun BoxScope.VoiceHoldTip(state: VoiceHoldState) {
    LaunchedEffect(state.tipVisible) {
        if (state.tipVisible) {
            kotlinx.coroutines.delay(VOICE_HOLD_TIP_MS)
            state.tipVisible = false
        }
    }
    if (!state.tipVisible) return
    val colors = LocalWaColors.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, WuppMotion.enter(WuppMotion.MEDIUM_SHORT_MS)) }
    val gapPx = with(LocalDensity.current) { 10.dp.roundToPx() }
    Box(modifier = Modifier.matchParentSize()) {
        Text(
            text = stringResource(R.string.voice_hold_tip),
            color = colors.textPrimary,
            fontSize = WuppTextSize.Body,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints())
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(
                            x = constraints.maxWidth - placeable.width,
                            y = -placeable.height - gapPx
                        )
                    }
                }
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * gapPx
                }
                .widthIn(max = 260.dp)
                .clip(RoundedCornerShape(WuppRadius.Medium))
                .background(colors.elevatedBar)
                .border(1.dp, colors.textSecondary.copy(alpha = 0.2f), RoundedCornerShape(WuppRadius.Medium))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
