package com.wa.beastclient.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.ui.components.NotSentRed
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.WuppThemeMode
import java.util.Locale

// The small labels between messages and under them.

@Composable
internal fun MessageTagLabel(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaColors.current
    // A bit brighter than secondary text, on a soft rounded background, so it reads at a glance.
    val tint = lerp(colors.textSecondary, colors.textPrimary, 0.35f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(WuppRadius.Small))
            .background(colors.textPrimary.copy(alpha = 0.08f))
            .padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            color = tint,
            fontSize = WuppTextSize.BodySmall,
            fontStyle = FontStyle.Italic,
            maxLines = 1
        )
    }
}

@Composable
internal fun DateHeaderPill(timestamp: Long) {
    val colors = LocalWaColors.current
    // Solid, so it reads over any bubble it floats above. In dark mode it's a quiet shade between
    // the chat and a bubble, with no line around it, like WhatsApp's.
    val pillBg = when {
        !colors.isDark -> WuppChatColors.DayLabelLight
        // The other dark themes have a darker chat, where that shade would vanish.
        colors.themeMode != WuppThemeMode.DARK -> lerp(colors.chatCanvas, colors.incomingBubble, 0.7f)
        else -> lerp(colors.chatCanvas, colors.incomingBubble, 0.35f)
    }
    val pillBorder = if (colors.isDark) Color.Transparent else Color.Black.copy(alpha = 0.08f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .border(0.65.dp, pillBorder, CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatChatDateHeader(timestamp),
                color = if (colors.isDark) colors.textSecondary else colors.textPrimary.copy(alpha = 0.88f),
                fontSize = WuppTextSize.Label,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun UnreadMessagesDividerPill(unreadCount: Int) {
    val colors = LocalWaColors.current
    val bandBg = if (colors.isDark) WuppChatColors.UnreadBandDark else WuppChatColors.UnreadBandLight
    val pillBg = if (colors.isDark) WuppChatColors.UnreadLabelDark else WuppChatColors.UnreadLabelLight
    val pillBorder = if (colors.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .background(bandBg)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .border(0.7.dp, pillBorder, CircleShape)
                .padding(horizontal = 16.dp, vertical = 5.dp)
        ) {
            Text(
                text = WaRealtimeService.formatUnreadDividerLabel(unreadCount),
                color = colors.textPrimary,
                fontSize = WuppTextSize.BodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun SystemNoticePill(text: String) {
    if (text.isBlank()) return
    val colors = LocalWaColors.current
    val pillBg = if (colors.isDark) WuppChatColors.NoticeDark else WuppChatColors.NoticeLight
    val pillBorder = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(WuppRadius.Large))
                .background(pillBg)
                .border(0.65.dp, pillBorder, RoundedCornerShape(WuppRadius.Large))
                .padding(horizontal = 13.dp, vertical = 6.dp)
        ) {
            Text(
                text = text,
                color = colors.textSecondary,
                fontSize = WuppTextSize.Label
            )
        }
    }
}

/** "5 replies" under a community announcement (#395). */
@Composable
internal fun AnnouncementRepliesPill(
    replies: List<ChatMessage>,
    alignEnd: Boolean,
    startInset: Dp,
    onClick: () -> Unit
) {
    val colors = LocalWaColors.current
    // Who replied, newest first, one face per person (#481), like the reply bar under a post
    // in WhatsApp and Telegram.
    val faces = remember(replies) {
        replies.sortedByDescending { it.timestamp }
            .distinctBy { it.senderJid.ifBlank { it.senderName } }
            .take(ANNOUNCEMENT_REPLY_FACES)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startInset, top = 3.dp, bottom = 2.dp),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .clip(CircleShape)
                .background(if (colors.isDark) WuppChatColors.UnderMessageDark else WuppChatColors.UnderMessageLight)
                .border(0.6.dp, colors.textSecondary.copy(alpha = 0.25f), CircleShape)
                .clickable(onClick = onClick)
                .padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                faces.forEachIndexed { i, reply ->
                    ContactAvatar(
                        jid = reply.senderJid,
                        avatarPath = null,
                        isGroup = false,
                        size = 20.dp,
                        initialChar = reply.senderName.trim().take(1).ifBlank { null },
                        modifier = Modifier
                            .padding(start = (i * 13).dp)
                            .zIndex((faces.size - i).toFloat())
                            .border(1.dp, if (colors.isDark) WuppChatColors.SheetCardDark else Color.White, CircleShape)
                    )
                }
            }
            Text(
                text = pluralStringResource(R.plurals.announcement_replies_count, replies.size, replies.size),
                color = colors.accentGreen,
                fontSize = WuppTextSize.BodySmall,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private const val ANNOUNCEMENT_REPLY_FACES = 3

/** Turned down several times while connected: one tap sends it again. */
@Composable
internal fun NotSentRetryPill(onClick: () -> Unit) {
    val colors = LocalWaColors.current
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 2.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .clip(CircleShape)
                .background(if (colors.isDark) WuppChatColors.UnderMessageDark else WuppChatColors.UnderMessageLight)
                .border(0.6.dp, NotSentRed.copy(alpha = 0.45f), CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = NotSentRed,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.message_not_sent_tap_to_retry),
                color = NotSentRed,
                fontSize = WuppTextSize.BodySmall,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun WaitingForConnectionPill() {
    val colors = LocalWaColors.current
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 2.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .clip(CircleShape)
                .background(if (colors.isDark) WuppChatColors.WaitingDark else WuppChatColors.WaitingLight)
                .border(0.6.dp, colors.divider.copy(alpha = 0.7f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.message_waiting_for_connection),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Caption,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** Today, Yesterday, the weekday for the rest of the past week, then the full date, like WhatsApp. */
internal fun formatChatDateHeader(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val zone = java.util.TimeZone.getDefault()
    fun dayNumber(ts: Long) = Math.floorDiv(ts + zone.getOffset(ts), 86_400_000L)
    return when (dayNumber(now) - dayNumber(timestamp)) {
        0L -> appString(R.string.chat_today)
        1L -> appString(R.string.chat_yesterday)
        in 2L..6L -> com.wa.beastclient.core.i18n.DateFormatCache.format("EEEE", timestamp)
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        else -> com.wa.beastclient.core.i18n.DateFormatCache.format("MMMM d, yyyy", timestamp)
    }
}
