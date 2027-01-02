package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.components.ReactionQuickAddDialog
import com.wa.beastclient.ui.components.WuppGlassContainer
import com.wa.beastclient.ui.components.expressivePressScale
import com.wa.beastclient.ui.components.glassRimAlpha
import com.wa.beastclient.ui.components.isDocumentMessage
import com.wa.beastclient.ui.components.maxMenuHeightPx
import com.wa.beastclient.ui.components.placeMessageMenu
import com.wa.beastclient.ui.components.popupFocusScrim
import com.wa.beastclient.ui.components.resolvePopupGlassAlpha
import com.wa.beastclient.ui.components.resolvePopupScrimAlpha
import com.wa.beastclient.ui.icons.ChatIcons
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppChatColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * The reaction bar and menu beside a long-pressed message, over a dimmed chat. Only draws the dim:
 * taps and scrolls still pass through, so more messages can be picked directly.
 */
@Composable
internal fun ChatMessageMenu(c: OpenChat, actions: ChatActions) {
    val ui = c.ui
    var last by remember { mutableStateOf<ChatMessage?>(null) }
    LaunchedEffect(ui.actionMenuTarget) {
        if (ui.actionMenuTarget != null) last = ui.actionMenuTarget else ui.showReactionEmojiInput = false
    }
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = ui.actionMenuTarget != null && ui.selectedMessages.isEmpty(),
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(motion.fastEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec())
    ) {
        val target = ui.actionMenuTarget ?: last ?: return@AnimatedVisibility
        // The only time a bubble's place on the screen is needed.
        DisposableEffect(c, target.id) {
            c.spots.follow(target.id)
            onDispose { c.spots.stopFollowing(target.id) }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            DimAroundBubble(c, target.id)
            MenuAroundBubble(c, actions, target)
        }
    }
}

/** Dims the chat so the menu reads clearly over busy messages, but keeps the long-pressed one bright. */
@Composable
private fun DimAroundBubble(c: OpenChat, id: String) {
    val colors = LocalWaColors.current
    val cornerRadius = with(LocalDensity.current) { 18.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .popupFocusScrim(
                color = Color.Black.copy(alpha = resolvePopupScrimAlpha(colors.isDark)),
                holeCornerRadiusPx = cornerRadius,
                holeShape = { c.spots.shapeOf(id) }
            ) {
                c.spots.spot.value?.translate(-c.ui.overlayOriginInRoot.x, -c.ui.overlayOriginInRoot.y)
            }
    )
}

/** The look both glass cards share. */
@Immutable
private class MenuGlass(val tint: Color, val alpha: Float, val denseAlpha: Float, val classic: Boolean)

@Composable
private fun rememberMenuGlass(c: OpenChat): MenuGlass {
    val dark = LocalWaColors.current.isDark
    val classic by c.settings.part { classicFlatLook }
    // Blur is only real when the backdrop is live: Smooth mode (on by itself on lower-end phones)
    // turns it off on any Android version (#485).
    val live = !classic && c.backdrop.live
    return remember(dark, classic, live) {
        MenuGlass(
            tint = if (dark) WuppChatColors.MenuGlassDark else WuppChatColors.MenuGlassLight,
            alpha = resolvePopupGlassAlpha(dark, liveBlur = live),
            denseAlpha = resolvePopupGlassAlpha(dark, liveBlur = live, dense = true),
            classic = classic
        )
    }
}

private fun menuRim(dark: Boolean): Color = Color.White.copy(alpha = if (dark) 0.08f else 0.45f)

