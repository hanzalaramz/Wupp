package com.wa.beastclient.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.wa.beastclient.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult

/** Tag used on link ranges inside message text. */
internal const val MESSAGE_URL_TAG = "wupp_url"

/**
 * Opens links in message text on a quick tap without getting in the way of anything else.
 *
 * It never consumes the press, so a long press anywhere on the bubble (links included)
 * still reaches the bubble and opens the message menu. Only a short tap that lands on a
 * link is consumed, so the bubble does not also treat it as a tap.
 */
internal fun Modifier.messageLinkTaps(
    text: AnnotatedString,
    layout: () -> TextLayoutResult?,
    onOpenUrl: (String) -> Unit
): Modifier = pointerInput(text) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var result: PointerInputChange? = null
            while (result == null) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull null
                if (change.isConsumed) return@withTimeoutOrNull null
                if ((change.position - down.position).getDistance() > slop) return@withTimeoutOrNull null
                if (change.changedToUp()) result = change
            }
            result
        }
        if (up != null) {
            val url = urlAt(text, layout(), down.position)
            if (url != null) {
                up.consume()
                onOpenUrl(url)
            }
        }
    }
}

internal fun urlAt(text: AnnotatedString, layout: TextLayoutResult?, position: Offset): String? {
    if (layout == null || text.isEmpty()) return null
    val offset = layout.getOffsetForPosition(position).coerceIn(0, text.length - 1)
    val box = layout.getBoundingBox(offset).inflate(6f)
    if (!box.contains(position)) return null
    return text.getStringAnnotations(MESSAGE_URL_TAG, offset, offset + 1).firstOrNull()?.item
}

/**
 * Tap-to-open links plus TalkBack actions ("Open link: ...") for every link in [text].
 */
@Composable
internal fun Modifier.messageLinks(
    text: AnnotatedString,
    layout: () -> TextLayoutResult?,
    /** Tap on "Read more" at the end of a long text. */
    onReadMore: (() -> Unit)? = null
): Modifier {
    val uriHandler = LocalUriHandler.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val urls = remember(text) {
        text.getStringAnnotations(MESSAGE_URL_TAG, 0, text.length).map { it.item }.distinct()
            .filter { it != READ_MORE_LINK }
    }
    val readMoreLabel = stringResource(R.string.chat_read_more)
    val labels = urls.map { url ->
        stringResource(R.string.chat_open_link_action, url.removePrefix(MESSAGE_PHONE_PREFIX).let { if (url.startsWith(MESSAGE_PHONE_PREFIX)) "+$it" else it })
    }
    val open: (String) -> Unit = { url ->
        if (url == READ_MORE_LINK) {
            onReadMore?.invoke()
        } else if (url.startsWith(MESSAGE_PHONE_PREFIX)) {
            showPhoneNumberActions(context, url.removePrefix(MESSAGE_PHONE_PREFIX))
        } else {
            openLinkInWuppFirst(context, uriHandler, url)
        }
    }
    val withTaps = this.messageLinkTaps(text = text, layout = layout, onOpenUrl = open)
    val readMoreAction = onReadMore?.takeIf { text.getStringAnnotations(MESSAGE_URL_TAG, 0, text.length).any { it.item == READ_MORE_LINK } }
    if (urls.isEmpty() && readMoreAction == null) return withTaps
    return withTaps.semantics {
        customActions = urls.mapIndexed { i, url ->
            CustomAccessibilityAction(labels[i]) {
                open(url)
                true
            }
        } + listOfNotNull(
            readMoreAction?.let { action ->
                CustomAccessibilityAction(readMoreLabel) {
                    action()
                    true
                }
            }
        )
    }
}

/**
 * Opens a link from a message. Chat, channel and group links stay in Wupp; Android would
 * otherwise send them to WhatsApp, since WhatsApp owns those web addresses. Others open normally.
 */
internal fun openLinkInWuppFirst(
    context: android.content.Context,
    uriHandler: androidx.compose.ui.platform.UriHandler,
    url: String
) {
    if (com.wa.beastclient.core.links.WhatsAppLinks.opensInWupp(url)) {
        val opened = runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .setPackage(context.packageName)
                    .putExtra(com.wa.beastclient.EXTRA_FROM_INSIDE_WUPP, true)
            )
        }.isSuccess
        if (opened) return
    }
    runCatching { uriHandler.openUri(url) }
}

/**
 * Tap on a phone number in a message (#356): message it in Wupp (even if it isn't saved),
 * call it with the phone app, or copy it.
 */
internal fun showPhoneNumberActions(context: android.content.Context, digits: String) {
    if (digits.isBlank()) return
    val display = "+$digits"
    val options = arrayOf(
        com.wa.beastclient.core.i18n.appString(R.string.chat_phone_message, display),
        com.wa.beastclient.core.i18n.appString(R.string.chat_phone_call, display),
        com.wa.beastclient.core.i18n.appString(R.string.chat_phone_copy)
    )
    android.app.AlertDialog.Builder(context)
        .setTitle(display)
        .setItems(options) { _, which ->
            when (which) {
                0 -> runCatching {
                    // Routed through Wupp's own wa.me handler, which opens or starts the chat.
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/$digits"))
                            .setPackage(context.packageName)
                            .putExtra(com.wa.beastclient.EXTRA_FROM_INSIDE_WUPP, true)
                    )
                }
                1 -> runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$display")))
                }
                else -> runCatching {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(display, display))
                }
            }
        }
        .show()
}
