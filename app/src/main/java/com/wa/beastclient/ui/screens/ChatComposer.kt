package com.wa.beastclient.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.media.LiveVoice
import com.wa.beastclient.data.media.VoiceNotePlaybackManager
import com.wa.beastclient.data.media.VoiceRecordingState
import com.wa.beastclient.ui.components.GlassButtonSize
import com.wa.beastclient.ui.components.VoiceHoldEnd
import com.wa.beastclient.ui.components.VoiceHoldHandlers
import com.wa.beastclient.ui.components.VoiceHoldLockDistance
import com.wa.beastclient.ui.components.VoiceHoldMicOverlay
import com.wa.beastclient.ui.components.VoiceHoldMotion
import com.wa.beastclient.ui.components.VoiceHoldTip
import com.wa.beastclient.ui.components.VoiceRecordPanel
import com.wa.beastclient.ui.components.WuppGlassBottomBar
import com.wa.beastclient.ui.components.WuppGlassCircleButton
import com.wa.beastclient.ui.components.WuppGlassHoldButton
import com.wa.beastclient.ui.components.WuppGlassTintedCircle
import com.wa.beastclient.ui.components.shouldSendHeldVoice
import com.wa.beastclient.ui.components.voiceHoldCancelDistancePx
import com.wa.beastclient.ui.components.voiceHoldGesture
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.launch

/** What you write with: the message box or the recording panel, with the attach tray and emoji panel under it. */
@Composable
internal fun ChatBottomBar(c: OpenChat, actions: ChatActions) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { c.ui.bottomOverlayPx = it.height }
    ) {
        if (c.cantWrite.value && !c.isChannel) {
            AdminsOnlyBar(c)
        } else if (!c.isChannel || c.canPostInChannel.value) {
            MessageOrRecording(c, actions)
            ChatAttachTray(c, actions)
            ChatEmojiPanel(c, actions)
        }
    }
}

@Composable
private fun AdminsOnlyBar(c: OpenChat) {
    val colors = LocalWaColors.current
    val barsFloat by c.barsFloat
    Surface(
        color = if (barsFloat) Color.Transparent else colors.appSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.chat_announce_only_hint),
                color = if (barsFloat) colors.textPrimary else colors.textSecondary,
                fontSize = WuppTextSize.Body
            )
        }
    }
}

/**
 * The message bar, or WhatsApp's two-row recording panel, edge to edge ([VoiceRecordPanel]).
 *
 * While you hold the mic the normal bar stays (the finger is on its mic); the panel only comes in
 * once you lock. Not clipped, so the big mic and the lock pill can spill above the bar.
 */
@Composable
private fun MessageOrRecording(c: OpenChat, actions: ChatActions) {
    val voiceHold = c.voiceHold
    val reducedMotion by c.reducedMotion
    val isRecording by c.isRecording
    LaunchedEffect(isRecording, voiceHold.settling) { if (!isRecording) voiceHold.settling = false }
    VoiceHoldMotion(voiceHold, reducedMotion)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val voice = remember(c, actions, context, haptic) { ChatVoice(c, actions, context, haptic) }
    AnimatedContent(
        targetState = isRecording && !voiceHold.holding && !voiceHold.settling,
        transitionSpec = {
            // The panel slides up from the bottom edge as the bar grows, and back down.
            (fadeIn(WuppMotion.fade(WuppMotion.MEDIUM_SHORT_MS)) togetherWith
                fadeOut(WuppMotion.fade(WuppMotion.exitMs(WuppMotion.MEDIUM_SHORT_MS)))) using
                SizeTransform(clip = false) { _, _ ->
                    if (reducedMotion) WuppMotion.none() else WuppMotion.enter(WuppMotion.LONG_MS)
                }
        },
        label = "composer_voice_mode"
    ) { recording ->
        if (recording) {
            RecordingPanel(c, voice)
        } else {
            // A Column, not the content's default stacking: the @mention list sits on top of the
            // message bar, like WhatsApp, instead of drawing over it.
            Column(modifier = Modifier.fillMaxWidth()) {
                MentionList(c)
                MessageBar(c, actions, voice)
            }
        }
    }
}