@Composable
private fun AnimatedVisibilityScope.MenuAroundBubble(c: OpenChat, actions: ChatActions, target: ChatMessage) {
    val ui = c.ui
    val overlayDensity = LocalDensity.current
    val glass = rememberMenuGlass(c)
    val isOutgoing = target.isFromMe && !c.isChannel
    var pillSizePx by remember(target.id) { mutableStateOf(IntSize.Zero) }
    var menuSizePx by remember(target.id) { mutableStateOf(IntSize.Zero) }
    val overlayW = ui.overlaySizePx.width
    val overlayH = ui.overlaySizePx.height
    val marginPx = with(overlayDensity) { 12.dp.roundToPx() }
    val gapPx = with(overlayDensity) { 8.dp.roundToPx() }
    val topSafePx = with(overlayDensity) { 6.dp.roundToPx() }
    val bottomSafePx = with(overlayDensity) { 10.dp.roundToPx() }

    val bubble = c.spots.spot.value
        ?.takeIf { overlayH > 0 && overlayW > 0 }
        ?.translate(-ui.overlayOriginInRoot.x, -ui.overlayOriginInRoot.y)
    val bTop = bubble?.top?.toInt() ?: (overlayH * 0.28f).toInt()
    val bBottom = bubble?.bottom?.toInt() ?: (overlayH * 0.42f).toInt()
    val bLeft = bubble?.left?.toInt() ?: marginPx
    val bRight = bubble?.right?.toInt() ?: (overlayW - marginPx).coerceAtLeast(marginPx)

    val estPillW = if (pillSizePx.width > 0) pillSizePx.width else with(overlayDensity) { 332.dp.roundToPx() }
    val estPillH = if (pillSizePx.height > 0) pillSizePx.height else with(overlayDensity) { 54.dp.roundToPx() }
    val estMenuW = if (menuSizePx.width > 0) menuSizePx.width else with(overlayDensity) { 196.dp.roundToPx() }
    val estMenuH = if (menuSizePx.height > 0) menuSizePx.height else with(overlayDensity) { 356.dp.roundToPx() }

    // Reaction bar and menu are placed together so they never overlap.
    val placement = placeMessageMenu(
        overlayH = overlayH,
        bubbleTop = bTop,
        bubbleBottom = bBottom,
        pillH = estPillH,
        menuH = if (ui.showMoreReactionEmojis) 0 else estMenuH,
        gap = gapPx,
        topSafe = topSafePx,
        bottomSafe = bottomSafePx
    )
    val pillY = placement.pillY
    val menuY = placement.menuY

    val maxPillX = (overlayW - marginPx - estPillW).coerceAtLeast(marginPx)
    val pillX = if (isOutgoing) {
        (bRight - estPillW).coerceIn(marginPx, maxPillX)
    } else {
        bLeft.coerceIn(marginPx, maxPillX)
    }
    val maxMenuX = (overlayW - marginPx - estMenuW).coerceAtLeast(marginPx)
    val menuX = if (isOutgoing) {
        (bRight - estMenuW).coerceIn(marginPx, maxMenuX)
    } else {
        bLeft.coerceIn(marginPx, maxMenuX)
    }

    ReactionBar(
        c = c,
        actions = actions,
        target = target,
        glass = glass,
        isOutgoing = isOutgoing,
        growsDown = pillY >= bTop,
        modifier = Modifier
            .offset { IntOffset(pillX, pillY) }
            .onSizeChanged { pillSizePx = it }
    )
    if (ui.showReactionEmojiInput) {
        ReactionQuickAddDialog(
            onPick = { emoji ->
                react(c, actions, target, emoji)
                ui.showReactionEmojiInput = false
            },
            onDismiss = { ui.showReactionEmojiInput = false },
            onAddToList = { emoji ->
                c.viewModel.addSavedReactionEmoji(emoji)
                ui.showReactionEmojiInput = false
            }
        )
    }
    if (!ui.showMoreReactionEmojis) {
        MessageOptions(
            c = c,
            actions = actions,
            target = target,
            glass = glass,
            isOutgoing = isOutgoing,
            growsDown = menuY >= bBottom,
            maxHeight = with(overlayDensity) {
                maxMenuHeightPx(overlayH, estPillH, gapPx, topSafePx, bottomSafePx).toDp()
            },
            modifier = Modifier
                .offset { IntOffset(menuX, menuY) }
                .onSizeChanged { menuSizePx = it }
        )
    }
}

private fun react(c: OpenChat, actions: ChatActions, target: ChatMessage, emoji: String) {
    actions.withGhostGuard { c.viewModel.sendReaction(c.jid, target, emoji) }
    c.ui.actionMenuTarget = null
    c.ui.showMoreReactionEmojis = false
    c.ui.showSelectionOverflow = false
}

