package com.wa.beastclient.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.data.media.MediaThumbs
import com.wa.beastclient.ui.icons.Icon
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppBubbleRadiusDp
import com.wa.beastclient.ui.theme.LocalWuppChatFontScale
import com.wa.beastclient.ui.theme.LocalWuppEmojiFontFamily
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import android.icu.text.BreakIterator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import com.wa.beastclient.ui.theme.LocalWuppChatTextDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset

/** One button on a business message. [value] is the link, code or phone digits, by [kind]. */
@Immutable
internal data class InteractiveButton(val kind: Kind, val label: String, val value: String = "") {
    enum class Kind { REPLY, URL, COPY, CALL, OTHER }
}

@Immutable
internal data class InteractiveListRow(val title: String, val description: String = "")

@Immutable
internal data class InteractiveListSection(val title: String, val rows: List<InteractiveListRow>)

/** A "View options" list: the button's text (may be empty) and its sections. */
@Immutable
internal data class InteractiveOptionList(val button: String, val sections: List<InteractiveListSection>)

/**
 * What a business message with buttons shows: text, buttons, an options list and side-scrolling
 * cards. The bridge reads it from the message and the app stores it in
 * [ChatMessage.interactiveJson]. [needsPhone] means some of it can only be seen on the phone.
 */
@Immutable
internal data class InteractiveCard(
    val header: String = "",
    val body: String = "",
    val footer: String = "",
    val buttons: List<InteractiveButton> = emptyList(),
    val list: InteractiveOptionList? = null,
    val cards: List<InteractiveCard> = emptyList(),
    val needsPhone: Boolean = false
) {
    val isEmpty: Boolean
        get() = header.isEmpty() && body.isEmpty() && footer.isEmpty() && buttons.isEmpty() &&
            list == null && cards.isEmpty()
}

private const val MAX_BUTTONS = 12
private const val MAX_CARDS = 10

/** Reads the card the bridge stored. Bad or missing data gives null instead of a crash. */
internal fun parseInteractiveCard(json: String): InteractiveCard? {
    if (json.isBlank()) return null
    return runCatching { readCard(JSONObject(json), depth = 0) }.getOrNull()
}

private fun readCard(o: JSONObject, depth: Int): InteractiveCard = InteractiveCard(
    header = o.optString("header").trim(),
    body = o.optString("body").trim(),
    footer = o.optString("footer").trim(),
    buttons = o.optJSONArray("buttons").objects().mapNotNull(::readButton).take(MAX_BUTTONS),
    list = o.optJSONObject("list")?.let(::readList),
    cards = if (depth == 0) {
        o.optJSONArray("cards").objects().take(MAX_CARDS).map { readCard(it, depth + 1) }
    } else {
        emptyList()
    },
    needsPhone = o.optBoolean("needsPhone", false)
)

private fun readButton(o: JSONObject): InteractiveButton? {
    val label = o.optString("label").trim()
    if (label.isEmpty()) return null
    val value = o.optString("value").trim()
    // Checked again here: only links, codes and numbers that look right can be used.
    val kind = when (o.optString("kind")) {
        "reply" -> InteractiveButton.Kind.REPLY
        "url" -> if (isSafeWebLink(value)) InteractiveButton.Kind.URL else InteractiveButton.Kind.OTHER
        "copy" -> if (value.isNotEmpty()) InteractiveButton.Kind.COPY else InteractiveButton.Kind.OTHER
        "call" -> if (value.length in 5..20 && value.all { it in '0'..'9' }) InteractiveButton.Kind.CALL else InteractiveButton.Kind.OTHER
        else -> InteractiveButton.Kind.OTHER
    }
    val kept = when (kind) {
        InteractiveButton.Kind.URL, InteractiveButton.Kind.COPY, InteractiveButton.Kind.CALL -> value
        else -> ""
    }
    return InteractiveButton(kind, label, kept)
}

