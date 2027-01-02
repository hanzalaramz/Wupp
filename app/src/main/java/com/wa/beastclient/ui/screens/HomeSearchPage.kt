package com.wa.beastclient.ui.screens

import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.DateFormatCache
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.data.media.MediaThumbs
import com.wa.beastclient.domain.appearance.HomeAppearanceConfig
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.ui.MainViewModel
import com.wa.beastclient.ui.components.ListWindow
import com.wa.beastclient.ui.components.DeliveryTickIcon
import com.wa.beastclient.ui.components.FullScreenMediaViewer
import com.wa.beastclient.ui.components.formatBytesCompact
import com.wa.beastclient.ui.components.formatChatListTime
import com.wa.beastclient.ui.components.resolveMentionsInText
import com.wa.beastclient.ui.components.trackMediaOrigin
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.motion.WuppMotion
import com.wa.beastclient.ui.motion.interruptibleBackProgress
import com.wa.beastclient.ui.navigation.prewarmChatOnPressDown
import com.wa.beastclient.ui.search.HomeSearchModel
import com.wa.beastclient.ui.search.HomeSearchResults
import com.wa.beastclient.ui.search.SearchFilter
import com.wa.beastclient.ui.search.SearchSnippet
import com.wa.beastclient.ui.search.matchRanges
import com.wa.beastclient.ui.search.searchSnippet
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppShowSeconds
import com.wa.beastclient.ui.theme.LocalWuppUse24Hour
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** The bar's gap to the status bar once it has moved up. */
private val SEARCH_BAR_TOP_GAP = 4.dp
private const val RECENTS_PER_ROW = 4
private const val GRID_COLUMNS = 3

/** How far open the page is when Home has faded out, and when the filters start to show. */
private const val HOME_GONE_AT = 0.7f
private const val CONTENT_IN_AT = 0.4f

/** Start loading more this many rows before the end. */
private const val LOAD_AHEAD_ROWS = 12

/**
 * How far the search page is open: 0 is Home, 1 is the page. One number moves everything, like in
 * WhatsApp: the bar glides up from its place in the list, Home slides up with it, the title and
 * buttons fade away, and the filters and recents come up under the bar. Back runs it in reverse,
 * and a back swipe can hold it anywhere in between.
 */
@Stable
internal class HomeSearchMotion(open: Boolean) {
    val progress = Animatable(if (open) 1f else 0f)

    /** Where the Home bar was when it was tapped, from the top of the screen. */
    var homeBarTopPx: Float = 0f

    /** False with reduced motion: then it only fades. */
    var moves: Boolean = true

    /** Only changes at the ends, so reading it doesn't rebuild Home on every frame. */
    val isShown: Boolean by derivedStateOf { progress.value > 0f }

    /** The Home bar is gone while the page's own bar stands in for it. */
    fun homeBarAlpha(): Float = if (moves && isShown) 0f else 1f

    fun travelPx(restTopPx: Float): Float =
        if (moves) (homeBarTopPx - restTopPx).coerceAtLeast(0f) else 0f
}

@Composable
internal fun rememberHomeSearchMotion(search: HomeSearchModel, reducedMotion: Boolean): HomeSearchMotion {
    val open by search.isOpen.collectAsStateWithLifecycle()
    val motion = remember { HomeSearchMotion(open) }
    motion.moves = !reducedMotion
    LaunchedEffect(open) {
        if (open) {
            motion.progress.animateTo(1f, if (reducedMotion) WuppMotion.reducedFadeEnterSpec() else WuppMotion.move(WuppMotion.LONG_MS))
        } else if (motion.isShown) {
            motion.progress.animateTo(
                0f,
                if (reducedMotion) WuppMotion.reducedFadeExitSpec() else WuppMotion.move(WuppMotion.exitMs(WuppMotion.LONG_MS))
            )
            // Only now, so the words don't blink away before the bar is back in place.
            search.reset()
        }
    }
    return motion
}

/** Top of the page's bar when it's open, from the top of the screen. */
@Composable
internal fun searchBarRestTopPx(): Float {
    val density = LocalDensity.current
    return WindowInsets.statusBars.getTop(density) + with(density) { SEARCH_BAR_TOP_GAP.toPx() }
}

