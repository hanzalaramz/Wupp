package com.wa.beastclient.ui.components

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import com.wa.beastclient.core.service.BusinessInfo
import com.wa.beastclient.core.service.BusinessInfoStore
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.ui.screens.messageRowContentType
import com.wa.beastclient.core.service.WaRealtimeService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Business messages with buttons: reading the card the bridge stored. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class InteractiveMessageCardTest {

    @Test
    fun readsTextButtonsAndList() {
        val card = parseInteractiveCard(
            """
            {"header":"Order #42","body":"Your parcel is on its way","footer":"Reply STOP to opt out",
             "buttons":[
               {"kind":"url","label":"Track","value":"https://track.example/42"},
               {"kind":"copy","label":"Copy code","value":"482913"},
               {"kind":"call","label":"Call us","value":"15550102030"},
               {"kind":"reply","label":"Thanks","value":"ignored"},
               {"kind":"other","label":"Pay now","value":"x"}
             ],
             "list":{"button":"Pick a time","sections":[{"title":"Today","rows":[{"title":"9:00","description":"Morning"}]}]},
             "needsPhone":true}
            """.trimIndent()
        )!!
        assertEquals("Order #42", card.header)
        assertEquals("Your parcel is on its way", card.body)
        assertEquals("Reply STOP to opt out", card.footer)
        assertEquals(
            listOf(
                InteractiveButton(InteractiveButton.Kind.URL, "Track", "https://track.example/42"),
                InteractiveButton(InteractiveButton.Kind.COPY, "Copy code", "482913"),
                InteractiveButton(InteractiveButton.Kind.CALL, "Call us", "15550102030"),
                InteractiveButton(InteractiveButton.Kind.REPLY, "Thanks"),
                InteractiveButton(InteractiveButton.Kind.OTHER, "Pay now")
            ),
            card.buttons
        )
        assertEquals("Pick a time", card.list?.button)
        assertEquals(listOf(InteractiveListRow("9:00", "Morning")), card.list?.sections?.single()?.rows)
        assertTrue(card.needsPhone)
        assertFalse(card.isEmpty)
    }

    @Test
    fun unsafeLinksAndBadNumbersCannotBeUsed() {
        val card = parseInteractiveCard(
            """
            {"buttons":[
              {"kind":"url","label":"A","value":"javascript:alert(1)"},
              {"kind":"url","label":"B","value":"intent://scan#Intent;end"},
              {"kind":"url","label":"C","value":"https://user:pw@evil.example/"},
              {"kind":"call","label":"D","value":"+1 555"},
              {"kind":"copy","label":"E","value":""},
              {"kind":"url","label":"","value":"https://no-label.example"}
            ]}
            """.trimIndent()
        )!!
        assertEquals(listOf("A", "B", "C", "D", "E"), card.buttons.map { it.label })
        assertTrue(card.buttons.all { it.kind == InteractiveButton.Kind.OTHER && it.value.isEmpty() })
    }

    @Test
    fun carouselCardsAreReadOneLevelDeep() {
        val card = parseInteractiveCard(
            """{"body":"Deals","cards":[{"header":"Shoes","buttons":[{"kind":"url","label":"Buy","value":"https://s.example"}],
                "cards":[{"body":"nested"}]}]}"""
        )!!
        assertEquals(1, card.cards.size)
        assertEquals("Shoes", card.cards[0].header)
        assertTrue(card.cards[0].cards.isEmpty())
    }

    @Test
    fun brokenOrMissingDataGivesNull() {
        assertNull(parseInteractiveCard(""))
        assertNull(parseInteractiveCard("{broken"))
        assertTrue(parseInteractiveCard("{}")!!.isEmpty)
    }

    @Test
    fun webLinkCheckMatchesTheBridge() {
        assertTrue(isSafeWebLink("https://shop.example/track?id=1"))
        assertTrue(isSafeWebLink("HTTP://Example.com"))
        assertFalse(isSafeWebLink("ftp://example.com"))
        assertFalse(isSafeWebLink("https:///path"))
        assertFalse(isSafeWebLink("https://exa mple.com"))
    }

    @Test
    fun businessMessagesAreKeptButNotForwarded() {
        val msg = MessageEntity(
            id = "m1",
            chatJid = "c@s.whatsapp.net",
            senderJid = "c@s.whatsapp.net",
            timestamp = 1,
            body = "Your code",
            msgType = "INTERACTIVE"
        )
        assertFalse(WaRealtimeService.isForwardableMessageType(msg))
        assertEquals("in_interactive", messageRowContentType(msg))
    }

    @Test
    fun theLinkUnderThePictureShowsOnlyTheWebsite() {
        assertEquals("shop.example", linkHost("https://www.Shop.example/sale?x=1#top"))
        assertEquals("shop.example", linkHost("http://shop.example:8080"))
        assertEquals("pay.shop.example", linkHost("https://pay.shop.example?to=https://other.example"))
    }

    /** Ten characters a line, which is enough to check where the text is cut. */
    private fun cut(text: String, lines: Int = 3) =
        collapseToLines(AnnotatedString(text), lines, "More", Color.Green) { s -> s.text.split('\n').sumOf { (it.length + 9) / 10 } }.text

    @Test
    fun longTextIsCutAtAWordWithReadMore() {
        assertEquals("short text", cut("short text"))
        assertEquals("one two three four five… More", cut("one two three four five six seven eight nine"))
        // A full stop before the dots would read as four dots.
        assertEquals("one two three four… More", cut("one two three four. " + "x".repeat(40)))
    }

    @Test
    fun textWithoutSpacesIsCutBetweenLettersAndNeverInsideAnEmoji() {
        val cut = cut("👍🏽".repeat(30))
        val kept = cut.removeSuffix("… More")
        assertTrue(kept.isNotEmpty() && kept.length % 4 == 0)
        assertTrue("👍🏽".repeat(30).startsWith(kept))
    }

    @Test
    fun businessInfoIsReadFromTheBridge() {
        assertEquals(
            BusinessInfo(verified = true, callable = false),
            BusinessInfoStore.parse("""{"known":true,"business":true,"verified":true,"callable":false}""")
        )
        assertEquals(BusinessInfo(verified = false, callable = true), BusinessInfoStore.parse("""{"business":true}"""))
        assertNull(BusinessInfoStore.parse("""{"known":true,"business":false}"""))
        assertNull(BusinessInfoStore.parse("{}"))
        assertNull(BusinessInfoStore.parse("broken"))
    }
}
