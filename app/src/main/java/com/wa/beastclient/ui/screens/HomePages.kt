package com.wa.beastclient.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.appearance.HomeAppearanceManager
import com.wa.beastclient.domain.appearance.HomeNavStyle
import com.wa.beastclient.domain.appearance.HomeNewChatStyle
import com.wa.beastclient.domain.appearance.moveNavTab
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.archivedThreadsFor
import com.wa.beastclient.ui.calling.ActiveCallFloatingBar
import com.wa.beastclient.ui.components.FloatingChatSelectionMenuOverlay
import com.wa.beastclient.ui.components.WuppGlassCircleButton
import com.wa.beastclient.ui.components.WuppGlassNavBar
import com.wa.beastclient.ui.components.setNavTabVisible
import com.wa.beastclient.ui.components.wuppBackdropSource
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.icons.WuppGlyphs
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.contrastingContentColor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

/** Where each tab's list is scrolled to. Kept outside Home, so it survives going into a chat. */
@Stable
internal class HomeListStates(
    val chats: LazyListState,
    val groups: LazyListState,
    val updates: LazyListState,
    val channels: LazyListState,
    val communities: LazyListState,
    val calls: LazyListState,
    val settings: LazyListState
)

/** Settings opened from the first-start hint: shows where Telegram is, once. */
@Stable
internal class HomeSettingsHint(val highlightTelegram: State<Boolean>, val onShown: () -> Unit)

/** The bars, the new-chat button and, between them, the tabs. */
@Composable
internal fun HomeFrame(
    home: Home,
    look: HomeLook,
    tabs: HomeTabs,
    currentTab: Int,
    lists: HomeListStates,
    hint: HomeSettingsHint,
    searchMotion: HomeSearchMotion
) {
    val searchPageOpen by home.viewModel.homeSearch.isOpen.collectAsStateWithLifecycle()
    Scaffold(
        // Behind the search page Home is only scenery, also for TalkBack.
        modifier = if (searchPageOpen) Modifier.clearAndSetSemantics { } else Modifier,
        containerColor = look.surface,
        topBar = { HomeTopBar(home, look, tabs) },
        floatingActionButton = { HomeNewChatButton(home, look) },
        snackbarHost = { SnackbarHost(home.snackbar) },
        bottomBar = { HomeBottomBar(home, look, tabs) }
    ) { innerPadding ->
        HomeContent(home, look, tabs, currentTab, lists, hint, searchMotion, innerPadding)
    }
}

/** The space under the top bar, read while measuring, so the bar changing height moves the tabs without redrawing them. */
private class UnderTopBar(private val inner: State<PaddingValues>) : PaddingValues {
    override fun calculateTopPadding(): Dp = inner.value.calculateTopPadding()
    override fun calculateBottomPadding(): Dp = 0.dp
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp
    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
}

@Composable
private fun HomeContent(
    home: Home,
    look: HomeLook,
    tabs: HomeTabs,
    currentTab: Int,
    lists: HomeListStates,
    hint: HomeSettingsHint,
    searchMotion: HomeSearchMotion,
    innerPadding: PaddingValues
) {
    val latestPadding = rememberUpdatedState(innerPadding)
    val underTopBar = remember { UnderTopBar(latestPadding) }
    val bottomPadding by remember { derivedStateOf { latestPadding.value.calculateBottomPadding() + 14.dp } }
    // The background and wallpaper fill the whole screen, under the top bar as well;
    // only the content below starts under the bar (#461).
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = look.background(
                Modifier
                    .fillMaxSize()
                    .then(if (!look.classic) Modifier.wuppBackdropSource(home.backdrop) else Modifier)
            )
        ) {
            // Optional picture behind the lists, darkened and blurred to taste (#388).
            HomeWallpaperPicture(look)
            HomeTabPager(home, look, tabs, currentTab, lists, hint, searchMotion, underTopBar, bottomPadding)
        }
        HomeSettingsScreen(home, look, lists, hint, underTopBar, bottomPadding)
        HomeArchivedScreen(home, look, underTopBar, bottomPadding)
        HomeRowMenu(home, look, currentTab, underTopBar)
    }
}