/** The full-screen search over Home. Stays in place under a chat opened from it. */
@Composable
internal fun HomeSearchPage(
    viewModel: MainViewModel,
    motion: HomeSearchMotion,
    homeAppearance: HomeAppearanceConfig,
    compactRows: Boolean,
    reducedMotion: Boolean,
    hideStealthBadges: Boolean,
    background: @Composable BoxScope.() -> Unit,
    onAvatarClick: (ChatEntity) -> Unit,
    onOpenChat: (String) -> Unit
) {
    val search = viewModel.homeSearch
    val open by search.isOpen.collectAsStateWithLifecycle()
    val request by search.request.collectAsStateWithLifecycle()
    val results by search.results.collectAsStateWithLifecycle()
    val recents by search.recents.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val restTop = searchBarRestTopPx()

    PredictiveBackHandler(enabled = open) { back ->
        val from = motion.progress.value
        try {
            back.collect { motion.progress.snapTo(interruptibleBackProgress(from, it.progress)) }
            search.close()
        } catch (e: CancellationException) {
            scope.launch { motion.progress.animateTo(1f, WuppMotion.move()) }
            throw e
        }
    }

    val showChat: (String) -> Unit = { jid ->
        keyboard?.hide()
        viewModel.rememberSearchedChat(jid)
        viewModel.prewarmChatNames(jid)
        onOpenChat(jid)
    }
    val openChat: (String) -> Unit = { jid ->
        // At its usual place, even if a message of it was left unopened.
        viewModel.openedAtMessage(jid)
        showChat(jid)
    }
    val openAt: (MessageEntity) -> Unit = { msg ->
        viewModel.openChatAt(msg.chatJid, msg.id)
        showChat(msg.chatJid)
    }
    var viewerTarget by remember { mutableStateOf<MessageEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Touches on empty parts of the page don't reach Home behind it.
            .pointerInput(Unit) { }
    ) {
        // Home is gone a little before the filters come in, so the two never show through each other.
        Box(Modifier.matchParentSize().graphicsLayer { alpha = (motion.progress.value / HOME_GONE_AT).coerceAtMost(1f) }) { background() }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = SEARCH_BAR_TOP_GAP + 48.dp)
                .imePadding()
                .graphicsLayer {
                    val p = motion.progress.value
                    alpha = ((p - CONTENT_IN_AT) / (1f - CONTENT_IN_AT)).coerceIn(0f, 1f)
                    translationY = motion.travelPx(restTop) * (1f - p)
                }
        ) {
            AnimatedVisibility(
                visible = request.filter == null,
                enter = if (reducedMotion) fadeIn(WuppMotion.fade()) else expandVertically(WuppMotion.enter()) + fadeIn(WuppMotion.fade()),
                exit = if (reducedMotion) fadeOut(WuppMotion.fade()) else shrinkVertically(WuppMotion.exit()) + fadeOut(WuppMotion.fade())
            ) {
                FilterChips(onPick = search::setFilter)
            }
            if (request.isBlank) {
                RecentSearches(
                    recents = recents,
                    onOpen = openChat,
                    onClearAll = viewModel::clearRecentSearches
                )
            } else {
                SearchResultsList(
                    results = results,
                    chatsByJid = rememberChatsByJid(viewModel),
                    homeAppearance = homeAppearance,
                    compactRows = compactRows,
                    reducedMotion = reducedMotion,
                    hideStealthBadges = hideStealthBadges,
                    onLoadMore = search::loadMore,
                    onAvatarClick = onAvatarClick,
                    onOpenChat = openChat,
                    onOpenMessage = openAt,
                    onOpenMedia = {
                        keyboard?.hide()
                        viewerTarget = it
                    }
                )
            }
        }

        SearchPageBar(
            initialQuery = request.query,
            filter = request.filter,
            open = open,
            progress = { motion.progress.value },
            onQueryChange = viewModel::updateSearchPage,
            onRemoveFilter = { search.setFilter(null) },
            onBack = {
                keyboard?.hide()
                search.close()
            },
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = SEARCH_BAR_TOP_GAP)
                .graphicsLayer {
                    val p = motion.progress.value
                    translationY = motion.travelPx(restTop) * (1f - p)
                    alpha = if (motion.moves) 1f else p
                }
        )
    }

    viewerTarget?.let { target ->
        // Oldest first, like a chat's own pictures, so swiping goes the same way.
        val gallery = remember(results.messages, target) {
            results.messages.filter { it.msgType == target.msgType && !it.localMediaPath.isNullOrBlank() }.asReversed()
        }
        val chatsByJid = rememberChatsByJid(viewModel)
        val names = LocalHomeNames.current
        val contactsByJid = names.contactsByJid
        val lidToPn = names.lidToPn
        FullScreenMediaViewer(
            msg = target,
            senderDisplayName = hitTitle(target.chatJid, chatsByJid, contactsByJid, lidToPn),
            senderDisplayNameFor = { hitTitle(it.chatJid, chatsByJid, contactsByJid, lidToPn) },
            gallery = gallery,
            originKeyFor = { searchOriginKey(it.id) },
            onDismiss = { viewerTarget = null },
            onSaveToGallery = { item ->
                val isVideo = item.msgType != "IMAGE"
                viewModel.exportMediaToGallery(
                    item.localMediaPath,
                    "WA_${item.id}.${if (isVideo) "mp4" else "png"}",
                    item.mimeType.ifBlank { if (isVideo) "video/mp4" else "image/png" }
                )
            },
            onReply = { item ->
                viewerTarget = null
                viewModel.openChatAt(item.chatJid, item.id)
                showChat(item.chatJid)
            }
        )
    }
}

