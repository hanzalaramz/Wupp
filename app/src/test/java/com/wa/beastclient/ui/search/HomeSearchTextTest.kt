package com.wa.beastclient.ui.search

import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.domain.search.RecentSearchStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class HomeSearchTextTest {

    @Test
    fun wordsAreSplitLikeTheMessageIndexSplitsThem() {
        assertEquals(listOf("don", "t", "stop"), searchWords("don't  stop!"))
        assertEquals(listOf("çay", "42"), searchWords("çay-42"))
        assertEquals(emptyList<String>(), searchWords("\"*-"))
    }

    @Test
    fun nothingTypedCanActAsASearchCommand() {
        assertEquals("cats* or* dogs*", buildFtsQuery("cats OR \"dogs\"", Locale.ENGLISH)?.asTyped)
        assertNull(buildFtsQuery("?!", Locale.ENGLISH))
        assertNull(buildFtsQuery("  ", Locale.ENGLISH))
        assertEquals("水*", buildFtsQuery("水", Locale.ENGLISH)?.asTyped)
    }

    @Test
    fun wordsOutsideAToZAreAlsoLookedForInTheOtherCase() {
        val typed = buildFtsQuery("Çay", Locale.ENGLISH)!!
        assertEquals("Çay*", typed.asTyped)
        assertEquals("çay*", typed.lower)
        assertEquals("", typed.title)
        assertEquals("Çay*", buildFtsQuery("çay", Locale.ENGLISH)!!.title)
        // Plain English needs only one.
        assertEquals(FtsQuery("dinner*", "", ""), buildFtsQuery("Dinner", Locale.ENGLISH))
    }

    @Test
    fun theLineStartsNearTheMatch() {
        val start = searchSnippet("Dinner on Friday", "din")
        assertEquals("Dinner on Friday", start.text)
        assertEquals(listOf(0..2), start.matches)

        val long = searchSnippet("We still have to\npick a day and a place, so tell me if dinner on Friday works", "dinner")
        assertTrue(long.text, long.text.startsWith("…"))
        val match = long.matches.single()
        assertEquals("dinner", long.text.substring(match))
        assertTrue("the match is near the start: ${long.text}", match.first < 30)
    }

    @Test
    fun onlyStartsOfWordsAreMarked() {
        assertEquals(listOf(4..5), matchRanges("she he", "he"))
        assertEquals(emptyList<IntRange>(), matchRanges("other", "he"))
    }

    private fun chat(jid: String, name: String, block: ChatEntity.() -> ChatEntity = { this }) =
        ChatEntity(jid = jid, name = name, lastMessageTimestamp = 1L, lastMessagePreview = "hi").block()

    private val chats = listOf(
        chat("1555@s.whatsapp.net", "Sara Malik"),
        chat("2@g.us", "Sara's party") { copy(isGroup = true, isArchived = true) },
        chat("3777@s.whatsapp.net", "Omar") { copy(lastMessagePreview = "ask Sara", unreadCount = 2) },
        chat("4@s.whatsapp.net", "Sara Secret") { copy(isLocked = true) }
    )

    private fun find(query: String, filter: SearchFilter? = null, hidden: Set<String> = setOf("4@s.whatsapp.net")) =
        searchHomeChats(chats, SearchRequest(query, filter), hidden, emptyMap(), emptyMap()).map { it.name }

    @Test
    fun archivedChatsAreFoundAndHiddenLockedOnesAreNot() {
        assertEquals(listOf("Sara Malik", "Sara's party"), find("sara").sorted())
        assertTrue("Sara Secret" in find("sara", hidden = emptySet()))
    }

    @Test
    fun aChatIsFoundByNumberButNotByItsLastMessage() {
        assertEquals(listOf("Omar"), find("777"))
        assertEquals(emptyList<String>(), find("ask"))
    }

    @Test
    fun unreadShowsOnlyUnreadChatsAndOtherFiltersShowNone() {
        assertEquals(listOf("Omar"), find("", SearchFilter.UNREAD))
        assertEquals(emptyList<String>(), find("sara", SearchFilter.UNREAD))
        assertEquals(emptyList<String>(), find("sara", SearchFilter.PHOTOS))
    }

    @Test
    fun recentsKeepTheNewestFirstOnceEach() {
        val max = RecentSearchStore.MAX_RECENTS
        val many = (1..max + 3).fold(emptyList<String>()) { acc, i -> RecentSearchStore.withNewest(acc, "$i") }
        assertEquals(max, many.size)
        assertEquals("${max + 3}", many.first())
        assertEquals(listOf("b", "a"), RecentSearchStore.withNewest(listOf("a", "b"), "b"))
    }
}
