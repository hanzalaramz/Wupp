package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.domain.appearance.HomeLayoutPreset
import com.wa.beastclient.domain.appearance.HomeNewChatStyle
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.HomeFilterChip
import com.wa.beastclient.ui.applyLocalPins
import com.wa.beastclient.ui.components.GlassButtonSize
import com.wa.beastclient.ui.components.GlassCapsuleAction
import com.wa.beastclient.ui.components.WuppBrandMark
import com.wa.beastclient.ui.components.WuppGlassBackButton
import com.wa.beastclient.ui.components.WuppGlassCapsule
import com.wa.beastclient.ui.components.WuppGlassCircleButton
import com.wa.beastclient.ui.components.WuppGlassHoldButton
import com.wa.beastclient.ui.components.WuppGlassMenu
import com.wa.beastclient.ui.components.WuppGlassTopBar
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.icons.WuppGlyphs
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppFixedColors
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.contrastingContentColor
import com.wa.beastclient.ui.theme.tightLetterSpacing
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

/**
 * The bar above the tabs: the title with its buttons, or the bar for selected chats, for the
 * Archived screen, or for Settings opened on its own.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeTopBar(home: Home, look: HomeLook, tabs: HomeTabs) {
    val state = home.state
    val colors = LocalWaColors.current
    val archivedScreenOpen by home.viewModel.archivedScreenOpen.collectAsStateWithLifecycle()
    val barState by remember(home) {
        derivedStateOf {
            val selectionTabActive = home.chrome.chromeTab.value in SELECTION_TABS
            when {
                state.settingsScreenOpen -> HomeBar.SETTINGS
                selectionTabActive && state.selection.multiSelectedJids.isNotEmpty() -> HomeBar.SELECTED
                selectionTabActive && state.selection.singleTarget != null -> HomeBar.ONE_SELECTED
                archivedScreenOpen -> HomeBar.ARCHIVED
                else -> HomeBar.TABS
            }
        }
    }
    val motionScheme = MaterialTheme.motionScheme
    Column(modifier = Modifier.background(if (look.wallpaper != null) Color.Transparent else colors.appSurface)) {
        AnimatedContent(
            targetState = barState,
            transitionSpec = {
                (fadeIn(motionScheme.fastEffectsSpec()) + slideInVertically(motionScheme.fastSpatialSpec()) { -it / 4 }) togetherWith
                    (fadeOut(motionScheme.fastEffectsSpec()) + slideOutVertically(motionScheme.fastSpatialSpec()) { -it / 4 }) using
                    // The buttons' shadows reach past the bar.
                    SizeTransform(clip = false)
            },
            contentKey = { it },
            label = "home_topbar_mode"
        ) { bar ->
            when (bar) {
                HomeBar.SETTINGS -> HomeBackTitleBar(
                    home = home,
                    look = look,
                    title = stringResource(R.string.nav_settings),
                    backLabel = appString(R.string.full_screen_status_viewer_back),
                    onBack = { state.settingsScreenOpen = false }
                )
                HomeBar.ARCHIVED -> ArchivedTopBar(home, look)
                HomeBar.SELECTED -> SelectedChatsTopBar(home, look)
                HomeBar.ONE_SELECTED -> HomeBackTitleBar(
                    home = home,
                    look = look,
                    title = stringResource(R.string.ui_chat_1_selected),
                    backLabel = appString(R.string.chat_clear_selection),
                    onBack = home.actions.clearSelection,
                    titleWeight = FontWeight.Normal,
                    titleGap = 12.dp
                )
                HomeBar.TABS -> HomeTabsTopBar(home, look, tabs)
            }
        }
    }
}

private enum class HomeBar { TABS, ONE_SELECTED, SELECTED, ARCHIVED, SETTINGS }

/** Tabs with chats, groups or channels you can select. */
private val SELECTION_TABS = setOf(0, 1, 2, 4, 6)

@Composable
private fun HomeBackTitleBar(
    home: Home,
    look: HomeLook,
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    titleWeight: FontWeight = FontWeight.SemiBold,
    titleGap: Dp = 8.dp
) {
    WuppGlassTopBar(
        backdropState = home.backdrop,
        classicMode = look.classic,
        showBottomDivider = false,
        height = 56.dp,
        leading = {
            WuppGlassBackButton(
                onClick = onBack,
                contentDescription = backLabel,
                backdropState = home.backdrop,
                classicMode = look.classic
            )
            Spacer(modifier = Modifier.width(titleGap))
            Text(
                text = title,
                fontSize = WuppTextSize.Headline,
                fontWeight = titleWeight,
                color = LocalWaColors.current.textPrimary,
                maxLines = 1
            )
        }
    )
}

