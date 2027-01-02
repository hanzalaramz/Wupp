package com.wa.beastclient.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.R
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppChatFontScale
import com.wa.beastclient.ui.theme.LocalWuppChatTextDirection
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor

/**
 * Shows a message's text where any part of it can be selected with the usual handles (#465).
 * Long messages can run past the screen in the chat, so picking a few words there is awkward;
 * here the text scrolls on its own and Android's normal Copy / Share / Select all bar works.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectMessageTextSheet(
    text: String,
    onCopyAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val fontScale = LocalWuppChatFontScale.current
    val textDirection = LocalWuppChatTextDirection.current.toComposeTextDirection()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxTextHeight = (LocalConfiguration.current.screenHeightDp * 0.62f).dp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevatedBar
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_select_text),
                color = colors.textPrimary,
                fontSize = WuppTextSize.TitleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.chat_select_text_hint),
                color = colors.textSecondary,
                fontSize = WuppTextSize.BodySmall
            )
            SelectionContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxTextHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = text,
                    color = colors.textPrimary,
                    fontSize = (MESSAGE_TEXT_SP * fontScale).sp,
                    lineHeight = (21.5f * fontScale).sp,
                    style = LocalTextStyle.current.copy(textDirection = textDirection)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_close), color = colors.textSecondary)
                }
                Button(
                    onClick = onCopyAll,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen)
                ) {
                    Text(
                        text = stringResource(R.string.chat_copy_all_text),
                        color = colors.accentGreen.contrastingContentColor()
                    )
                }
            }
        }
    }
}