@Composable
private fun RecordingPanel(c: OpenChat, voice: ChatVoice) {
    val viewModel = c.viewModel
    val chatJid = c.jid
    val reducedMotion by c.reducedMotion
    // Kept while the panel slides away after sending or deleting.
    val last = remember { arrayOfNulls<Any>(2) }
    c.recording.value?.let {
        last[0] = it
        last[1] = viewModel.voiceRecordings.live(chatJid)
    }
    val live = last[1] as? LiveVoice ?: return
    VoiceRecordPanel(
        state = last[0] as VoiceRecordingState,
        previewId = VoiceNotePlaybackManager.previewId(chatJid),
        voice = live,
        reducedMotion = reducedMotion,
        bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        onDiscard = { viewModel.cancelVoiceRecording(chatJid) },
        onPauseOrResume = { viewModel.pauseOrResumeVoiceRecording(chatJid) },
        onListen = { viewModel.listenToVoiceRecording(chatJid, it) },
        onToggleViewOnce = { viewModel.voiceRecordings.toggleViewOnce(chatJid) },
        onSend = voice::send
    )
}

/** Recording a voice message: hold the mic, slide toward the start to cancel, slide up to lock (D4.6, K6-K8). */
@Stable
internal class ChatVoice(
    private val c: OpenChat,
    private val actions: ChatActions,
    private val context: Context,
    private val haptic: HapticFeedback
) {
    private val ui = c.ui
    private val viewModel = c.viewModel

    /** TalkBack's double-tap on the mic, since holding and sliding is hard there. */
    fun startHandsFree() {
        if (!canRecord()) return askForMicrophone(startsHandsFree = true)
        actions.withSendGuards { if (!c.isRecording.value) viewModel.startVoiceRecording(c.jid) }
    }

    fun send() {
        ui.scrollToBottomPending = true
        viewModel.sendVoiceRecording(
            chatJid = c.jid,
            allowUnsavedColdStart = c.allowUnsavedColdStart,
            quoted = ui.replyTarget
        )
        ui.replyTarget = null
        actions.jumps.goToNewest()
    }

    val hold = VoiceHoldHandlers(
        onTap = { c.voiceHold.tipVisible = true },
        onHoldStart = ::startHolding,
        onHoldEnd = ::endHolding
    )

    private fun startHolding(): Boolean {
        c.voiceHold.tipVisible = false
        if (!canRecord()) {
            askForMicrophone(startsHandsFree = false)
            return false
        }
        // A guard that asks first (ghost mode, a brand-new chat) can't run mid-hold: ask, then
        // record hands-free once they say yes.
        val settings = c.settings.value
        if ((settings.ghostPresence && settings.ghostOutboundGuardPrompt) || c.coldStartWarning.value) {
            startHandsFree()
            return false
        }
        viewModel.startVoiceRecording(c.jid)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        return true
    }

    private fun endHolding(end: VoiceHoldEnd, heldMs: Long) {
        when (end) {
            VoiceHoldEnd.RELEASE -> if (shouldSendHeldVoice(heldMs)) {
                send()
            } else {
                viewModel.cancelVoiceRecording(c.jid)
                c.voiceHold.tipVisible = true
            }
            VoiceHoldEnd.CANCEL -> {
                haptic.performHapticFeedback(HapticFeedbackType.Reject)
                viewModel.cancelVoiceRecording(c.jid)
            }
            VoiceHoldEnd.LOCK -> haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            VoiceHoldEnd.ABORT -> if (shouldSendHeldVoice(heldMs)) {
                viewModel.leaveVoiceRecording(c.jid)
            } else {
                viewModel.cancelVoiceRecording(c.jid)
            }
        }
    }

    private fun canRecord() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askForMicrophone(startsHandsFree: Boolean) {
        ui.micPermStartsHandsFree = startsHandsFree
        actions.launchers.microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** Where the message bar's buttons go, from Settings. */
@Immutable
internal data class MessageBarLook(
    val classic: Boolean,
    /** #483: the attach (+) and camera buttons can trade places. In Classic that changes their order. */
    val swapsCamera: Boolean,
    private val attachInside: Boolean
) {
    /** #483: attach can move inside the message box. In Classic it and the camera always are. */
    val attachInBox: Boolean get() = classic || attachInside

    /** The send button, the mic and everything in the Classic box share one size. */
    val buttonSize: Dp get() = if (classic) 48.dp else GlassButtonSize
}

@Composable
internal fun messageBoxColor(look: MessageBarLook): Color {
    val colors = LocalWaColors.current
    return when {
        // In Dark that's #20272B, the theme's raised surface.
        colors.isDark -> colors.elevatedBar
        // Straight on the wallpaper, like WhatsApp's white box.
        look.classic -> colors.appSurface
        else -> WuppChatColors.MessageBoxLight
    }
}

/** (+), the message box, then the camera and mic, or the send button once you type. */
@Composable
private fun MessageBar(c: OpenChat, actions: ChatActions, voice: ChatVoice) {
    val ui = c.ui
    val look by c.settings.part {
        MessageBarLook(classicFlatLook, composerSwapCameraAndAttach, composerAttachInsideField)
    }
    val barsFloat by c.barsFloat
    WuppGlassBottomBar(
        backdropState = c.backdrop,
        classicMode = look.classic,
        fadeBottom = !ui.showAttachTray && !ui.showEmojiPicker,
        // Classic has no bar: the wallpaper runs on behind the box, like WhatsApp.
        floating = barsFloat || look.classic
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    if (look.classic) PaddingValues(start = 8.dp, end = 9.5.dp, top = 3.dp, bottom = 5.dp)
                    else PaddingValues(horizontal = 8.dp, vertical = 7.dp)
                ),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(if (look.classic) 8.5.dp else 6.dp)
        ) {
            // Far left: (+) by default, the camera when swapped, nothing when (+) is inside the box.
            when {
                look.classic -> Unit
                c.isChannel -> AttachButton(c, actions, look)
                look.swapsCamera -> CameraButton(c, actions, look, Modifier.hiddenWhileHolding(c))
                !look.attachInBox -> AttachButton(c, actions, look, Modifier.hiddenWhileHolding(c))
            }
            MessageBox(c, actions, look, Modifier.weight(1f))
            SendOrMic(c, actions, voice, look)
        }
    }
}

