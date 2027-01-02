package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.stealth.ReadPopupPosition
import com.wa.beastclient.ui.calling.ActiveCallFloatingBar
import com.wa.beastclient.ui.components.GlassButtonSize
import com.wa.beastclient.ui.components.SoftGlassBarEdge
import com.wa.beastclient.ui.components.SoftGlassHeaderEdge
import com.wa.beastclient.ui.components.WuppGlassCircleButton
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.flow.first

/** What lies over the messages: the call bar and warning, then the date, menu, pop-ups and round buttons. */
@Composable
internal fun ColumnScope.ChatOverlays(c: OpenChat, actions: ChatActions) {
    ActiveCallFloatingBar()
    if (c.coldStartWarning.value) NewPersonWarning(onAllow = { c.ui.coldStartConfirmed = true })
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                c.ui.overlayOriginInRoot = coords.positionInRoot()
                c.ui.overlaySizePx = coords.size
            }
    ) {
        FloatingDate(
            listState = c.listState,
            pagedItems = c.messages,
            hidden = { c.ui.actionMenuTarget != null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
        ChatMessageMenu(c, actions)
        ForwardProgress(c)
        ReadPopup(c)
        JumpButtons(c, actions, Modifier.align(Alignment.BottomEnd))
    }
}

/** Blurs the messages that run on under the floating header and message bar. */
@Composable
internal fun ChatGlassEdges(c: OpenChat, headerHeight: Dp) {
    if (!c.barsFloat.value) return
    val barMeasured by remember(c) { derivedStateOf { c.messageBar.measured } }
    Box(modifier = Modifier.fillMaxSize()) {
        SoftGlassHeaderEdge(c.backdrop, height = headerHeight)
        if (barMeasured) {
            Box(modifier = Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
                SoftGlassBarEdge(
                    backdropState = c.backdrop,
                    height = { c.messageBar.height },
                    below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/** Warns before the first message to someone you never wrote with (WhatsApp's error 463). */
@Composable
private fun NewPersonWarning(onAllow: () -> Unit) {
    val colors = LocalWaColors.current
    val amber = WuppChatColors.Warning
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(amber.copy(alpha = 0.14f))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Warning, null, tint = amber, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.ui_chat_unsaved_number_0_prior_messages),
            color = colors.textPrimary,
            fontSize = WuppTextSize.Label,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onAllow
        ) {
            Text(
                text = stringResource(R.string.ui_calling_setup_allow),
                color = amber,
                fontSize = WuppTextSize.Label,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** The dark (or light) pill the pop-ups of a chat sit on. */
@Composable
private fun PopupPill(padding: PaddingValues, spacing: Dp, content: @Composable RowScope.() -> Unit) {
    val dark = LocalWaColors.current.isDark
    val shape = RoundedCornerShape(WuppRadius.XXLarge)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (dark) WuppChatColors.ToastDark else WuppChatColors.ToastLight)
            .border(0.65.dp, if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f), shape)
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        content = content
    )
}

@Composable
private fun BoxScope.ForwardProgress(c: OpenChat) {
    val colors = LocalWaColors.current
    val progress by c.viewModel.forwardProgress.collectAsStateWithLifecycle()
    val reducedMotion by c.reducedMotion
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        AnimatedVisibility(
            visible = progress != null,
            enter = WuppMotion.dropFromTopEnter(WuppMotion.MEDIUM_MS, reducedMotion),
            exit = WuppMotion.liftToTopExit(WuppMotion.MEDIUM_MS, reducedMotion)
        ) {
            val now = progress
            if (now != null) {
                PopupPill(PaddingValues(horizontal = 14.dp, vertical = 8.dp), spacing = 8.dp) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = colors.accentGreen,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.forwarding_progress_toast, now.sent, now.total),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.BodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** "Sara has read your message". Settings → Notifications → Pop-up Position: bottom (default) or top. */
@Composable
private fun BoxScope.ReadPopup(c: OpenChat) {
    val ui = c.ui
    val colors = LocalWaColors.current
    val reducedMotion by c.reducedMotion
    val onTop by c.settings.part { readPopupPosition == ReadPopupPosition.TOP }
    val visible by remember(ui) {
        derivedStateOf { ui.readReceiptBannerTitle != null && ui.actionMenuTarget == null }
    }
    Box(
        modifier = Modifier
            .align(if (onTop) Alignment.TopCenter else Alignment.BottomCenter)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        AnimatedVisibility(
            visible = visible,
            // Slides in from the edge it sits on and leaves back toward that edge faster.
            enter = if (onTop) {
                WuppMotion.dropFromTopEnter(WuppMotion.MEDIUM_MS, reducedMotion)
            } else {
                WuppMotion.riseFromBottomEnter(WuppMotion.MEDIUM_MS, reducedMotion)
            },
            exit = if (onTop) {
                WuppMotion.liftToTopExit(WuppMotion.MEDIUM_MS, reducedMotion)
            } else {
                WuppMotion.sinkToBottomExit(WuppMotion.MEDIUM_MS, reducedMotion)
            }
        ) {
            PopupPill(PaddingValues(start = 10.dp, end = 16.dp, top = 7.dp, bottom = 7.dp), spacing = 9.dp) {
                Image(
                    painter = painterResource(R.drawable.wupp_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                )
                Column {
                    Text(
                        text = ui.readReceiptBannerTitle.orEmpty(),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.BodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.ui_chat_has_read_your_message),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Label,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** To the next unread @mention of you, and down to the newest message. */
@Composable
private fun JumpButtons(c: OpenChat, actions: ChatActions, modifier: Modifier) {
    val ui = c.ui
    val mentions by c.unreadMentions
    val farFromNewest by remember(c) {
        derivedStateOf {
            isFarFromNewestMessages(
                firstIndex = c.listState.firstVisibleItemIndex,
                firstOffset = c.listState.firstVisibleItemScrollOffset,
                viewportHeight = c.listState.layoutInfo.viewportSize.height
            ) || (
                // After a jump back in time the newest messages aren't loaded yet.
                c.messages.itemCount > 0 &&
                    c.messages.loadState.refresh is LoadState.NotLoading &&
                    !c.messages.loadState.prepend.endOfPaginationReached
                )
        }
    }
    val menuOpen by remember(ui) { derivedStateOf { ui.actionMenuTarget != null } }
    if (menuOpen || (mentions.isEmpty() && !farFromNewest)) return
    val classic by c.settings.part { classicFlatLook }
    val colors = LocalWaColors.current
    Column(
        modifier = modifier.padding(end = 12.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (mentions.isNotEmpty()) {
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                WuppGlassCircleButton(
                    onClick = { actions.jumps.toMention(mentions.first().messageId) },
                    contentDescription = appString(R.string.chat_jump_to_unread_mention),
                    imageVector = Icons.Rounded.AlternateEmail,
                    size = GlassButtonSize,
                    tint = colors.accentGreen,
                    backdropState = c.backdrop,
                    classicMode = classic
                )
                if (mentions.size > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(WuppRadius.Small))
                            .background(colors.brightGreen)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (mentions.size > 99) "99+" else mentions.size.toString(),
                            color = colors.brightGreen.contrastingContentColor(),
                            fontSize = WuppTextSize.Micro,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        if (farFromNewest) {
            WuppGlassCircleButton(
                onClick = actions.jumps::goToNewest,
                contentDescription = appString(R.string.chat_scroll_to_latest_message),
                imageVector = Icons.Rounded.KeyboardDoubleArrowDown,
                size = GlassButtonSize,
                iconSize = 21.dp,
                backdropState = c.backdrop,
                classicMode = classic
            )
        }
    }
}