@Composable
private fun rememberChatsByJid(viewModel: MainViewModel): Map<String, ChatEntity> {
    val chats by viewModel.searchableChats.collectAsStateWithLifecycle()
    return remember(chats) { chats.associateBy { it.jid } }
}

private fun searchOriginKey(messageId: String): String = "search:$messageId"

/** The same pill as on Home, with a back arrow, the picked filter and a keyboard that searches. */
@Composable
private fun SearchPageBar(
    initialQuery: String,
    filter: SearchFilter?,
    open: Boolean,
    progress: () -> Float,
    onQueryChange: (String) -> Unit,
    onRemoveFilter: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    // Kept here, not read back from the view model, so fast typing never loses a letter.
    var text by rememberSaveable { mutableStateOf(initialQuery) }
    // Once per opening: coming back from a chat leaves the keyboard down, like WhatsApp.
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open && !focusedOnce) {
            focusedOnce = true
            focus.requestFocus()
            keyboard?.show()
        }
        if (!open) focusedOnce = false
    }
    val change: (String) -> Unit = {
        text = it
        onQueryChange(it)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(48.dp)
            .clip(CircleShape)
            .background(homeSearchBarFill()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            // The magnifier turns into the arrow while the bar moves.
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.offset(x = 3.dp).size(22.dp).graphicsLayer { alpha = 1f - progress() }
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.full_screen_status_viewer_back),
                tint = colors.textPrimary,
                modifier = Modifier.size(24.dp).graphicsLayer { alpha = progress() }
            )
        }
        Spacer(Modifier.width(2.dp))
        if (filter != null) {
            val removeLabel = stringResource(R.string.search_remove_filter, stringResource(filter.labelRes()))
            Row(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(colors.pillActiveBg)
                    .clickable(role = Role.Button, onClickLabel = removeLabel, onClick = onRemoveFilter)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(filter.icon(), null, tint = colors.pillActiveText, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(filter.labelRes()),
                    color = colors.pillActiveText,
                    fontSize = WuppTextSize.Body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                Icon(Icons.Rounded.Close, null, tint = colors.pillActiveText, modifier = Modifier.size(15.dp))
            }
        }
        BasicTextField(
            value = text,
            onValueChange = change,
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = WuppTextSize.Title),
            cursorBrush = SolidColor(colors.brightGreen),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            decorationBox = { field ->
                // What was typed fades out on the way back, and the hint fades in.
                Box(Modifier.graphicsLayer { alpha = if (text.isEmpty()) 1f else progress() }) { field() }
                if (text.isEmpty() || progress() < 1f) {
                    Text(
                        text = stringResource(if (filter == null) R.string.home_search_placeholder else R.string.ui_home_appearance_search),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer { alpha = if (text.isEmpty()) 1f else 1f - progress() }
                    )
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .onPreviewKeyEvent {
                    // Deleting with nothing typed takes the filter away.
                    if (it.key == Key.Backspace && it.type == KeyEventType.KeyDown && text.isEmpty() && filter != null) {
                        onRemoveFilter()
                        true
                    } else {
                        false
                    }
                }
        )
        if (text.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        change("")
                        focus.requestFocus()
                        keyboard?.show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.ui_home_clear_search),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
    }
}

