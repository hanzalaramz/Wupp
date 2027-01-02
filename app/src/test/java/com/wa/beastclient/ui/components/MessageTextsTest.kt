package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.ui.graphics.Color
import com.wa.beastclient.data.db.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Texts made ahead of time have to be the ones a bubble asks for, and never an outdated one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MessageTextsTest {
    private val look = TextLook(linkColor = Color.Green, codeBackground = Color.Gray, emojiFont = null, readMoreLabel = "Read more")

    private fun message(body: String, type: String = "TEXT", mentions: String = "") = MessageEntity(
        id = "m", chatJid = "c", senderJid = "s", isFromMe = false, timestamp = 1, body = body, msgType = type, mentionsCsv = mentions
    )

    private fun textOf(msg: MessageEntity, names: ((String) -> String?)? = null, steps: Int = WHOLE_TEXT, look: TextLook = this.look) =
        MessageTexts.of(msg, msg.body, names, steps, look)

    @Test
    fun theSameTextIsMadeOnce() {
        val first = textOf(message("See https://example.com"))
        assertSame(first, textOf(message("See https://example.com")))
        assertNotSame("another colour", first, textOf(message("See https://example.com"), look = look.copy(linkColor = Color.Red)))
        assertNotSame("edited", first, textOf(message("See https://example.org")))
    }

    @Test
    fun aNewNameShowsInItsMentions() {
        val msg = message("Ask @15550100001", mentions = SARA)
        val unnamed = textOf(msg, MentionNames(mapOf(SARA to "Sara")))
        assertEquals("Ask @Sara", unnamed.plain)
        assertSame(unnamed, textOf(msg, MentionNames(mapOf(SARA to "Sara"))))
        assertEquals("Ask @Sara Malik", textOf(msg, MentionNames(mapOf(SARA to "Sara Malik"))).plain)
    }

    @Test
    fun namesDoNotSplitTextsWithoutMentions() {
        val msg = message("Nobody mentioned here")
        assertSame(textOf(msg, MentionNames(mapOf(SARA to "Sara"))), textOf(msg, MentionNames(mapOf(SARA to "Omar"))))
    }

    @Test
    fun aLongTextOpensStepByStep() {
        val msg = message((1..400).joinToString(" ") { "word$it" })
        val closed = textOf(msg, steps = 0)
        assertTrue(closed.styled.text.endsWith("… Read more"))
        assertTrue(textOf(msg, steps = 1).styled.length > closed.styled.length)
        assertEquals(msg.body, textOf(msg).styled.text)
    }

    @Test
    fun onlyAnEmojiMessageIsDrawnBig() {
        assertEquals(1, textOf(message("🎉")).bigEmoji)
        assertEquals(0, textOf(message("🎉", type = "IMAGE")).bigEmoji)
        assertEquals(0, textOf(message("Yes 🎉")).bigEmoji)
    }

    private companion object {
        const val SARA = "15550100001@s.whatsapp.net"
    }
}
