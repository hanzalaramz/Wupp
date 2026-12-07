package com.wa.beastclient.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.domain.lists.ChatList
import com.wa.beastclient.domain.lists.ChatListStore
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * Make or change one of your own chat lists (#279): its name and which chats are in it.
 * [existing] null means a new list. Chats already in the list stay ticked at the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListEditorSheet(
    existing: ChatList?,
    chats: List<ChatEntity>,
    titleFor: (ChatEntity) -> String,
    avatar: @Composable (ChatEntity) -> Unit,
    onSave: (name: String, chatJids: List<String>) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    /** #533: mute (true) or unmute (false) every chat in this saved list at once. */
    onMuteAll: ((muted: Boolean) -> Unit)? = null
) {
    val colors = LocalWaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var query by rememberSaveable { mutableStateOf("") }
    val picked = remember(existing?.id) { mutableStateListOf<String>().apply { addAll(existing?.chatJids.orEmpty()) } }
    var confirmDelete by remember { mutableStateOf(false) }

    // Ticked chats first (in the order they were added), then everything else by recent activity.
    val initialPicked = remember(existing?.id) { existing?.chatJids.orEmpty().toSet() }
    val ordered = remember(chats, initialPicked) {
        chats.sortedWith(
            compareByDescending<ChatEntity> { it.jid in initialPicked }
                .thenByDescending { it.lastMessageTimestamp }
        )
    }
    val needle = query.trim().lowercase()
    val visible = remember(ordered, needle) {
        if (needle.isEmpty()) ordered
        else ordered.filter { titleFor(it).lowercase().contains(needle) || it.jid.lowercase().contains(needle) }
    }
    val cleanName = ChatListStore.cleanName(name)
    val canSave = cleanName.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevatedBar
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(if (existing == null) R.string.chat_lists_new_title else R.string.chat_lists_edit_title),
                    color = colors.textPrimary,
                    fontSize = WuppTextSize.TitleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (existing != null && onMuteAll != null) {
                    // Unmute when every chat in the list is already muted, otherwise mute them all.
                    val listJids = existing.chatJids.toSet()
                    val listChats = chats.filter { it.jid in listJids }
                    val allMuted = listChats.isNotEmpty() && listChats.all { it.isMuted }
                    if (listChats.isNotEmpty()) {
                        IconButton(onClick = { onMuteAll(!allMuted) }) {
                            Icon(
                                if (allMuted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                                stringResource(if (allMuted) R.string.chat_lists_unmute_all else R.string.chat_lists_mute_all),
                                tint = colors.textSecondary
                            )
                        }
                    }
                }
                if (existing != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.chat_lists_delete), tint = colors.antiDeleteRed)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.common_close), tint = colors.textSecondary)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= ChatListStore.MAX_NAME_LENGTH) name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.chat_lists_name_label)) },
                placeholder = { Text(stringResource(R.string.chat_lists_name_hint)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentGreen,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(WuppRadius.Large),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary) },
                placeholder = { Text(stringResource(R.string.chat_lists_search_chats)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentGreen,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(WuppRadius.Large),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = pluralStringResource(R.plurals.chat_lists_selected_count, picked.size, picked.size),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Label
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                if (visible.isEmpty()) {
                    item(key = "empty") {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.chat_lists_no_chats_found), color = colors.textSecondary, fontSize = WuppTextSize.Body)
                        }
                    }
                }
                items(visible, key = { it.jid }) { chat ->
                    val checked = chat.jid in picked
                    val toggle = {
                        if (checked) picked.remove(chat.jid)
                        else if (picked.size < ChatListStore.MAX_CHATS_PER_LIST) picked.add(chat.jid)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { toggle() }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        avatar(chat)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = titleFor(chat),
                            color = colors.textPrimary,
                            fontSize = WuppTextSize.Body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { toggle() },
                            colors = CheckboxDefaults.colors(checkedColor = colors.accentGreen)
                        )
                    }
                }
            }

            Button(
                onClick = { onSave(cleanName, picked.toList()) },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Text(stringResource(R.string.chat_lists_save), fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.chat_lists_delete_confirm_title, existing.name)) },
            text = { Text(stringResource(R.string.chat_lists_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.chat_lists_delete), color = colors.antiDeleteRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}
