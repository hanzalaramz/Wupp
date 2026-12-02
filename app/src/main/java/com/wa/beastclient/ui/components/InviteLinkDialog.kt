package com.wa.beastclient.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.ui.INVITE_KIND_CHANNEL
import com.wa.beastclient.ui.InviteLinkPreview
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.launch
import java.text.NumberFormat

/**
 * Shown when a channel or group link is opened: looks it up, then lets the user follow / join
 * it in Wupp. Nothing is joined until the user taps the button. If Wupp can't look it up, the
 * user can still open the link in WhatsApp.
 */
@Composable
fun InviteLinkDialog(
    kind: String,
    code: String,
    resolve: suspend (kind: String, code: String) -> InviteLinkPreview?,
    join: suspend (InviteLinkPreview) -> String?,
    onOpenChat: (String) -> Unit,
    onOpenInWhatsApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val scope = rememberCoroutineScope()
    var loading by remember(kind, code) { mutableStateOf(true) }
    var preview by remember(kind, code) { mutableStateOf<InviteLinkPreview?>(null) }
    var joining by remember(kind, code) { mutableStateOf(false) }
    val isChannel = kind == INVITE_KIND_CHANNEL

    LaunchedEffect(kind, code) {
        preview = resolve(kind, code)
        loading = false
    }

    val current = preview
    AlertDialog(
        onDismissRequest = { if (!joining) onDismiss() },
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = {
            Text(
                text = when {
                    current != null -> current.name.ifBlank {
                        stringResource(if (isChannel) R.string.invite_link_channel else R.string.invite_link_group)
                    }
                    else -> stringResource(if (isChannel) R.string.invite_link_channel else R.string.invite_link_group)
                },
                fontWeight = FontWeight.SemiBold,
                fontSize = WuppTextSize.TitleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            when {
                loading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.accentGreen, modifier = Modifier.size(28.dp))
                }
                current == null -> Text(
                    text = stringResource(R.string.invite_link_lookup_failed),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Body
                )
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (current.size > 0) {
                        val count = NumberFormat.getIntegerInstance().format(current.size)
                        Text(
                            text = pluralStringResource(
                                if (isChannel) R.plurals.invite_link_followers else R.plurals.invite_link_members,
                                current.size.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                count
                            ),
                            color = colors.textSecondary,
                            fontSize = WuppTextSize.BodySmall
                        )
                    }
                    if (current.description.isNotBlank()) {
                        Text(
                            text = current.description,
                            color = colors.textPrimary,
                            fontSize = WuppTextSize.Body,
                            modifier = Modifier
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                    if (!isChannel && current.needsApproval && !current.alreadyMember) {
                        Text(
                            text = stringResource(R.string.invite_link_needs_approval),
                            color = colors.textSecondary,
                            fontSize = WuppTextSize.BodySmall
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !joining,
                onClick = if (!loading && current == null) onOpenInWhatsApp else onDismiss
            ) {
                Text(
                    text = stringResource(
                        if (!loading && current == null) R.string.invite_link_open_in_whatsapp else R.string.common_cancel
                    ),
                    color = colors.textSecondary
                )
            }
        },
        confirmButton = {
            if (current != null) {
                Button(
                    enabled = !joining,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                    onClick = {
                        joining = true
                        scope.launch {
                            val jid = join(current)
                            joining = false
                            if (jid != null) onOpenChat(jid) else if (current.needsApproval) onDismiss()
                        }
                    }
                ) {
                    if (joining) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text(
                            text = stringResource(
                                when {
                                    current.alreadyMember -> R.string.invite_link_open
                                    isChannel -> R.string.invite_link_follow
                                    else -> R.string.invite_link_join
                                }
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (!loading) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.common_cancel), color = colors.textSecondary)
                }
            }
        }
    )
}
