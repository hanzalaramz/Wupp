package com.wa.beastclient.ui.components

import com.wa.beastclient.core.i18n.appString

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.wa.beastclient.ui.theme.WuppTextSize
import androidx.compose.ui.res.stringResource
import com.wa.beastclient.R

/** Pages shown by the lightbox: the surrounding chat media when [target] is part of it. */
internal fun resolveLightboxPages(target: MessageEntity, gallery: List<MessageEntity>): List<MessageEntity> =
    if (gallery.any { it.id == target.id }) gallery else listOf(target)

internal fun resolveLightboxStartIndex(pages: List<MessageEntity>, targetId: String): Int =
    pages.indexOfFirst { it.id == targetId }.coerceAtLeast(0)

internal fun resolveLightboxPageKey(pages: List<MessageEntity>, index: Int): String =
    pages.getOrNull(index)?.id ?: "page_$index"

/** Largest side kept in memory for full-screen photos so big camera images never OOM. */
private const val LIGHTBOX_MAX_BITMAP_SIDE = 2400

private fun decodeLightboxBitmap(file: File): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
    var sample = 1
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        while (bounds.outWidth / sample > LIGHTBOX_MAX_BITMAP_SIDE ||
            bounds.outHeight / sample > LIGHTBOX_MAX_BITMAP_SIDE
        ) {
            sample *= 2
        }
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap() }.getOrNull()
}

/**
 * Pinch-zoom + pan detector that only claims touches while zooming (two fingers) or while the
 * image is already zoomed in, so one-finger swipes at 1x still reach the surrounding pager.
 */
private suspend fun PointerInputScope.detectLightboxZoomPan(
    isZoomed: () -> Boolean,
    onGesture: (zoom: Float, pan: Offset) -> Unit
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            val canceled = event.changes.any { it.isConsumed }
            if (!canceled && (pressedCount > 1 || isZoomed())) {
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoom != 1f || pan != Offset.Zero) {
                    onGesture(zoom, pan)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        } while (!canceled && event.changes.any { it.pressed })
    }
}