private fun readList(o: JSONObject): InteractiveOptionList? {
    val sections = o.optJSONArray("sections").objects().map { s ->
        InteractiveListSection(
            title = s.optString("title").trim(),
            rows = s.optJSONArray("rows").objects().mapNotNull { r ->
                val title = r.optString("title").trim()
                if (title.isEmpty()) null else InteractiveListRow(title, r.optString("description").trim())
            }
        )
    }.filter { it.rows.isNotEmpty() }
    if (sections.isEmpty()) return null
    return InteractiveOptionList(o.optString("button").trim(), sections)
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** Plain web links only: http or https, with a host and no user name or password in them. */
internal fun isSafeWebLink(url: String): Boolean {
    if (url.isEmpty() || url.length > 2048 || url.any { it.isWhitespace() || it.isISOControl() }) return false
    val lower = url.lowercase(Locale.ROOT)
    val rest = when {
        lower.startsWith("https://") -> lower.removePrefix("https://")
        lower.startsWith("http://") -> lower.removePrefix("http://")
        else -> return false
    }
    val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
    return authority.isNotEmpty() && '@' !in authority
}

/**
 * A business message with buttons (banks, shops, airlines, delivery services): its picture,
 * text, side-scrolling cards and buttons. Link buttons open the link, "Copy code" copies the
 * code and call buttons offer to call; none of these send anything to WhatsApp. Replies and
 * options lists are shown, and answered from the phone.
 */
@Composable
internal fun InteractiveMessageCard(
    msg: ChatMessage,
    card: InteractiveCard,
    isSelectionMode: Boolean,
    isDownloading: Boolean,
    downloadError: String?,
    onRequestDownload: () -> Unit,
    onAutoRequestDownload: () -> Unit,
    onOpenPicture: () -> Unit,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    metaCluster: @Composable () -> Unit
) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val fontScale = LocalWuppChatFontScale.current
    var openList by remember(msg.id) { mutableStateOf<InteractiveOptionList?>(null) }

    val onButton: (InteractiveButton) -> Unit = { button ->
        if (isSelectionMode) {
            onToggleSelect()
        } else {
            when (button.kind) {
                InteractiveButton.Kind.URL -> openLinkInWuppFirst(context, uriHandler, button.value)
                InteractiveButton.Kind.COPY -> copyInteractiveCode(context, button.label, button.value)
                InteractiveButton.Kind.CALL -> showPhoneNumberActions(context, button.value)
                InteractiveButton.Kind.REPLY -> showShortToast(context, R.string.interactive_reply_on_phone)
                InteractiveButton.Kind.OTHER -> showShortToast(context, R.string.interactive_button_on_phone)
            }
        }
    }
    val onListButton: (InteractiveOptionList) -> Unit = { list ->
        if (isSelectionMode) onToggleSelect() else openList = list
    }

    val hasPicture = msg.mimeType.startsWith("image/")
    val link = if (hasPicture) card.buttons.firstOrNull { it.kind == InteractiveButton.Kind.URL } else null
    val hasNote = card.needsPhone || card.isEmpty
    // Buttons and cards take the whole width. Text alone gets a bubble of its own size.
    val fillsWidth = hasPicture || card.buttons.isNotEmpty() || card.list != null || card.cards.isNotEmpty()
    val wide = if (fillsWidth) Modifier.fillMaxWidth() else Modifier
    val textDirection = LocalWuppChatTextDirection.current.toComposeTextDirection()
    val textStyle = LocalTextStyle.current.copy(textDirection = textDirection)
    Column(modifier = if (hasPicture) Modifier.width(PictureCardWidth) else Modifier) {
        if (hasPicture) {
            InteractivePicture(
                msg = msg,
                isSelectionMode = isSelectionMode,
                isDownloading = isDownloading,
                downloadError = downloadError,
                // With the link under it, only the top corners are round.
                flatBottom = link != null,
                onRequestDownload = onRequestDownload,
                onAutoRequestDownload = onAutoRequestDownload,
                onOpenPicture = onOpenPicture,
                onToggleSelect = onToggleSelect,
                onLongClick = onLongClick
            )
            link?.let { InteractiveLinkStrip(url = it.value, onClick = { onButton(it) }, onLongClick = onLongClick) }
        }
        Column(
            modifier = wide.padding(
                start = CardTextInset,
                end = CardTextInset - 2.dp,
                top = if (hasPicture) 6.dp else 1.dp,
                bottom = 5.dp
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (card.header.isNotEmpty()) {
                Text(
                    text = card.header,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = (MESSAGE_TEXT_SP * fontScale).sp,
                    lineHeight = (20.5f * fontScale).sp,
                    style = textStyle
                )
            }
            // The time sits at the end of whatever text comes last.
            val timeAfterFooter = card.footer.isNotEmpty() && !hasNote
            val timeAfterBody = card.body.isNotEmpty() && !timeAfterFooter && !hasNote
            if (card.body.isNotEmpty()) {
                InteractiveBodyText(
                    msg = msg,
                    text = card.body,
                    fontScale = fontScale,
                    // Close to the real width, so "Read more" is there from the first frame.
                    expectedWidth = if (hasPicture) PictureCardWidth - CardTextInset * 2 + 2.dp else Dp.Unspecified,
                    modifier = wide,
                    time = metaCluster.takeIf { timeAfterBody }
                )
            }
            if (card.footer.isNotEmpty()) {
                val footerLayout = remember { arrayOfNulls<TextLayoutResult>(1) }
                val footer: @Composable () -> Unit = {
                    Text(
                        text = card.footer,
                        color = colors.textSecondary,
                        fontSize = (13f * fontScale).sp,
                        lineHeight = (17f * fontScale).sp,
                        style = textStyle,
                        onTextLayout = { footerLayout[0] = it }
                    )
                }
                if (timeAfterFooter) {
                    TextWithTime({ footerLayout[0] }, wide, text = footer, time = metaCluster)
                } else {
                    footer()
                }
            }
            if (hasNote) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.interactive_open_on_phone_note),
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Label
                    )
                }
            }
            if (!timeAfterBody && !timeAfterFooter) {
                Box(modifier = Modifier.align(Alignment.End)) { metaCluster() }
            }
        }
        if (card.cards.isNotEmpty()) {
            InteractiveCarousel(
                cards = card.cards,
                onButton = onButton,
                onListButton = onListButton,
                onLongClick = onLongClick
            )
        }
        Column(modifier = Modifier.reachBubbleEdges()) {
            InteractiveButtons(
                buttons = card.buttons,
                list = card.list,
                onButton = onButton,
                onListButton = onListButton,
                onLongClick = onLongClick
            )
        }
    }

    openList?.let { list ->
        InteractiveListDialog(list = list, onDismiss = { openList = null })
    }
}

