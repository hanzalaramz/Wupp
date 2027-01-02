package com.wa.beastclient.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.media.MediaThumbs
import com.wa.beastclient.data.media.StickerSoundPlayer
import com.wa.beastclient.ui.components.AnimatedStickerImage
import com.wa.beastclient.ui.components.MessageMetaCluster
import com.wa.beastclient.ui.components.formatMessageClock
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppStickerSizeDp
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import java.io.File

/** A sticker: no bubble, with the time in a small dark pill. */
@Composable
internal fun StickerBody(
    msg: ChatMessage,
    localPath: String?,
    isDownloadingMedia: Boolean,
    mediaDownloadError: String?,
    actions: BubbleActions
) {
    val localFile = remember(localPath) { localPath?.let(::File) }
    var replayNonce by remember(msg.id) { mutableStateOf(0) }
    // Size picked in Settings > Chats (#499); placeholders scale with it.
    val stickerDp = LocalWuppStickerSizeDp.current
    val placeholderDp = (stickerDp * 14 / 15).dp

    LaunchedEffect(msg.id, localFile != null) {
        if (localFile == null && !isDownloadingMedia && mediaDownloadError == null) {
            actions.download(msg, askedFor = false)
        }
    }

    Box(
        modifier = Modifier
            .sizeIn(
                minWidth = (stickerDp * 4 / 5).dp,
                minHeight = (stickerDp * 4 / 5).dp,
                maxWidth = (stickerDp + 10).dp,
                maxHeight = (stickerDp + 10).dp
            )
            .combinedClickable(
                onClick = {
                    when {
                        actions.isPicking -> actions.pick(msg)
                        localFile == null -> actions.download(msg, askedFor = true)
                        else -> {
                            replayNonce++
                            actions.openSticker(msg)
                        }
                    }
                },
                onLongClick = { actions.pick(msg) }
            )
    ) {
        if (localFile != null) {
            AnimatedStickerImage(
                file = localFile,
                contentDescription = appString(R.string.ui_chat_sticker),
                maxDecodeDimPx = 512,
                replayNonce = replayNonce,
                modifier = Modifier
                    .size(stickerDp.dp)
                    .align(Alignment.Center),
                placeholder = {
                    Box(
                        modifier = Modifier
                            .size(placeholderDp)
                            .clip(RoundedCornerShape(WuppRadius.Medium))
                            .background(Color.Black.copy(alpha = 0.08f))
                    )
                }
            )
        } else if (isDownloadingMedia) {
            Box(
                modifier = Modifier
                    .size(placeholderDp)
                    .align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = Color.White.copy(alpha = 0.8f),
                    strokeWidth = 2.5.dp
                )
            }
        } else {
            // Placeholder / tap to download, over the sticker's own small preview when it came with one (#403).
            val stickerCtx = LocalContext.current
            val previewBitmap = remember(msg.id) {
                runCatching {
                    val f = MediaThumbs.stickerFile(stickerCtx, msg.id)
                    if (f.exists() && f.length() > 0L) android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
            Box(
                modifier = Modifier
                    .size(placeholderDp)
                    .clip(RoundedCornerShape(WuppRadius.Medium))
                    .background(Color.Black.copy(alpha = 0.15f))
                    .align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp)
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tab_sticker),
                        contentDescription = appString(R.string.chat_download_sticker),
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (mediaDownloadError != null) appString(R.string.scheduled_messages_retry) else appString(R.string.chat_tap_to_load),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = WuppTextSize.Caption
                    )
                    // Size before downloading, like WhatsApp (#403).
                    if (msg.fileSize > 0L && mediaDownloadError == null) {
                        val stickerContext = LocalContext.current
                        Text(
                            text = remember(msg.fileSize) {
                                android.text.format.Formatter.formatShortFileSize(stickerContext, msg.fileSize)
                            },
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = WuppTextSize.Caption
                        )
                    }
                }
            }
        }

        // Stickers that carry a sound get a speaker button, muted until tapped (#403).
        if (msg.durationSec > 0 && !actions.isPicking) {
            StickerSoundButton(
                msg = msg,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 4.dp, top = 4.dp)
            )
        }

        // WhatsApp-style floating dark timestamp pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 4.dp, bottom = 4.dp)
                .clip(RoundedCornerShape(WuppRadius.Small))
                .background(WuppChatColors.StickerTimePill)
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            MessageMetaCluster(
                timeText = formatMessageClock(msg.timestamp, includeSeconds = LocalWuppShowSeconds.current, use24Hour = LocalWuppUse24Hour.current),
                isEdited = msg.isEdited,
                isEphemeral = msg.isEphemeral,
                isDeleted = msg.isDeletedBySender,
                deletedAtMs = msg.deletedAt,
                isFromMe = msg.isFromMe,
                deliveryStatus = msg.deliveryStatus,
                isPinned = msg.isPinned,
                tintOverride = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

/**
 * Speaker button on a sticker that has a sound (#403). The sound is fetched only when tapped,
 * then plays once. Tapping again while it plays stops it.
 */
@Composable
private fun StickerSoundButton(msg: ChatMessage, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val playingId by StickerSoundPlayer.playingId.collectAsStateWithLifecycle()
    val soundPaths by WaRealtimeService.stickerSoundPaths.collectAsStateWithLifecycle()
    val downloadingIds by WaRealtimeService.downloadingMediaIds.collectAsStateWithLifecycle()
    val failedIds by WaRealtimeService.failedMediaIds.collectAsStateWithLifecycle()
    val soundId = remember(msg.id) { WaRealtimeService.stickerSoundId(msg.id) }
    val soundPath = soundPaths[msg.id]
    val isPlaying = playingId == msg.id
    val isFetching = soundId in downloadingIds
    var playWhenReady by remember(msg.id) { mutableStateOf(false) }

    // Play as soon as the sound the user asked for arrives; give up if it fails.
    LaunchedEffect(playWhenReady, soundPath, soundId in failedIds) {
        if (!playWhenReady) return@LaunchedEffect
        if (soundPath != null) {
            playWhenReady = false
            StickerSoundPlayer.play(context, msg.id, soundPath)
        } else if (soundId in failedIds) {
            playWhenReady = false
        }
    }
    // Stop when the chat closes. Scrolling away is caught below, because the list keeps the bubble
    // around a little longer than it's on screen.
    DisposableEffect(msg.id) {
        onDispose { StickerSoundPlayer.stopIfPlaying(msg.id) }
    }

    val label = appString(if (isPlaying) R.string.chat_sticker_sound_stop else R.string.chat_sticker_sound_play)
    Box(
        modifier = modifier
            .onVisibilityChanged(minFractionVisible = 0f) { visible ->
                if (!visible) {
                    playWhenReady = false
                    StickerSoundPlayer.stopIfPlaying(msg.id)
                }
            }
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClickLabel = label) {
                when {
                    isPlaying -> StickerSoundPlayer.stop()
                    soundPath != null && File(soundPath).exists() ->
                        StickerSoundPlayer.play(context, msg.id, soundPath)
                    else -> {
                        playWhenReady = true
                        WaRealtimeService.requestStickerSoundDownload(context, msg)
                    }
                }
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (isFetching && playWhenReady) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = Color.White,
                strokeWidth = 1.5.dp
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