@Composable
private fun ArchivedTopBar(home: Home, look: HomeLook) {
    val groupFilter by home.viewModel.archivedScreenGroupFilter.collectAsStateWithLifecycle()
    HomeBackTitleBar(
        home = home,
        look = look,
        title = stringResource(if (groupFilter == true) R.string.home_archived_groups else R.string.home_archived_chats),
        backLabel = appString(R.string.full_screen_status_viewer_back),
        onBack = { home.viewModel.closeArchivedScreen() }
    )
}

/** The selected chats, newest copies, in the order they were picked. */
@Composable
private fun rememberSelectedChats(home: Home): List<ChatEntity> {
    val viewModel = home.viewModel
    val selection = home.state.selection
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val chats by viewModel.filteredChats.collectAsStateWithLifecycle()
    val groups by viewModel.filteredGroups.collectAsStateWithLifecycle()
    val archived by viewModel.allArchivedThreads.collectAsStateWithLifecycle()
    val pins by viewModel.stealthConfig.collectPart { it.localPinnedChats }
    return remember(selection, allChats, chats, groups, archived, pins) {
        val jids = selection.multiSelectedJids.ifEmpty { setOfNotNull(selection.singleTarget?.jid) }
        val picked = HashMap<String, ChatEntity>()
        listOf(allChats, chats, groups, archived).forEach { list ->
            list.forEach { if (it.jid in jids) picked[it.jid] = it }
        }
        applyLocalPins(jids.mapNotNull { picked[it] }, pins, WaRealtimeService.persistedLidToPn)
    }
}

@Composable
private fun SelectedChatsTopBar(home: Home, look: HomeLook) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val colors = LocalWaColors.current
    val selectedChats = rememberSelectedChats(home)
    val selCount = state.selection.multiSelectedJids.size
    val allPinned = selectedChats.isNotEmpty() && selectedChats.all { it.isPinned }
    val allMuted = selectedChats.isNotEmpty() && selectedChats.all { it.isMuted }
    val allArchived = selectedChats.isNotEmpty() && selectedChats.all { it.isArchived }
    val allFavorite = selectedChats.isNotEmpty() && selectedChats.all { it.isFavorite }
    val anyUnread = selectedChats.any { it.unreadCount > 0 }
    val targetJids = state.selection.multiSelectedJids.toList()

    WuppGlassTopBar(
        backdropState = home.backdrop,
        classicMode = look.classic,
        showBottomDivider = false,
        height = 56.dp,
        leading = {
            WuppGlassBackButton(
                onClick = {
                    state.clearSelection()
                },
                contentDescription = appString(R.string.chat_clear_selection),
                backdropState = home.backdrop,
                classicMode = look.classic
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = appString(R.string.chat_selected, selCount),
                fontSize = WuppTextSize.TitleLarge,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1
            )
        },
        trailing = {
            WuppGlassCapsule(
                backdropState = home.backdrop,
                classicMode = look.classic
            ) {
                GlassCapsuleAction(
                    onClick = {
                        viewModel.pinChats(targetJids, !allPinned)
                        state.clearSelection()
                    },
                    contentDescription = if (allPinned) appString(R.string.unpin_message) else appString(R.string.pin_message),
                    imageVector = Icons.Rounded.PushPin,
                    iconSize = 21.dp,
                    tint = if (allPinned) colors.brightGreen else colors.textPrimary
                )
                GlassCapsuleAction(
                    onClick = {
                        viewModel.muteChats(targetJids, !allMuted)
                        state.clearSelection()
                    },
                    contentDescription = if (allMuted) appString(R.string.chat_action_unmute) else appString(R.string.chat_action_mute),
                    imageVector = if (allMuted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                    iconSize = 21.dp
                )
                GlassCapsuleAction(
                    onClick = {
                        actions.archiveWithUndo(targetJids, !allArchived)
                        state.clearSelection()
                    },
                    contentDescription = if (allArchived) appString(R.string.home_unarchive) else appString(R.string.home_archive),
                    imageVector = if (allArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                    iconSize = 21.dp
                )
                GlassCapsuleAction(
                    onClick = { state.pendingDeleteJids = targetJids },
                    contentDescription = appString(R.string.home_delete_locally),
                    imageVector = Icons.Rounded.Delete,
                    tint = colors.antiDeleteRed
                )
                Box {
                    GlassCapsuleAction(
                        onClick = { state.selectionOverflowExpanded = true },
                        contentDescription = appString(R.string.home_more_actions),
                        imageVector = Icons.Rounded.MoreVert,
                        iconSize = 21.dp
                    )
                    WuppGlassMenu(
                        expanded = state.selectionOverflowExpanded,
                        onDismissRequest = { state.selectionOverflowExpanded = false },
                        backdropState = home.backdrop,
                        classicMode = look.classic
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (anyUnread) appString(R.string.chat_peek_mark_read) else appString(R.string.chat_peek_mark_unread)) },
                            onClick = {
                                state.selectionOverflowExpanded = false
                                viewModel.setChatsUnreadLocal(targetJids, !anyUnread)
                                state.clearSelection()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (allFavorite) appString(R.string.chat_peek_remove_favorite) else appString(R.string.chat_peek_add_favorite)) },
                            onClick = {
                                state.selectionOverflowExpanded = false
                                viewModel.favoriteChats(targetJids, !allFavorite)
                                state.clearSelection()
                            }
                        )
                        if (selectedChats.size == 1) {
                            val only = selectedChats.first()
                            DropdownMenuItem(
                                text = { Text(if (only.jid.endsWith("@newsletter", ignoreCase = true)) appString(R.string.home_channel_info) else appString(R.string.home_view_contact)) },
                                onClick = {
                                    state.selectionOverflowExpanded = false
                                    state.clearSelection()
                                    actions.openInfoOf(only)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ui_home_select_all)) },
                            onClick = {
                                state.selectionOverflowExpanded = false
                                actions.selectAll(home.chrome.chromeTab.value)
                            }
                        )
                    }
                }
            }
        }
    )
}

