package com.wa.beastclient.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.launch
import org.json.JSONObject

/** A username as WhatsApp takes it: no "@", 3 to 35 letters, digits, dots or underscores. */
internal fun cleanUsernameQuery(raw: String): String? {
    val bare = raw.trim().removePrefix("@").trim().lowercase()
    if (bare.length !in 3..35) return null
    if (!bare.all { it.isLetterOrDigit() || it == '.' || it == '_' }) return null
    return bare
}

/**
 * Find someone by their WhatsApp @username (#98). One search sends one small request; searches
 * are spaced at least 5 seconds apart. Some people ask for a 4-digit username key as well.
 */
@Composable
fun UsernameLookupDialog(
    initialQuery: String,
    onLookup: suspend (username: String, key: String) -> Result<JSONObject>,
    onOpenChat: (jid: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery.trim()) }
    var key by remember { mutableStateOf("") }
    var needsKey by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<JSONObject?>(null) }

    val clean = cleanUsernameQuery(query)

    fun search() {
        val username = clean ?: return
        busy = true
        message = null
        found = null
        scope.launch {
            val result = onLookup(username, if (needsKey) key.trim() else "")
            busy = false
            result.onSuccess { json ->
                when (json.optString("status")) {
                    "found" -> found = json
                    "key_required" -> {
                        needsKey = true
                        message = appString(if (key.isBlank()) R.string.username_key_needed else R.string.username_key_wrong)
                    }
                    "not_found" -> message = appString(R.string.username_not_found)
                    "invalid" -> message = appString(R.string.username_invalid)
                    "cooldown" -> message = appString(R.string.username_wait)
                    else -> message = appString(R.string.username_lookup_failed)
                }
            }.onFailure { message = it.message?.takeIf(String::isNotBlank) ?: appString(R.string.username_lookup_failed) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        title = { Text(stringResource(R.string.username_find_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it.take(40)
                        found = null
                        needsKey = false
                        message = null
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.username_label)) },
                    placeholder = { Text("@username") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (needsKey) {
                    OutlinedTextField(
                        value = key,
                        onValueChange = { v -> key = v.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.username_key_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(stringResource(R.string.username_find_hint), color = colors.textSecondary, fontSize = WuppTextSize.Label)
                if (busy) CircularProgressIndicator(color = colors.accentGreen)
                message?.let { Text(it, color = colors.textSecondary, fontSize = WuppTextSize.BodySmall) }
                found?.let { json ->
                    val name = json.optString("businessName").ifBlank { "@" + json.optString("username") }
                    Text(
                        text = stringResource(R.string.username_found, name),
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = WuppTextSize.Body
                    )
                }
            }
        },
        confirmButton = {
            val result = found
            if (result != null) {
                TextButton(onClick = {
                    val jid = result.optString("pnJid").ifBlank { result.optString("jid") }
                    if (jid.isNotBlank()) onOpenChat(jid)
                }) { Text(stringResource(R.string.username_open_chat), color = colors.accentGreen) }
            } else {
                TextButton(
                    onClick = { search() },
                    enabled = clean != null && !busy && (!needsKey || key.length == 4)
                ) { Text(stringResource(R.string.username_search), color = colors.accentGreen) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel), color = colors.textSecondary) }
        }
    )
}
