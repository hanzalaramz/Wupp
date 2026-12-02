package com.wa.beastclient.ui.components

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

/**
 * Link card: small image on the side, then title, description and site name.
 * Shown inside message bubbles and above the message box while typing a link.
 */
@Composable
fun LinkPreviewCard(
    url: String,
    title: String,
    description: String,
    thumbnail: ImageBitmap?,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null
) {
    val colors = LocalWaColors.current
    val uriHandler = LocalUriHandler.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val host = runCatching { URL(url).host.removePrefix("www.") }.getOrDefault(url)
    val autoDir = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(WuppRadius.Medium))
                .background(colors.quotedBg)
                .clickable(enabled = onDismiss == null) { openLinkInWuppFirst(context, uriHandler, url) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(72.dp)
                        .fillMaxHeight()
                        .sizeIn(minHeight = 72.dp)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 10.dp,
                        end = if (onDismiss != null) 30.dp else 10.dp,
                        top = 7.dp,
                        bottom = 7.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (title.isNotBlank()) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = WuppTextSize.Body,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = autoDir,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.BodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = autoDir,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (host.isNotBlank()) {
                    Text(
                        text = host,
                        color = colors.textSecondary.copy(alpha = 0.8f),
                        fontSize = WuppTextSize.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (onDismiss != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(21.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = appString(R.string.link_preview_card_remove_link_preview),
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

/** Loads a saved preview thumbnail off the main thread. */
@Composable
fun rememberLinkThumb(path: String): ImageBitmap? {
    val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = if (path.isBlank()) null else withContext(Dispatchers.IO) {
            runCatching {
                File(path).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    return bmp
}

/** Decodes an in-memory preview thumbnail (composer, before sending). */
@Composable
fun rememberLinkThumb(bytes: ByteArray?): ImageBitmap? {
    val bmp by produceState<ImageBitmap?>(initialValue = null, key1 = bytes) {
        value = if (bytes == null || bytes.isEmpty()) null else withContext(Dispatchers.Default) {
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
    return bmp
}