@Composable
private fun HomeTabPager(
    home: Home,
    look: HomeLook,
    tabs: HomeTabs,
    currentTab: Int,
    lists: HomeListStates,
    hint: HomeSettingsHint,
    searchMotion: HomeSearchMotion,
    underTopBar: PaddingValues,
    bottomPadding: Dp
) {
    val state = home.state
    val pagerState = home.pager
    val tabOrder = tabs.order
    val latestTabOrder by rememberUpdatedState(tabOrder)
    val latestCurrentTab by rememberUpdatedState(currentTab)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                val resolvedTab = resolveTabIdForPagerIndex(latestTabOrder, settled)
                if (resolvedTab != latestCurrentTab) home.actions.selectTab(resolvedTab)
            }
    }

    var lastSyncedTabOrder by remember { mutableStateOf(tabOrder) }
    val tabTapReveal = remember { Animatable(1f) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && tabTapReveal.value < 1f) tabTapReveal.snapTo(1f)
        }
    }
    LaunchedEffect(currentTab, tabOrder) {
        val targetPage = resolvePagerIndexForTab(tabOrder, currentTab)
        // A reorder or hidden tab moves the open page; jump there instead of sliding past other tabs.
        val orderChanged = lastSyncedTabOrder != tabOrder
        lastSyncedTabOrder = tabOrder
        if (pagerState.currentPage != targetPage && pagerState.targetPage != targetPage) {
            pagerState.scrollToPage(targetPage)
            if (!orderChanged) {
                // Part C3 N4: bottom tab tap crossfades with a tiny 8 dp vertical rise
                // instead of sweeping horizontally across unrelated middle tabs.
                tabTapReveal.snapTo(0f)
                tabTapReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = if (look.reducedMotion) {
                        WuppMotion.fade(WuppMotion.REDUCED_FADE_MS)
                    } else {
                        WuppMotion.enter(WuppMotion.MEDIUM_MS)
                    }
                )
            }
        }
    }

    val archivedScreenOpen by home.viewModel.archivedScreenOpen.collectAsStateWithLifecycle()
    val swipeAllowed by remember(home) {
        derivedStateOf {
            !state.selection.hasAnySelection && state.peekChatTarget == null &&
                !archivedScreenOpen && !state.settingsScreenOpen
        }
    }
    val searchBarRestTop = searchBarRestTopPx()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(underTopBar)
            // The list moves up together with the search bar.
            .graphicsLayer {
                translationY = -searchMotion.travelPx(searchBarRestTop) * searchMotion.progress.value
            }
    ) {
        ActiveCallFloatingBar()
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = swipeAllowed,
            key = { pageIndex -> resolveTabIdForPagerIndex(tabOrder, pageIndex) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = tabTapReveal.value
                    val shiftPx = WuppMotion.TAB_SWITCH_SHIFT.toPx()
                    alpha = p
                    translationY = WuppMotion.tabSwitchOffsetPx(p, shiftPx, look.reducedMotion)
                }
        ) { pageIndex ->
            when (val tab = resolveTabIdForPagerIndex(tabOrder, pageIndex)) {
                0, 4 -> {
                    val isGroupsTab = tab == 4 && tabs.separateGroups
                    HomeChatsPage(
                        home = home,
                        look = look,
                        tabs = tabs,
                        isGroupsTab = isGroupsTab,
                        listState = if (isGroupsTab) lists.groups else lists.chats,
                        bottomPadding = bottomPadding,
                        searchMotion = searchMotion
                    )
                }
                1 -> HomeUpdatesPage(home, look, tabs, pageIndex, lists.updates, bottomPadding)
                6 -> HomeChannelsPage(home, lists.channels, bottomPadding)
                2 -> HomeCommunitiesPage(home, lists.communities, bottomPadding)
                5 -> HomeCallsPage(home, lists.calls, bottomPadding)
                else -> {
                    val isActive by remember(pagerState, pageIndex) { derivedStateOf { pagerState.settledPage == pageIndex } }
                    HomeSettingsPage(home, lists.settings, hint, bottomPadding, isActive)
                }
            }
        }
    }
}