/** Title, menu and round buttons of the tab on screen. */
@Composable
private fun HomeTabsTopBar(home: Home, look: HomeLook, tabs: HomeTabs) {
    val compact = look.appearance.layoutPreset == HomeLayoutPreset.COMPACT
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (look.wallpaper != null) Color.Transparent else look.surface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (compact) 4.dp else 6.dp)
    ) {
        // Row 1: round glass buttons
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) { HomeMenuButton(home, look, tabs) }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { HomeTabButtons(home, look) }
        }

        // Row 2: Section title — large editorial for iOS-inspired, sleek branded bar for Classic, slim for Compact.
        // Every tab has this row, Settings too, so the bar keeps one height while swiping.
        // Settings used to drop it, and the height change shoved the whole page up or down.
        Spacer(modifier = Modifier.height(if (compact) 2.dp else 6.dp))
        HomeTitleRow(home, look)
    }
}

@Composable
private fun HomeMenuButton(home: Home, look: HomeLook, tabs: HomeTabs) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val chromeTab by home.chrome.chromeTab
    // The Settings tab has no menu: theme and everything else live in Settings.
    if (chromeTab != 3) {
        WuppGlassCircleButton(
            onClick = { state.overflowExpanded = true },
            contentDescription = appString(R.string.home_menu),
            imageVector = Icons.Rounded.MoreHoriz,
            size = GlassButtonSize,
            iconSize = 22.dp,
            backdropState = home.backdrop,
            classicMode = look.classic
        )
        WuppGlassMenu(
            expanded = state.overflowExpanded,
            onDismissRequest = { state.overflowExpanded = false },
            backdropState = home.backdrop,
            classicMode = look.classic
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_home_linked_devices)) },
                leadingIcon = { Icon(Icons.Rounded.QrCode2, null) },
                onClick = {
                    state.overflowExpanded = false
                    state.showPairingDialog = true
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_home_starred_messages)) },
                leadingIcon = { Icon(Icons.Rounded.StarOutline, null) },
                onClick = {
                    state.overflowExpanded = false
                    viewModel.selectFilter(HomeFilterChip.FAVORITES)
                    actions.selectTab(0)
                }
            )
            DropdownMenuItem(
                text = {
                    Text(stringResource(R.string.home_archived_chats))
                },
                leadingIcon = { Icon(Icons.Rounded.Archive, null) },
                onClick = {
                    state.overflowExpanded = false
                    viewModel.openArchivedScreen(
                        groupFilter = when (chromeTab) {
                            0 -> false
                            4 -> true
                            else -> null
                        }
                    )
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.nav_settings)) },
                leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                onClick = {
                    state.overflowExpanded = false
                    if (3 in tabs.order) {
                        actions.selectTab(3)
                    } else {
                        state.clearSelection()
                        state.settingsScreenOpen = true
                    }
                }
            )
            DropdownMenuItem(
                text = { Text(appString(R.string.home_home_appearance, look.appearance.layoutPreset.label)) },
                leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                onClick = {
                    state.overflowExpanded = false
                    state.showHomeAppearanceSheet = true
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.multi_send_title)) },
                leadingIcon = { Icon(Icons.Rounded.Campaign, null) },
                onClick = {
                    state.overflowExpanded = false
                    state.showMultiSendComposer = true
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ui_chat_scheduled_messages)) },
                leadingIcon = { Icon(Icons.Rounded.Schedule, null) },
                onClick = {
                    state.overflowExpanded = false
                    state.showScheduledSheet = true
                }
            )
        }
    }
}

