package com.wa.beastclient.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.core.logging.AppLogManager
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.StatusEntity
import com.wa.beastclient.domain.appearance.HomeAppearanceConfig
import com.wa.beastclient.domain.appearance.HomeAppearanceManager
import com.wa.beastclient.domain.appearance.HomeSurfaceTone
import com.wa.beastclient.domain.lists.ChatList
import com.wa.beastclient.domain.scheduling.ScheduledMessage
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.components.ChatSelectionState
import com.wa.beastclient.ui.components.GitHubFeedbackType
import com.wa.beastclient.ui.components.HomeWallpaperLayer
import com.wa.beastclient.ui.components.StatusComposerMode
import com.wa.beastclient.ui.components.WuppBackdropState
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppFixedColors
import com.wa.beastclient.ui.withLocalPins
import kotlinx.coroutines.flow.StateFlow

/**
 * What's open, picked or typed on Home.
 *
 * It's a class, not a long list of variables in [HomeScreen], so a menu opening only redraws that
 * menu. It also keeps [HomeScreen] small enough for Android to compile (see tools/dexcheck).
 */
@Stable
internal class HomeScreenState(
    settingsScreenOpen: MutableState<Boolean>,
    crashNoticePending: Boolean
) {
    /**
     * Settings normally lives on the You tab. When that tab is hidden, the menu opens Settings as its
     * own screen instead of un-hiding the tab (#335).
     */
    var settingsScreenOpen by settingsScreenOpen

    var selection by mutableStateOf(ChatSelectionState())
    var selectionOverflowExpanded by mutableStateOf(false)
    var pendingDeleteJids by mutableStateOf<List<String>>(emptyList())
    var peekChatTarget by mutableStateOf<ChatEntity?>(null)
    val menuSpot = ChatMenuSpot()

    var overflowExpanded by mutableStateOf(false)
    var editProfileRequestNonce by mutableIntStateOf(0)

    /** Editor for your own chat lists (#279): the list (null for a new one), and if it was opened from the Groups tab. */
    var chatListEditor by mutableStateOf<Pair<ChatList?, Boolean>?>(null)

    /** Open "Find by username" dialog (#98), holding what to search for; null = closed. */
    var usernameLookupQuery by mutableStateOf<String?>(null)
    var showPairingDialog by mutableStateOf(false)
    var showQuickContactPicker by mutableStateOf(false)
    var showMultiSendComposer by mutableStateOf(false)
    var showContactQrSheet by mutableStateOf(false)
    var contactQrInitialTab by mutableIntStateOf(0)
    var showHomeCrashDialog by mutableStateOf(crashNoticePending)
    var showHomeLogsViewer by mutableStateOf(false)
    var quickContactTarget by mutableStateOf<ChatEntity?>(null)
    var activeStatusViewer by mutableStateOf<StatusEntity?>(null)
    var statusComposerInitialMode by mutableStateOf<StatusComposerMode?>(null)
    var activeFeedbackType by mutableStateOf<GitHubFeedbackType?>(null)
    var showAccountSwitcherSheet by mutableStateOf(false)
    var showMediaVaultSheet by mutableStateOf(false)
    var showScheduledSheet by mutableStateOf(false)
    var showScheduleDialog by mutableStateOf(false)
    var editingScheduledMessage by mutableStateOf<ScheduledMessage?>(null)
    var scheduleDialogChatJid by mutableStateOf("")
    var scheduleDialogChatTitle by mutableStateOf("")
    var showMessageHistorySheet by mutableStateOf(false)
    var messageHistoryChatFilter by mutableStateOf<String?>(null)
    var showStickerStudioDialog by mutableStateOf(false)
    var quickControlsChatTarget by mutableStateOf<ChatEntity?>(null)
    var quickControlsWallpaperChat by mutableStateOf<ChatEntity?>(null)
    var showLockedChatsPinPrompt by mutableStateOf(false)
    var showHomeCallingSetupDialog by mutableStateOf(false)
    var showNavBarEditor by mutableStateOf(false)
    var showHomeAppearanceSheet by mutableStateOf(false)

    fun clearSelection() {
        selection = ChatSelectionState()
        selectionOverflowExpanded = false
    }

    fun openScheduleDialog(chatJid: String, chatTitle: String, editing: ScheduledMessage? = null) {
        editingScheduledMessage = editing
        scheduleDialogChatJid = chatJid
        scheduleDialogChatTitle = chatTitle
        showScheduleDialog = true
    }

    fun openMessageHistory(chatJid: String?) {
        messageHistoryChatFilter = chatJid
        showMessageHistorySheet = true
    }

    fun openContactQr(tab: Int) {
        contactQrInitialTab = tab
        showContactQrSheet = true
    }
}