@Composable
private fun HomeChatsPage(
    home: Home,
    look: HomeLook,
    tabs: HomeTabs,
    isGroupsTab: Boolean,
    listState: LazyListState,
    bottomPadding: Dp,
    searchMotion: HomeSearchMotion
) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val chats by (if (isGroupsTab) viewModel.filteredGroups else viewModel.filteredChats).collectAsStateWithLifecycle()
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val selectedChip by (if (isGroupsTab) viewModel.selectedGroupsFilter else viewModel.selectedFilter).collectAsStateWithLifecycle()
    // One count for the tab badges and the Unread chips, the same rows the Unread chip lists.
    val unreadCount by viewModel.homeUnreadCounts.collectAsStateWithLifecycle()
    val allArchived by viewModel.allArchivedThreads.collectAsStateWithLifecycle()
    val hiddenLockedCount by viewModel.hiddenLockedChatsCount.collectAsStateWithLifecycle()
    val lockConfig by viewModel.appLockConfig.collectAsStateWithLifecycle()
    val lockedChatsRevealed by viewModel.lockedChatsRevealed.collectAsStateWithLifecycle()
    val chatLists by viewModel.chatLists.collectAsStateWithLifecycle()
    val selectedListId by (if (isGroupsTab) viewModel.selectedGroupsListId else viewModel.selectedListId).collectAsStateWithLifecycle()
    val compactRows by viewModel.stealthConfig.collectPart { it.compactChatRows }
    val hideStealthBadges by viewModel.stealthConfig.collectPart { it.hideStealthStatusBadges }
    val heartbeat by viewModel.heartbeatStatus.collectAsStateWithLifecycle()
    val connectionState by viewModel.bridgeStatus.collectPart { it.connectionState }
    val groupFilter = tabs.groupFilterFor(isGroupsTab)
    val archived = remember(allArchived, groupFilter) { archivedThreadsFor(allArchived, groupFilter) }
    ChatsTabContent(
        chats = chats,
        allChats = allChats,
        selectedChip = selectedChip,
        unreadChipCount = if (isGroupsTab) unreadCount.groups else unreadCount.chats,
        listState = listState,
        selectedChatJids = state.selection.multiSelectedJids,
        singleSelectedChatJid = state.selection.singleTarget?.jid,
        menuSpot = state.menuSpot,
        onDismissSelection = actions.clearSelection,
        bottomPadding = bottomPadding,
        archivedCount = archived.size,
        archivedUnreadCount = remember(archived) { archived.count { it.unreadCount > 0 } },
        hiddenLockedCount = hiddenLockedCount,
        hideLockedBehindLock = lockConfig.hideLockedChatsBehindLock,
        hasSecretCode = lockConfig.hasSecretCode,
        lockedChatsRevealed = lockedChatsRevealed,
        compactRows = compactRows,
        homeAppearance = look.appearance,
        reducedMotion = look.reducedMotion,
        showSeconds = LocalWuppShowSeconds.current,
        hideStealthBadges = hideStealthBadges,
        groupFilterMode = groupFilter,
        chatLists = chatLists,
        selectedListId = selectedListId,
        onSelectList = { id -> viewModel.selectChatList(id, groupsTab = isGroupsTab) },
        onEditList = { list -> state.chatListEditor = list to isGroupsTab },
        searchBarAlpha = searchMotion::homeBarAlpha,
        onOpenSearch = { barTop ->
            state.clearSelection()
            searchMotion.homeBarTopPx = barTop
            viewModel.homeSearch.open()
        },
        heartbeat = heartbeat,
        connectionState = connectionState,
        onSelectChip = { chip -> actions.selectChip(chip, isGroupsTab) },
        onOpenArchived = { viewModel.openArchivedScreen(groupFilter = groupFilter) },
        onRequestRevealLockedChats = { actions.requestRevealLockedChats() },
        onHideRevealedLockedChats = { viewModel.setLockedChatsRevealed(false) },
        onResetHeartbeat = { viewModel.recordPrimaryHeartbeatNow() },
        onSeedShowcase = { viewModel.seedShowcaseData() },
        onAvatarClick = actions.onAvatarClick,
        onChatClick = actions.onChatClick,
        onChatLongClick = actions.onChatLongClick
    )
}

