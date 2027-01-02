package com.wa.beastclient.ui.screens

import com.wa.beastclient.core.service.UnreadDividerState
import com.wa.beastclient.data.db.MessageRow
import com.wa.beastclient.ui.components.MediaAlbum
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** How rows sit between the rows around them. All lists here are newest first, like the chat. */
class RowPlansTest {
    private val zone = TimeZone.getDefault()

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun tearDown() = TimeZone.setDefault(zone)

    private fun row(id: String, minute: Int, sender: String = SARA, type: String = "TEXT", body: String = "Hi", status: String = "READ") =
        MessageRow(
            id = id, chatJid = CHAT, senderJid = sender, senderName = "", isFromMe = sender == ME, timestamp = NOON + minute * 60_000L,
            body = body, msgType = type, mimeType = "", localMediaPath = null, mediaSha256 = null,
            fileSize = 0, durationSec = 0, waveformCsv = "", audioTranscript = null, deliveryStatus = status,
            isDeletedBySender = false, deletedAt = 0, isEdited = false, editedAt = 0, isViewOnce = false,
            viewOnceState = "NONE", isEphemeral = false, ephemeralDuration = 0, ephemeralStart = 0,
            quotedId = null, quotedSender = null, quotedBody = null, mentionsCsv = "", reactionSummary = "",
            isPinned = false, pinnedUntil = 0, pinnedAt = 0, deliveredAt = 0, readAt = 0, playedAt = 0,
            linkUrl = "", linkTitle = "", linkDescription = "", linkThumbPath = "", mediaWidth = 0,
            mediaHeight = 0, hasHdCopy = false, quotedType = "", interactiveJson = "", isForwarded = false,
            forwardingScore = 0, albumParentId = "", isBroadcast = false, isBodyCut = false
        )

    private fun photo(id: String, minute: Int, sender: String = SARA) = row(id, minute, sender, type = "IMAGE", body = "")
    private fun placeholder(id: String, minute: Int) = row(id, minute, type = "UNKNOWN", body = "")

    private fun plan(
        rows: List<MessageRow?>,
        before: RowPlans = RowPlans.None,
        rules: AnnouncementRules = NO_FOLDING,
        unread: UnreadDividerState? = null,
        bot: Boolean = false
    ) = planRows(rows, bot, rules, unread, before)

    private fun RowPlans.of(id: String) = planOf(id)!!

    @Test
    fun aRunStartsAndEndsWhereThePersonChanges() {
        val plans = plan(listOf(row("d", 4, OMAR), row("c", 3), row("b", 2), row("a", 1)))
        assertEquals(listOf(true, true), plans.of("d").let { listOf(it.startsRun, it.endsRun) })
        assertEquals(listOf(false, true), plans.of("c").let { listOf(it.startsRun, it.endsRun) })
        assertEquals(listOf(false, false), plans.of("b").let { listOf(it.startsRun, it.endsRun) })
        assertEquals(listOf(true, false), plans.of("a").let { listOf(it.startsRun, it.endsRun) })
        assertEquals(listOf("d"), plans.list.filter { it!!.isNewest }.map { it!!.msg.id })
    }

    @Test
    fun aHiddenMessageBetweenTwoDoesNotSplitThem() {
        val plans = plan(listOf(row("c", 3), placeholder("b", 2), row("a", 1)))
        assertTrue(plans.of("b").hidden)
        assertFalse(plans.of("c").startsRun)
        assertFalse(plans.of("a").endsRun)
    }

    @Test
    fun aDayStartsWithItsDate() {
        val plans = plan(listOf(row("c", 24 * 60 + 1), row("b", 24 * 60), row("a", 0)))
        assertEquals(listOf(false, true, true), plans.list.map { it!!.showsDate })
        assertTrue("a new day starts a new run", plans.of("b").startsRun)
    }

    @Test
    fun noDateWhileTheMessageAboveIsNotLoaded() {
        assertFalse(plan(listOf(row("b", 1), null)).of("b").showsDate)
        assertTrue(plan(listOf(row("b", 1))).of("b").showsDate)
    }

    @Test
    fun photosSentTogetherAreDrawnByTheNewest() {
        val plans = plan(listOf(row("z", 9), photo("p4", 3), photo("p3", 2), photo("p2", 1), photo("p1", 0), row("a", -5)))
        assertEquals(listOf("p1", "p2", "p3", "p4"), plans.of("p4").album.map { it.id })
        assertEquals(listOf("p3", "p2", "p1"), plans.list.filter { it!!.hidden }.map { it!!.msg.id })
        assertFalse("the run goes on past the album", plans.of("a").endsRun)
    }

    @Test
    fun aPhotoAfterATextShowsTheNameAgain() {
        val plans = plan(listOf(photo("c", 3), row("b", 2), row("a", 1)))
        assertTrue(plans.of("c").showsSender)
        assertFalse(plans.of("b").showsSender)
    }

    @Test
    fun everyPhotoOfAnAlbumOwesItsOwnReadReceipt() {
        val photos = listOf(4, 3, 2, 1).map { photo("p$it", it).copy(deliveryStatus = "RECEIVED") }
        assertEquals(listOf("p1", "p2", "p3", "p4"), plan(photos).of("p4").owedReceipts.map { it.id })
        assertEquals(emptyList<String>(), plan(listOf(row("a", 1, ME))).of("a").owedReceipts.map { it.id })
    }

