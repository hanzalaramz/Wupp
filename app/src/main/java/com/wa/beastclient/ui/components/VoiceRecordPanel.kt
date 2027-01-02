package com.wa.beastclient.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.data.media.LiveVoice
import com.wa.beastclient.data.media.VOICE_BAR_MS
import com.wa.beastclient.data.media.VoiceLevels
import com.wa.beastclient.data.media.VoiceNotePlaybackManager
import com.wa.beastclient.data.media.VoiceRecordingState
import com.wa.beastclient.data.media.VoiceWaveform
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max

// Measured from WhatsApp's recording panel: a bar every 4.57 dp, dots as tall as they're wide.
private val BAR_PITCH = 4.57.dp
private val BAR_WIDTH = 2.6.dp
private val BAR_MAX_HEIGHT = 34.7.dp
private val WAVE_HEIGHT = 40.dp
private val BUTTON_SIZE = 52.dp
private val PANEL_RADIUS = 29.dp

/** How much of the way from the screen's color to the raised one the panel is. */
private const val PANEL_TINT = 0.36f

/** Length so far in whole seconds, from the recorder itself, so pausing never makes it drift. */
@Composable
internal fun rememberRecordedSeconds(recordedMs: () -> Long, isPaused: Boolean): State<Int> =
    produceState((recordedMs() / 1000L).toInt(), isPaused) {
        // Right after a pause the last moment is still being written.
        var checks = 0
        while (!isPaused || checks++ < 4) {
            val ms = recordedMs()
            value = (ms / 1000L).toInt()
            delay(minOf(200L, 1000L - ms % 1000L))
        }
    }

/**
 * Where the live wave has scrolled to, in bars. Bars come in ten times a second; this glides
 * between them so the wave moves on every screen frame, and never shows a bar that isn't there yet.
 */
internal class VoiceWaveScroller {
    private var lastFrameNanos = 0L
    private var shown = -1.0

    fun onFrame(frameNanos: Long, count: Long): Double {
        if (shown < 0.0) {
            shown = count.toDouble()
        } else {
            shown += (frameNanos - lastFrameNanos) / 1_000_000.0 / VOICE_BAR_MS
            shown += (count - LAG_BARS - shown) * CATCH_UP
            shown = shown.coerceIn(max(0.0, count - MAX_LAG_BARS), count.toDouble())
        }
        lastFrameNanos = frameNanos
        return shown
    }

    private companion object {
        /** Stays a little behind, so a bar that comes late doesn't make it stop. */
        const val LAG_BARS = 0.6
        const val MAX_LAG_BARS = 3.0
        const val CATCH_UP = 0.06
    }
}

/**
 * Lets every bar ease to its height: new ones grow in, and when you get louder the ones before
 * shrink a little to make room, the way they will look in the message.
 */
internal class VoiceBarHeights {
    private val shown = FloatArray(VoiceLevels.KEEP)
    private val numbers = LongArray(VoiceLevels.KEEP) { -1L }
    private var lastFrameNanos = 0L

    fun onFrame(frameNanos: Long, levels: VoiceLevels, instant: Boolean) {
        val ms = (frameNanos - lastFrameNanos) / 1_000_000f
        val share = if (instant || lastFrameNanos == 0L) 1f else 1f - exp(-ms / EASE_MS)
        lastFrameNanos = frameNanos
        for (index in max(0L, levels.count - VoiceLevels.KEEP) until levels.count) {
            val slot = (index % VoiceLevels.KEEP).toInt()
            if (numbers[slot] != index) {
                numbers[slot] = index
                shown[slot] = 0f
            }
            shown[slot] += ((levels.heightAt(index) ?: 0f) - shown[slot]) * share
        }
    }

    fun at(index: Long): Float? = (index % VoiceLevels.KEEP).toInt().let { if (numbers[it] == index) shown[it] else null }

    private companion object {
        const val EASE_MS = 55f
    }
}

/**
 * The bar you get after locking a recording, laid out like WhatsApp's: length, live wave and view
 * once on top, then delete, pause and send. While paused you can listen to it before sending.
 */
