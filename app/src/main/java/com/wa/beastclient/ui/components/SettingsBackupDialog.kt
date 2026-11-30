package com.wa.beastclient.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.wa.beastclient.domain.settings.SettingsBackupFormat
import com.wa.beastclient.domain.settings.SettingsBackupManager
import com.wa.beastclient.domain.settings.SettingsBackupParseResult
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWaMonoFamily
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.WuppRadius
import androidx.compose.ui.res.stringResource
import com.wa.beastclient.R

/**
 * Export the current settings as a JSON file (or copy the JSON), and import settings
 * from a JSON file or pasted text. Everything happens on the phone.
 */
@Composable
fun SettingsBackupDialog(
    onDismiss: () -> Unit,
    onLanguageChanged: () -> Unit = {}
) {
    val colors = LocalWaColors.current
    val mono = LocalWaMonoFamily.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pastedJson by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var pendingBackup by remember { mutableStateOf<SettingsBackupParseResult.Success?>(null) }

    fun checkJson(raw: String) {
        when (val result = SettingsBackupManager.preview(raw)) {
            is SettingsBackupParseResult.Success -> {
                errorText = null
                pendingBackup = result
            }
            is SettingsBackupParseResult.Failure -> errorText = result.message
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = SettingsBackupManager.exportJson()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Couldn't open the file")
                }
            }
            Toast.makeText(
                context,
                result.fold(
                    onSuccess = { "Settings saved" },
                    onFailure = { err -> err.message ?: "Couldn't save the file" }
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val limit = SettingsBackupFormat.MAX_INPUT_CHARS + 1
                        val bytes = stream.readNBytesCompat(limit)
                        String(bytes, Charsets.UTF_8)
                    } ?: error("Couldn't open the file")
                }
            }
            text.fold(
                onSuccess = { checkJson(it) },
                onFailure = { errorText = it.message ?: "Couldn't read the file" }
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        containerColor = colors.elevatedBar,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.ImportExport, contentDescription = null, tint = colors.brightGreen)
                Text(
                    text = stringResource(R.string.ui_settings_backup_export_import_settings),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = WuppTextSize.TitleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.ui_settings_backup_save_your_current_settings_as) +
                        "Your app lock PIN, vault lock, wallpapers, fonts and per-chat settings are not included.",
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    lineHeight = 17.sp
                )

                SectionLabel("Export")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { saveLauncher.launch(SettingsBackupManager.suggestedFileName()) },
                        shape = RoundedCornerShape(WuppRadius.Medium),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.ui_settings_backup_save_file), fontSize = WuppTextSize.BodySmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val json = SettingsBackupManager.exportJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Wupp settings", json))
                            Toast.makeText(context, "Settings JSON copied", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(WuppRadius.Medium),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.ui_settings_backup_copy_json), fontSize = WuppTextSize.BodySmall)
                    }
                }

                HorizontalDivider(color = colors.divider, thickness = 0.7.dp)

                SectionLabel("Import")
                OutlinedButton(
                    onClick = {
                        errorText = null
                        openLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                    },
                    shape = RoundedCornerShape(WuppRadius.Medium),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ui_settings_backup_choose_json_file), fontSize = WuppTextSize.BodySmall)
                }

                OutlinedTextField(
                    value = pastedJson,
                    onValueChange = {
                        pastedJson = it.take(SettingsBackupFormat.MAX_INPUT_CHARS + 1)
                        errorText = null
                    },
                    label = { Text(stringResource(R.string.ui_settings_backup_or_paste_settings_json)) },
                    placeholder = { Text(stringResource(R.string.ui_settings_backup_format_wupp_settings)) },
                    textStyle = TextStyle(fontFamily = mono, fontSize = WuppTextSize.Caption, color = colors.textPrimary),
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp)
                )

                Button(
                    onClick = { checkJson(pastedJson) },
                    enabled = pastedJson.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brightGreen,
                        contentColor = colors.brightGreen.contrastingContentColor()
                    ),
                    shape = RoundedCornerShape(WuppRadius.Medium),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_settings_backup_import_pasted_json), fontWeight = FontWeight.SemiBold)
                }

                errorText?.let { msg ->
                    Surface(
                        color = colors.antiDeleteRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(WuppRadius.Medium),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            color = colors.antiDeleteRed,
                            fontSize = WuppTextSize.BodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = colors.brightGreen)
            }
        }
    )

    pendingBackup?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingBackup = null },
            containerColor = colors.elevatedBar,
            title = {
                Text(
                    text = stringResource(R.string.ui_settings_backup_replace_your_settings),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = WuppTextSize.TitleLarge
                )
            },
            text = {
                val from = buildString {
                    if (backup.appVersion.isNotBlank()) append("From Wupp v${backup.appVersion}")
                    if (backup.exportedAt.isNotBlank()) {
                        if (isNotEmpty()) append(", ")
                        append("saved ${backup.exportedAt.replace('T', ' ').removeSuffix("Z")} UTC")
                    }
                }
                Text(
                    text = buildString {
                        append("Found ${backup.totalCount} settings. Matching settings will be replaced with the ones from this file.")
                        if (from.isNotBlank()) append("\n\n$from")
                    },
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Body,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val summary = runCatching { SettingsBackupManager.apply(backup) }
                    pendingBackup = null
                    summary.onSuccess { s ->
                        pastedJson = ""
                        Toast.makeText(
                            context,
                            if (s.appliedCount > 0) "Imported ${s.appliedCount} settings" else "Nothing to import from this file",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (s.languageChanged) onLanguageChanged()
                    }.onFailure { err ->
                        errorText = err.message ?: "Import failed"
                    }
                }) {
                    Text(stringResource(R.string.ui_settings_backup_replace), color = colors.brightGreen, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackup = null }) {
                    Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = LocalWaColors.current
    Text(
        text = text,
        color = colors.textPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = WuppTextSize.Body
    )
}

/** Reads at most [limit] bytes. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8 * 1024)
    var total = 0
    while (total < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - total))
        if (n < 0) break
        out.write(buf, 0, n)
        total += n
    }
    return out.toByteArray()
}
