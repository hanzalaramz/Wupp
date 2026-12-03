package com.wa.beastclient.ui.components

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wa.beastclient.ui.theme.LocalWaColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Swipe a message toward the middle of the screen to reply: the row follows the finger with
 * some resistance, a light tick plays when it's far enough, and it glides back without bouncing.
 *
 * Mirrored for right-to-left languages. The drag only updates drawing, not the message itself,
 * so dragging stays smooth on slow phones.
 */
@Composable
fun SwipeToReplyBox(
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalWaColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdPx = with(density) { SWIPE_REPLY_THRESHOLD_DP.dp.toPx() }
    val maxDragPx = with(density) { SWIPE_REPLY_MAX_DP.dp.toPx() }
    // Finger moving right is "forward" in left-to-right languages, left in Arabic.
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .pointerInput(forward) {
                detectHorizontalDragGestures(
                    onDragStart = { triggered = false },
                    onDragEnd = {
                        if (triggered) onReply()
                        triggered = false
                        scope.launch { offsetX.animateTo(0f, SwipeReplySnapBack) }
                    },
                    onDragCancel = {
                        triggered = false
                        scope.launch { offsetX.animateTo(0f, SwipeReplySnapBack) }
                    }
                ) { change, dragAmount ->
                    val forwardDrag = dragAmount * forward
                    if (offsetX.value > 0f || forwardDrag > 0f) {
                        change.consume()
                        val next = swipeReplyNextOffset(offsetX.value, forwardDrag, maxDragPx)
                        scope.launch { offsetX.snapTo(next) }
                        if (!triggered && next >= thresholdPx) {
                            triggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                    }
                }
            }
    ) {
        // Always composed; only its drawing changes while dragging.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 14.dp)
                .size(34.dp)
                .graphicsLayer {
                    val progress = (offsetX.value / thresholdPx).coerceIn(0f, 1f)
                    val shown = if (progress > 0.05f) progress else 0f
                    alpha = shown
                    scaleX = 0.6f + 0.4f * shown
                    scaleY = scaleX
                }
                .background(colors.elevatedBar.copy(alpha = 0.9f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Reply,
                contentDescription = appString(R.string.ui_full_screen_media_viewer_reply),
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        Box(modifier = Modifier.offset { IntOffset(offsetX.value.roundToInt(), 0) }) {
            content()
        }
    }
}

internal const val SWIPE_REPLY_THRESHOLD_DP = 56
internal const val SWIPE_REPLY_MAX_DP = 78

/** The row moves a bit slower than the finger. */
internal const val SWIPE_REPLY_RESISTANCE = 0.55f

/** Glide back with no bounce. */
private val SwipeReplySnapBack = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium
)

/** Next row offset (always >= 0, in the "forward" direction) after the finger moved [forwardDragPx]. */
internal fun swipeReplyNextOffset(currentPx: Float, forwardDragPx: Float, maxPx: Float): Float =
    (currentPx + forwardDragPx * SWIPE_REPLY_RESISTANCE).coerceIn(0f, maxPx)
