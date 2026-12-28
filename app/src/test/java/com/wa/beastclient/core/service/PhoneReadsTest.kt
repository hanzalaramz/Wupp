package com.wa.beastclient.core.service

import android.app.Application
import androidx.room.Room
import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.data.db.WaUiDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What you read on your phone while Wupp was offline, arriving late or before its message. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhoneReadsTest {
    private lateinit var db: WaUiDatabase
    private lateinit var dao: WaDao
    private val chat = "15550007777@s.whatsapp.net"

    @Before
    fun setUp() = runBlocking<Unit> {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), WaUiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.waDao()
        dao.upsertChat(ChatEntity(jid = chat, name = "Reads"))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun receive(id: String, ts: Long) = dao.upsertIncomingMessageAndRefreshChat(
        message = MessageEntity(id = id, chatJid = chat, senderJid = chat, timestamp = ts, body = id, deliveryStatus = "DELIVERED"),
        chatNameHint = "",
        isGroup = false,
        incrementUnread = true
    )

    private suspend fun park(buffer: OrphanEventBuffer, id: String, type: String, maxOfType: Int = 2) =
        buffer.park(dao, id, type, JSONObject().put("id", id), eventTs = 1L, nowMs = 1L, maxOfType = maxOfType)

    @Test
    fun aLateReadKeepsNewerMessagesUnreadAndTheirNotification() = runBlocking {
        receive("OLD", 10_000L)
        receive("NEW", 90_000L)

        assertEquals("Something is still unread", emptyList<String>(), applyPhoneRead(dao, listOf(chat), 20_000L, 20_000L))
        assertEquals(1, dao.getUnreadCount(chat))
        assertEquals("READ", dao.getMessage("OLD")!!.deliveryStatus)
        assertEquals("DELIVERED", dao.getMessage("NEW")!!.deliveryStatus)

        assertEquals(listOf(chat), applyPhoneRead(dao, listOf(chat), Long.MAX_VALUE, 99_000L))
        assertEquals(0, dao.getUnreadCount(chat))
    }

    @Test
    fun aReadThatCameBeforeItsMessageStillCounts() = runBlocking {
        val buffer = OrphanEventBuffer()
        park(buffer, "M1", "RECEIPT")
        receive("M1", 10_000L)
        assertEquals(1, dao.getUnreadCount(chat))

        val replayed = buffer.drainForMessage(dao, "M1") { type, _ ->
            assertEquals("RECEIPT", type)
            applyPhoneRead(dao, listOf(chat), 20_000L, 20_000L)
        }
        assertEquals(1, replayed)
        assertEquals(0, dao.getUnreadCount(chat))
        assertEquals("READ", dao.getMessage("M1")!!.deliveryStatus)
        assertEquals("It is used once", 0, buffer.drainForMessage(dao, "M1") { _, _ -> })
    }

    @Test
    fun manyWaitingReceiptsNeverPushOutAnEdit() = runBlocking {
        val buffer = OrphanEventBuffer(maxRows = 5)
        buffer.park(dao, "EDITED", "MESSAGE_EDIT", JSONObject(), eventTs = 1L, nowMs = 1L)
        (1..20).forEach { park(buffer, "R$it", "RECEIPT") }

        assertEquals(1, dao.getOrphanEventsForMessage("EDITED").size)
        assertEquals("Only the newest receipts wait", 2, dao.countOrphanEventsOfType("RECEIPT"))
        assertEquals(1, dao.getOrphanEventsForMessage("R20").size)
    }

    @Test
    fun onlyReceiptsForChatsWait() {
        assertTrue(receiptWaitsForMessage("READ_SELF", chat))
        assertTrue(receiptWaitsForMessage("DELIVERED", "123@g.us"))
        assertFalse(receiptWaitsForMessage("RETRY", chat))
        assertFalse(receiptWaitsForMessage("READ_SELF", "status@broadcast"))
        assertFalse(receiptWaitsForMessage("READ_SELF", "1@newsletter"))
        assertFalse(receiptWaitsForMessage("READ_SELF", ""))
    }
}