@StringRes
private fun SearchFilter.labelRes(): Int = when (this) {
    SearchFilter.UNREAD -> R.string.home_filter_unread
    SearchFilter.PHOTOS -> R.string.ui_contact_info_photos
    SearchFilter.VIDEOS -> R.string.ui_contact_info_videos
    SearchFilter.LINKS -> R.string.search_filter_links
    SearchFilter.GIFS -> R.string.search_filter_gifs
    SearchFilter.AUDIO -> R.string.ui_contact_info_audio
    SearchFilter.DOCUMENTS -> R.string.ui_contact_info_documents
    SearchFilter.POLLS -> R.string.search_filter_polls
}

private fun SearchFilter.icon(): ImageVector = when (this) {
    SearchFilter.UNREAD -> Icons.Outlined.MarkChatUnread
    SearchFilter.PHOTOS -> Icons.Outlined.Image
    SearchFilter.VIDEOS -> Icons.Outlined.Videocam
    SearchFilter.LINKS -> Icons.Rounded.Link
    SearchFilter.GIFS -> Icons.Outlined.GifBox
    SearchFilter.AUDIO -> Icons.Rounded.Headphones
    SearchFilter.DOCUMENTS -> Icons.AutoMirrored.Outlined.InsertDriveFile
    SearchFilter.POLLS -> Icons.Rounded.BarChart
}