@Composable
internal fun rememberHomeScreenState(): HomeScreenState {
    val context = LocalContext.current
    val settingsScreenOpen = rememberSaveable { mutableStateOf(false) }
    return remember { HomeScreenState(settingsScreenOpen, AppLogManager.hasPendingCrashNotice(context)) }
}

/**
 * Where the row with the open long-press menu is, so the menu sits next to it and follows it. Only
 * that one row reports in. Every row used to, on every frame of a scroll.
 */
@Stable
internal class ChatMenuSpot {
    private var row by mutableStateOf<Pair<String, Rect>?>(null)

    fun report(jid: String, bounds: Rect) {
        // The same chat can also be on the next tab over, which is laid out off screen.
        if (!bounds.isEmpty) row = jid to bounds
    }

    fun of(jid: String): Rect? = row?.takeIf { it.first == jid }?.second
}

/** Reports this row's place while [spot] is given, which is only while its long-press menu is open. */
internal fun Modifier.reportMenuSpot(spot: ChatMenuSpot?, jid: String): Modifier =
    if (spot == null) this else onGloballyPositioned { spot.report(jid, it.boundsInRoot()) }

/** What every part of Home needs. The same object while Home is up, so passing it on redraws nothing. */
@Stable
internal class Home(
    val viewModel: MainViewModel,
    val state: HomeScreenState,
    val actions: HomeActions,
    val backdrop: WuppBackdropState,
    val pager: PagerState,
    val chrome: HomePagerChrome,
    val snackbar: SnackbarHostState
)

/** The tabs in the bottom bar, in order, and whether groups and channels have their own. */
@Immutable
internal data class HomeTabs(
    val order: List<Int>,
    val separateGroups: Boolean,
    val separateChannels: Boolean
) {
    /** Which chats a tab lists: null = all, false = chats only, true = groups only. */
    fun groupFilterFor(isGroupsTab: Boolean): Boolean? = when {
        isGroupsTab && separateGroups -> true
        separateGroups -> false
        else -> null
    }
}

@Composable
internal fun rememberHomeTabs(viewModel: MainViewModel): HomeTabs {
    val separateGroups by viewModel.stealthConfig.collectPart { it.separateGroupsAndChats }
    val separateChannels by viewModel.stealthConfig.collectPart { it.separateChannelsTab && !it.hideChannels }
    val hidden by HomeAppearanceManager.config.collectPart { it.hiddenNavTabs }
    val order by HomeAppearanceManager.config.collectPart { it.navTabOrder }
    return remember(separateGroups, separateChannels, hidden, order) {
        HomeTabs(resolveHomeTabOrder(separateGroups, separateChannels, hidden, order), separateGroups, separateChannels)
    }
}

@Immutable
internal data class HomeWallpaper(val uri: String, val dim: Float, val blur: Float)

/** Colors, background and layout picked for Home. */
@Immutable
internal data class HomeLook(
    val appearance: HomeAppearanceConfig,
    val reducedMotion: Boolean,
    val accent: Color,
    val surface: Color,
    val gradient: Brush?,
    /** With a Home wallpaper the picture runs under the top bar too, so the bar goes see-through (#461). */
    val wallpaper: HomeWallpaper?,
    val classic: Boolean
) {
    fun background(modifier: Modifier): Modifier =
        if (gradient != null) modifier.background(gradient) else modifier.background(surface)
}

