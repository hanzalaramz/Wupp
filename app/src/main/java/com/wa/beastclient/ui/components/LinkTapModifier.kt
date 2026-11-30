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
    layout: () -> TextLayoutResult?
): Modifier {
    val uriHandler = LocalUriHandler.current
    val urls = remember(text) {
        text.getStringAnnotations(MESSAGE_URL_TAG, 0, text.length).map { it.item }.distinct()
    }
    val labels = urls.map { stringResource(R.string.chat_open_link_action, it) }
    val open: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) } }
    val withTaps = this.messageLinkTaps(text = text, layout = layout, onOpenUrl = open)
    if (urls.isEmpty()) return withTaps
    return withTaps.semantics {
        customActions = urls.mapIndexed { i, url ->
            CustomAccessibilityAction(labels[i]) {
                open(url)
                true
            }
        }
    }
}