/** Draws over the card's own side space, so lines and buttons go from edge to edge. */
private fun Modifier.reachBubbleEdges(): Modifier = layout { measurable, constraints ->
    val inset = BusinessCardInset.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = inset * 2))
    val width = (placeable.width - inset * 2).coerceAtLeast(0)
    layout(width, placeable.height) { placeable.place(-inset, 0) }
}

/** The website the first link button opens, under the picture. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InteractiveLinkStrip(url: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = LocalWaColors.current
    val host = remember(url) { linkHost(url) }
    val corner = (LocalWuppBubbleRadiusDp.current - 3).coerceAtLeast(4).dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.09f else 0.05f))
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = host,
            color = receivedMetaColor(colors),
            fontSize = WuppTextSize.BodySmall,
            maxLines = 1,
            // The end of an address says whose site it is, so that part always shows.
            overflow = TextOverflow.StartEllipsis,
            style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
        )
    }
}

/** "shop.example" from a web link that passed [isSafeWebLink]. */
internal fun linkHost(url: String): String =
    url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringBefore(':').lowercase(Locale.ROOT).removePrefix("www.")

/**
 * The text, with the same *bold*, _italic_ and tappable links as a normal message. In a chat only
 * its first [CARD_TEXT_LINES] lines show, then "Read more", like WhatsApp.
 */
