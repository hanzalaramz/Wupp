package com.wa.beastclient.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/** Asks before a message or call gives away that you're online while Ghost Mode is on. */
@Composable
internal fun GhostGuardDialog(
    dontAskAgain: Boolean,
    onDontAskAgainChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(stringResource(R.string.ui_chat_send_in_ghost_mode), fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(
                    stringResource(R.string.ui_chat_ghost_mode_is_active_wupp),
                    fontSize = WuppTextSize.Body
                )
                Spacer(modifier = Modifier.height(10.dp))
                // #390: stop asking for every message; it can be turned back on in Privacy settings.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(WuppRadius.Medium))
                        .clickable { onDontAskAgainChange(!dontAskAgain) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = dontAskAgain, onCheckedChange = onDontAskAgainChange)
                    Text(
                        stringResource(R.string.ghost_guard_dont_show_again),
                        fontSize = WuppTextSize.Body,
                        color = colors.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.ui_chat_send_anyway), color = colors.brightGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

/** Warns before calling a number you haven't saved and never chatted with. */
@Composable
internal fun ColdCallDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = ConfirmDangerDialog(
    title = stringResource(R.string.ui_chat_cold_call_safety_warning),
    body = stringResource(R.string.ui_chat_this_number_isn_t_saved_2),
    confirmLabel = stringResource(R.string.ui_chat_place_call_anyway),
    onConfirm = onConfirm,
    onDismiss = onDismiss
)

/** "Are you sure?" before something that can't be undone. The confirm button is red. */
@Composable
internal fun ConfirmDangerDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(body, fontSize = WuppTextSize.Body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = colors.antiDeleteRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}