@Composable
private fun HomeUpdatesPage(
    home: Home,
    look: HomeLook,
    tabs: HomeTabs,
    pageIndex: Int,
    listState: LazyListState,
    bottomPadding: Dp
) {
    val viewModel = home.viewModel
    val state = home.state
    val actions = home.actions
    val pager = home.pager
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val hiddenLockedJids by viewModel.hiddenLockedJids.collectAsStateWithLifecycle()
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    val searchQuery by viewModel.homeSearchQuery.collectAsStateWithLifecycle()
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val lidToPn by viewModel.lidToPnMap.collectAsStateWithLifecycle()
    val archivedScreenOpen by viewModel.archivedScreenOpen.collectAsStateWithLifecycle()
    val cardVideosAllowed by remember(home, pageIndex, look.reducedMotion) {
        derivedStateOf {
            pager.currentPage == pageIndex &&
                !pager.isScrollInProgress &&
                state.activeStatusViewer == null &&
                state.statusComposerInitialMode == null &&
                state.peekChatTarget == null &&
                !archivedScreenOpen &&
                !state.settingsScreenOpen &&
                !look.reducedMotion
        }
    }
    UpdatesStatusTab(
        statuses = statuses,
        channels = channels,
        allChats = allChats,
        allContacts = allContacts,
        hiddenLockedJids = hiddenLockedJids,
        preferPhonebookNames = stealth.preferPhonebookContactNames,
        ownJid = ownJid,
        searchQuery = searchQuery,
        listState = listState,
        bottomPadding = bottomPadding,
        verticalStatusLayout = stealth.statusVerticalLayout,
        hideChannels = stealth.hideChannels || tabs.separateChannels,
        hideMutedStatuses = stealth.hideMutedStatuses,
        mutedStatusJids = stealth.mutedStatusJids,
        lidToPn = lidToPn,
        showSeconds = LocalWuppShowSeconds.current,
        selectedChatJids = state.selection.multiSelectedJids,
        singleSelectedChatJid = state.selection.singleTarget?.jid,
        menuSpot = state.menuSpot,
        onChannelLongClick = actions.onChatLongClick,
        onDismissSelection = actions.clearSelection,
        onSearchChange = { viewModel.updateHomeSearch(it) },
        onOpenStatus = { state.activeStatusViewer = it },
        onToggleMuteStatusSender = { rawSenderJid, currentlyMuted -> actions.toggleStatusMute(rawSenderJid, currentlyMuted) },
        onAddStatus = { mode -> state.statusComposerInitialMode = mode },
        onOpenChannel = actions.onChatClick,
        cardVideosAllowed = cardVideosAllowed
    )
}

@Composable
private fun HomeChannelsPage(home: Home, listState: LazyListState, bottomPadding: Dp) {
    val channels by home.viewModel.channels.collectAsStateWithLifecycle()
    val searchQuery by home.viewModel.homeSearchQuery.collectAsStateWithLifecycle()
    ChannelsTabContent(
        channels = channels,
        searchQuery = searchQuery,
        listState = listState,
        bottomPadding = bottomPadding,
        selectedChatJids = home.state.selection.multiSelectedJids,
        singleSelectedChatJid = home.state.selection.singleTarget?.jid,
        menuSpot = home.state.menuSpot,
        onChannelLongClick = home.actions.onChatLongClick,
        onDismissSelection = home.actions.clearSelection,
        onOpenChannel = home.actions.onChatClick
    )
}

@Composable
private fun HomeCommunitiesPage(home: Home, listState: LazyListState, bottomPadding: Dp) {
    val allChats by home.viewModel.allChats.collectAsStateWithLifecycle()
    CommunitiesTab(
        allChats = allChats,
        listState = listState,
        bottomPadding = bottomPadding,
        selectedChatJids = home.state.selection.multiSelectedJids,
        singleSelectedChatJid = home.state.selection.singleTarget?.jid,
        menuSpot = home.state.menuSpot,
        onGroupLongClick = home.actions.onChatLongClick,
        onDismissSelection = home.actions.clearSelection,
        onOpenGroup = home.actions.onChatClick
    )
}