@Composable
fun FullScreenMediaViewer(
    msg: MessageEntity,
    senderDisplayName: String,
    onDismiss: () -> Unit,
    onSaveToGallery: (MessageEntity) -> Unit,
    onReply: ((MessageEntity) -> Unit)? = null,
    onQuickReaction: ((MessageEntity, String) -> Unit)? = null,
    gallery: List<MessageEntity> = emptyList(),
    senderDisplayNameFor: (MessageEntity) -> String = { senderDisplayName }
) {
    val pages = remember(msg.id, gallery) { resolveLightboxPages(msg, gallery) }
    val pagerState = rememberPagerState(
        initialPage = resolveLightboxStartIndex(pages, msg.id),
        pageCount = { pages.size }
    )
    var syncedInitialForGallery by remember(msg.id) { mutableStateOf(false) }
    LaunchedEffect(msg.id, pages) {
        if (!syncedInitialForGallery && gallery.any { it.id == msg.id }) {
            val targetIdx = resolveLightboxStartIndex(pages, msg.id)
            if (pagerState.currentPage != targetIdx) {
                pagerState.scrollToPage(targetIdx)
            }
            syncedInitialForGallery = true
        }
    }
    val current = pages.getOrElse(pagerState.currentPage) { msg }
    val mediaFile = remember(current.id, current.localMediaPath) {
        current.localMediaPath?.takeIf { it.isNotBlank() }?.let { path ->
            File(path).takeIf { it.exists() && it.length() > 0L }
        }
    }

    var showChrome by remember { mutableStateOf(true) }
    var showOverflow by remember { mutableStateOf(false) }

    val use24Hour = LocalWuppUse24Hour.current
    val formattedTime = remember(current.timestamp, use24Hour) {
        if (current.timestamp > 0L) {
            val pattern = if (use24Hour) "MMMM d, HH:mm" else "MMMM d, h:mm a"
            SimpleDateFormat(pattern, Locale.getDefault()).format(Date(current.timestamp))
        } else {
            ""
        }
    }
    val headerTitle = if (current.isFromMe) {
        "You"
    } else {
        senderDisplayNameFor(current).ifBlank { current.senderName.ifBlank { "Contact" } }
    }
    val positionLabel = if (pages.size > 1) "${pagerState.currentPage + 1} / ${pages.size}" else ""

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { index -> resolveLightboxPageKey(pages, index) }
            ) { pageIndex ->
                val pageMsg = pages.getOrElse(pageIndex) { msg }
                MediaLightboxPage(
                    msg = pageMsg,
                    isActivePage = pagerState.settledPage == pageIndex,
                    showChrome = showChrome,
                    onToggleChrome = { showChrome = !showChrome }
                )
            }

            // Top bar overlay with AMOLED dark-glass circular action orbs
            val darkOrbBg = Color(0xD914181D)
            val darkOrbBorder = Color.White.copy(alpha = 0.14f)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LightboxDarkOrb(
                        onClick = onDismiss,
                        bgColor = darkOrbBg,
                        borderColor = darkOrbBorder
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = appString(R.string.full_screen_status_viewer_back),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp)
                    ) {
                        Text(
                            text = headerTitle,
                            color = Color.White,
                            fontSize = WuppTextSize.Title,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = listOf(formattedTime, positionLabel)
                            .filter { it.isNotBlank() }
                            .joinToString("  ·  ")
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                color = Color(0xFFB8C0C6),
                                fontSize = WuppTextSize.Label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (current.isDeletedBySender || current.isViewOnce) {
                            Row(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (current.isDeletedBySender) {
                                    Text(
                                        text = formatDeletedLabel(
                                            deletedAtMs = current.deletedAt,
                                            fallbackTimestampMs = current.timestamp,
                                            includeSeconds = LocalWuppShowSeconds.current,
                                            use24Hour = use24Hour
                                        ),
                                        color = Color(0xFFFF6B6B),
                                        fontSize = WuppTextSize.Caption,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFF3A1417))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                if (current.isViewOnce) {
                                    Text(
                                        text = stringResource(R.string.ui_full_screen_media_viewer_view_once),
                                        color = Color(0xFF2BC46D),
                                        fontSize = WuppTextSize.Caption,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFF0E2C1F))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (mediaFile != null) {
                        LightboxDarkOrb(
                            onClick = { onSaveToGallery(current) },
                            bgColor = darkOrbBg,
                            borderColor = darkOrbBorder
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = appString(R.string.ui_media_vault_save_to_gallery),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (onReply != null) {
                        LightboxDarkOrb(
                            onClick = {
                                onReply(current)
                                onDismiss()
                            },
                            bgColor = darkOrbBg,
                            borderColor = darkOrbBorder
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Reply,
                                contentDescription = appString(R.string.ui_full_screen_media_viewer_reply),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Box {
                        LightboxDarkOrb(
                            onClick = { showOverflow = true },
                            bgColor = darkOrbBg,
                            borderColor = darkOrbBorder
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = appString(R.string.full_screen_status_viewer_more),
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                            containerColor = Color(0xFF14181D)
                        ) {
                            if (mediaFile != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ui_full_screen_media_viewer_save_to_gallery), color = Color.White) },
                                    onClick = {
                                        showOverflow = false
                                        onSaveToGallery(current)
                                    }
                                )
                            }
                            if (onReply != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ui_full_screen_media_viewer_reply), color = Color.White) },
                                    onClick = {
                                        showOverflow = false
                                        onReply(current)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom caption + AMOLED Reply pill + Quick emoji reaction orbs
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (current.body.isNotBlank()) {
                        Text(
                            text = current.body,
                            color = Color.White,
                            fontSize = WuppTextSize.BodyLarge,
                            lineHeight = 20.sp
                        )
                    }
                    if (onReply != null || onQuickReaction != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            if (onReply != null) {
                                val replyInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .expressivePressScale(replyInteraction, pressedScale = 0.97f)
                                        .clip(CircleShape)
                                        .background(Color(0xE812161B))
                                        .border(0.65.dp, darkOrbBorder, CircleShape)
                                        .clickable(
                                            interactionSource = replyInteraction,
                                            indication = null
                                        ) {
                                            onReply(current)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = stringResource(R.string.ui_full_screen_media_viewer_reply_2),
                                        color = Color(0xFFB8C0C6),
                                        fontSize = WuppTextSize.BodyLarge
                                    )
                                }
                            }
                            if (onQuickReaction != null) {
                                listOf("❤️", "🙏", "👍", "😊").forEach { emoji ->
                                    LightboxDarkOrb(
                                        onClick = { onQuickReaction(current, emoji) },
                                        bgColor = Color(0xE812161B),
                                        borderColor = darkOrbBorder
                                    ) {
                                        Text(text = emoji, fontSize = WuppTextSize.TitleLarge, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightboxDarkOrb(
    onClick: () -> Unit,
    bgColor: Color,
    borderColor: Color,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(38.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .background(bgColor)
            .border(0.65.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private class LightboxImageLoad(val bitmap: ImageBitmap?)

@Composable
private fun MediaLightboxPage(
    msg: MessageEntity,
    isActivePage: Boolean,
    showChrome: Boolean,
    onToggleChrome: () -> Unit
) {
    val mediaFile = remember(msg.id, msg.localMediaPath) {
        msg.localMediaPath?.takeIf { it.isNotBlank() }?.let { path ->
            File(path).takeIf { it.exists() && it.length() > 0L }
        }
    }
    val isVideo = msg.mimeType.startsWith("video/", ignoreCase = true) ||
        (msg.msgType.uppercase() == "VIDEO") ||
        (msg.msgType.uppercase() == "GIF" && mediaFile != null && !mediaFile.extension.equals("gif", ignoreCase = true) && !msg.mimeType.equals("image/gif", ignoreCase = true))
    val isImageGif = msg.mimeType.equals("image/gif", ignoreCase = true) ||
        mediaFile?.extension.equals("gif", ignoreCase = true) == true
    val isAudio = msg.msgType.uppercase() == "PTT" || msg.msgType.uppercase() == "AUDIO" ||
        msg.mimeType.startsWith("audio/", ignoreCase = true)

    when {
        isAudio && mediaFile != null -> {
            if (isActivePage) {
                AudioLightboxStage(
                    file = mediaFile,
                    durationSec = msg.durationSec,
                    label = if (msg.msgType.equals("PTT", ignoreCase = true)) appString(R.string.full_screen_media_viewer_voice_message) else appString(R.string.full_screen_media_viewer_audio_message),
                    onToggleChrome = onToggleChrome
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
        }

        isImageGif && mediaFile != null -> {
            coil3.compose.AsyncImage(
                model = mediaFile,
                contentDescription = msg.body,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onToggleChrome)
            )
        }

        isVideo && mediaFile != null -> {
            // Only the settled page owns a player so neighbouring videos never start playing mid-swipe.
            if (isActivePage) {
                VideoLightboxStage(
                    file = mediaFile,
                    showChrome = showChrome,
                    onToggleChrome = onToggleChrome
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
        }

        mediaFile != null -> {
            val load by produceState<LightboxImageLoad?>(initialValue = null, mediaFile) {
                value = LightboxImageLoad(
                    withContext(Dispatchers.IO) { decodeLightboxBitmap(mediaFile) }
                )
            }
            val bitmap = load?.bitmap
            when {
                bitmap != null -> ZoomableLightboxImage(
                    msgId = msg.id,
                    bitmap = bitmap,
                    contentDescription = msg.body,
                    onToggleChrome = onToggleChrome
                )

                load == null -> Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                else -> LightboxMessagePlaceholder(msg = msg, onToggleChrome = onToggleChrome)
            }
        }

        else -> LightboxMessagePlaceholder(msg = msg, onToggleChrome = onToggleChrome)
    }
}

@Composable
private fun ZoomableLightboxImage(
    msgId: String,
    bitmap: ImageBitmap,
    contentDescription: String,
    onToggleChrome: () -> Unit
) {
    var scale by remember(msgId) { mutableFloatStateOf(1f) }
    var offsetX by remember(msgId) { mutableFloatStateOf(0f) }
    var offsetY by remember(msgId) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(msgId) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            scale = 2.4f
                        }
                    }
                )
            }
            .pointerInput(msgId) {
                detectLightboxZoomPan(isZoomed = { scale > 1.02f }) { zoom, pan ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    if (nextScale > 1.02f) {
                        val maxOffset = (nextScale - 1f) * 650f
                        offsetX = (offsetX + pan.x).coerceIn(-maxOffset, maxOffset)
                        offsetY = (offsetY + pan.y).coerceIn(-maxOffset, maxOffset)
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
        )
    }
}

@Composable
private fun LightboxMessagePlaceholder(
    msg: MessageEntity,
    onToggleChrome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable { onToggleChrome() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = if (msg.localMediaPath.isNullOrBlank()) appString(R.string.full_screen_media_viewer_downloading_media) else appString(R.string.full_screen_media_viewer_unable_to_open_media_file),
                color = Color.White,
                fontSize = WuppTextSize.BodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (msg.body.isNotBlank()) {
                Text(
                    text = msg.body,
                    color = Color(0xFFB8C2C7),
                    fontSize = WuppTextSize.BodySmall
                )
            }
        }
    }
}

@Composable
private fun VideoLightboxStage(
    file: File,
    showChrome: Boolean = true,
    onToggleChrome: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(file.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    var isPlaying by remember(player) { mutableStateOf(true) }
    var playbackFailed by remember(player) { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackFailed = true
                isPlaying = false
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isPlaying) {
        while (true) {
            durationMs = player.duration.coerceAtLeast(0L)
            positionMs = player.currentPosition.coerceAtLeast(0L)
            delay(200L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggleChrome
            ),
        contentAlignment = Alignment.Center
    ) {
        AspectFitVideoSurface(
            player = player,
            file = file,
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(
            visible = showChrome || !isPlaying,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable {
                        if (playbackFailed) {
                            playbackFailed = false
                            player.prepare()
                            player.play()
                        } else if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0L)
                            player.play()
                        } else if (player.isPlaying) {
                            player.pause()
                        } else {
                            player.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = when {
                        playbackFailed -> appString(R.string.full_screen_media_viewer_retry_playback)
                        isPlaying -> appString(R.string.full_screen_media_viewer_pause)
                        else -> appString(R.string.full_screen_media_viewer_play)
                    },
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        if (playbackFailed) {
            Text(
                text = stringResource(R.string.ui_full_screen_media_viewer_video_couldn_t_play_tap),
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).offset(y = 52.dp)
            )
        }
        AnimatedVisibility(
            visible = !playbackFailed && durationMs > 0L && (showChrome || !isPlaying),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 92.dp)
            ) {
                Slider(
                    value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        player.seekTo((frac * durationMs).toLong())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF2BC46D),
                        activeTrackColor = Color(0xFF2BC46D),
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    )
                )
            }
        }
    }
}

@Composable
private fun AudioLightboxStage(
    file: File,
    durationSec: Int,
    label: String,
    onToggleChrome: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(file.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    var isPlaying by remember(player) { mutableStateOf(true) }
    var playbackFailed by remember(player) { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf((durationSec.coerceAtLeast(0) * 1000L)) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackFailed = true
                isPlaying = false
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    positionMs = 0L
                    player.seekTo(0L)
                    player.playWhenReady = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            val dur = player.duration
            if (dur > 0L) durationMs = dur
            positionMs = player.currentPosition.coerceAtLeast(0L)
            delay(100L)
        }
    }

    fun formatSec(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(total / 60L, total % 60L)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onToggleChrome),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF202B32)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = appString(R.string.full_screen_media_viewer_voice_message),
                    tint = Color(0xFF2BC46D),
                    modifier = Modifier.size(56.dp)
                )
            }
            Text(
                text = if (playbackFailed) appString(R.string.full_screen_media_viewer_audio_couldn_t_play_tap_play) else label,
                color = Color.White,
                fontSize = WuppTextSize.Title,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2BC46D))
                    .clickable {
                        if (playbackFailed) {
                            playbackFailed = false
                            player.prepare()
                            player.play()
                        } else if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0L)
                            player.play()
                        } else if (player.isPlaying) {
                            player.pause()
                        } else {
                            player.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = when {
                        playbackFailed -> appString(R.string.full_screen_media_viewer_retry_playback)
                        isPlaying -> appString(R.string.full_screen_media_viewer_pause)
                        else -> appString(R.string.full_screen_media_viewer_play)
                    },
                    tint = Color(0xFF0C1317),
                    modifier = Modifier.size(36.dp)
                )
            }
            val safeDur = durationMs.coerceAtLeast(1L)
            Slider(
                value = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
                enabled = !playbackFailed && durationMs > 0L,
                onValueChange = { frac ->
                    player.seekTo((frac * safeDur).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF2BC46D),
                    activeTrackColor = Color(0xFF2BC46D),
                    inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                )
            )
            Text(
                text = "${formatSec(positionMs)} / ${formatSec(durationMs)}",
                color = Color(0xFFD0D6DA),
                fontSize = WuppTextSize.BodySmall
            )
        }
    }
}
