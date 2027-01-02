package com.wa.beastclient.ui.components

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.core.i18n.appString

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.R
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.media.VoiceNotePlaybackManager
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.screens.ContactAvatar
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWaMonoFamily
import com.wa.beastclient.ui.theme.LocalWuppBubbleStyle
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import com.wa.beastclient.ui.theme.WuppBubbleStyle
import com.wa.beastclient.ui.theme.WuppFixedColors
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.data.media.VoiceWaveform

private const val VOICE_WAVEFORM_BARS = 42

/** Shown until a real waveform is known: an even row of dots, never a made-up shape. */
private val FLAT_WAVEFORM = List(VOICE_WAVEFORM_BARS) { 0f }

// One 48 dp row, like WhatsApp's: picture, play button and waveform side by side, with the
// length and the time tucked under the waveform. The middle of the wave sits 22 dp from the top.
private val VOICE_ROW_HEIGHT = 48.dp
private val VOICE_AVATAR_SIZE = 48.dp
private val VOICE_PLAY_SIZE = 40.dp
private val VOICE_WAVE_TOP = 7.dp
private val VOICE_WAVE_HEIGHT = 30.dp
private val VOICE_PLAY_TOP = VOICE_WAVE_TOP + VOICE_WAVE_HEIGHT / 2 - VOICE_PLAY_SIZE / 2

/** Widest the row gets. With [VoiceSidePad] on both sides that is WhatsApp's 316 dp bubble. */
private val VOICE_MAX_WIDTH = 301.dp
private val VOICE_DOT_RADIUS = 6.dp

/** Room beside the play button. A narrow phone keeps it for the waveform instead. */
private val VOICE_PLAY_GAP = 11.5.dp
private val VOICE_PLAY_GAP_NARROW = 3.dp

/** Padding of a voice message's bubble. The bottom is part of [VoiceNoteBubble], so Transcribe can reach the edge. */
internal val VoiceSidePad = 7.5.dp
internal val VoiceTopPad = 7.5.dp
private val VOICE_BOTTOM_PAD = 7.5.dp

/** The language a voice message needs, and how far its download is ([progress] is 0 to 1, null before it starts). */
data class TranscriptDownload(val language: String, val sizeMb: Int, val progress: Float?)

/**
 * Voice message bubble, laid out like WhatsApp's:
 * - Sent: your picture with a mic badge, then play, then the waveform. Received: play, the
 *   waveform, then the sender's picture. A music file shows a headphones disc instead.
 * - While the note plays, the picture turns into the 1×/1.5×/2× speed pill.
 * - The mic and the dot turn blue once the note is played. Until then they are green on a note
 *   you got and grey on a note you sent.
 * - The dot moves on every screen frame. Tap or drag the waveform to seek.
 */