@Composable
private fun HomeCallsPage(home: Home, listState: LazyListState, bottomPadding: Dp) {
    val viewModel = home.viewModel
    val ownJid by viewModel.bridgeStatus.collectPart { it.ownJid }
    val stealth by viewModel.stealthConfig.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val allChats by viewModel.allChats.collectAsStateWithLifecycle()
    val allContacts by viewModel.allContacts.collectAsStateWithLifecycle()
    val hiddenLockedJids by viewModel.hiddenLockedJids.collectAsStateWithLifecycle()
    val searchQuery by viewModel.homeSearchQuery.collectAsStateWithLifecycle()
    CallsTab(
        ownJid = ownJid,
        stealth = stealth,
        callLogs = callLogs,
        allChats = allChats,
        allContacts = allContacts,
        hiddenLockedJids = hiddenLockedJids,
        searchQuery = searchQuery,
        onSearchChange = { viewModel.updateHomeSearch(it) },
        listState = listState,
        bottomPadding = bottomPadding,
        showSeconds = LocalWuppShowSeconds.current,
        onOpenChat = home.actions.openChat,
        onStartCall = { peerJid, peerName, avatarPath, isVideo -> home.actions.startCall(peerJid, peerName, avatarPath, isVideo) },
        onNewCallClick = home.actions.openContactPicker,
        onOpenCallingSettings = { home.state.showHomeCallingSetupDialog = true }
    )
}

/** The same Settings page for the You tab and for the screen of its own used while that tab is hidden. */
@Composable
private fun HomeSettingsPage(
    home: Home,
    listState: LazyListState,
    hint: HomeSettingsHint,
    bottomPadding: Dp,
    isActive: Boolean
) {
    val state = home.state
    val savedHistoryCount by home.viewModel.savedHistoryCount.collectAsStateWithLifecycle()
    val customStickerCount by home.viewModel.customStickers.collectPart { it.size }
    ToolsVaultTab(
        viewModel = home.viewModel,
        listState = listState,
        bottomPadding = bottomPadding,
        savedHistoryCount = savedHistoryCount,
        customStickerCount = customStickerCount,
        editProfileRequestNonce = state.editProfileRequestNonce,
        isTabActive = isActive,
        highlightTelegramInSettings = hint.highlightTelegram.value,
        onTelegramHighlightConsumed = hint.onShown,
        onOpenMessageHistory = { state.openMessageHistory(chatJid = null) },
        onOpenMediaVault = { state.showMediaVaultSheet = true },
        onOpenStickerStudio = { state.showStickerStudioDialog = true },
        onOpenContactQr = { state.openContactQr(tab = 0) },
        onOpenNavBarEditor = { state.showNavBarEditor = true },
        onOpenFeedback = { state.activeFeedbackType = it }
    )
}

/** A screen that slides in over the tabs, on Home's own background. */
@Composable
private fun HomeOverlay(visible: Boolean, look: HomeLook, underTopBar: PaddingValues, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = if (look.reducedMotion) fadeIn() else slideInHorizontally { it } + fadeIn(),
        exit = if (look.reducedMotion) fadeOut() else slideOutHorizontally { it } + fadeOut()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HomeBackgroundFill(look)
            Box(modifier = Modifier.fillMaxSize().padding(underTopBar)) { content() }
        }
    }
}

@Composable
private fun HomeSettingsScreen(
    home: Home,
    look: HomeLook,
    lists: HomeListStates,
    hint: HomeSettingsHint,
    underTopBar: PaddingValues,
    bottomPadding: Dp
) {
    HomeOverlay(home.state.settingsScreenOpen, look, underTopBar) {
        HomeSettingsPage(home, lists.settings, hint, bottomPadding, isActive = true)
    }
}

@Composable
private fun HomeArchivedScreen(home: Home, look: HomeLook, underTopBar: PaddingValues, bottomPadding: Dp) {
    val open by home.viewModel.archivedScreenOpen.collectAsStateWithLifecycle()
    HomeOverlay(open, look, underTopBar) { HomeArchivedPage(home, look, bottomPadding) }
}