@Composable
private fun InteractiveBodyText(
    msg: ChatMessage,
    text: String,
    fontScale: Float,
    expectedWidth: Dp,
    modifier: Modifier,
    time: (@Composable () -> Unit)?
) {
    val colors = LocalWaColors.current
    val linkColor = colors.accentGreen
    val codeBg = colors.elevatedBar.copy(alpha = 0.65f)
    val emojiFamily = LocalWuppEmojiFontFamily.current
    val styled = remember(text, linkColor, codeBg, emojiFamily) {
        formatWhatsAppBody(text = text, linkColor = linkColor, codeBg = codeBg).withEmojiFont(emojiFamily)
    }
    val style = LocalTextStyle.current.copy(
        fontSize = (MESSAGE_TEXT_SP * fontScale).sp,
        lineHeight = (20.5f * fontScale).sp,
        textDirection = LocalWuppChatTextDirection.current.toComposeTextDirection()
    )
    val readMore = LocalReadMore.current
    val collapses = readMore != null && readMore.canCollapse(msg) && readMore.openedSteps(msg.id) == 0
    val readMoreLabel = stringResource(R.string.chat_read_more)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var width by remember(expectedWidth, density) {
        mutableIntStateOf(if (expectedWidth == Dp.Unspecified) 0 else with(density) { expectedWidth.roundToPx() })
    }
    val shown = remember(styled, style, collapses, readMoreLabel, width, linkColor) {
        if (collapses && width > 0) {
            collapseToLines(styled, CARD_TEXT_LINES, readMoreLabel, linkColor) {
                measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount
            }
        } else {
            styled
        }
    }
    // Kept across recompositions so a link tap never reads an old layout.
    val layout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val body: @Composable () -> Unit = {
        Text(
            text = shown,
            color = colors.textPrimary,
            style = style,
            maxLines = if (collapses) CARD_TEXT_LINES else Int.MAX_VALUE,
            onTextLayout = {
                layout[0] = it
                val room = it.layoutInput.constraints.maxWidth
                if (room != Constraints.Infinity) width = room
            },
            modifier = Modifier.messageLinks(
                text = shown,
                layout = { layout[0] },
                onReadMore = readMore?.let { r -> { r.expand(msg.id) } }
            )
        )
    }
    if (time != null) {
        TextWithTime({ layout[0] }, modifier, text = body, time = time)
    } else {
        body()
    }
}

/**
 * [text] cut so that it and "Read more" fit in [maxLines] lines, or all of it when it already does.
 * It cuts at a space or line end where there is one, and never inside an emoji.
 */
internal fun collapseToLines(
    text: AnnotatedString,
    maxLines: Int,
    label: String,
    labelColor: Color,
    lineCount: (AnnotatedString) -> Int
): AnnotatedString {
    if (lineCount(text) <= maxLines) return text
    fun cutAt(end: Int): AnnotatedString = buildAnnotatedString {
        // "off). Valid" becomes "off)…", not "off).…".
        append(text.subSequence(0, text.text.substring(0, end).trimEnd('.', ',', ' ').length))
        append("… ")
        pushStringAnnotation(MESSAGE_URL_TAG, READ_MORE_LINK)
        withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append(label) }
        pop()
    }
    // Places to cut: the end of each word. Without spaces (Chinese, Thai), the end of any letter.
    val raw = text.text
    val wordEnds = (1 until raw.length).filter { raw[it].isWhitespace() && !raw[it - 1].isWhitespace() }
    val ends = if (wordEnds.size >= maxLines) wordEnds else {
        val letters = BreakIterator.getCharacterInstance().apply { setText(raw) }
        generateSequence(letters.next().takeIf { it != BreakIterator.DONE }) { _ ->
            letters.next().takeIf { it != BreakIterator.DONE }
        }.filter { it < raw.length }.toList()
    }
    // The last place that still fits; more text never takes fewer lines.
    var low = 0
    var high = ends.size - 1
    var best = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lineCount(cutAt(ends[mid])) <= maxLines) {
            best = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return if (best < 0) text else cutAt(ends[best])
}

