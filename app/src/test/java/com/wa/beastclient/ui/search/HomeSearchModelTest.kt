package com.wa.beastclient.ui.search

import android.app.Application
import androidx.room.Room
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.search.RecentSearchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The search page's results, against a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeSearchModelTest {
    private lateinit var db: WaUiDatabase
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val chats = MutableStateFlow<List<ChatEntity>>(emptyList())
    private val hidden = MutableStateFlow<Set<String>>(emptySet())
    private val recents = MutableStateFlow<List<String>>(emptyList())

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), WaUiDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
    }

    private fun model(dao: () -> WaDao = { db.waDao() }) =
        HomeSearchModel(scope, dao, chats, MutableStateFlow(emptyList()), hidden, MutableStateFlow(emptyMap()), recents)

    private suspend fun say(id: String, text: String, at: Long, chat: String = "a", type: String = "TEXT", block: MessageEntity.() -> MessageEntity = { this }) {
        if (chats.value.none { it.jid == chat }) {
            ChatEntity(jid = chat, name = chat).let { chats.value += it; db.waDao().upsertChat(it) }
        }
        db.waDao().upsertMessage(
            MessageEntity(id = id, chatJid = chat, senderJid = chat, timestamp = at, body = text, msgType = type).block()
        )
    }

    private suspend fun HomeSearchModel.settled(): HomeSearchResults = withTimeout(10_000) {
        results.first { !it.searching && it.request == request.value }
    }

    @Test
    fun everyMatchCanBeReachedNotJustTheFirstFew() = runBlocking {
        repeat(150) { say("m$it", "dinner plan $it", it.toLong()) }
        val search = model()
        search.setQuery("Dinner")
        val first = search.settled()
        assertEquals(HomeSearchModel.PAGE_SIZE, first.messages.size)
        assertEquals("m149", first.messages.first().id)
        assertTrue(first.hasMore)
        val all = withTimeout(10_000) {
            search.results.first { if (it.hasMore) search.loadMore(); !it.hasMore && it.messages.size > 60 }
        }
        assertEquals((149 downTo 0).map { "m$it" }, all.messages.map { it.id })
    }

    /** Reading a result far down for a while and going back used to throw you up to the first 60. */
    @Test
    fun comingBackToASearchStillHasEverythingYouScrolledThrough() = runBlocking {
        repeat(150) { say("m$it", "dinner plan $it", it.toLong()) }
        val search = model()
        search.setQuery("dinner")
        withTimeout(10_000) {
            search.results.first { if (it.messages.size == HomeSearchModel.PAGE_SIZE) search.loadMore(); it.messages.size == 120 }
        }
        // A chat covers the page long enough for it to stop looking.
        delay(HomeSearchModel.STOP_AFTER_MS + 500)
        say("new", "dinner now", 1_000)
        val sizes = mutableListOf<Int>()
        withTimeout(10_000) { search.results.first { sizes += it.messages.size; it.messages.firstOrNull()?.id == "new" } }
        assertTrue("$sizes", sizes.all { it >= 120 })
        assertTrue(search.results.value.hasMore)
    }

    @Test
    fun aSlowOlderSearchNeverLandsOnTopOfANewerOne() = runBlocking {
        say("old", "din din", 1)
        say("new", "dinner", 2)
        // The first search takes long; the second is quick.
        val real = db.waDao()
        val slow = java.lang.reflect.Proxy.newProxyInstance(WaDao::class.java.classLoader, arrayOf(WaDao::class.java)) { _, method, args ->
            if (method.name == "searchMessagesPage" && args[0] == "din*") Thread.sleep(700)
            method.invoke(real, *args)
        } as WaDao
        val search = model { slow }
        search.setQuery("din")
        delay(HomeSearchModel.TYPING_PAUSE_MS + 150)
        search.setQuery("dinner")
        assertEquals(listOf("new"), search.settled().messages.map { it.id })
        delay(900)
        assertEquals(listOf("new"), search.results.value.messages.map { it.id })
    }

    @Test
    fun filtersShowTheirOwnKindAndNothingHiddenDeletedOrViewOnce() = runBlocking {
        say("photo", "", 5, type = "IMAGE")
        say("captioned", "dinner table", 6, type = "IMAGE")
        say("once", "", 7, type = "IMAGE") { copy(isViewOnce = true) }
        say("gone", "", 8, type = "IMAGE") { copy(isDeletedBySender = true) }
        say("secret", "", 9, chat = "locked", type = "IMAGE")
        say("voice", "", 10, type = "PTT")
        say("link", "see https://example.com", 11)
        say("nolink", "the http protocol", 12)
        say("dinner", "dinner", 13)
        hidden.value = setOf("locked")
        val search = model()
        search.setFilter(SearchFilter.PHOTOS)
        assertEquals(listOf("captioned", "photo"), search.settled().messages.map { it.id })
        search.setQuery("dinner")
        assertEquals(listOf("captioned"), search.settled().messages.map { it.id })
        search.setQuery("")
        search.setFilter(SearchFilter.AUDIO)
        assertEquals(listOf("voice"), search.settled().messages.map { it.id })
        search.setFilter(SearchFilter.LINKS)
        assertEquals(listOf("link"), search.settled().messages.map { it.id })
    }

    @Test
    fun wordsAreFoundInEitherCaseOutsideEnglishToo() = runBlocking {
        say("low", "çay var mı", 1)
        say("high", "Çay hazır", 2)
        say("system", "Çay joined", 3, type = "SYSTEM")
        val search = model()
        for (typed in listOf("Çay", "çay")) {
            search.setQuery(typed)
            assertEquals(typed, listOf("high", "low"), search.settled().messages.map { it.id })
        }
    }

    @Test
    fun recentSearchesNeverShowALockedChat() = runBlocking {
        chats.value = listOf(ChatEntity(jid = "a", name = "A"), ChatEntity(jid = "b", name = "B", isLocked = true))
        recents.value = listOf("b", "a", "unknown")
        assertEquals(listOf("A"), withTimeout(10_000) { model().recents.first { it.isNotEmpty() } }.map { it.name })
    }

    @Test
    fun brokenSavedRecentsJustMeanNone() {
        assertEquals(emptyList<String>(), RecentSearchStore.decode("not json"))
        assertEquals(listOf("a", "b"), RecentSearchStore.decode("[\"a\",\"b\",\"a\",\"\"]"))
    }
}
