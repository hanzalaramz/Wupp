package com.wa.beastclient.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.OutboxStatus
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.media.MediaThumbs
import com.wa.beastclient.ui.components.MediaAlbum
import com.wa.beastclient.ui.components.MediaBubbleSizing
import com.wa.beastclient.ui.components.MessageMetaCluster
import com.wa.beastclient.ui.components.UploadStateOverlay
import com.wa.beastclient.ui.components.formatMessageClock
import com.wa.beastclient.ui.components.trackMediaOrigin
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.LocalScreenSettled
import com.wa.beastclient.ui.motion.awaitScreenSettled
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppBubbleRadiusDp
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Photos and videos sent together, as one bubble: a 2×2 grid like WhatsApp, with "+N" on the
 * last tile when there are more. Tapping a tile opens it full screen; "+N" opens the album page.
 */
@Composable
internal fun MediaAlbumGrid(
    items: List<ChatMessage>,
    newest: ChatMessage,
    edge: MediaEdge,
    isSelectionMode: Boolean,
    isItemDownloading: (String) -> Boolean,
    onOpenItem: (ChatMessage) -> Unit,
    onDownloadItem: (ChatMessage, Boolean) -> Unit,
    onOpenAlbum: () -> Unit,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    showTime: Boolean = true,
    onCancelItemUpload: (ChatMessage) -> Unit = {},
    onRetryItemUpload: (ChatMessage) -> Unit = {}
) {
    val showSeconds = LocalWuppShowSeconds.current
    val use24Hour = LocalWuppUse24Hour.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val gap = 3.dp
    val gridWidth = MediaBubbleSizing.maxWidthFor(screenWidthDp).dp
    val tileSize = (gridWidth - gap) / 2
    // Without a frame the bubble itself rounds the corners.
    val cornerRadius = if (edge.flush) 0.dp else (LocalWuppBubbleRadiusDp.current.toFloat() - 3f).coerceAtLeast(4f).dp
    val shown = items.take(MediaAlbum.GRID_TILES)
    val extra = MediaAlbum.hiddenCount(items.size)
    // Rows of tiles, keeping the album square: two stacked, three as one wide and two below,
    // four or more as a 2×2 grid.
    val rows = when (shown.size) {
        2 -> shown.map { listOf(it) }
        3 -> listOf(shown.take(1), shown.drop(1))
        else -> shown.chunked(2)
    }
    Box(
        modifier = Modifier
            .width(gridWidth + edge.tail)
            .clip(RoundedCornerShape(cornerRadius))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            var tileIdx = 0
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEachIndexed { column, item ->
                        // The tile beside the tail fills it.
                        val tailWidth = (if (column == 0) edge.tailStart else 0.dp) +
                            (if (column == row.lastIndex) edge.tailEnd else 0.dp)
                        val isPlusTile = extra > 0 && tileIdx == MediaAlbum.GRID_TILES - 1
                        tileIdx++
                        MediaAlbumTile(
                            item = item,
                            size = tileSize,
                            modifier = Modifier.size((if (row.size == 1) gridWidth else tileSize) + tailWidth, tileSize),
                            plusCount = if (isPlusTile) extra else 0,
                            isDownloading = isItemDownloading(item.id),
                            onClick = {
                                when {
                                    isSelectionMode -> onToggleSelect()
                                    isPlusTile -> onOpenAlbum()
                                    !item.localMediaPath.isNullOrBlank() -> onOpenItem(item)
                                    else -> onDownloadItem(item, true)
                                }
                            },
                            onLongPress = onLongPress,
                            onAutoDownload = { onDownloadItem(item, false) },
                            // The "+N" tile stays a door to the album page.
                            showUploadState = !isPlusTile && !isSelectionMode && item.isFromMe &&
                                (item.deliveryStatus == OutboxStatus.PENDING || item.deliveryStatus == OutboxStatus.FAILED),
                            onCancelUpload = { onCancelItemUpload(item) },
                            onRetryUpload = { onRetryItemUpload(item) }
                        )
                    }
                }
            }
        }
        // The time of the newest item, over the last tile (under the caption when there is one).
        if (showTime) Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = PhotoTimeEnd + edge.tailEnd, bottom = PhotoTimeBottom)
        ) {
            MessageMetaCluster(
                timeText = formatMessageClock(newest.timestamp, includeSeconds = showSeconds, use24Hour = use24Hour),
                isEdited = false,
                isEphemeral = newest.isEphemeral,
                isFromMe = newest.isFromMe,
                deliveryStatus = newest.deliveryStatus,
                tintOverride = PhotoTimeColor,
                isPinned = newest.isPinned,
                onPhoto = true
            )
        }
    }
}