/** The round buttons on the right. They change with the tab. */
@Composable
private fun HomeTabButtons(home: Home, look: HomeLook) {
    val state = home.state
    val actions = home.actions
    val chromeTab by home.chrome.chromeTab
    val isLoggedIn by home.viewModel.bridgeStatus.collectPart { it.isLoggedIn }
    val metaAiOnTop by home.viewModel.stealthConfig.collectPart { it.metaAiButtonPlace == StealthMatrixManager.META_AI_BUTTON_TOP }
    val hideCamera by home.viewModel.stealthConfig.collectPart { it.hideHomeCameraShortcut }
    val showTopBarNewChat = look.appearance.newChatButtonStyle == HomeNewChatStyle.TOP_BAR_ONLY ||
        look.appearance.newChatButtonStyle == HomeNewChatStyle.BOTH
    when (chromeTab) {
        0, 4 -> {
            if (metaAiOnTop && isLoggedIn) {
                WuppGlassCircleButton(
                    onClick = actions.openMetaAi,
                    contentDescription = appString(R.string.home_meta_ai_button),
                    imageVector = Icons.Rounded.AutoAwesome,
                    size = GlassButtonSize,
                    iconSize = 20.dp,
                    backdropState = home.backdrop,
                    classicMode = look.classic
                )
            }
            if (!hideCamera) {
                WuppGlassCircleButton(
                    onClick = actions.openCamera,
                    contentDescription = appString(R.string.chat_camera),
                    drawableRes = R.drawable.ic_camera_reply,
                    size = GlassButtonSize,
                    iconSize = 20.dp,
                    backdropState = home.backdrop,
                    classicMode = look.classic
                )
            }
            if (showTopBarNewChat) {
                WuppGlassHoldButton(
                    onClick = actions.openContactPicker,
                    onLongClick = actions.openLockedChatsFromNewChat,
                    onLongClickLabel = appString(R.string.home_open_locked_chats),
                    fill = look.accent,
                    backdropState = home.backdrop,
                    classicMode = look.classic
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = appString(R.string.home_new_chat),
                        tint = look.accent.contrastingContentColor(),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        5 -> {
            WuppGlassCircleButton(
                onClick = actions.openContactPicker,
                contentDescription = appString(R.string.home_new_call),
                imageVector = Icons.Rounded.Add,
                size = GlassButtonSize,
                iconSize = 23.dp,
                backdropState = home.backdrop,
                classicMode = look.classic
            )
        }
        3 -> {
            WuppGlassCircleButton(
                onClick = { state.showAccountSwitcherSheet = true },
                contentDescription = appString(R.string.ui_home_switch_account),
                imageVector = Icons.Rounded.Add,
                size = GlassButtonSize,
                iconSize = 22.dp,
                backdropState = home.backdrop,
                classicMode = look.classic
            )
            WuppGlassCircleButton(
                onClick = { state.editProfileRequestNonce++ },
                contentDescription = appString(R.string.home_edit_profile),
                imageVector = Icons.Rounded.Edit,
                size = GlassButtonSize,
                iconSize = 20.dp,
                backdropState = home.backdrop,
                classicMode = look.classic
            )
        }
    }
}

@Composable
private fun HomeTitleRow(home: Home, look: HomeLook) {
    val colors = LocalWaColors.current
    val chromeTab by home.chrome.chromeTab
    AnimatedContent(
        targetState = chromeTab,
        transitionSpec = {
            fadeIn(WuppMotion.fade(WuppMotion.MEDIUM_SHORT_MS, delayMs = WuppMotion.INSTANT_MS)) togetherWith
                fadeOut(WuppMotion.fade(WuppMotion.SHORT_MS)) using
                androidx.compose.animation.SizeTransform(clip = false)
        },
        contentAlignment = Alignment.CenterStart,
        label = "home_tab_title"
    ) { titleTab ->
        val titleText = when (titleTab) {
            0 -> if (look.appearance.layoutPreset == HomeLayoutPreset.CLASSIC) "Wupp" else stringResource(R.string.nav_chats)
            4 -> stringResource(R.string.nav_groups)
            1 -> stringResource(R.string.nav_updates)
            6 -> stringResource(R.string.nav_channels)
            2 -> stringResource(R.string.nav_communities)
            3 -> stringResource(R.string.nav_settings)
            else -> stringResource(R.string.nav_calls)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (look.appearance.layoutPreset == HomeLayoutPreset.CLASSIC) {
                WuppBrandMark(accent = look.accent, size = 26.dp)
            }
            Text(
                text = titleText,
                color = colors.textPrimary,
                fontSize = when (look.appearance.layoutPreset) {
                    HomeLayoutPreset.IOS_INSPIRED -> 32.sp
                    HomeLayoutPreset.CLASSIC -> 24.sp
                    HomeLayoutPreset.COMPACT -> 21.sp
                    HomeLayoutPreset.AIRY -> 28.sp
                    HomeLayoutPreset.CARDS -> 26.sp
                    HomeLayoutPreset.EDITORIAL -> 34.sp
                },
                fontWeight = when (look.appearance.layoutPreset) {
                    HomeLayoutPreset.AIRY -> FontWeight.Light
                    HomeLayoutPreset.EDITORIAL -> FontWeight.Black
                    else -> FontWeight.ExtraBold
                },
                fontFamily = if (look.appearance.layoutPreset == HomeLayoutPreset.EDITORIAL) {
                    androidx.compose.ui.text.font.FontFamily.Serif
                } else {
                    null
                },
                letterSpacing = tightLetterSpacing(titleText, (-0.5).sp),
                maxLines = 1
            )
            if (titleTab == 0) {
                HomeConnectionBadge(home)
                GhostProfileChip(home)
            }
        }
    }
}

/** "Live", "Connecting" or "Offline" next to the Chats title. A tap turns offline mode on or off. */
@Composable
private fun HomeConnectionBadge(home: Home) {
    val viewModel = home.viewModel
    val colors = LocalWaColors.current
    val isLoggedIn by viewModel.bridgeStatus.collectPart { it.isLoggedIn }
    val connectionState by viewModel.bridgeStatus.collectPart { it.connectionState }
    val offlineMode by viewModel.stealthConfig.collectPart { it.offlineMode }
    val hideBadges by viewModel.stealthConfig.collectPart { it.hideStealthStatusBadges }
    val badge = resolveTopBarConnectionBadge(
        connectionState = connectionState,
        offlineMode = offlineMode
    )
    val statusColor by animateColorAsState(
        targetValue = when (badge.tone) {
            TopBarStatusTone.LIVE -> colors.brightGreen
            TopBarStatusTone.SYNCING -> colors.warningAmber
            TopBarStatusTone.OFFLINE -> WuppFixedColors.Danger
            TopBarStatusTone.IDLE -> colors.textSecondary.copy(alpha = 0.55f)
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "top_bar_status_dot"
    )
    val showBadge = !hideBadges ||
        badge.tone == TopBarStatusTone.OFFLINE
    if (!showBadge) return
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(statusColor.copy(alpha = 0.14f))
            .then(
                if (isLoggedIn) {
                    Modifier.clickable { viewModel.toggleOfflineMode() }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (badge.tone == TopBarStatusTone.OFFLINE) {
            Icon(
                imageVector = Icons.Rounded.Flight,
                contentDescription = appString(R.string.home_offline_mode),
                tint = statusColor,
                modifier = Modifier.size(11.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(6.5.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
        }
        Text(
            text = badge.label,
            color = statusColor,
            fontSize = WuppTextSize.Caption,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 12.sp
        )
    }
}

/** #315: one tap flips between the saved Ghost and Visible profiles. */
@Composable
private fun GhostProfileChip(home: Home) {
    val viewModel = home.viewModel
    val colors = LocalWaColors.current
    val isLoggedIn by viewModel.bridgeStatus.collectPart { it.isLoggedIn }
    val enabled by viewModel.stealthConfig.collectPart { it.ghostProfilesEnabled }
    val visibleLive by viewModel.stealthConfig.collectPart { it.ghostProfileVisibleActive }
    if (!enabled || !isLoggedIn) return
    val chipTint = if (visibleLive) colors.brightGreen else colors.textSecondary
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(chipTint.copy(alpha = 0.14f))
            .clickable { viewModel.switchGhostProfile() }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = WuppGlyphs.Ghost,
            contentDescription = appString(R.string.ghost_profiles_title),
            tint = chipTint,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = if (visibleLive) appString(R.string.ghost_profile_visible) else appString(R.string.ghost_profile_ghost),
            color = chipTint,
            fontSize = WuppTextSize.Caption,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 12.sp
        )
    }
}