/** The picture at the top: blurred preview until it's downloaded, then the real picture. */
@Composable
private fun InteractivePicture(
    msg: ChatMessage,
    isSelectionMode: Boolean,
    isDownloading: Boolean,
    downloadError: String?,
    flatBottom: Boolean,
    onRequestDownload: () -> Unit,
    onAutoRequestDownload: () -> Unit,
    onOpenPicture: () -> Unit,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val path = msg.localMediaPath.orEmpty()
    val file by produceState<File?>(initialValue = null, path) {
        value = if (path.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { File(path).takeIf { it.isFile && it.length() > 0L } }
        }
    }
    val downloaded = file
    // Follows the photo auto-download setting, like a normal photo.
    LaunchedEffect(msg.id, path.isBlank()) {
        if (path.isBlank() && !isDownloading && downloadError == null) onAutoRequestDownload()
    }
    val preview by produceState(initialValue = MediaThumbs.cachedBlurred(msg.id), msg.id, downloaded == null) {
        if (downloaded == null && value == null) {
            value = withContext(Dispatchers.IO) { MediaThumbs.loadBlurred(context, msg.id) }
        }
    }
    val ratio = if (msg.mediaWidth > 0 && msg.mediaHeight > 0) {
        (msg.mediaWidth.toFloat() / msg.mediaHeight.toFloat()).coerceIn(0.8f, 1.91f)
    } else {
        1.91f
    }
    // Corners follow the bubble, inset by its thin edge, like a photo with a caption.
    val corner = (LocalWuppBubbleRadiusDp.current - 3).coerceAtLeast(4).dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(
                RoundedCornerShape(
                    topStart = corner,
                    topEnd = corner,
                    bottomStart = if (flatBottom) 0.dp else corner,
                    bottomEnd = if (flatBottom) 0.dp else corner
                )
            )
            .background(colors.elevatedBar)
            .combinedClickable(
                role = Role.Image,
                onClick = {
                    when {
                        isSelectionMode -> onToggleSelect()
                        downloaded != null -> onOpenPicture()
                        else -> onRequestDownload()
                    }
                },
                onLongClick = onLongClick
            )
    ) {
        if (downloaded != null) {
            coil3.compose.AsyncImage(
                model = downloaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            preview?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.interactive_download_picture),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/** Space between a business message's picture and the edge of its bubble. */
internal val BusinessCardInset = 4.dp

/** Space between the card's edge and its text. */
private val CardTextInset = 4.dp

/** With [BusinessCardInset] on both sides the bubble is as wide as WhatsApp's. */
private val PictureCardWidth = 254.dp

private const val CARD_TEXT_LINES = 5

/** The buttons under the text, one per row, then the options-list button. */
@Composable
private fun InteractiveButtons(
    buttons: List<InteractiveButton>,
    list: InteractiveOptionList?,
    onButton: (InteractiveButton) -> Unit,
    onListButton: (InteractiveOptionList) -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalWaColors.current
    val dividerColor = colors.textSecondary.copy(alpha = 0.2f)
    buttons.forEach { button ->
        HorizontalDivider(thickness = 1.dp, color = dividerColor)
        InteractiveButtonRow(
            icon = button.kind.icon(),
            label = button.label,
            onClick = { onButton(button) },
            onLongClick = onLongClick
        )
    }
    if (list != null) {
        HorizontalDivider(thickness = 1.dp, color = dividerColor)
        InteractiveButtonRow(
            icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
            label = list.button.ifEmpty { stringResource(R.string.interactive_view_options) },
            onClick = { onListButton(list) },
            onLongClick = onLongClick
        )
    }
}

private fun InteractiveButton.Kind.icon(): ImageVector = when (this) {
    InteractiveButton.Kind.URL -> Icons.AutoMirrored.Rounded.OpenInNew
    InteractiveButton.Kind.COPY -> Icons.Rounded.ContentCopy
    InteractiveButton.Kind.CALL -> Icons.Rounded.Call
    InteractiveButton.Kind.REPLY -> Icons.AutoMirrored.Rounded.Reply
    InteractiveButton.Kind.OTHER -> Icons.Rounded.PhoneAndroid
}

@Composable
private fun InteractiveButtonRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentGreen,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = colors.accentGreen,
            fontSize = WuppTextSize.Title,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

/**
 * Side-scrolling cards. A plain scrolling row (not a lazy list): there are at most ten, and a
 * reply bubble measures its content's natural width, which lazy lists can't report.
 */
@Composable
private fun InteractiveCarousel(
    cards: List<InteractiveCard>,
    onButton: (InteractiveButton) -> Unit,
    onListButton: (InteractiveOptionList) -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalWaColors.current
    val shape = RoundedCornerShape(WuppRadius.Medium)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        cards.forEach { item ->
            Column(
                modifier = Modifier
                    .width(210.dp)
                    .clip(shape)
                    .border(0.8.dp, colors.textSecondary.copy(alpha = 0.25f), shape)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (item.header.isNotEmpty()) {
                        Text(
                            text = item.header,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = WuppTextSize.Body,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.body.isNotEmpty()) {
                        Text(
                            text = item.body,
                            color = colors.textPrimary,
                            fontSize = WuppTextSize.BodySmall,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.footer.isNotEmpty()) {
                        Text(
                            text = item.footer,
                            color = colors.textSecondary,
                            fontSize = WuppTextSize.Label,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                InteractiveButtons(
                    buttons = item.buttons,
                    list = item.list,
                    onButton = onButton,
                    onListButton = onListButton,
                    onLongClick = onLongClick
                )
            }
        }
    }
}

/** The options of a list, to read. Picking one is done on the phone. */
@Composable
private fun InteractiveListDialog(list: InteractiveOptionList, onDismiss: () -> Unit) {
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = list.button.ifEmpty { stringResource(R.string.interactive_view_options) },
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                list.sections.forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (section.title.isNotEmpty()) {
                            Text(
                                text = section.title,
                                color = colors.accentGreen,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = WuppTextSize.Label
                            )
                        }
                        section.rows.forEach { row ->
                            Column {
                                Text(text = row.title, color = colors.textPrimary, fontSize = WuppTextSize.Body)
                                if (row.description.isNotEmpty()) {
                                    Text(
                                        text = row.description,
                                        color = colors.textSecondary,
                                        fontSize = WuppTextSize.BodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.interactive_pick_on_phone),
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.Label
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = colors.accentGreen)
            }
        },
        containerColor = colors.elevatedBar
    )
}

/**
 * Copies a code from a "Copy code" button. Marked as sensitive, so Android hides it in the
 * clipboard preview (these are often one-time passwords). Nothing is sent anywhere.
 */
private fun copyInteractiveCode(context: Context, label: String, code: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(label, code)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    runCatching { clipboard.setPrimaryClip(clip) }
    // Android 13 and newer show their own "copied" message.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        showShortToast(context, R.string.interactive_code_copied)
    }
}

private fun showShortToast(context: Context, @StringRes resId: Int) {
    Toast.makeText(context, appString(resId), Toast.LENGTH_SHORT).show()
}
