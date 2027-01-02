package com.wa.beastclient.ui.components

import android.os.Build
import androidx.collection.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.MultiParagraphIntrinsics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.resolveDefaults
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.wa.beastclient.R
import com.wa.beastclient.data.db.ChatMessage
import com.wa.beastclient.domain.stealth.ChatTextDirection
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.LocalWuppChatFontScale
import com.wa.beastclient.ui.theme.LocalWuppChatTextDirection
import com.wa.beastclient.ui.theme.LocalWuppEmojiFontFamily

/** A message's text, ready to draw: names filled in for mentions, links, bold and emoji marked. */
@Immutable
internal class PreparedText(
    val plain: String,
    val styled: AnnotatedString,
    /** One to three emoji and nothing else is drawn big, like WhatsApp. 0 for any other text. */
    val bigEmoji: Int
)

/** What a text's look depends on, apart from the message itself. */
@Immutable
internal data class TextLook(
    val linkColor: Color,
    val codeBackground: Color,
    /** #497: the emoji style picked in Settings, applied to just the emoji. */
    val emojiFont: FontFamily?,
    val readMoreLabel: String
)

@Composable
internal fun rememberTextLook(): TextLook {
    val colors = LocalWaColors.current
    val emojiFont = LocalWuppEmojiFontFamily.current
    val readMoreLabel = stringResource(R.string.chat_read_more)
    return remember(colors, emojiFont, readMoreLabel) {
        TextLook(colors.accentGreen, colors.elevatedBar.copy(alpha = 0.65f), emojiFont, readMoreLabel)
    }
}

/** The names a message's mentions show, looked up ahead of time. Two with the same names are equal. */
@Immutable
internal data class MentionNames(private val byJid: Map<String, String?>) : (String) -> String? {
    override fun invoke(jid: String): String? = byJid[jid]
}

/** Shows the whole text, without "Read more". */
internal const val WHOLE_TEXT = -1

/** How much of a long message is open: taps on "Read more" so far, or [WHOLE_TEXT]. */
internal fun ReadMoreState?.openedStepsOf(msg: ChatMessage): Int =
    if (this != null && canCollapse(msg)) openedSteps(msg.id) else WHOLE_TEXT

/**
 * Message texts that are ready to draw. Marking links, mentions, bold and emoji takes a while for a
 * long text, and a row that scrolls in has only a few milliseconds. The chat fills this in the
 * background for every message it has loaded; a text that isn't here yet is made on the spot.
 */
internal object MessageTexts {
    private data class Key(
        val text: String,
        val mentionsCsv: String,
        val names: MentionNames?,
        val openedSteps: Int,
        val mayBeBigEmoji: Boolean,
        val look: TextLook
    )

    private val ready = LruCache<Key, PreparedText>(600)

    fun of(msg: ChatMessage, text: String, names: ((String) -> String?)?, openedSteps: Int, look: TextLook): PreparedText {
        val usedNames = names.takeIf { msg.mentionsCsv.isNotBlank() }
        val mayBeBigEmoji = msg.msgType == "TEXT" && !msg.isDeletedBySender && msg.linkUrl.isBlank()
        if (usedNames != null && usedNames !is MentionNames) {
            return prepare(text, msg.mentionsCsv, usedNames, openedSteps, mayBeBigEmoji, look)
        }
        val key = Key(text, msg.mentionsCsv, usedNames, openedSteps, mayBeBigEmoji, look)
        return ready[key]
            ?: prepare(text, msg.mentionsCsv, usedNames, openedSteps, mayBeBigEmoji, look).also { ready.put(key, it) }
    }

    private fun prepare(
        text: String,
        mentionsCsv: String,
        names: ((String) -> String?)?,
        openedSteps: Int,
        mayBeBigEmoji: Boolean,
        look: TextLook
    ): PreparedText {
        // #723/#724: keep the names we put in, so a name with spaces ("@John Smith") is colored whole.
        val mentions = if (mentionsCsv.isNotBlank() && names != null) {
            resolveMentions(text, mentionsCsv, names)
        } else {
            ResolvedMentions(text, emptyList())
        }
        // Long texts in the chat show their start and "Read more", like WhatsApp.
        val start = if (openedSteps == WHOLE_TEXT) null else readMoreCut(mentions.text, openedSteps)
        val body = formatWhatsAppBody(
            text = start ?: mentions.text,
            linkColor = look.linkColor,
            codeBg = look.codeBackground,
            highlightMentions = mentionsCsv.isNotBlank(),
            mentionTokens = mentions.tokens,
            mentionJids = mentions.jids
        )
        val styled = if (start == null) body else buildAnnotatedString {
            append(body)
            append("… ")
            pushStringAnnotation(MESSAGE_URL_TAG, READ_MORE_LINK)
            withStyle(SpanStyle(color = look.linkColor, fontWeight = FontWeight.SemiBold)) { append(look.readMoreLabel) }
            pop()
        }
        return PreparedText(
            plain = mentions.text,
            styled = styled.withEmojiFont(look.emojiFont),
            bigEmoji = if (mayBeBigEmoji) jumboEmojiCount(mentions.text) else 0
        )
    }
}

/** The style a message's text is drawn with, except for its colour. */
internal fun messageTextStyle(base: TextStyle, bigEmoji: Int, fontScale: Float, direction: ChatTextDirection): TextStyle {
    val sizeSp = if (bigEmoji > 0) jumboEmojiFontSizeSp(bigEmoji) * fontScale else MESSAGE_TEXT_SP * fontScale
    val lineSp = if (bigEmoji > 0) jumboEmojiFontSizeSp(bigEmoji) * 1.2f * fontScale else 20.5f * fontScale
    return base.merge(
        TextStyle(
            fontSize = sizeSp.sp,
            lineHeight = lineSp.sp,
            textDirection = direction.toComposeTextDirection()
        )
    )
}

/**
 * Measures the words of a text on a background thread. Android keeps the width of every word it has
 * measured, so when the message scrolls in, laying it out is mostly looking those up. Compose does
 * the same for a text it is already drawing (BackgroundTextMeasurement in BasicText.android.kt);
 * here it happens well before that, with the limits Compose uses.
 */
@Immutable
internal class WordMeasurer(
    private val style: TextStyle,
    private val fontScale: Float,
    private val textDirection: ChatTextDirection,
    private val density: Density,
    private val fonts: FontFamily.Resolver,
    private val layoutDirection: LayoutDirection
) {
    fun measure(text: PreparedText) {
        if (!worthIt || text.styled.length !in MIN_CHARS until MAX_CHARS) return
        MultiParagraphIntrinsics(
            annotatedString = text.styled,
            style = resolveDefaults(messageTextStyle(style, text.bigEmoji, fontScale, textDirection), layoutDirection),
            placeholders = emptyList(),
            density = density,
            fontFamilyResolver = fonts,
            softWrap = true
        ).maxIntrinsicWidth
    }

    private companion object {
        const val MIN_CHARS = 8
        const val MAX_CHARS = 1000

        /** Before Android 9 one lock covers all text work, so this would hold up the screen instead. */
        val worthIt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Runtime.getRuntime().availableProcessors() >= 4
    }
}

@Composable
internal fun rememberWordMeasurer(style: TextStyle): WordMeasurer {
    val fontScale = LocalWuppChatFontScale.current
    val textDirection = LocalWuppChatTextDirection.current
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current
    return remember(style, fontScale, textDirection, density, fonts, layoutDirection) {
        WordMeasurer(style, fontScale, textDirection, density, fonts, layoutDirection)
    }
}