/** Hidden while you hold the mic, like WhatsApp; the button keeps its place. */
private fun Modifier.hiddenWhileHolding(c: OpenChat): Modifier =
    graphicsLayer { alpha = 1f - c.voiceHold.cover() }

/** (+) or the paperclip, a keyboard while the tray is open. */
@Composable
internal fun AttachButton(
    c: OpenChat,
    actions: ChatActions,
    look: MessageBarLook,
    modifier: Modifier = Modifier,
    insideBox: Boolean = false
) {
    val colors = LocalWaColors.current
    val trayOpen = c.ui.showAttachTray
    val icon = when {
        trayOpen -> Icons.Rounded.Keyboard
        look.classic -> ChatIcons.AttachFile
        else -> Icons.Rounded.Add
    }
    val label = when {
        c.isChannel -> appString(R.string.poll_label)
        trayOpen -> appString(R.string.chat_show_keyboard)
        else -> appString(R.string.chat_attach)
    }
    val onClick: () -> Unit = {
        // A poll is the only thing besides text a channel post can be here.
        if (c.isChannel) c.ui.showCreatePollDialog = true else actions.toggleAttachTray()
    }
    if (!insideBox) {
        WuppGlassCircleButton(
            onClick = onClick,
            contentDescription = label,
            modifier = modifier,
            imageVector = icon,
            size = GlassButtonSize,
            iconSize = if (trayOpen) 22.dp else 26.dp,
            backdropState = c.backdrop,
            classicMode = false
        )
        return
    }
    Box(
        modifier = modifier
            .size(if (look.classic) look.buttonSize else 34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (look.classic) colors.textSecondary else colors.textPrimary,
            modifier = Modifier.size(
                when {
                    look.classic -> 24.dp
                    trayOpen -> 18.dp
                    else -> 22.dp
                }
            )
        )
    }
}

/** Tap for a photo, hold for a video. */
@Composable
internal fun CameraButton(c: OpenChat, actions: ChatActions, look: MessageBarLook, modifier: Modifier = Modifier) {
    val colors = LocalWaColors.current
    WuppGlassHoldButton(
        onClick = { actions.openCamera() },
        onLongClick = { actions.openCamera(video = true) },
        modifier = modifier,
        size = look.buttonSize,
        backdropState = c.backdrop,
        classicMode = look.classic
    ) {
        Icon(
            imageVector = if (look.classic) ChatIcons.PhotoCamera else Icons.Rounded.PhotoCamera,
            contentDescription = appString(R.string.chat_camera_photo_or_video),
            tint = if (look.classic) colors.textSecondary else colors.textPrimary,
            modifier = Modifier.size(if (look.classic) 24.dp else 23.dp)
        )
    }
}