@Composable
fun VoiceNoteBubble(
    msg: ChatMessage,
    ghostPlayedActive: Boolean,
    onManualSendPlayedReceipt: () -> Unit,
    onRequestDownload: () -> Unit = {},
    isDownloadingMedia: Boolean = false,
    mediaDownloadError: String? = null,
    modifier: Modifier = Modifier,
    /** Whose picture to show: yours on a note you sent, the sender's on one you got. */
    avatarJid: String = "",
    avatarPath: String? = null,
    /** Stealth "hide profile pictures": show the plain placeholder instead. */
    hideAvatar: Boolean = false,
    onClickAvatar: (() -> Unit)? = null,
    resolvedSenderLabel: String? = null,
    transcriptEnabled: Boolean = false,
    isTranscribing: Boolean = false,
    transcriptError: String? = null,
    /** The text so far while it's being written down. */
    liveTranscript: String? = null,
    /** Set when the message is in a language that isn't on the phone yet. */
    transcriptDownload: TranscriptDownload? = null,
    onRequestTranscribe: (() -> Unit)? = null
) {
    val colors = LocalWaColors.current
    val mono = LocalWaMonoFamily.current
    val context = LocalContext.current

    // The sender's own waveform (from the message) when there is one. Otherwise build it once
    // from the downloaded audio, the same way WhatsApp does, and save it.
    val trustedWaveform = remember(msg.waveformCsv) {
        msg.waveformCsv.takeIf { VoiceWaveform.isTrusted(it) }?.let { VoiceWaveform.parse(it) }
    }

    val mediaFileExists = remember(msg.localMediaPath) {
        !msg.localMediaPath.isNullOrBlank() &&
            File(msg.localMediaPath).let { it.exists() && it.length() > 0L }
    }

    val peaks by produceState(
        initialValue = trustedWaveform?.let { VoiceWaveform.toBars(it, VOICE_WAVEFORM_BARS) }
            ?: FLAT_WAVEFORM,
        key1 = trustedWaveform,
        key2 = msg.localMediaPath,
        key3 = mediaFileExists
    ) {
        if (trustedWaveform != null) {
            value = VoiceWaveform.toBars(trustedWaveform, VOICE_WAVEFORM_BARS)
            return@produceState
        }
        val path = msg.localMediaPath
        if (!mediaFileExists || path.isNullOrBlank()) {
            value = FLAT_WAVEFORM
            return@produceState
        }
        val built = withContext(VoiceWaveform.decodeDispatcher) { VoiceWaveform.fromFile(File(path)) }
        if (built == null) {
            value = FLAT_WAVEFORM
            return@produceState
        }
        value = VoiceWaveform.toBars(built, VOICE_WAVEFORM_BARS)
        withContext(Dispatchers.IO) {
            runCatching {
                WaUiDatabase.getInstance(context).waDao().updateWaveform(msg.id, built.joinToString(","))
            }
        }
    }

    val playbackState by VoiceNotePlaybackManager.state.collectAsStateWithLifecycle()
    val isThisActive = playbackState.activeMessageId == msg.id
    val isPlaying = isThisActive && playbackState.isPlaying

    var isScrubbing by remember(msg.id) { mutableStateOf(false) }
    var scrubFraction by remember(msg.id) { mutableFloatStateOf(0f) }
    var isDownloading by remember(msg.id) { mutableStateOf(false) }
    var autoPlayOnDownload by remember(msg.id) { mutableStateOf(false) }
    val speedIndex = playbackState.speedIndex

    val senderLabel = remember(msg.isFromMe, msg.senderName, msg.senderJid, resolvedSenderLabel) {
        if (msg.isFromMe) {
            com.wa.beastclient.core.i18n.appString(com.wa.beastclient.R.string.ui_call_you)
        } else {
            resolvedSenderLabel?.removePrefix("~ ")?.trim()?.takeIf { it.isNotBlank() }
                ?: com.wa.beastclient.domain.contacts.ParticipantDisplayResolver.resolve(
                    rawJidOrText = msg.senderJid,
                    explicitName = msg.senderName,
                    lidToPn = com.wa.beastclient.core.service.WaRealtimeService.persistedLidToPn,
                    prefixPushWithTilde = false
                ).primary
        }
    }

    LaunchedEffect(mediaFileExists, autoPlayOnDownload) {
        if (mediaFileExists) {
            isDownloading = false
            if (autoPlayOnDownload && !msg.localMediaPath.isNullOrBlank()) {
                autoPlayOnDownload = false
                VoiceNotePlaybackManager.play(
                    context = context,
                    messageId = msg.id,
                    chatJid = msg.chatJid,
                    senderLabel = senderLabel,
                    filePath = msg.localMediaPath.orEmpty(),
                    durationHintSec = msg.durationSec,
                    initialSeekFraction = scrubFraction
                )
                if (!msg.isFromMe && msg.deliveryStatus != "PLAYED" && !ghostPlayedActive) {
                    onManualSendPlayedReceipt()
                }
            }
        }
    }

    val effectiveDownloading = !mediaFileExists && (isDownloading || isDownloadingMedia)

    LaunchedEffect(mediaDownloadError, isDownloadingMedia) {
        if (!mediaDownloadError.isNullOrBlank() && !isDownloadingMedia) {
            isDownloading = false
            autoPlayOnDownload = false
        }
    }

    LaunchedEffect(isDownloading, mediaFileExists) {
        if (isDownloading && !mediaFileExists) {
            delay(15_000L)
            isDownloading = false
            autoPlayOnDownload = false
        }
    }

    // The length in the text. The dot uses the player's exact length (see dotDurationMs); the text
    // keeps the larger of that and the message's own seconds, so it reads the same as before.
    val totalDurationSec = remember(msg.durationSec, isThisActive, playbackState.durationMs) {
        val playerSec = if (isThisActive && playbackState.durationMs > 0L) {
            (max(playbackState.durationMs, msg.durationSec * 1000L) / 1000L).toInt()
        } else 0
        max(1, if (playerSec > 0) playerSec else msg.durationSec)
    }

    val playbackFraction = if (isScrubbing) {
        scrubFraction
    } else if (isThisActive) {
        val durMs = playbackState.durationMs.takeIf { it > 0L } ?: (totalDurationSec * 1000L)
        VoiceNotePlaybackManager.computePlaybackFraction(playbackState.currentPositionMs, durMs)
    } else {
        scrubFraction
    }

    val currentSec = if (isScrubbing) {
        (totalDurationSec * scrubFraction).toInt()
    } else if (isThisActive) {
        (playbackState.currentPositionMs / 1000L).toInt()
    } else {
        (totalDurationSec * scrubFraction).toInt()
    }

    LaunchedEffect(isThisActive, playbackState.isEnded) {
        if (isThisActive && playbackState.isEnded) {
            scrubFraction = 0f
        }
    }

    val showSeconds = LocalWuppShowSeconds.current
    val bubbleSurfaceColor = when {
        LocalWuppBubbleStyle.current == WuppBubbleStyle.OUTLINE -> colors.chatCanvas
        msg.isFromMe -> colors.outgoingBubble
        else -> colors.incomingBubble
    }
    val showSpeedPill = isPlaying || isScrubbing || playbackFraction > 0.005f
    val isMusicFile = msg.msgType == "AUDIO"
    val isPlayed = msg.deliveryStatus.equals("PLAYED", ignoreCase = true)
    val onDarkOutgoing = msg.isFromMe && colors.isDark
    // The same grey on both sides, like WhatsApp, unless a theme's sent color would swallow it.
    val neutralTint = if (onDarkOutgoing && !isReadableOn(colors.textSecondary, bubbleSurfaceColor)) {
        Color.White.copy(alpha = 0.66f)
    } else {
        colors.textSecondary
    }
    // Blue once played. Before that, green on a note you got (not played yet, or Ghost mode held
    // the receipt back) and grey on a note you sent.
    val playedTint = when {
        isPlayed -> colors.blueTick
        msg.isFromMe -> neutralTint
        else -> colors.accentGreen
    }

    // Where the dot is while this note plays, moved on every screen frame. Only the drawing reads
    // it, so each frame redraws the waveform and nothing else.
    val liveDotMs = remember(msg.id) { mutableDoubleStateOf(-1.0) }
    val dotDurationMs = if (isThisActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        totalDurationSec * 1000L
    }
    val latestDotDurationMs by rememberUpdatedState(dotDurationMs)
    val runFrameClock = isPlaying && !isScrubbing
    LaunchedEffect(msg.id, runFrameClock, playbackState.seekSerial) {
        liveDotMs.doubleValue = -1.0
        if (!runFrameClock) return@LaunchedEffect
        // Runs until a pause, a seek, the end or a drag restarts this effect. It never quits by
        // itself: a note just tapped says "playing" a few frames before the player really moves,
        // and quitting there left the dot to the time text's 4 jumps a second (see VoiceDotClock).
        val clock = VoiceNotePlaybackManager.VoiceDotClock()
        while (true) {
            val frameNanos = withFrameNanos { it }
            liveDotMs.doubleValue = clock.onFrame(
                frameNanos = frameNanos,
                rawPlayerMs = VoiceNotePlaybackManager.livePositionMs(msg.id),
                speed = VoiceNotePlaybackManager.speedForIndex(VoiceNotePlaybackManager.state.value.speedIndex),
                durationMs = latestDotDurationMs
            )
        }
    }

    val speedPill: @Composable (Modifier) -> Unit = { pillModifier ->
        val speedInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = pillModifier
                .expressivePressScale(speedInteraction, pressedScale = 0.90f)
                .clip(CircleShape)
                .background(if (colors.isDark) Color.Black.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.08f))
                .height(26.dp)
                .width(42.dp)
                .clickable(
                    interactionSource = speedInteraction,
                    indication = null
                ) {
                    VoiceNotePlaybackManager.cycleSpeed()
                }
                .semantics { contentDescription = appString(R.string.voice_note_bubble_playback_speed_tap_to_change) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when (speedIndex) {
                    1 -> "1.5×"
                    2 -> "2×"
                    else -> "1×"
                },
                fontSize = WuppTextSize.Label,
                fontWeight = FontWeight.SemiBold,
                fontFamily = mono,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }

    // The picture (or the headphones disc for a music file) with its mic badge. While the note
    // plays it fades into the speed pill. The slot keeps its size, so nothing around it moves.
    val avatarSlot: @Composable () -> Unit = {
        val morph by animateFloatAsState(
            targetValue = if (showSpeedPill) 1f else 0f,
            animationSpec = WuppMotion.fade(WuppMotion.MEDIUM_SHORT_MS),
            label = "voiceAvatarToSpeed"
        )
        Box(modifier = Modifier.size(VOICE_AVATAR_SIZE), contentAlignment = Alignment.Center) {
            if (morph < 1f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            alpha = 1f - morph
                            val scale = 1f - 0.25f * morph
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    if (isMusicFile) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(CircleShape)
                                .background(WuppFixedColors.MusicFile),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    } else {
                        val canOpenProfile = onClickAvatar != null && !hideAvatar && !showSpeedPill
                        ContactAvatar(
                            jid = avatarJid,
                            avatarPath = if (hideAvatar) null else avatarPath,
                            isGroup = false,
                            size = VOICE_AVATAR_SIZE,
                            hideAvatar = hideAvatar,
                            modifier = if (canOpenProfile) {
                                Modifier
                                    .clip(CircleShape)
                                    .clickable { onClickAvatar() }
                            } else {
                                Modifier
                            }
                        )
                        // Filled whatever icon pack is picked, like WhatsApp's badge, with a rim in the
                        // bubble's color that keeps it apart from the picture.
                        val micModifier = Modifier
                            .align(if (msg.isFromMe) Alignment.BottomEnd else Alignment.BottomStart)
                            .offset(x = if (msg.isFromMe) 8.3.dp else (-8.3).dp, y = 2.dp)
                            .size(22.dp)
                        androidx.compose.material3.Icon(
                            imageVector = VoiceMicRim,
                            contentDescription = null,
                            tint = bubbleSurfaceColor,
                            modifier = micModifier
                        )
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = appString(
                                if (isPlayed) R.string.voice_note_bubble_played else R.string.voice_note_bubble_not_played
                            ),
                            tint = playedTint,
                            modifier = micModifier
                        )
                    }
                }
            }
            if (morph > 0f) {
                speedPill(
                    Modifier.graphicsLayer {
                        alpha = morph
                        val scale = 0.7f + 0.3f * morph
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }
        }
    }

    val playButtonSlot: @Composable () -> Unit = {
        val playInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .padding(top = VOICE_PLAY_TOP)
                .size(VOICE_PLAY_SIZE)
                .expressivePressScale(playInteraction, pressedScale = 0.86f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = playInteraction,
                    indication = null
                ) {
                    if (mediaFileExists && !msg.localMediaPath.isNullOrBlank()) {
                        VoiceNotePlaybackManager.togglePlayPause(
                            context = context,
                            messageId = msg.id,
                            chatJid = msg.chatJid,
                            senderLabel = senderLabel,
                            filePath = msg.localMediaPath.orEmpty(),
                            durationHintSec = msg.durationSec,
                            initialSeekFraction = scrubFraction,
                            onStartedPlaying = {
                                if (!msg.isFromMe && msg.deliveryStatus != "PLAYED" && !ghostPlayedActive) {
                                    onManualSendPlayedReceipt()
                                }
                            }
                        )
                    } else {
                        isDownloading = true
                        autoPlayOnDownload = true
                        onRequestDownload()
                    }
                }
                .semantics {
                    contentDescription = when {
                        effectiveDownloading -> appString(R.string.voice_note_bubble_downloading_voice_message)
                        isPlaying -> appString(R.string.voice_note_bubble_pause_voice_message)
                        !mediaFileExists -> appString(R.string.voice_note_bubble_download_voice_message)
                        else -> appString(R.string.voice_note_bubble_play_voice_message)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (effectiveDownloading) {
                @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                LoadingIndicator(
                    modifier = Modifier.size(22.dp),
                    color = colors.textPrimary
                )
            } else {
                // A solid triangle like WhatsApp's, drawn filled whatever icon pack is picked.
                androidx.compose.material3.Icon(
                    imageVector = when {
                        isPlaying -> Icons.Rounded.Pause
                        !mediaFileExists -> Icons.Rounded.Download
                        else -> ChatIcons.Play
                    },
                    contentDescription = null,
                    tint = neutralTint,
                    modifier = Modifier.size(if (isPlaying) 32.dp else 24.dp)
                )
            }
        }
    }

    val activeBarColor = if (onDarkOutgoing) {
        Color.White.copy(alpha = 0.94f)
    } else {
        colors.textPrimary.copy(alpha = 0.85f)
    }
    val inactiveBarColor = if (onDarkOutgoing) {
        Color.White.copy(alpha = 0.20f)
    } else {
        colors.textSecondary.copy(alpha = 0.41f)
    }
    val playGap = if (LocalConfiguration.current.screenWidthDp >= 360) VOICE_PLAY_GAP else VOICE_PLAY_GAP_NARROW
    // Where the wave starts and ends inside its box. On a note you sent the ticks reach past it.
    val waveEndInset = if (msg.isFromMe) 10.dp else 2.dp
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val waveLeft = if (isRtl) waveEndInset else VOICE_DOT_RADIUS
    val waveRight = if (isRtl) VOICE_DOT_RADIUS else waveEndInset

    Column(
        modifier = modifier
            .widthIn(max = VOICE_MAX_WIDTH)
            .fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .height(VOICE_ROW_HEIGHT)
        ) {
            if (msg.isFromMe) {
                avatarSlot()
            }
            Spacer(modifier = Modifier.width(playGap))
            playButtonSlot()
            Spacer(modifier = Modifier.width(1.dp))

            // Waveform with the dot, and under it the length (start) and the time and ticks (end).
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Canvas(
                    modifier = Modifier
                        .padding(top = VOICE_WAVE_TOP)
                        .fillMaxWidth()
                        .height(VOICE_WAVE_HEIGHT)
                        .semantics {
                            contentDescription = appString(R.string.voice_note_bubble_voice_message_playback_position)
                            progressBarRangeInfo = ProgressBarRangeInfo(playbackFraction, 0f..1f)
                            setProgress { target ->
                                if (mediaFileExists) {
                                    val fraction = target.coerceIn(0f, 1f)
                                    scrubFraction = fraction
                                    if (isThisActive) {
                                        VoiceNotePlaybackManager.seekToFraction(msg.id, fraction)
                                    }
                                    true
                                } else false
                            }
                        }
                        .pointerInput(msg.id, isThisActive, peaks, totalDurationSec) {
                            detectTapGestures { offset ->
                                val frac = waveFractionAt(offset.x, waveLeft, waveRight)
                                scrubFraction = frac
                                if (isThisActive) {
                                    VoiceNotePlaybackManager.seekToFraction(msg.id, frac)
                                }
                            }
                        }
                        .pointerInput(msg.id, isThisActive, peaks, totalDurationSec) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isScrubbing = true
                                    scrubFraction = waveFractionAt(offset.x, waveLeft, waveRight)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    scrubFraction = waveFractionAt(change.position.x, waveLeft, waveRight)
                                },
                                onDragEnd = {
                                    if (isThisActive) {
                                        VoiceNotePlaybackManager.seekToFraction(msg.id, scrubFraction)
                                    }
                                    isScrubbing = false
                                },
                                onDragCancel = {
                                    isScrubbing = false
                                }
                            )
                        }
                ) {
                    val liveMs = liveDotMs.doubleValue
                    val fraction = when {
                        isScrubbing -> scrubFraction
                        liveMs >= 0.0 && dotDurationMs > 0L ->
                            (liveMs / dotDurationMs.toDouble()).toFloat().coerceIn(0f, 1f)
                        else -> playbackFraction
                    }
                    val thumbRadius = (if (isScrubbing) 7.dp else VOICE_DOT_RADIUS).toPx()
                    val trackX = waveLeft.toPx()
                    val trackW = (size.width - trackX - waveRight.toPx()).coerceAtLeast(1f)
                    val barCount = peaks.size.coerceAtLeast(1)
                    val slotW = trackW / barCount
                    val barW = (slotW * 0.52f).coerceIn(1.9.dp.toPx(), 2.6.dp.toPx())
                    val minBarH = 2.6.dp.toPx()
                    val maxBarH = (size.height * 0.70f).coerceAtLeast(minBarH)
                    val centerY = size.height / 2f

                    peaks.forEachIndexed { idx, normAmp ->
                        val ratio = (idx + 0.5f) / barCount.toFloat()
                        val clamped = normAmp.coerceIn(0f, 1f)
                        val barH = minBarH + clamped * (maxBarH - minBarH)
                        val x = trackX + idx * slotW + (slotW - barW) / 2f
                        val active = ratio <= fraction && (fraction > 0f || isPlaying || isScrubbing)
                        drawRoundRect(
                            color = if (active) activeBarColor else inactiveBarColor,
                            topLeft = Offset(x, centerY - barH / 2f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }

                    val thumbX = trackX + trackW * fraction
                    drawCircle(
                        color = bubbleSurfaceColor,
                        radius = thumbRadius + 1.dp.toPx(),
                        center = Offset(thumbX, centerY)
                    )
                    drawCircle(
                        color = playedTint,
                        radius = thumbRadius,
                        center = Offset(thumbX, centerY)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 5.5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val shownSec = if (isPlaying || isScrubbing || currentSec > 0) currentSec else totalDurationSec
                    Text(
                        text = "%d:%02d".format(shownSec / 60, shownSec % 60),
                        fontSize = WuppTextSize.Label,
                        lineHeight = 13.sp,
                        color = if (isScrubbing) colors.textPrimary else neutralTint,
                        fontWeight = if (isScrubbing) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    MessageMetaCluster(
                        timeText = formatMessageClock(
                            msg.timestamp,
                            includeSeconds = showSeconds,
                            use24Hour = LocalWuppUse24Hour.current
                        ),
                        isEdited = msg.isEdited,
                        isEphemeral = msg.isEphemeral,
                        isDeleted = msg.isDeletedBySender,
                        deletedAtMs = msg.deletedAt,
                        isFromMe = msg.isFromMe,
                        deliveryStatus = msg.deliveryStatus,
                        timeTint = neutralTint
                    )
                }
            }

            if (!msg.isFromMe) {
                // Wider here: the mic badge sits on this side of the picture, next to the time.
                Spacer(modifier = Modifier.width(18.5.dp))
                avatarSlot()
            }
        }

        // Official-WhatsApp-style inline voice note transcript below the waveform row.
        val transcriptText = (msg.audioTranscript?.takeIf { it.isNotBlank() } ?: liveTranscript)?.trim().orEmpty()
        val showTranscriptBlock = isTranscribing ||
            transcriptText.isNotEmpty() ||
            !transcriptError.isNullOrBlank() ||
            (transcriptEnabled && mediaFileExists && onRequestTranscribe != null)

        if (!showTranscriptBlock) {
            Spacer(modifier = Modifier.height(VOICE_BOTTOM_PAD))
        } else {
            val dividerColor = if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
            val mutedColor = if (msg.isFromMe && colors.isDark) {
                Color.White.copy(alpha = 0.72f)
            } else {
                colors.textSecondary
            }

            Spacer(modifier = Modifier.height(5.dp))
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)

            when {
                isTranscribing && transcriptText.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                        LoadingIndicator(
                            modifier = Modifier.size(14.dp),
                            color = mutedColor
                        )
                        Text(
                            text = transcriptDownload?.progress?.let {
                                appString(R.string.voice_transcript_downloading_percent, (it * 100f).roundToInt())
                            } ?: appString(R.string.voice_transcript_transcribing),
                            fontSize = WuppTextSize.BodySmall,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                transcriptText.isNotEmpty() -> {
                    // Not tied to the text: opened while it's still being written, it stays open.
                    var expanded by remember(msg.id) { mutableStateOf(false) }
                    var hasOverflow by remember(msg.id) { mutableStateOf(false) }
                    // The chat holds only the start of a very long one. The rest is read once it's opened.
                    val wholeText by produceState<String?>(null, msg.id, msg.isBodyCut, expanded) {
                        if (expanded && msg.isBodyCut) {
                            value = runCatching {
                                WaUiDatabase.getInstance(context).waDao().getMessage(msg.id)?.audioTranscript
                            }.getOrNull()
                        }
                    }
                    val shownText = wholeText?.trim()?.takeIf { expanded && it.length > transcriptText.length }
                        ?: transcriptText

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = hasOverflow || expanded) { expanded = !expanded }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = if (isTranscribing) "$shownText …" else shownText,
                            fontSize = WuppTextSize.Body,
                            lineHeight = 19.sp,
                            color = if (msg.isFromMe && colors.isDark) {
                                Color.White.copy(alpha = 0.94f)
                            } else {
                                colors.textPrimary
                            },
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { layout ->
                                if (!expanded && layout.hasVisualOverflow) {
                                    hasOverflow = true
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (hasOverflow || expanded) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Rounded.KeyboardArrowUp
                                } else {
                                    Icons.Rounded.KeyboardArrowDown
                                },
                                contentDescription = appString(
                                    if (expanded) R.string.voice_transcript_collapse
                                    else R.string.voice_transcript_expand
                                ),
                                tint = mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                !transcriptError.isNullOrBlank() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = onRequestTranscribe != null) {
                                onRequestTranscribe?.invoke()
                            }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (transcriptDownload != null && transcriptError != "missing_language") {
                                appString(R.string.voice_transcript_download_failed)
                            } else if (transcriptDownload != null) {
                                appString(R.string.voice_transcript_language_needed, transcriptDownload.language)
                            } else {
                                appString(R.string.voice_transcript_unavailable)
                            },
                            fontSize = WuppTextSize.BodySmall,
                            color = mutedColor,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onRequestTranscribe != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (transcriptDownload != null) {
                                    appString(R.string.voice_transcript_download_language, transcriptDownload.sizeMb)
                                } else {
                                    appString(R.string.blocked_contacts_retry)
                                },
                                fontSize = WuppTextSize.BodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentGreen
                            )
                        }
                    }
                }

                transcriptEnabled && mediaFileExists && onRequestTranscribe != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRequestTranscribe() }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = null,
                            tint = mutedColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = appString(R.string.voice_transcript_action),
                            fontSize = WuppTextSize.BodySmall,
                            fontWeight = FontWeight.Medium,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** The mic badge, a little bigger all round. */
private val VoiceMicRim: ImageVector by lazy { ChatIcons.grown(Icons.Rounded.Mic, by = 2f) }

/** How far along the voice message a touch at [x] is. */
private fun PointerInputScope.waveFractionAt(x: Float, left: Dp, right: Dp): Float {
    val track = (size.width - left.toPx() - right.toPx()).coerceAtLeast(1f)
    return ((x - left.toPx()) / track).coerceIn(0f, 1f)
}

/** At least 3 to 1, what icons and big text need. */
private fun isReadableOn(color: Color, background: Color): Boolean {
    val a = color.luminance() + 0.05f
    val b = background.luminance() + 0.05f
    return maxOf(a, b) / minOf(a, b) >= 3f
}