/** The quick reactions, and under them the larger grid once (+) is tapped. */
@Composable
private fun AnimatedVisibilityScope.ReactionBar(
    c: OpenChat,
    actions: ChatActions,
    target: ChatMessage,
    glass: MenuGlass,
    isOutgoing: Boolean,
    growsDown: Boolean,
    modifier: Modifier
) {
    val ui = c.ui
    val reducedMotion by c.reducedMotion
    var barWidthPx by remember(target.id) { mutableIntStateOf(0) }
    val origin = TransformOrigin(
        pivotFractionX = if (isOutgoing) 0.85f else 0.15f,
        pivotFractionY = if (growsDown) 0f else 1f
    )
    Column(
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .animateEnterExit(
                enter = WuppMotion.growFromOriginEnter(
                    transformOrigin = origin,
                    durationMs = WuppMotion.MEDIUM_MS,
                    reducedMotion = reducedMotion
                ),
                exit = WuppMotion.shrinkToOriginExit(
                    transformOrigin = origin,
                    enterMs = WuppMotion.MEDIUM_MS,
                    reducedMotion = reducedMotion
                )
            )
    ) {
        QuickReactions(c, actions, target, glass, Modifier.onSizeChanged { barWidthPx = it.width })

        val gridOrigin = TransformOrigin(pivotFractionX = if (isOutgoing) 0.85f else 0.15f, pivotFractionY = 0f)
        AnimatedVisibility(
            visible = ui.showMoreReactionEmojis,
            enter = WuppMotion.growFromOriginEnter(
                transformOrigin = gridOrigin,
                durationMs = WuppMotion.MEDIUM_MS,
                reducedMotion = reducedMotion
            ),
            exit = WuppMotion.shrinkToOriginExit(
                transformOrigin = gridOrigin,
                enterMs = WuppMotion.MEDIUM_MS,
                reducedMotion = reducedMotion
            )
        ) {
            val width = with(LocalDensity.current) { maxOf(barWidthPx.toDp(), REACTION_PANEL_MIN_WIDTH) }
            MoreReactions(c, actions, target, glass, Modifier.padding(top = 6.dp).width(width))
        }
    }
}

