package com.wa.beastclient.core

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.PollVoteEntity
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.lists.ChatList
import com.wa.beastclient.domain.lists.ChatListStore
import com.wa.beastclient.domain.stealth.HistorySessionCleaner
import com.wa.beastclient.ui.HomeFilterChip
import com.wa.beastclient.ui.components.cleanUsernameQuery
import com.wa.beastclient.ui.components.nextPollChoice
import com.wa.beastclient.ui.components.parsePollOptions
import com.wa.beastclient.ui.components.readyPollOptions
import com.wa.beastclient.ui.components.tallyPoll
import com.wa.beastclient.ui.components.withTrailingEmptyOption
import com.wa.beastclient.ui.filterHomeThreads
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.lang.reflect.Proxy

/** Polls (#443), usernames (#98), clearing history on close (#272) and chat lists (#279). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class IssueSweep7Test {

    // ---- #279 chat lists ----

    @Test
    fun chatListsSurviveARoundTripAndDropBrokenEntries() {
        val lists = listOf(
            ChatList("a", "Family", listOf("1@s.whatsapp.net", "2@g.us")),
            ChatList("b", "Work", emptyList())
        )
        assertEquals(lists, ChatListStore.decode(ChatListStore.encode(lists)))
        assertEquals(emptyList<ChatList>(), ChatListStore.decode("not json"))
        assertEquals(emptyList<ChatList>(), ChatListStore.decode(null))
        val messy = """[{"id":"x","name":"  Pals ","chats":["1@lid","1@lid",""]},{"id":"","name":"no id"},{"id":"x","name":"dupe"}]"""
        assertEquals(listOf(ChatList("x", "Pals", listOf("1@lid"))), ChatListStore.decode(messy))
    }

    @Test
    fun listNamesAreTrimmedAndCapped() {
        assertEquals("Friends", ChatListStore.cleanName("  Friends\n"))
        assertEquals(ChatListStore.MAX_NAME_LENGTH, ChatListStore.cleanName("x".repeat(80)).length)
    }

    @Test
    fun homeShowsOnlyChatsInTheSelectedList() {
        val alice = ChatEntity(jid = "111@s.whatsapp.net", name = "Alice", lastMessagePreview = "hi", lastMessageTimestamp = 3)
        val bob = ChatEntity(jid = "222@lid", name = "Bob", lastMessagePreview = "yo", lastMessageTimestamp = 2)
        val team = ChatEntity(jid = "9@g.us", name = "Team", isGroup = true, lastMessagePreview = "ok", lastMessageTimestamp = 1)
        val all = listOf(alice, bob, team)
        assertEquals(all, filterHomeThreads(all, HomeFilterChip.ALL, "", hideLocked = false))
        assertEquals(
            listOf(alice, team),
            filterHomeThreads(all, HomeFilterChip.ALL, "", hideLocked = false, listJids = setOf("111@s.whatsapp.net", "9@g.us"))
        )
        // Bob was added under his phone number and now shows under his @lid.
        assertEquals(
            listOf(bob),
            filterHomeThreads(
                all, HomeFilterChip.ALL, "", hideLocked = false,
                listJids = setOf("222@s.whatsapp.net"),
                lidToPn = mapOf("222@lid" to "222@s.whatsapp.net")
            )
        )
        assertEquals(emptyList<ChatEntity>(), filterHomeThreads(all, HomeFilterChip.ALL, "", hideLocked = false, listJids = emptySet()))
    }

    // ---- #272 clear history when Wupp is closed ----

    @Test
    fun historyIsOnlyClearedOnAFreshOpenWithTheSettingOn() {
        assertEquals(500L, HistorySessionCleaner.cutoffFor(enabled = true, freshStart = true, lastUiStopMs = 500L, nowMs = 1_000L))
        assertEquals(0L, HistorySessionCleaner.cutoffFor(enabled = false, freshStart = true, lastUiStopMs = 500L, nowMs = 1_000L))
        assertEquals(0L, HistorySessionCleaner.cutoffFor(enabled = true, freshStart = false, lastUiStopMs = 500L, nowMs = 1_000L))
        assertEquals(0L, HistorySessionCleaner.cutoffFor(enabled = true, freshStart = true, lastUiStopMs = 0L, nowMs = 1_000L))
        // A clock that moved backwards must not wipe everything.
        assertEquals(0L, HistorySessionCleaner.cutoffFor(enabled = true, freshStart = true, lastUiStopMs = 5_000L, nowMs = 1_000L))
    }

    // ---- #443 polls ----

    private fun vote(voter: String, vararg picked: String, at: Long = 1L) =
        PollVoteEntity("p1", voter, voter, JSONArray(picked.toList()).toString(), at)

    @Test
    fun pollTallyCountsLatestChoicesAndIgnoresUnknownOptions() {
        val options = listOf("Pizza", "Sushi", "Tacos")
        val tally = tallyPoll(
            options,
            listOf(
                vote("a@lid", "Pizza", "Tacos"),
                vote("b@lid", "Pizza"),
                vote("c@lid"), // took their vote back
                vote("d@lid", "Burgers"), // not in the poll
                vote(PollVoteEntity.ME, "Sushi")
            )
        )
        assertEquals(3, tally.totalVoters)
        assertEquals(2, tally.votersByOption.getValue("Pizza").size)
        assertEquals(1, tally.votersByOption.getValue("Sushi").size)
        assertEquals(1, tally.votersByOption.getValue("Tacos").size)
        assertEquals(setOf("Sushi"), tally.myChoices)
    }

    @Test
    fun tappingAnOptionSwapsTogglesOrClears() {
        assertEquals(setOf("B"), nextPollChoice(setOf("A"), "B", multiple = false))
        assertEquals(emptySet<String>(), nextPollChoice(setOf("A"), "A", multiple = false))
        assertEquals(setOf("A", "B"), nextPollChoice(setOf("A"), "B", multiple = true))
        assertEquals(setOf("B"), nextPollChoice(setOf("A", "B"), "A", multiple = true))
    }

    @Test
    fun newPollNeedsAQuestionAndTwoToTwelveDifferentOptions() {
        assertEquals(listOf("Yes", "No"), readyPollOptions("Ready?", listOf(" Yes ", "", "No", " ")))
        assertNull(readyPollOptions("  ", listOf("Yes", "No")))
        assertNull(readyPollOptions("Q", listOf("Yes")))
        assertNull(readyPollOptions("Q", listOf("Yes", "Yes")))
        assertNull(readyPollOptions("Q", (1..13).map { "o$it" }))
        assertEquals(12, readyPollOptions("Q", (1..12).map { "o$it" })?.size)
    }

    @Test
    fun pollEditorKeepsOneEmptyFieldAtTheEnd() {
        assertEquals(listOf("", ""), withTrailingEmptyOption(listOf("", "")))
        assertEquals(listOf("a", "b", ""), withTrailingEmptyOption(listOf("a", "b")))
        assertEquals(listOf("a", ""), withTrailingEmptyOption(listOf("a", "", "")))
        val full = (1..12).map { "o$it" }
        assertEquals(full, withTrailingEmptyOption(full))
    }

    @Test
    fun pollOptionsParseSafely() {
        assertEquals(listOf("A", "B"), parsePollOptions("""["A","","B"]"""))
        assertEquals(emptyList<String>(), parsePollOptions("{broken"))
    }

    @Test
    fun migration12To13CreatesPollAndUsernameTablesLikeRoomExpects() {
        val executed = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) executed.add(args[0] as String)
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase
        WaUiDatabase.MIGRATION_12_13.migrate(db)
        assertEquals(12, WaUiDatabase.MIGRATION_12_13.startVersion)
        assertEquals(13, WaUiDatabase.MIGRATION_12_13.endVersion)

        // Each table and index must match the schema Room generated, or opening the database fails.
        val schema = File("schemas/com.wa.beastclient.data.db.WaUiDatabase/13.json")
        assertTrue("Room schema 13.json is missing", schema.exists())
        val entities = JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
        val expected = mutableListOf<String>()
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val name = e.getString("tableName")
            if (name !in setOf("polls", "poll_votes", "contact_usernames")) continue
            expected += e.getString("createSql").replace("\${TABLE_NAME}", name)
            val indices = e.optJSONArray("indices") ?: JSONArray()
            for (j in 0 until indices.length()) {
                expected += indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name)
            }
        }
        assertEquals(4, expected.size)
        assertTrue("migration SQL differs from Room schema: $executed vs $expected", executed.toSet() == expected.toSet())
    }

    // ---- #98 usernames ----

    @Test
    fun usernameSearchTakesOnlyValidHandles() {
        assertEquals("jane.doe_1", cleanUsernameQuery("  @Jane.Doe_1 "))
        assertNull(cleanUsernameQuery("@ab"))
        assertNull(cleanUsernameQuery("has space"))
        assertNull(cleanUsernameQuery("x".repeat(36)))
    }
}