@Composable
private fun FilterChips(onPick: (SearchFilter) -> Unit) {
    val colors = LocalWaColors.current
    LazyRow(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(SearchFilter.entries, key = { it.name }) { filter ->
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(homeSearchBarFill())
                    .clickable(role = Role.Button) { onPick(filter) }
                    .padding(start = 11.dp, end = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(filter.icon(), null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    text = stringResource(filter.labelRes()),
                    color = colors.textPrimary,
                    fontSize = WuppTextSize.Body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecentSearches(recents: List<ChatEntity>, onOpen: (String) -> Unit, onClearAll: () -> Unit) {
    if (recents.isEmpty()) return
    val colors = LocalWaColors.current
    val names = LocalHomeNames.current
    LazyColumn(contentPadding = searchListPadding()) {
        item(key = "recents_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.search_recent),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(CircleShape)
                        .background(homeSearchBarFill())
                        .clickable(role = Role.Button, onClick = onClearAll)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.search_clear_all),
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.Body,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        items(recents.chunked(RECENTS_PER_ROW), key = { row -> "recents_${row.first().jid}" }) { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { chat ->
                    val title by remember(names, chat) {
                        derivedStateOf { chatListTitle(chat, contactsByJid = names.contactsByJid, lidToPn = names.lidToPn) }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .prewarmChatOnPressDown(chat.jid)
                            .clickable { onOpen(chat.jid) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ContactAvatar(jid = chat.jid, avatarPath = chat.avatarPath, isGroup = chat.isGroup, size = 64.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = title,
                            color = colors.textSecondary,
                            fontSize = WuppTextSize.BodySmall,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(RECENTS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun searchListPadding(): PaddingValues =
    PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)

@Composable
private fun SearchResultsList(
    results: HomeSearchResults,
    chatsByJid: Map<String, ChatEntity>,
    homeAppearance: HomeAppearanceConfig,
    compactRows: Boolean,
    reducedMotion: Boolean,
    hideStealthBadges: Boolean,
    onLoadMore: () -> Unit,
    onAvatarClick: (ChatEntity) -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenMessage: (MessageEntity) -> Unit,
    onOpenMedia: (MessageEntity) -> Unit
) {
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    // A new search starts at the top; more of the same one doesn't move anything.
    LaunchedEffect(results.request) { listState.scrollToItem(0) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { if (it) keyboard?.hide() }
    }
    LaunchedEffect(results.messages.size, results.hasMore, results.request) {
        if (!results.hasMore) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - LOAD_AHEAD_ROWS
        }.first { it }
        onLoadMore()
    }

    val filter = results.request.filter
    val query = results.request.query
    val messagesHeader = if (filter == null) R.string.settings_group_messages else null
    val showSeconds = LocalWuppShowSeconds.current
    val gridRows = remember(results.messages, filter) {
        if (filter?.isGrid == true) photoGridRows(results.messages) else emptyList()
    }
    LazyColumn(
        state = listState,
        cacheWindow = ListWindow,
        contentPadding = searchListPadding(),
        modifier = Modifier.fillMaxSize()
    ) {
        if (results.chats.isNotEmpty()) {
            if (filter == null) sectionHeader(R.string.nav_chats)
            items(results.chats, key = { "chat_${it.jid}" }, contentType = { "chat" }) { chat ->
                ChatListRow(
                    chat = chat,
                    compactRows = compactRows,
                    homeAppearance = homeAppearance,
                    reducedMotion = reducedMotion,
                    showSeconds = showSeconds,
                    hideStealthBadges = hideStealthBadges,
                    onAvatarClick = { onAvatarClick(chat) },
                    onRowClick = { onOpenChat(chat.jid) }
                )
            }
        }
        if (results.contacts.isNotEmpty()) {
            sectionHeader(R.string.home_search_contacts_header)
            items(results.contacts, key = { "contact_${it.jid}" }, contentType = { "contact" }) { contact ->
                ContactHitRow(contact, query) { onOpenChat(contact.jid) }
            }
        }
        if (results.messages.isNotEmpty()) {
            messagesHeader?.let { sectionHeader(it) }
            if (filter?.isGrid == true) {
                items(gridRows, key = { it.key }, contentType = { if (it.month != null) "month" else "photos" }) { row ->
                    if (row.month != null) {
                        SectionTitle(row.month)
                    } else {
                        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            row.items.forEach { msg ->
                                MediaHitTile(msg, Modifier.weight(1f), onOpenMedia = onOpenMedia, onOpenMessage = onOpenMessage)
                            }
                            repeat(GRID_COLUMNS - row.items.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else {
                items(results.messages, key = { "message_${it.id}" }, contentType = { "message" }) { msg ->
                    MessageHitRow(msg, chatsByJid, query, filter) { onOpenMessage(msg) }
                }
            }
        }
        if (results.isEmpty && !results.searching && !results.hasMore) {
            item(key = "nothing") { NothingFound(query) }
        }
    }
}

private fun LazyListScope.sectionHeader(@StringRes title: Int) {
    item(key = "header_$title", contentType = "header") { SectionTitle(stringResource(title)) }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = LocalWaColors.current.textSecondary,
        fontSize = WuppTextSize.BodyLarge,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun NothingFound(query: String) {
    Text(
        text = if (query.isBlank()) stringResource(R.string.search_nothing_found) else stringResource(R.string.search_no_results, query.trim()),
        color = LocalWaColors.current.textSecondary,
        fontSize = WuppTextSize.BodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp)
    )
}

@Composable
private fun ContactHitRow(contact: ContactEntity, query: String, onClick: () -> Unit) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .prewarmChatOnPressDown(contact.jid)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContactAvatar(jid = contact.jid, avatarPath = contact.avatarPath, isGroup = false, size = 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = highlighted(SearchSnippet(contact.name, matchRanges(contact.name, query)), colors.accentGreen),
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = WuppTextSize.Title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (contact.aboutText.isNotBlank()) {
                Text(
                    text = contact.aboutText,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** One message: which chat it's in and when on top, the matching part of the text below. */
@Composable
private fun MessageHitRow(
    msg: MessageEntity,
    chatsByJid: Map<String, ChatEntity>,
    query: String,
    filter: SearchFilter?,
    onClick: () -> Unit
) {
    val colors = LocalWaColors.current
    val names = LocalHomeNames.current
    val title by remember(names, chatsByJid, msg.chatJid) {
        derivedStateOf { hitTitle(msg.chatJid, chatsByJid, names.contactsByJid, names.lidToPn) }
    }
    val line by remember(names, msg, query, chatsByJid, colors.accentGreen) {
        derivedStateOf {
            val name = { jid: String, fallback: String -> personName(jid, fallback, chatsByJid, names.contactsByJid, names.lidToPn) }
            val snippet = searchSnippet(hitBody(msg) { jid -> name(jid, "") }, query)
            val isGroup = chatsByJid[msg.chatJid]?.isGroup ?: msg.chatJid.endsWith("@g.us")
            val sender = if (isGroup && !msg.isFromMe) "${name(msg.senderJid, msg.senderName)}: " else ""
            highlighted(snippet, colors.accentGreen, prefix = sender)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .prewarmChatOnPressDown(msg.chatJid)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (filter != null) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(homeSearchBarFill()),
                contentAlignment = Alignment.Center
            ) {
                Icon(filter.icon(), null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = WuppTextSize.Title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = formatChatListTime(
                        msg.timestamp,
                        includeSeconds = LocalWuppShowSeconds.current,
                        use24Hour = LocalWuppUse24Hour.current
                    ),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Label,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (msg.isFromMe) {
                    DeliveryTickIcon(
                        status = msg.deliveryStatus,
                        mutedColor = colors.textSecondary,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Text(
                    text = line,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Body,
                    maxLines = if (filter == SearchFilter.LINKS) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (filter == SearchFilter.DOCUMENTS && msg.fileSize > 0L) {
                    Text(
                        text = formatBytesCompact(msg.fileSize),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Label,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaHitTile(
    msg: MessageEntity,
    modifier: Modifier,
    onOpenMedia: (MessageEntity) -> Unit,
    onOpenMessage: (MessageEntity) -> Unit
) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val isVideo = msg.msgType != "IMAGE"
    val onPhone by produceState(false, msg.localMediaPath) {
        value = withContext(Dispatchers.IO) { msg.localMediaPath?.let { File(it).length() > 0L } == true }
    }
    val thumb by produceState<ImageBitmap?>(null, msg.id, msg.localMediaPath) {
        // Not downloaded: the small blurred preview that came with the message. Nothing is fetched.
        value = loadChatWallThumbnail(msg.localMediaPath, isVideo)
            ?: withContext(Dispatchers.IO) { MediaThumbs.loadBlurred(context, msg.id) }
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .trackMediaOrigin(searchOriginKey(msg.id))
            .background(colors.pillInactiveBg)
            .clickable { if (onPhone) onOpenMedia(msg) else onOpenMessage(msg) }
    ) {
        val picture = thumb
        val label = stringResource(if (isVideo) R.string.contact_info_video_thumbnail else R.string.contact_info_photo_thumbnail)
        if (picture != null) {
            Image(picture, label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                imageVector = if (isVideo) Icons.Outlined.Videocam else Icons.Outlined.Image,
                contentDescription = label,
                tint = colors.textSecondary,
                modifier = Modifier.align(Alignment.Center).size(26.dp)
            )
        }
        if (msg.msgType == "VIDEO" && msg.durationSec > 0) {
            Text(
                text = "%d:%02d".format(msg.durationSec / 60, msg.durationSec % 60),
                color = Color.White,
                fontSize = WuppTextSize.Caption,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

/** A month's name, or up to three pictures of it. */
internal class PhotoGridRow(val key: String, val month: String?, val items: List<MessageEntity>)

internal fun photoGridRows(messages: List<MessageEntity>): List<PhotoGridRow> {
    val rows = ArrayList<PhotoGridRow>()
    messages.groupBy { DateFormatCache.format("LLLL yyyy", it.timestamp) }.forEach { (month, items) ->
        rows += PhotoGridRow("month_$month", month.replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) }, emptyList())
        items.chunked(GRID_COLUMNS).forEach { rows += PhotoGridRow("photos_${it.first().id}", null, it) }
    }
    return rows
}

private fun hitTitle(
    chatJid: String,
    chatsByJid: Map<String, ChatEntity>,
    contactsByJid: Map<String, ContactEntity>,
    lidToPn: Map<String, String>
): String = chatListTitle(
    chatsByJid[chatJid] ?: ChatEntity(jid = chatJid, name = "", isGroup = chatJid.endsWith("@g.us")),
    contactsByJid = contactsByJid,
    lidToPn = lidToPn
)

private fun personName(
    jid: String,
    saidName: String,
    chatsByJid: Map<String, ChatEntity>,
    contactsByJid: Map<String, ContactEntity>,
    lidToPn: Map<String, String>
): String = ParticipantDisplayResolver.resolve(
    rawJidOrText = jid,
    explicitName = saidName,
    chatsByJid = chatsByJid,
    contactsByJid = contactsByJid,
    lidToPn = lidToPn
).primary

private fun hitBody(msg: MessageEntity, mentionName: (String) -> String): String {
    val own = msg.body.ifBlank { msg.audioTranscript.orEmpty() }
    return if (own.isBlank() || msg.msgType == "PTT" && msg.audioTranscript.isNullOrBlank()) {
        localizeStoredPreview(WaDao.previewTextFor(msg))
    } else {
        resolveMentionsInText(own, msg.mentionsCsv, mentionName)
    }
}

private fun highlighted(snippet: SearchSnippet, accent: Color, prefix: String = ""): AnnotatedString = buildAnnotatedString {
    append(prefix)
    append(snippet.text)
    snippet.matches.forEach {
        addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), prefix.length + it.first, prefix.length + it.last + 1)
    }
}