@Composable
internal fun VoiceRecordPanel(
    state: VoiceRecordingState,
    previewId: String,
    voice: LiveVoice,
    reducedMotion: Boolean,
    /** Height of the phone's own bar below; it gets the screen's color, like in WhatsApp. */
    bottomInset: Dp,
    onDiscard: () -> Unit,
    onPauseOrResume: () -> Unit,
    onListen: (fromFraction: Float) -> Unit,
    onToggleViewOnce: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaColors.current
    val panelColor = if (colors.isDark) lerp(colors.appSurface, colors.elevatedBar, PANEL_TINT) else colors.appSurface
    val recordedSec by rememberRecordedSeconds({ voice.recordedMs }, state.isPaused)
    val preview = rememberPreview(previewId, state.canListen, { voice.recordedMs })
    if (!state.isPaused) KeepScreenOn()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(colors.appSurface, topLeft = Offset(0f, size.height), size = Size(size.width, bottomInset.toPx()))
            }
            .clip(RoundedCornerShape(topStart = PANEL_RADIUS, topEnd = PANEL_RADIUS))
            .background(panelColor)
            // Touches between the buttons don't reach the chat.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(top = 21.dp, bottom = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 23.dp, end = 16.dp).height(WAVE_HEIGHT),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = state.canListen,
                enter = if (reducedMotion) fadeIn(WuppMotion.fade()) else fadeIn(WuppMotion.fade()) + expandHorizontally(WuppMotion.enter()),
                exit = if (reducedMotion) fadeOut(WuppMotion.fade()) else fadeOut(WuppMotion.fade()) + shrinkHorizontally(WuppMotion.exit())
            ) {
                val label = stringResource(
                    if (preview.isPlaying) R.string.voice_note_bubble_pause_voice_message else R.string.voice_note_bubble_play_voice_message
                )
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(WAVE_HEIGHT)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onListen(preview.fraction()) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (preview.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            val seconds = preview.seconds ?: recordedSec
            Text(
                text = "%d:%02d".format(seconds / 60, seconds % 60),
                color = colors.textPrimary,
                style = TextStyle(fontSize = WuppTextSize.Headline, fontFeatureSettings = "tnum"),
                maxLines = 1
            )
            Spacer(Modifier.width(15.dp))
            Crossfade(
                targetState = state.canListen,
                animationSpec = WuppMotion.fade(WuppMotion.MEDIUM_SHORT_MS),
                label = "voice_wave",
                modifier = Modifier.weight(1f)
            ) { whole ->
                if (whole) {
                    WholeWave(voice, preview)
                } else {
                    LiveWave(voice, isMoving = !state.isPaused, reducedMotion = reducedMotion)
                }
            }
            Spacer(Modifier.width(16.dp))
            ViewOnceButton(isOn = state.isViewOnce, onClick = onToggleViewOnce)
        }
        Spacer(Modifier.height(17.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(BUTTON_SIZE),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundButton(
                color = colors.antiDeleteRed.copy(alpha = 0.14f),
                onClick = onDiscard
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.chat_discard_voice_note),
                    tint = colors.antiDeleteRed,
                    modifier = Modifier.size(25.dp)
                )
            }
            PauseButton(isPaused = state.isPaused, onClick = onPauseOrResume, modifier = Modifier.weight(1f))
            RoundButton(color = colors.brightGreen, onClick = onSend) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.chat_send_voice_note),
                    tint = colors.brightGreen.contrastingContentColor(),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun RoundButton(color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(BUTTON_SIZE)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun PauseButton(isPaused: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalWaColors.current
    Box(
        modifier = modifier
            .height(BUTTON_SIZE)
            .clip(CircleShape)
            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(isPaused, animationSpec = WuppMotion.fade(), label = "voice_pause") { paused ->
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (paused) Icons.Rounded.Mic else Icons.Rounded.Pause,
                    contentDescription = null,
                    // The red mic says: tap to record again.
                    tint = if (paused) colors.antiDeleteRed else colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(if (paused) R.string.scheduled_messages_resume else R.string.full_screen_media_viewer_pause),
                    color = colors.textPrimary,
                    fontSize = WuppTextSize.Body,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ViewOnceButton(isOn: Boolean, onClick: () -> Unit) {
    val colors = LocalWaColors.current
    val fill by animateFloatAsState(if (isOn) 1f else 0f, WuppMotion.fade(), label = "voice_view_once")
    Box(
        modifier = Modifier
            .size(WAVE_HEIGHT)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .drawBehind { drawCircle(colors.brightGreen, radius = 15.dp.toPx() * (0.8f + 0.2f * fill), alpha = fill) },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_view_once),
            contentDescription = stringResource(if (isOn) R.string.chat_view_once_enabled else R.string.chat_enable_view_once),
            tint = lerp(colors.textPrimary, colors.brightGreen.contrastingContentColor(), fill),
            modifier = Modifier.size(25.dp)
        )
    }
}

/** Your voice as you talk: the newest bar comes in at the end and the rest glide toward the start. */
@Composable
private fun LiveWave(voice: LiveVoice, isMoving: Boolean, reducedMotion: Boolean) {
    val barColor = LocalWaColors.current.textSecondary
    val scroller = remember(voice) { VoiceWaveScroller() }
    val scrolledTo = remember(voice) { mutableDoubleStateOf(voice.levels.count.toDouble()) }
    val heights = remember(voice) { VoiceBarHeights().apply { onFrame(1L, voice.levels, instant = true) } }
    LaunchedEffect(voice, isMoving) {
        while (isMoving) {
            withFrameNanos { frame ->
                val now = voice.levels
                heights.onFrame(frame, now, instant = reducedMotion)
                scrolledTo.doubleValue = if (reducedMotion) now.count.toDouble() else scroller.onFrame(frame, now.count)
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(WAVE_HEIGHT)) {
        val shown = scrolledTo.doubleValue
        val pitch = BAR_PITCH.toPx()
        val newest = floor(shown).toLong() - if (shown == floor(shown)) 1 else 0
        clipRect {
            var index = newest
            while (index >= 0) {
                val fromEnd = ((shown - index) * pitch).toFloat() - pitch / 2f
                // The oldest bar fades out at the start instead of being cut in half.
                val inside = ((size.width - fromEnd - BAR_WIDTH.toPx() / 2f) / pitch).coerceAtMost(1f)
                if (inside <= 0f) break
                val height = heights.at(index) ?: break
                val x = if (layoutDirection == LayoutDirection.Rtl) fromEnd else size.width - fromEnd
                drawBar(x, height, barColor.copy(alpha = barColor.alpha * inside))
                index--
            }
        }
    }
}

/** The whole recording while paused. Tap or drag to jump, like on a voice message in the chat. */
@Composable
private fun WholeWave(voice: LiveVoice, preview: VoicePreview) {
    val colors = LocalWaColors.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val values = remember(voice, voice.levels.count) { voice.waveform() }
    val label = stringResource(R.string.voice_note_bubble_voice_message_playback_position)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(WAVE_HEIGHT)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(preview.fraction(), 0f..1f)
                setProgress {
                    preview.jumpTo(it.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(preview, isRtl) {
                detectTapGestures { preview.jumpTo(shareAt(it.x, size.width, isRtl)) }
            }
            .pointerInput(preview, isRtl) {
                detectHorizontalDragGestures(
                    onDragStart = { preview.dragTo(shareAt(it.x, size.width, isRtl)) },
                    onDragEnd = { preview.endDrag() },
                    onDragCancel = { preview.endDrag() }
                ) { change, _ ->
                    change.consume()
                    preview.dragTo(shareAt(change.position.x, size.width, isRtl))
                }
            }
    ) {
        val fraction = preview.fraction()
        val bars = (size.width / BAR_PITCH.toPx()).toInt().coerceAtLeast(1)
        val pitch = size.width / bars
        VoiceWaveform.toBars(values, bars).forEachIndexed { i, height ->
            val along = (i + 0.5f) / bars
            drawBar(
                x = size.width * if (isRtl) 1f - along else along,
                height = height,
                color = if (along <= fraction) colors.textPrimary else colors.textSecondary.copy(alpha = 0.6f),
                width = minOf(BAR_WIDTH.toPx(), pitch * 0.6f)
            )
        }
        val radius = 6.dp.toPx()
        val dotAt = radius + (size.width - radius * 2f) * if (isRtl) 1f - fraction else fraction
        drawCircle(colors.accentGreen, radius, Offset(dotAt, size.height / 2f))
    }
}

/** How far along the wave a touch is, from its start. */
private fun shareAt(x: Float, width: Int, isRtl: Boolean): Float {
    val share = (x / width).coerceIn(0f, 1f)
    return if (isRtl) 1f - share else share
}

private fun DrawScope.drawBar(x: Float, height: Float, color: Color, width: Float = BAR_WIDTH.toPx()) {
    val tall = width + (BAR_MAX_HEIGHT.toPx() - width) * height.coerceIn(0f, 1f)
    drawRoundRect(
        color = color,
        topLeft = Offset(x - width / 2f, (size.height - tall) / 2f),
        size = Size(width, tall),
        cornerRadius = CornerRadius(width / 2f)
    )
}

/** Listening to your own recording before sending it. */
private class VoicePreview(private val id: String) {
    var isActive by mutableStateOf(false)
    var isPlaying by mutableStateOf(false)
    var positionMs by mutableDoubleStateOf(0.0)
    var durationMs by mutableDoubleStateOf(1.0)

    /** Where you dragged or tapped to before pressing play, or while dragging. */
    private var picked by mutableFloatStateOf(0f)
    private var isDragging by mutableStateOf(false)

    fun fraction(): Float =
        if (isActive && !isDragging) (positionMs / durationMs).toFloat().coerceIn(0f, 1f) else picked

    /** The time to show, or null for the whole length. */
    val seconds: Int? get() = if (isActive) (positionMs / 1000.0).toInt() else null

    fun dragTo(fraction: Float) {
        isDragging = true
        picked = fraction
    }

    fun endDrag() = jumpTo(picked)

    fun jumpTo(fraction: Float) {
        picked = fraction
        isDragging = false
        if (isActive) positionMs = fraction * durationMs
        // Also after it played to the end: play then starts from here. Does nothing before the first play.
        VoiceNotePlaybackManager.seekToFraction(id, fraction)
    }

    fun reset() {
        picked = 0f
        isDragging = false
        positionMs = 0.0
    }
}

@Composable
private fun rememberPreview(id: String, canListen: Boolean, recordedMs: () -> Long): VoicePreview {
    val player by VoiceNotePlaybackManager.state.collectAsStateWithLifecycle()
    val preview = remember(id) { VoicePreview(id) }
    val isMine = player.activeMessageId == id
    val latestRecordedMs by rememberUpdatedState(recordedMs)
    LaunchedEffect(canListen) { preview.reset() }
    LaunchedEffect(isMine, player.isEnded, player.isPlaying, player.seekSerial, player.durationMs, canListen) {
        preview.durationMs = player.durationMs.takeIf { isMine && it > 0L }?.toDouble()
            ?: latestRecordedMs().coerceAtLeast(1L).toDouble()
        preview.isPlaying = isMine && player.isPlaying
        if (!isMine || player.isEnded) {
            if (preview.isActive) preview.reset()
            preview.isActive = false
            return@LaunchedEffect
        }
        preview.positionMs = player.currentPositionMs.toDouble()
        preview.isActive = true
        if (!player.isPlaying) return@LaunchedEffect
        val clock = VoiceNotePlaybackManager.VoiceDotClock()
        while (true) {
            val frame = withFrameNanos { it }
            val at = clock.onFrame(frame, VoiceNotePlaybackManager.livePositionMs(id), speed = 1f, durationMs = preview.durationMs.toLong())
            if (at >= 0.0) preview.positionMs = at
        }
    }
    return preview
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        keepScreenOn(view, view, true)
        onDispose { keepScreenOn(view, view, false) }
    }
}