@Composable
private fun HomeArchivedPage(home: Home, look: HomeLook, bottomPadding: Dp) {
    val viewModel = home.viewModel
    val chats by viewModel.archivedChats.collectAsStateWithLifecycle()
    val groupFilter by viewModel.archivedScreenGroupFilter.collectAsStateWithLifecycle()
    val compactRows by viewModel.stealthConfig.collectPart { it.compactChatRows }
    val hideStealthBadges by viewModel.stealthConfig.collectPart { it.hideStealthStatusBadges }
    ArchivedChatsContent(
        chats = chats,
        emptyText = stringResource(if (groupFilter == true) R.string.home_archived_groups_empty else R.string.home_archived_empty),
        selectedChatJids = home.state.selection.multiSelectedJids,
        singleSelectedChatJid = home.state.selection.singleTarget?.jid,
        compactRows = compactRows,
        homeAppearance = look.appearance,
        reducedMotion = look.reducedMotion,
        showSeconds = LocalWuppShowSeconds.current,
        hideStealthBadges = hideStealthBadges,
        background = Color.Transparent,
        bottomPadding = bottomPadding,
        menuSpot = home.state.menuSpot,
        onAvatarClick = home.actions.onAvatarClick,
        onChatClick = home.actions.onChatClick,
        onChatLongClick = home.actions.onChatLongClick
    )
}

/** The long-press menu next to its chat row. */
@Composable
private fun HomeRowMenu(home: Home, look: HomeLook, currentTab: Int, underTopBar: PaddingValues) {
    val state = home.state
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(underTopBar)
            .onGloballyPositioned { coords ->
                originInRoot = coords.positionInRoot()
                sizePx = coords.size
            }
    ) {
        val target = state.selection.singleTarget?.takeIf { currentTab in MENU_TABS }?.let { rememberLiveChat(home.viewModel, it) }
        // Read only while the menu is up: this spot moves on every frame of a screen slide.
        val menuOrigin = remember { arrayOf(Offset.Zero) }
        if (target != null) menuOrigin[0] = originInRoot
        FloatingChatSelectionMenuOverlay(
            targetChat = target,
            rowBoundsInRoot = target?.let { state.menuSpot.of(it.jid) },
            overlayOriginInRoot = menuOrigin[0],
            overlaySizePx = sizePx,
            backdropState = home.backdrop,
            classicMode = look.classic,
            onDismiss = home.actions.clearSelection,
            onAction = home.actions.runChatMenuAction
        )
    }
}

/** Tabs whose rows open the long-press menu. */
private val MENU_TABS = setOf(0, 1, 2, 4, 6)