@Composable
private fun QuickReactions(c: OpenChat, actions: ChatActions, target: ChatMessage, glass: MenuGlass, modifier: Modifier) {
    val ui = c.ui
    val colors = LocalWaColors.current
    val quick by c.settings.part { quickReactionEmojis }
    val myReaction by remember(target.id) { c.viewModel.observeMyReaction(target.id) }
        .collectAsStateWithLifecycle(initialValue = null)
    WuppGlassContainer(
        shape = CircleShape,
        colors = colors,
        elevation = 14.dp,
        backdropState = c.backdrop,
        blurRadius = 16.dp,
        refractionHeight = 10.dp,
        refractionAmount = 18.dp,
        chromaticAberration = false,
        surfaceTintOverride = glass.tint,
        surfaceAlphaOverride = glass.alpha,
        rimAlpha = glassRimAlpha(colors.isDark),
        classicMode = glass.classic,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .border(width = 0.55.dp, color = menuRim(colors.isDark), shape = CircleShape)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            quick.ifEmpty { StealthMatrixManager.DEFAULT_QUICK_REACTIONS }.forEach { emoji ->
                val interaction = remember(emoji) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .expressivePressScale(interaction, pressedScale = 0.80f)
                        .clip(CircleShape)
                        .background(if (myReaction == emoji) colors.brightGreen.copy(alpha = 0.24f) else Color.Transparent)
                        .clickable(
                            interactionSource = interaction,
                            indication = null
                        ) { react(c, actions, target, emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = WuppTextSize.Display)
                }
            }
            Spacer(modifier = Modifier.width(2.dp))
            val moreInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (colors.isDark) Color.White.copy(alpha = 0.34f)
                        else Color.Black.copy(alpha = 0.14f)
                    )
                    .clickable(
                        interactionSource = moreInteraction,
                        indication = ripple()
                    ) { ui.showMoreReactionEmojis = !ui.showMoreReactionEmojis },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (ui.showMoreReactionEmojis) Icons.Rounded.Close else Icons.Rounded.Add,
                    contentDescription = appString(R.string.chat_more_reactions),
                    tint = if (colors.isDark) WuppChatColors.MenuIconOnDisc else colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * A compact grid, as wide as the reaction bar above it. The last cell opens "react with any emoji",
 * so every row is full and nothing sits empty.
 */
@Composable
private fun MoreReactions(c: OpenChat, actions: ChatActions, target: ChatMessage, glass: MenuGlass, modifier: Modifier) {
    val colors = LocalWaColors.current
    val shape = RoundedCornerShape(WuppRadius.XLarge)
    // #456: emojis you added come first; long-press one to take it off.
    val saved by c.settings.part { savedReactionEmojis }
    val rows = remember(saved) {
        (saved + EXTRA_REACTION_EMOJIS.filter { it !in saved } + "").chunked(REACTION_PANEL_COLUMNS)
    }
    WuppGlassContainer(
        shape = shape,
        colors = colors,
        elevation = 14.dp,
        backdropState = c.backdrop,
        blurRadius = 16.dp,
        refractionHeight = 10.dp,
        refractionAmount = 18.dp,
        surfaceTintOverride = glass.tint,
        surfaceAlphaOverride = glass.denseAlpha,
        rimAlpha = glassRimAlpha(colors.isDark),
        classicMode = glass.classic,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .border(width = 0.55.dp, color = menuRim(colors.isDark), shape = shape)
                .heightIn(max = 172.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            rows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { emoji ->
                        ReactionCell(
                            emoji = emoji,
                            onLongClick = if (emoji in saved) ({ c.viewModel.removeSavedReactionEmoji(emoji) }) else null,
                            onClick = {
                                if (emoji.isEmpty()) c.ui.showReactionEmojiInput = true
                                else react(c, actions, target, emoji)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/** One emoji of the grid. Empty: the (+) for any other emoji. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReactionCell(emoji: String, onLongClick: (() -> Unit)?, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalWaColors.current
    val interaction = remember(emoji) { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(38.dp)
            .expressivePressScale(interaction, pressedScale = 0.80f)
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (emoji.isEmpty()) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    if (colors.isDark) Color.White.copy(alpha = 0.14f)
                    else Color.Black.copy(alpha = 0.08f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = appString(R.string.reaction_quick_add_react_with_any_emoji),
                tint = if (colors.isDark) WuppChatColors.MenuTextDark else colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        } else {
            Text(text = emoji, fontSize = WuppTextSize.Headline)
        }
    }
}

/** Reply, copy, forward and so on, with the rest behind "More". */
@Composable
private fun AnimatedVisibilityScope.MessageOptions(
    c: OpenChat,
    actions: ChatActions,
    target: ChatMessage,
    glass: MenuGlass,
    isOutgoing: Boolean,
    growsDown: Boolean,
    maxHeight: Dp,
    modifier: Modifier
) {
    val ui = c.ui
    val colors = LocalWaColors.current
    val reducedMotion by c.reducedMotion
    val cantWrite by c.cantWrite
    val isDocument = remember(target) { !target.localMediaPath.isNullOrBlank() && isDocumentMessage(target) }
    val (mainActions, moreActions) = remember(target, cantWrite, isDocument) {
        resolveFloatingContextActions(
            msg = target,
            isChannel = c.isChannel,
            isGroupAnnounceLocked = cantWrite,
            isDocument = isDocument
        )
    }
    val textColor = if (colors.isDark) WuppChatColors.MenuTextDark else colors.textPrimary
    val deleteColor = if (colors.isDark) WuppChatColors.MenuDeleteDark else WuppChatColors.MenuDeleteLight
    val shape = RoundedCornerShape(WuppRadius.Sheet)
    val origin = TransformOrigin(
        pivotFractionX = if (isOutgoing) 0.85f else 0.15f,
        pivotFractionY = if (growsDown) 0f else 1f
    )
    Box(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .animateEnterExit(
                enter = WuppMotion.growFromOriginEnter(
                    transformOrigin = origin,
                    durationMs = WuppMotion.MEDIUM_MS,
                    reducedMotion = reducedMotion
                ),
                exit = WuppMotion.shrinkToOriginExit(
                    transformOrigin = origin,
                    enterMs = WuppMotion.MEDIUM_MS,
                    reducedMotion = reducedMotion
                )
            )
    ) {
        WuppGlassContainer(
            modifier = Modifier.width(196.dp),
            shape = shape,
            colors = colors,
            elevation = 16.dp,
            backdropState = c.backdrop,
            blurRadius = 18.dp,
            refractionHeight = 10.dp,
            refractionAmount = 20.dp,
            surfaceTintOverride = glass.tint,
            surfaceAlphaOverride = glass.alpha,
            rimAlpha = glassRimAlpha(colors.isDark),
            classicMode = glass.classic
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .border(width = 0.55.dp, color = menuRim(colors.isDark), shape = shape)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp)
            ) {
                mainActions.forEach { action ->
                    val tint = if (action == SelectionBarAction.DELETE) deleteColor else textColor
                    MenuRow(
                        label = if (action == SelectionBarAction.MESSAGE_INFO) {
                            appString(R.string.chat_context_selection_menu_info)
                        } else {
                            labelForSingleAction(target, isDocument, action)
                        },
                        tint = tint,
                        onClick = { actions.run(action, target, isDocument) }
                    ) {
                        ContextMenuActionGlyph(action = action, tint = tint, modifier = Modifier.size(22.dp))
                    }
                }
                MenuRow(
                    label = appString(
                        if (ui.showSelectionOverflow) R.string.chat_context_selection_menu_less
                        else R.string.full_screen_status_viewer_more
                    ),
                    tint = textColor,
                    onClick = { ui.showSelectionOverflow = !ui.showSelectionOverflow }
                ) {
                    ContextMenuActionGlyph(action = null, tint = textColor, modifier = Modifier.size(22.dp))
                }
                // Pin, save to gallery, open with, edit history, select text.
                AnimatedVisibility(visible = ui.showSelectionOverflow) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = if (colors.isDark) Color.White.copy(alpha = 0.12f) else colors.divider,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        moreActions.forEach { action ->
                            val isUnpin = action == SelectionBarAction.PIN_UNPIN && target.isPinned
                            val tint = if (isUnpin) colors.accentGreen else textColor
                            MenuRow(
                                label = labelForSingleAction(target, isDocument, action),
                                tint = tint,
                                verticalPadding = 11.5.dp,
                                onClick = { actions.run(action, target, isDocument) }
                            ) {
                                Icon(
                                    imageVector = iconForSingleAction(action),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    verticalPadding: Dp = 12.5.dp,
    icon: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = 20.dp, top = verticalPadding, bottom = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        icon()
        Text(
            text = label,
            color = tint,
            fontSize = WuppTextSize.Title,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun iconForSingleAction(action: SelectionBarAction): ImageVector = when (action) {
    SelectionBarAction.REPLY -> Icons.AutoMirrored.Rounded.Reply
    SelectionBarAction.FORWARD -> ChatIcons.Forward
    SelectionBarAction.PIN_UNPIN -> Icons.Rounded.PushPin
    SelectionBarAction.EDIT -> Icons.Rounded.Edit
    SelectionBarAction.COPY -> Icons.Rounded.ContentCopy
    SelectionBarAction.TRANSCRIBE -> Icons.Rounded.Subtitles
    SelectionBarAction.SAVE_MEDIA -> Icons.Rounded.Download
    SelectionBarAction.MESSAGE_INFO -> Icons.Rounded.Info
    SelectionBarAction.EDIT_HISTORY -> Icons.Rounded.History
    SelectionBarAction.OPEN_DOCUMENT -> Icons.Rounded.Description
    SelectionBarAction.SELECT_TEXT -> Icons.Rounded.TextFields
    SelectionBarAction.MARK_READ_UP_TO -> Icons.Rounded.DoneAll
    SelectionBarAction.DELETE -> Icons.Rounded.Delete
}

internal fun labelForSingleAction(msg: ChatMessage, isDocument: Boolean, action: SelectionBarAction): String = when (action) {
    SelectionBarAction.REPLY -> appString(R.string.ui_full_screen_media_viewer_reply)
    SelectionBarAction.FORWARD -> appString(R.string.chat_forward)
    SelectionBarAction.PIN_UNPIN -> if (msg.isPinned) {
        appString(R.string.unpin_message)
    } else {
        appString(R.string.pin_message)
    }
    SelectionBarAction.EDIT -> appString(R.string.scheduled_messages_edit)
    SelectionBarAction.COPY -> appString(R.string.ui_git_hub_copy)
    SelectionBarAction.TRANSCRIBE -> appString(R.string.voice_transcript_action)
    SelectionBarAction.SAVE_MEDIA -> if (isDocument) {
        appString(R.string.chat_doc_save_downloads)
    } else {
        appString(R.string.ui_media_vault_save_to_gallery)
    }
    SelectionBarAction.MESSAGE_INFO -> appString(R.string.ui_message_info_message_info)
    SelectionBarAction.EDIT_HISTORY -> appString(R.string.chat_edit_history)
    SelectionBarAction.OPEN_DOCUMENT -> appString(R.string.chat_doc_open_with)
    SelectionBarAction.SELECT_TEXT -> appString(R.string.chat_select_text)
    SelectionBarAction.MARK_READ_UP_TO -> appString(R.string.chat_mark_read_up_to_here)
    SelectionBarAction.DELETE -> appString(R.string.chat_peek_delete)
}

internal enum class SelectionBarAction {
    REPLY,
    FORWARD,
    PIN_UNPIN,
    EDIT,
    TRANSCRIBE,
    SAVE_MEDIA,
    COPY,
    MESSAGE_INFO,
    EDIT_HISTORY,
    OPEN_DOCUMENT,
    /** Opens the text in a sheet where any part of it can be selected and copied (#465). */
    SELECT_TEXT,
    /** Sends read receipts for this message and everything before it (#768). */
    MARK_READ_UP_TO,
    DELETE
}

internal data class SelectionBarLayout(
    val directActions: List<SelectionBarAction>,
    val overflowActions: List<SelectionBarAction>
)

internal fun resolveSelectionBarLayout(
    msg: ChatMessage,
    isChannel: Boolean,
    isGroupAnnounceLocked: Boolean,
    isGroup: Boolean,
    isDocument: Boolean,
    maxDirectWithoutOverflow: Int = 6
): SelectionBarLayout {
    val isVoiceNote = (msg.msgType == "PTT" || msg.msgType == "AUDIO") && !msg.isDeletedBySender
    val hasCopyableText = msg.body.isNotBlank() || !msg.audioTranscript.isNullOrBlank()
    val available = buildList {
        if (!isChannel && !isGroupAnnounceLocked) add(SelectionBarAction.REPLY)
        if (com.wa.beastclient.core.service.WaRealtimeService.isForwardableMessageType(msg)) {
            add(SelectionBarAction.FORWARD)
        }
        if (isVoiceNote && msg.audioTranscript.isNullOrBlank()) {
            add(SelectionBarAction.TRANSCRIBE)
        }
        add(SelectionBarAction.MESSAGE_INFO)
        add(SelectionBarAction.PIN_UNPIN)
        if (msg.isFromMe && msg.msgType == "TEXT") add(SelectionBarAction.EDIT)
        if (!msg.localMediaPath.isNullOrBlank()) {
            add(SelectionBarAction.SAVE_MEDIA)
        }
        if (hasCopyableText) add(SelectionBarAction.COPY)
        if (!msg.localMediaPath.isNullOrBlank() && isDocument) {
            add(SelectionBarAction.OPEN_DOCUMENT)
        }
        if (msg.isEdited) add(SelectionBarAction.EDIT_HISTORY)
        add(SelectionBarAction.DELETE)
    }

    if (available.size <= maxDirectWithoutOverflow) {
        return SelectionBarLayout(directActions = available, overflowActions = emptyList())
    }

    // Reserve one slot for the overflow button while keeping Delete always directly reachable.
    val nonDelete = available.filter { it != SelectionBarAction.DELETE }
    val directNonDeleteCount = (maxDirectWithoutOverflow - 2).coerceAtLeast(1)
    val direct = nonDelete.take(directNonDeleteCount) + SelectionBarAction.DELETE
    val overflow = nonDelete.drop(directNonDeleteCount)
    return SelectionBarLayout(directActions = direct, overflowActions = overflow)
}

/** "Mark read up to here" fits messages from others in chats and groups, not channels (#768). */
internal fun canMarkReadUpTo(msg: ChatMessage, isChannel: Boolean): Boolean =
    !msg.isFromMe && !isChannel && msg.msgType != "SYSTEM" && msg.id.isNotBlank()

internal fun resolveFloatingContextActions(
    msg: ChatMessage,
    isChannel: Boolean,
    isGroupAnnounceLocked: Boolean,
    isDocument: Boolean
): Pair<List<SelectionBarAction>, List<SelectionBarAction>> {
    val isVoiceNote = (msg.msgType == "PTT" || msg.msgType == "AUDIO") && !msg.isDeletedBySender
    val hasCopyableText = msg.body.isNotBlank() || !msg.audioTranscript.isNullOrBlank()
    val primary = buildList {
        if (!isChannel && !isGroupAnnounceLocked) add(SelectionBarAction.REPLY)
        if (com.wa.beastclient.core.service.WaRealtimeService.isForwardableMessageType(msg)) {
            add(SelectionBarAction.FORWARD)
        }
        if (isVoiceNote && msg.audioTranscript.isNullOrBlank()) {
            add(SelectionBarAction.TRANSCRIBE)
        }
        if (hasCopyableText) add(SelectionBarAction.COPY)
        if (msg.isFromMe && msg.msgType == "TEXT") add(SelectionBarAction.EDIT)
        add(SelectionBarAction.DELETE)
        add(SelectionBarAction.MESSAGE_INFO)
    }
    val secondary = buildList {
        add(SelectionBarAction.PIN_UNPIN)
        if (!msg.localMediaPath.isNullOrBlank()) {
            add(SelectionBarAction.SAVE_MEDIA)
        }
        if (!msg.localMediaPath.isNullOrBlank() && isDocument) {
            add(SelectionBarAction.OPEN_DOCUMENT)
        }
        if (msg.isEdited) add(SelectionBarAction.EDIT_HISTORY)
        if (hasCopyableText) add(SelectionBarAction.SELECT_TEXT)
        if (canMarkReadUpTo(msg, isChannel)) add(SelectionBarAction.MARK_READ_UP_TO)
    }
    return primary to secondary
}

@Composable
private fun ContextMenuActionGlyph(
    action: SelectionBarAction?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.075f).coerceAtLeast(1.45f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (action) {
            SelectionBarAction.REPLY -> {
                // Hollow outlined curved reply arrow pointing left
                val p = Path().apply {
                    moveTo(w * 0.42f, h * 0.20f)
                    lineTo(w * 0.14f, h * 0.45f)
                    lineTo(w * 0.42f, h * 0.70f)
                    lineTo(w * 0.42f, h * 0.54f)
                    cubicTo(w * 0.64f, h * 0.54f, w * 0.78f, h * 0.62f, w * 0.87f, h * 0.79f)
                    cubicTo(w * 0.86f, h * 0.50f, w * 0.68f, h * 0.36f, w * 0.42f, h * 0.36f)
                    close()
                }
                drawPath(path = p, color = tint, style = stroke)
            }
            SelectionBarAction.FORWARD -> {
                // Hollow outlined curved forward arrow pointing right
                val p = Path().apply {
                    moveTo(w * 0.58f, h * 0.20f)
                    lineTo(w * 0.86f, h * 0.45f)
                    lineTo(w * 0.58f, h * 0.70f)
                    lineTo(w * 0.58f, h * 0.54f)
                    cubicTo(w * 0.36f, h * 0.54f, w * 0.22f, h * 0.62f, w * 0.13f, h * 0.79f)
                    cubicTo(w * 0.14f, h * 0.50f, w * 0.32f, h * 0.36f, w * 0.58f, h * 0.36f)
                    close()
                }
                drawPath(path = p, color = tint, style = stroke)
            }
            SelectionBarAction.COPY -> {
                // Two crisp overlapping outlined pages
                val cr = CornerRadius(w * 0.10f, h * 0.10f)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.28f),
                    size = Size(w * 0.52f, h * 0.58f),
                    cornerRadius = cr,
                    style = stroke
                )
                val back = Path().apply {
                    moveTo(w * 0.32f, h * 0.28f)
                    lineTo(w * 0.32f, h * 0.20f)
                    quadraticTo(w * 0.32f, h * 0.13f, w * 0.39f, h * 0.13f)
                    lineTo(w * 0.75f, h * 0.13f)
                    quadraticTo(w * 0.82f, h * 0.13f, w * 0.82f, h * 0.20f)
                    lineTo(w * 0.82f, h * 0.64f)
                    quadraticTo(w * 0.82f, h * 0.71f, w * 0.75f, h * 0.71f)
                    lineTo(w * 0.70f, h * 0.71f)
                }
                drawPath(path = back, color = tint, style = stroke)
            }
            SelectionBarAction.EDIT -> {
                // Slim hollow diagonal pencil
                val body = Path().apply {
                    moveTo(w * 0.18f, h * 0.82f)
                    lineTo(w * 0.24f, h * 0.62f)
                    lineTo(w * 0.68f, h * 0.18f)
                    quadraticTo(w * 0.74f, h * 0.12f, w * 0.80f, h * 0.18f)
                    lineTo(w * 0.82f, h * 0.20f)
                    quadraticTo(w * 0.88f, h * 0.26f, w * 0.82f, h * 0.32f)
                    lineTo(w * 0.38f, h * 0.76f)
                    close()
                }
                drawPath(path = body, color = tint, style = stroke)
                drawLine(
                    color = tint,
                    start = Offset(w * 0.59f, h * 0.27f),
                    end = Offset(w * 0.73f, h * 0.41f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
            SelectionBarAction.DELETE -> {
                // Crisp hollow trash bin with top handle, lid bar, tapered body, and 2 vertical ribs
                drawLine(
                    color = tint,
                    start = Offset(w * 0.18f, h * 0.26f),
                    end = Offset(w * 0.82f, h * 0.26f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                val handle = Path().apply {
                    moveTo(w * 0.38f, h * 0.26f)
                    lineTo(w * 0.38f, h * 0.18f)
                    quadraticTo(w * 0.38f, h * 0.14f, w * 0.43f, h * 0.14f)
                    lineTo(w * 0.57f, h * 0.14f)
                    quadraticTo(w * 0.62f, h * 0.14f, w * 0.62f, h * 0.18f)
                    lineTo(w * 0.62f, h * 0.26f)
                }
                drawPath(path = handle, color = tint, style = stroke)
                val bin = Path().apply {
                    moveTo(w * 0.26f, h * 0.26f)
                    lineTo(w * 0.30f, h * 0.80f)
                    quadraticTo(w * 0.31f, h * 0.86f, w * 0.37f, h * 0.86f)
                    lineTo(w * 0.63f, h * 0.86f)
                    quadraticTo(w * 0.69f, h * 0.86f, w * 0.70f, h * 0.80f)
                    lineTo(w * 0.74f, h * 0.26f)
                }
                drawPath(path = bin, color = tint, style = stroke)
                drawLine(
                    color = tint,
                    start = Offset(w * 0.43f, h * 0.40f),
                    end = Offset(w * 0.44f, h * 0.73f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.57f, h * 0.40f),
                    end = Offset(w * 0.56f, h * 0.73f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
            SelectionBarAction.MESSAGE_INFO -> {
                // Crisp outlined info circle with dot + vertical stem
                drawCircle(
                    color = tint,
                    radius = w * 0.38f,
                    center = Offset(w * 0.50f, h * 0.50f),
                    style = stroke
                )
                drawCircle(
                    color = tint,
                    radius = sw * 0.58f,
                    center = Offset(w * 0.50f, h * 0.34f)
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.46f),
                    end = Offset(w * 0.50f, h * 0.69f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
            else -> {
                // Outlined circle with 3 crisp centered dots ("More")
                drawCircle(
                    color = tint,
                    radius = w * 0.38f,
                    center = Offset(w * 0.50f, h * 0.50f),
                    style = stroke
                )
                val dotR = sw * 0.62f
                drawCircle(color = tint, radius = dotR, center = Offset(w * 0.34f, h * 0.50f))
                drawCircle(color = tint, radius = dotR, center = Offset(w * 0.50f, h * 0.50f))
                drawCircle(color = tint, radius = dotR, center = Offset(w * 0.66f, h * 0.50f))
            }
        }
    }
}

/** Reaction panel: 7 columns, 41 emojis plus the "any emoji" cell = 6 full rows. */
private const val REACTION_PANEL_COLUMNS = 7
private val REACTION_PANEL_MIN_WIDTH = 270.dp
private val EXTRA_REACTION_EMOJIS = listOf(
    "😍", "🔥", "👏", "🎉", "💯", "🤣", "🥳",
    "🤝", "🙌", "✨", "👀", "🫡", "😭", "😡",
    "👌", "✅", "💔", "🤔", "😅", "😎", "🥰",
    "😘", "🤗", "🫶", "😏", "😴", "🤯", "🥶",
    "😤", "🙈", "💀", "🤡", "👻", "🎯", "⚡",
    "🫢", "🫣", "😬", "🙃", "😇", "🤩"
)
