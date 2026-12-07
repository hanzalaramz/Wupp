package com.wa.beastclient.ui.components

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.contrastingContentColor
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/** True when [grapheme] is a single emoji/symbol cluster rather than plain letters or digits. */
private fun looksLikeEmoji(grapheme: String): Boolean {
    if (grapheme.isBlank()) return false
    var sawEmoji = false
    var i = 0
    while (i < grapheme.length) {
        val cp = grapheme.codePointAt(i)
        when {
            cp >= 0x1F000 ||
                cp in 0x2190..0x2BFF ||
                cp in 0x2600..0x27BF ||
                cp == 0x200D ||
                cp in 0xFE00..0xFE0F ||
                cp in 0x1FA00..0x1FAFF -> sawEmoji = true
            Character.isLetterOrDigit(cp) -> return false
        }
        i += Character.charCount(cp)
    }
    return sawEmoji
}

/**
 * Small prompt that lets the user react to a message with ANY emoji: type or paste an emoji, or
 * type a word and pick the emoji the keyboard suggests. Only a single emoji grapheme is accepted.
 */
@Composable
fun ReactionQuickAddDialog(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    /** #456: keep the emoji in the reaction grid for next time. Null hides the button. */
    onAddToList: ((String) -> Unit)? = null
) {
    val colors = LocalWaColors.current
    var input by remember { mutableStateOf("") }
    val grapheme = remember(input) { StealthMatrixManager.extractFirstGrapheme(input) }
    val valid = remember(grapheme) { looksLikeEmoji(grapheme) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = {
            Text(
                text = appString(R.string.reaction_quick_add_react_with_any_emoji),
                fontWeight = FontWeight.Bold,
                fontSize = WuppTextSize.TitleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = appString(R.string.reaction_quick_add_type_or_paste_an_emoji_or),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "e.g. 🫠",
                            color = colors.textSecondary,
                            fontSize = WuppTextSize.Label
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentGreen,
                        unfocusedBorderColor = colors.divider,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(WuppRadius.Medium),
                    modifier = Modifier.fillMaxWidth()
                )
                if (grapheme.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(
                                if (valid) colors.accentGreen.copy(alpha = 0.18f)
                                else colors.pillInactiveBg
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = grapheme, fontSize = WuppTextSize.Display)
                    }
                }
            }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = onDismiss) {
                    Text(text = appString(R.string.common_cancel), color = colors.textSecondary)
                }
                if (onAddToList != null) {
                    TextButton(enabled = valid, onClick = { if (valid) onAddToList(grapheme) }) {
                        Text(
                            text = appString(R.string.reaction_quick_add_add_to_list),
                            color = if (valid) colors.accentGreen else colors.textSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { if (valid) onPick(grapheme) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen)
            ) {
                Text(text = appString(R.string.reaction_quick_add_react), color = colors.accentGreen.contrastingContentColor(), fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
