package com.wa.beastclient.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What a stored call entry means, read once from its "Title|Subtitle" body. */
data class CallLogInfo(
    val title: String,
    val subtitle: String,
    val isVideo: Boolean,
    val isMissed: Boolean,
    val isOutgoing: Boolean
)

private val MISSED_WORDS = listOf("No answer", "Missed", "Declined", "Do Not Disturb", "Unknown caller")

fun parseCallLog(msg: MessageEntity): CallLogInfo {
    val parts = msg.body.split("|", limit = 2)
    val title = parts.getOrNull(0)?.ifBlank { null } ?: appString(R.string.chat_voice_call)
    val subtitle = parts.getOrNull(1)?.ifBlank { null } ?: when {
        msg.durationSec in 1..59 -> appString(R.string.chat_sec, msg.durationSec)
        msg.durationSec >= 60 -> appString(R.string.chat_min, (msg.durationSec + 30) / 60)
        else -> "No answer"
    }
    val missedText = title.contains("Missed", ignoreCase = true) ||
        title.contains("Silenced", ignoreCase = true) ||
        MISSED_WORDS.any { subtitle.contains(it, ignoreCase = true) }
    return CallLogInfo(
        title = title,
        subtitle = subtitle,
        isVideo = title.contains("Video", ignoreCase = true),
        isMissed = missedText && !msg.isFromMe,
        isOutgoing = msg.isFromMe
    )
}

/** A run of calls with one person, of one kind, on one day. Shown as a single row. */
data class CallLogGroup(val head: MessageEntity, val info: CallLogInfo, val count: Int)

/** Merges back-to-back calls with the same person and outcome, newest first. */
fun groupCallLogs(logs: List<MessageEntity>): List<CallLogGroup> {
    val out = ArrayList<CallLogGroup>(logs.size)
    for (log in logs) {
        val info = parseCallLog(log)
        val last = out.lastOrNull()
        if (last != null &&
            last.head.chatJid == log.chatJid &&
            last.info.isMissed == info.isMissed &&
            last.info.isVideo == info.isVideo &&
            last.info.isOutgoing == info.isOutgoing &&
            isSameDay(last.head.timestamp, log.timestamp)
        ) {
            out[out.lastIndex] = last.copy(count = last.count + 1)
        } else {
            out += CallLogGroup(log, info, 1)
        }
    }
    return out
}

private fun isSameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
        ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

/** "Today", "Yesterday", or a short date for older calls. */
fun callLogDayLabel(epochMs: Long, now: Long = System.currentTimeMillis()): String = when {
    isSameDay(epochMs, now) -> appString(R.string.call_log_today)
    isSameDay(epochMs, now - 86_400_000L) -> appString(R.string.call_log_yesterday)
    else -> SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(epochMs))
}

fun callDirectionIcon(info: CallLogInfo): ImageVector = when {
    info.isMissed -> Icons.AutoMirrored.Rounded.CallMissed
    info.isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
    else -> Icons.AutoMirrored.Rounded.CallReceived
}

@Composable
fun CallLogDayHeader(label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        color = LocalWaColors.current.textSecondary,
        fontSize = WuppTextSize.BodySmall,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
    )
}

/**
 * One line in the Calls tab: who, what happened and when, with a single call-back button
 * that repeats the same kind of call.
 */
@Composable
fun CallLogRow(
    group: CallLogGroup,
    displayName: String,
    timeText: String,
    avatar: @Composable () -> Unit,
    onOpen: () -> Unit,
    onCallBack: (isVideo: Boolean) -> Unit
) {
    val colors = LocalWaColors.current
    val info = group.info
    val accent = if (info.isMissed) colors.antiDeleteRed else colors.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        avatar()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayName,
                    color = if (info.isMissed) colors.antiDeleteRed else colors.textPrimary,
                    fontSize = WuppTextSize.BodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (group.count > 1) {
                    Text(
                        text = " (${group.count})",
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.BodySmall
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = callDirectionIcon(info),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                if (info.isVideo) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = appString(R.string.chat_video_call),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = info.subtitle,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = timeText,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Label,
            modifier = Modifier.padding(start = 8.dp)
        )
        Box(
            modifier = Modifier
                .padding(start = 4.dp)
                .size(40.dp)
                .clip(CircleShape)
                .clickable { onCallBack(info.isVideo) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (info.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                contentDescription = appString(R.string.call_log_call_back),
                tint = colors.accentGreen,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Filter pill for the Calls tab header. */
@Composable
fun CallLogFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: ImageVector? = null,
    emphasized: Boolean = false
) {
    val colors = LocalWaColors.current
    val shape = CircleShape
    val bg = when {
        emphasized -> colors.accentGreen
        selected -> colors.pillActiveBg
        else -> Color.Transparent
    }
    val fg = when {
        emphasized -> colors.accentGreen.contrastingContentColor()
        selected -> colors.pillActiveText
        else -> colors.textSecondary
    }
    Row(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .then(if (!selected && !emphasized) Modifier.border(0.8.dp, colors.divider, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (leading != null) {
            Icon(leading, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        }
        Text(text = label, color = fg, fontSize = WuppTextSize.BodySmall, fontWeight = FontWeight.Medium)
    }
}

/**
 * Call entry inside a chat. The whole card calls back; the trailing glyph shows which kind
 * of call that will be.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallMessageCard(
    info: CallLogInfo,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaColors.current
    val tone = if (info.isMissed) colors.antiDeleteRed else colors.accentGreen
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WuppRadius.Medium))
            .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.06f else 0.04f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(WuppRadius.Medium))
                .background(tone.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = callDirectionIcon(info),
                contentDescription = null,
                tint = tone,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = info.title,
                color = colors.textPrimary,
                fontSize = WuppTextSize.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = info.subtitle,
                color = if (info.isMissed) colors.antiDeleteRed.copy(alpha = 0.85f) else colors.textSecondary,
                fontSize = WuppTextSize.Label,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = if (info.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
            contentDescription = appString(R.string.call_log_call_back),
            tint = colors.accentGreen,
            modifier = Modifier.size(20.dp)
        )
    }
}