/** Far right: camera and mic when empty, a green send button when typing. In Classic only the mic is there. */
@Composable
private fun SendOrMic(c: OpenChat, actions: ChatActions, voice: ChatVoice, look: MessageBarLook) {
    val motion = MaterialTheme.motionScheme
    val typing by rememberHasDraftText(c.ui)
    AnimatedContent(
        targetState = typing,
        transitionSpec = {
            (scaleIn(
                animationSpec = motion.fastSpatialSpec(),
                initialScale = 0.78f
            ) + fadeIn(motion.fastEffectsSpec())) togetherWith
                (scaleOut(
                    animationSpec = motion.fastEffectsSpec(),
                    targetScale = 0.78f
                ) + fadeOut(motion.fastEffectsSpec())) using
                SizeTransform(clip = false)
        },
        label = "composer_right_actions"
    ) { showsSend ->
        if (showsSend) {
            SendButton(actions, look)
        } else if (!c.isChannel) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Next to the mic: the camera by default, (+) when swapped.
                when {
                    look.classic -> Unit
                    !look.swapsCamera -> CameraButton(c, actions, look, Modifier.hiddenWhileHolding(c))
                    !look.attachInBox -> AttachButton(c, actions, look, Modifier.hiddenWhileHolding(c))
                }
                MicButton(c, voice, look)
            }
        }
    }
}

/** Tap to send, hold to pick a day and time for it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SendButton(actions: ChatActions, look: MessageBarLook) {
    val colors = LocalWaColors.current
    Box(
        modifier = Modifier
            .size(look.buttonSize)
            .clip(CircleShape)
            .background(colors.brightGreen)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                onClick = actions::sendDraft,
                onLongClick = actions::scheduleDraft
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = appString(R.string.chat_sticker_send),
            tint = colors.brightGreen.contrastingContentColor(),
            modifier = Modifier.size(if (look.classic) 22.dp else 18.dp)
        )
    }
}

/**
 * Hold to record, let go to send, slide to cancel, slide up to lock. Scheduling, which used to be
 * on a long press here, is in the (+) tray.
 */
@Composable
private fun MicButton(c: OpenChat, voice: ChatVoice, look: MessageBarLook) {
    val colors = LocalWaColors.current
    val voiceHold = c.voiceHold
    val label = stringResource(R.string.chat_record_voice_note)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interaction = remember { MutableInteractionSource() }
    val cancelPx = voiceHoldCancelPx()
    val lockPx = with(LocalDensity.current) { VoiceHoldLockDistance.toPx() }
    val iconSize = if (look.classic) 24.dp else 23.dp
    Box(
        modifier = Modifier
            .size(look.buttonSize)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick(label = label) {
                    voice.startHandsFree()
                    true
                }
            }
            .voiceHoldGesture(
                state = voiceHold,
                enabled = true,
                isRtl = isRtl,
                cancelDistancePx = cancelPx,
                lockDistancePx = lockPx,
                interactionSource = interaction,
                handlers = { voice.hold }
            ),
        contentAlignment = Alignment.Center
    ) {
        val fill = colors.brightGreen
        val micModifier = Modifier
            .matchParentSize()
            // The big mic starts out exactly as big as this one and takes over once it grows.
            .graphicsLayer { alpha = if (voiceHold.presence.value > 0f) 0f else 1f }
        val icon: @Composable () -> Unit = {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = fill.contrastingContentColor(),
                modifier = Modifier.size(iconSize)
            )
        }
        if (look.classic) {
            Box(
                modifier = micModifier
                    .clip(CircleShape)
                    .background(fill)
                    .indication(interaction, ripple()),
                contentAlignment = Alignment.Center
            ) { icon() }
        } else {
            // Green glass like the send button it turns into.
            WuppGlassTintedCircle(
                color = fill,
                modifier = micModifier,
                backdropState = c.backdrop
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .indication(interaction, ripple())
                )
                icon()
            }
        }
        if (voiceHold.isOnScreen) {
            VoiceHoldMicOverlay(
                state = voiceHold,
                isRtl = isRtl,
                cancelDistancePx = cancelPx,
                lockDistancePx = lockPx,
                buttonSize = look.buttonSize,
                buttonIconSize = iconSize
            )
        }
        VoiceHoldTip(voiceHold)
    }
}

@Composable
internal fun voiceHoldCancelPx(): Float {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    return with(LocalDensity.current) { voiceHoldCancelDistancePx(screenWidthDp.dp.toPx(), density) }
}