    @Test
    fun theUnreadLineSitsAboveTheFirstUnreadMessage() {
        val plans = plan(listOf(row("b", 2), row("a", 1)), unread = UnreadDividerState(CHAT, 7, "b"))
        assertEquals(listOf(7, 0), plans.list.map { it!!.unreadLine })
    }

    @Test
    fun aTypedAnswerFromMetaAiIsNotAnEdit() {
        val edited = row("a", 1).copy(isEdited = true)
        assertFalse(plan(listOf(edited), bot = true).of("a").msg.isEdited)
        assertTrue(plan(listOf(edited)).of("a").msg.isEdited)
    }

    @Test
    fun repliesToAnAnnouncementFoldAway() {
        val rules = AnnouncementRules(active = true, admins = setOf(SARA), youAreAdmin = false)
        val reply = row("b", 2, OMAR).copy(quotedId = "a", quotedSender = SARA)
        val plans = plan(listOf(reply, row("a", 1)), rules = rules)
        assertTrue(plans.of("b").hidden)
        assertFalse(plans.of("a").hidden)
    }

    /** What didn't change keeps its object. That's how a new message leaves the other rows alone. */
    @Test
    fun aNewMessageOnlyReplansItsNeighbour() {
        val old = (1..20).map { row("m$it", it) }.reversed()
        val before = plan(old)
        val after = plan(listOf(row("m21", 21)) + old, before)
        assertNotSame("no longer the last of the run", before.of("m20"), after.of("m20"))
        assertSame("its names and text are still right", before.of("m20").ready, after.of("m20").ready)
        (1..19).forEach { assertSame("m$it", before.of("m$it"), after.of("m$it")) }
        assertSame("nothing changed", after, plan(listOf(row("m21", 21)) + old, after))
    }

    @Test
    fun anEditedMessageLooksItsTextUpAgain() {
        val before = plan(listOf(row("b", 2), row("a", 1)))
        val after = plan(listOf(row("b", 2), row("a", 1).copy(body = "Hello")), before)
        assertNotSame(before.of("a").ready, after.of("a").ready)
        assertSame(before.of("b"), after.of("b"))
    }

    /** One pass over the whole list has to agree with looking around each row by itself. */
    @Test
    fun agreesWithLookingAroundEveryRow() {
        val random = Random(7)
        repeat(3_000) { round ->
            var minute = 0
            val rows = List(random.nextInt(1, 24)) { i ->
                minute -= if (random.nextInt(8) == 0) random.nextInt(60, 2_000) else random.nextInt(0, 3)
                val who = PEOPLE[random.nextInt(PEOPLE.size)]
                when (random.nextInt(9)) {
                    0 -> placeholder("m$i", minute)
                    1 -> row("m$i", minute, who, type = "SYSTEM")
                    2 -> row("m$i", minute, who, type = "PTT", body = "")
                    3 -> if (random.nextInt(4) == 0) null else row("m$i", minute, who)
                    4, 5, 6 -> photo("m$i", minute, if (random.nextBoolean()) SARA else who)
                    else -> row("m$i", minute, who)
                }
            }
            val plans = plan(rows)
            rows.indices.forEach { i -> assertEquals("round $round, row $i of $rows", lookedUp(rows, i), plans.list[i]?.let(::shown)) }
        }
    }

    private fun shown(p: RowPlan): List<Any> =
        if (p.hidden) listOf("hidden") else listOf(p.album.map { it.id }, p.showsDate, p.startsRun, p.endsRun, p.showsSender)

    private fun lookedUp(rows: List<MessageRow?>, index: Int): List<Any>? {
        val msg = rows[index] ?: return null
        if (isHiddenPlaceholderMessage(msg)) return listOf("hidden")
        val album = MediaAlbum.runAt(index, rows.size, { rows.getOrNull(it) }, ::isHiddenPlaceholderMessage)
        if (album != null && album.newestIndex != index) return listOf("hidden")
        fun day(m: MessageRow) = Math.floorDiv(m.timestamp, 86_400_000L)
        var up = (album?.oldestIndex ?: index) + 1
        while (up < rows.size && rows[up]?.let(::isHiddenPlaceholderMessage) == true) up++
        val above = rows.getOrNull(up)
        val date = !(up < rows.size && above == null) && (above == null || day(above) != day(msg))
        val below = (index - 1 downTo 0).firstNotNullOfOrNull { i -> rows[i]?.takeUnless(::isHiddenPlaceholderMessage) }
        val starts = above == null || date || above.senderJid != msg.senderJid
        val ends = below == null || day(below) != day(msg) || below.msgType == "SYSTEM" || below.senderJid != msg.senderJid
        val nameAgain = !msg.isFromMe && msg.msgType in setOf("PTT", "IMAGE") && above?.msgType != msg.msgType
        return listOf(album?.items.orEmpty().map { it.id }, date, starts, ends, starts || nameAgain)
    }

    private companion object {
        const val CHAT = "120363000000000001@g.us"
        const val SARA = "15550100001@s.whatsapp.net"
        const val OMAR = "15550100002@s.whatsapp.net"
        const val ME = "15550100009@s.whatsapp.net"
        const val NOON = 1_764_849_600_000L
        val PEOPLE = listOf(SARA, OMAR, ME)
        val NO_FOLDING = AnnouncementRules(active = false, admins = emptySet(), youAreAdmin = false)
    }
}