/** One square tile of an album: the picture, or its blurred preview with a download button. */
@Composable
private fun MediaAlbumTile(
    item: ChatMessage,
    size: androidx.compose.ui.unit.Dp,
    plusCount: Int,
    isDownloading: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onAutoDownload: () -> Unit,
    modifier: Modifier = Modifier.size(size),
    /** Part A6.5: shows this photo's upload, with X, while it is being sent. */
    showUploadState: Boolean = false,
    onCancelUpload: () -> Unit = {},
    onRetryUpload: () -> Unit = {}
) {
    val colors = LocalWaColors.current
    val isVideo = item.msgType == "VIDEO" || item.mimeType.startsWith("video/", ignoreCase = true)
    val localFile = remember(item.localMediaPath) {
        item.localMediaPath?.takeIf { it.isNotBlank() }?.let { p ->
            File(p).takeIf { it.exists() && it.length() > 0L }
        }
    }
    val previewKey = localFile?.let { mediaPreviewCacheKey(it.absolutePath, isVideo) }
    val settled = LocalScreenSettled.current
    val preview by produceState(
        initialValue = previewKey?.let { MediaPreviewCache.get(it)?.bitmap },
        key1 = localFile?.absolutePath,
        key2 = isVideo
    ) {
        if (localFile != null && previewKey != null && value == null) {
            awaitScreenSettled(settled)
            value = withContext(Dispatchers.IO) { loadMediaPreviewMeta(localFile.absolutePath, isVideo).bitmap }
        }
    }
    val thumbContext = LocalContext.current
    val needsThumb = preview == null
    val thumb by produceState(
        initialValue = if (needsThumb) MediaThumbs.cachedBlurred(item.id) else null,
        item.id,
        needsThumb
    ) {
        if (needsThumb && value == null) {
            value = withContext(Dispatchers.IO) { MediaThumbs.loadBlurred(thumbContext, item.id) }
        }
    }
    // Photos fetch on their own like a single photo does; videos wait for a tap.
    LaunchedEffect(item.id, localFile != null) {
        if (localFile == null && !isVideo && !isDownloading) onAutoDownload()
    }
    Box(
        modifier = modifier
            .trackMediaOrigin(item.id)
            .background(colors.quotedBg)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        contentAlignment = Alignment.Center
    ) {
        val picture = preview ?: thumb
        if (picture != null) {
            Image(
                bitmap = picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (plusCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$plusCount",
                    color = Color.White,
                    fontSize = WuppTextSize.DisplayLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            return@Box
        }
        if (showUploadState) {
            UploadStateOverlay(
                messageId = item.id,
                notSent = item.deliveryStatus == OutboxStatus.FAILED,
                onCancel = onCancelUpload,
                onRetry = onRetryUpload,
                size = 40.dp
            )
        } else if (localFile == null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = appString(R.string.chat_doc_download, item.msgType),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        } else if (isVideo) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = appString(R.string.chat_play_video),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        if (isVideo && item.durationSec > 0) {
            Text(
                text = formatVideoDuration(item.durationSec),
                color = Color.White,
                fontSize = WuppTextSize.Caption,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 5.dp)
            )
        }
    }
}

/** Every photo and video of one album, full width, like WhatsApp's album page. */
@Composable
internal fun MediaAlbumPage(
    items: List<ChatMessage>,
    title: String,
    isItemDownloading: (String) -> Boolean,
    onOpenItem: (ChatMessage) -> Unit,
    onDownloadItem: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.chatCanvas)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = appString(R.string.full_screen_status_viewer_back),
                        tint = colors.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.Title,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = appString(R.string.chat_album_items, items.size),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.BodySmall
                    )
                }
            }
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(count = items.size, key = { items[it].id }) { i ->
                    val item = items[i]
                    val ratio = if (item.mediaWidth > 0 && item.mediaHeight > 0) {
                        (item.mediaWidth.toFloat() / item.mediaHeight).coerceIn(0.5f, 2f)
                    } else 1f
                    MediaAlbumTile(
                        item = item,
                        size = 0.dp,
                        plusCount = 0,
                        isDownloading = isItemDownloading(item.id),
                        onClick = {
                            if (!item.localMediaPath.isNullOrBlank()) onOpenItem(item) else onDownloadItem(item)
                        },
                        onLongPress = {},
                        onAutoDownload = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .clip(RoundedCornerShape(WuppRadius.Small))
                    )
                }
            }
        }
    }
}