@Composable
private fun HomeNewChatButton(home: Home, look: HomeLook) {
    val state = home.state
    val actions = home.actions
    val viewModel = home.viewModel
    val archivedScreenOpen by viewModel.archivedScreenOpen.collectAsStateWithLifecycle()
    val style = look.appearance.newChatButtonStyle
    val onChatTab by remember(home) {
        derivedStateOf {
            home.chrome.chromeTab.value.let { it == 0 || it == 4 } && !archivedScreenOpen &&
                !state.settingsScreenOpen && !state.selection.hasAnySelection
        }
    }
    if (!onChatTab || style == HomeNewChatStyle.TOP_BAR_ONLY) return
    val metaAiOnFab by viewModel.stealthConfig.collectPart { it.metaAiButtonPlace == StealthMatrixManager.META_AI_BUTTON_FAB }
    val hideCamera by viewModel.stealthConfig.collectPart { it.hideHomeCameraShortcut }
    val isLoggedIn by viewModel.bridgeStatus.collectPart { it.isLoggedIn }
    val newChatFabInteraction = remember { MutableInteractionSource() }
    val onNewChatFabClick = rememberFabClickWithLongPress(
        interactionSource = newChatFabInteraction,
        onLongPress = actions.openLockedChatsFromNewChat,
        onClick = actions.openContactPicker
    )
    if (style == HomeNewChatStyle.EXTENDED_PILL) {
        ExtendedFloatingActionButton(
            onClick = onNewChatFabClick,
            interactionSource = newChatFabInteraction,
            containerColor = look.accent,
            contentColor = look.accent.contrastingContentColor(),
            shape = RoundedCornerShape(WuppRadius.XLarge),
            icon = { Icon(Icons.Rounded.Edit, contentDescription = appString(R.string.ui_home_appearance_new_chat)) },
            text = { Text(stringResource(R.string.ui_home_appearance_new_chat), fontWeight = FontWeight.SemiBold) }
        )
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // #560: Meta AI above New chat, like WhatsApp (the place is picked in Settings).
            if (metaAiOnFab && isLoggedIn) {
                WuppGlassCircleButton(
                    onClick = actions.openMetaAi,
                    contentDescription = appString(R.string.home_meta_ai_button),
                    imageVector = Icons.Rounded.AutoAwesome,
                    size = 46.dp,
                    iconSize = 22.dp,
                    backdropState = home.backdrop,
                    classicMode = look.classic
                )
            }
            // #384: a separate camera button above New chat (hidden with the camera shortcut setting).
            if (!hideCamera && isLoggedIn) {
                WuppGlassCircleButton(
                    onClick = actions.openCamera,
                    contentDescription = appString(R.string.chat_camera),
                    imageVector = WuppGlyphs.AttachCamera,
                    size = 46.dp,
                    iconSize = 22.dp,
                    backdropState = home.backdrop,
                    classicMode = look.classic
                )
            }
            FloatingActionButton(
                onClick = onNewChatFabClick,
                interactionSource = newChatFabInteraction,
                containerColor = look.accent,
                contentColor = look.accent.contrastingContentColor(),
                shape = RoundedCornerShape(WuppRadius.XLarge)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = appString(R.string.ui_home_appearance_new_chat))
            }
        }
    }
}

@Composable
private fun HomeBottomBar(home: Home, look: HomeLook, tabs: HomeTabs) {
    val viewModel = home.viewModel
    val appearance = look.appearance
    val archivedScreenOpen by viewModel.archivedScreenOpen.collectAsStateWithLifecycle()
    if (archivedScreenOpen || home.state.settingsScreenOpen) return
    val chromeTab by home.chrome.chromeTab
    val unread by viewModel.homeUnreadCounts.collectAsStateWithLifecycle()
    WuppGlassNavBar(
        currentTab = chromeTab,
        unreadChatsCount = unread.chats,
        onSelectTab = home.actions.selectTab,
        backdropState = home.backdrop,
        classicMode = look.classic || appearance.navBarStyle == HomeNavStyle.DOCKED_BAR,
        showLabels = appearance.showNavLabels && appearance.navBarStyle != HomeNavStyle.COMPACT_ICONS,
        compactIcons = appearance.navBarStyle == HomeNavStyle.COMPACT_ICONS,
        hiddenNavTabs = appearance.hiddenNavTabs,
        navTabOrder = appearance.navTabOrder,
        onMoveTab = { tabId, step ->
            HomeAppearanceManager.update { cfg ->
                cfg.copy(navTabOrder = moveNavTab(cfg.navTabOrder, tabs.order, tabId, step))
            }
        },
        onHideTab = { tabId ->
            setNavTabVisible(
                tabId,
                visible = false,
                onSetSeparateGroups = home.actions.setSeparateGroups,
                onSetSeparateChannels = home.actions.setSeparateChannels
            )
        },
        onEditTabs = { home.state.showNavBarEditor = true },
        separateGroupsAndChats = tabs.separateGroups,
        unreadGroupsCount = unread.groups,
        separateChannelsTab = tabs.separateChannels,
        chatsLabel = stringResource(R.string.nav_chats),
        groupsLabel = stringResource(R.string.nav_groups),
        updatesLabel = stringResource(R.string.nav_updates),
        channelsLabel = stringResource(R.string.nav_channels),
        communitiesLabel = stringResource(R.string.nav_communities),
        callsLabel = stringResource(R.string.nav_calls),
        youLabel = stringResource(R.string.nav_you),
        livePagerPosition = home.chrome.livePagerPosition,
        pagerTabOrder = tabs.order,
        reducedMotion = look.reducedMotion
    )
}
