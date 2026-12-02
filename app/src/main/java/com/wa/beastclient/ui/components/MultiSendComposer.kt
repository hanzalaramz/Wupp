package com.wa.beastclient.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.ui.theme.WaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

private const val MULTI_SEND_PREFS = "wupp_multi_send"
private const val KEY_WARNING_SEEN = "warning_seen_v1"

/**
 * Write one message and send it to several chats or groups (#396). Capped at the same
 * [WaRealtimeService.MAX_FORWARD_RECIPIENTS] as forwarding. The flag-risk warning is shown in
 * full the first time only; after that a one-line reminder stays.
 */
@Composable
fun MultiSendComposerDialog(
    allChats: List<ChatEntity>,
    announceLockedGroups: Set<String>,
    colors: WaColors,
    onDismiss: () -> Unit,
    onSend: (targets: List<String>, text: String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MULTI_SEND_PREFS, Context.MODE_PRIVATE) }
    val firstTime = remember { !prefs.getBoolean(KEY_WARNING_SEEN, false) }
    var text by remember { mutableStateOf("") }
    var pickingTargets by remember { mutableStateOf(false) }

    if (pickingTargets) {
        ForwardMessageDialog(
            allChats = allChats,
            announceLockedGroups = announceLockedGroups,
            currentChatJid = "",
            colors = colors,
            onDismiss = { pickingTargets = false },
            onConfirmForward = { targets ->
                if (targets.isNotEmpty() && text.isNotBlank()) {
                    prefs.edit().putBoolean(KEY_WARNING_SEEN, true).apply()
                    onSend(targets, text.trim())
                }
                onDismiss()
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(stringResource(R.string.multi_send_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.multi_send_placeholder)) },
                    minLines = 3,
                    maxLines = 8,
                    shape = RoundedCornerShape(WuppRadius.Large),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (firstTime) {
                        stringResource(R.string.multi_send_warning_full, WaRealtimeService.MAX_FORWARD_RECIPIENTS)
                    } else {
                        stringResource(R.string.multi_send_warning_short, WaRealtimeService.MAX_FORWARD_RECIPIENTS)
                    },
                    fontSize = WuppTextSize.BodySmall,
                    color = if (firstTime) colors.warningAmber else colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (firstTime) colors.warningAmber.copy(alpha = 0.10f) else colors.elevatedBar,
                            RoundedCornerShape(WuppRadius.Medium)
                        )
                        .padding(if (firstTime) 10.dp else 0.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = { pickingTargets = true }
            ) {
                Text(stringResource(R.string.multi_send_choose_chats), color = colors.brightGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}