@Composable
internal fun rememberHomeLook(viewModel: MainViewModel): HomeLook {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val appearance by HomeAppearanceManager.config.collectAsStateWithLifecycle()
    val classic by viewModel.stealthConfig.collectPart { it.classicFlatLook }
    val wallpaper by viewModel.stealthConfig.collectPart { cfg ->
        if (cfg.homeWallpaperUri.startsWith("file:")) {
            HomeWallpaper(cfg.homeWallpaperUri, cfg.homeWallpaperDim, cfg.homeWallpaperBlur)
        } else {
            null
        }
    }
    val reducedMotion = remember(appearance.reducedMotion, context) {
        HomeAppearanceManager.isReducedMotionEffective(context, appearance)
    }
    return remember(appearance, classic, wallpaper, reducedMotion, colors) {
        val surface = when (appearance.surfaceTone) {
            HomeSurfaceTone.OLED_PURE -> if (colors.isDark) Color.Black else colors.appSurface
            HomeSurfaceTone.ELEVATED_CARDS -> if (colors.isDark) WuppFixedColors.CardsBackgroundDark else WuppFixedColors.CardsBackgroundLight
            HomeSurfaceTone.ADAPTIVE -> colors.appSurface
            HomeSurfaceTone.GRADIENT -> colors.appSurface
        }
        HomeLook(
            appearance = appearance,
            reducedMotion = reducedMotion,
            accent = appearance.accentStyle.resolve(colors.isDark),
            surface = surface,
            // Subtle, theme-derived vertical gradient for the Home background: a light accent wash at the
            // top, the flat surface through the middle, and a touch deeper at the base on dark themes.
            gradient = if (appearance.surfaceTone == HomeSurfaceTone.GRADIENT) {
                Brush.verticalGradient(
                    listOf(
                        lerp(surface, colors.accentGreen, if (colors.isDark) 0.09f else 0.05f),
                        surface,
                        if (colors.isDark) lerp(surface, Color.Black, 0.22f) else lerp(surface, colors.accentGreen, 0.03f)
                    )
                )
            } else {
                null
            },
            wallpaper = wallpaper,
            classic = classic
        )
    }
}

/**
 * Home's background for a screen that covers the tabs: full height and lined up with the one
 * behind, with the same wallpaper, instead of a plain dark fill (#507).
 */
@Composable
internal fun BoxScope.HomeBackgroundFill(look: HomeLook) {
    Box(look.background(Modifier.matchParentSize()))
    HomeWallpaperPicture(look)
}

@Composable
internal fun BoxScope.HomeWallpaperPicture(look: HomeLook) {
    look.wallpaper?.let { HomeWallpaperLayer(it.uri, it.dim, it.blur) }
}

/** One part of a bigger stream: whoever reads it is redrawn only when that part changes. */
@Composable
internal fun <T, R> StateFlow<T>.collectPart(part: (T) -> R): State<R> {
    val whole = collectAsStateWithLifecycle()
    return remember(whole) { derivedStateOf { part(whole.value) } }
}

/**
 * The newest copy of [target], archived or not, with its Wupp-only pin applied, so a chat pinned
 * past WhatsApp's 3-pin limit shows "Unpin" instead of "Pin".
 */
@Composable
internal fun rememberLiveChat(viewModel: MainViewModel, target: ChatEntity): ChatEntity {
    val chats by viewModel.allChats.collectAsStateWithLifecycle()
    val archived by viewModel.allArchivedThreads.collectAsStateWithLifecycle()
    val pins by viewModel.stealthConfig.collectPart { it.localPinnedChats }
    return remember(target, chats, archived, pins) {
        (chats.firstOrNull { it.jid == target.jid } ?: archived.firstOrNull { it.jid == target.jid } ?: target)
            .withLocalPins(pins, WaRealtimeService.persistedLidToPn)
    }
}
