package com.wa.beastclient.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

internal data class ParticipantPopupTarget(
    val jid: String,
    val name: String,
    val avatarPath: String?,
    val phoneDisplay: String = "",
    val altJid: String = "",
    val isAdmin: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupParticipantActionSheet(
    target: ParticipantPopupTarget,
    formattedPhone: String,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onVideoCall: () -> Unit,
    onMessage: () -> Unit,
    onSaveContact: () -> Unit,
    onViewProfilePhoto: () -> Unit,
    onOpenContactInfo: () -> Unit
) {
    val colors = LocalWaColors.current
    val sheetBg = if (colors.isDark) WuppChatColors.CallSheetDark else colors.elevatedBar
    val cardBg = if (colors.isDark) WuppChatColors.PersonCardDark else colors.appSurface
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onViewProfilePhoto)
            ) {
                ContactAvatar(
                    jid = target.jid,
                    avatarPath = target.avatarPath,
                    isGroup = false,
                    size = 76.dp,
                    initialChar = extractAvatarInitialChar(target.name)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = target.name.ifBlank { target.jid.substringBefore("@") },
                    color = colors.textPrimary,
                    fontSize = WuppTextSize.Headline,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (target.isAdmin) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = appString(R.string.chat_group_admin),
                        tint = colors.accentGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (formattedPhone.isNotBlank() && formattedPhone != target.name) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formattedPhone,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top
            ) {
                ParticipantQuickActionButton(
                    icon = Icons.Rounded.Call,
                    label = appString(R.string.call_call),
                    onClick = onCall
                )
                ParticipantQuickActionButton(
                    icon = Icons.Rounded.Videocam,
                    label = appString(R.string.contact_info_video_cd),
                    onClick = onVideoCall
                )
                ParticipantQuickActionButton(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    label = appString(R.string.chat_input_placeholder),
                    onClick = onMessage
                )
                ParticipantQuickActionButton(
                    icon = Icons.Rounded.PersonAdd,
                    label = appString(R.string.common_save),
                    onClick = onSaveContact
                )
                ParticipantQuickActionButton(
                    icon = Icons.Rounded.Person,
                    label = appString(R.string.chat_photo),
                    onClick = onViewProfilePhoto
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WuppRadius.Large))
                    .background(cardBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenContactInfo)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = stringResource(R.string.ui_chat_contact_info),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.Title,
                        fontWeight = FontWeight.Medium
                    )
                }
                HorizontalDivider(color = colors.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = stringResource(R.string.common_close),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.Title,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ParticipantQuickActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalWaColors.current
    Column(
        modifier = Modifier
            .widthIn(min = 56.dp)
            .clip(RoundedCornerShape(WuppRadius.Medium))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colors.brightGreen.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.brightGreen,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = WuppTextSize.Label,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
