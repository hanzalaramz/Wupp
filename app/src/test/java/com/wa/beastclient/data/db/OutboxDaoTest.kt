package com.wa.beastclient.data.db

import android.app.Application
import androidx.room.Room
import com.wa.beastclient.core.service.OutboxStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The clock → tick life of a message written with no connection. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OutboxDaoTest {

    private lateinit var db: WaUiDatabase
    private lateinit var dao: WaDao
    private val chat = "111@s.whatsapp.net"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), WaUiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.waDao()
    }

    @After
    fun tearDown() = db.close()

    private fun queued(id: String, ts: Long) = MessageEntity(
        id = id,
        chatJid = chat,
        senderJid = "me@s.whatsapp.net",
        senderName = "You",
        isFromMe = true,
        timestamp = ts,
        body = "hello $id",
        deliveryStatus = OutboxStatus.PENDING
    )

    private fun row(id: String, ts: Long) =
        OutboxEntity(messageId = id, chatJid = chat, kind = "TEXT", payloadJson = "{}", createdAt = ts)

    private suspend fun status(id: String) = dao.getMessage(id)?.deliveryStatus

    @Test
    fun aQueuedMessageShowsAClockThenOneTickOnceSent() = runBlocking {
        dao.enqueueOutgoingMessage(queued("3EB0A", 1_000), row("3EB0A", 1_000))
        assertEquals(OutboxStatus.PENDING, status("3EB0A"))
        assertEquals(OutboxStatus.PENDING, dao.getChat(chat)?.lastMessageStatus)
        assertNotNull(dao.getOutboxRow("3EB0A"))

        dao.markOutboxSent("3EB0A")
        assertEquals("SENT", status("3EB0A"))
        assertEquals("SENT", dao.getChat(chat)?.lastMessageStatus)
        assertNull(dao.getOutboxRow("3EB0A"))

        // Normal receipts carry on from there.
        dao.updateDeliveryStatus("3EB0A", "DELIVERED")
        assertEquals("DELIVERED", status("3EB0A"))
    }

    @Test
    fun aLaterReadReceiptCannotTickAMessageThatHasNotGoneOut() = runBlocking {
        dao.enqueueOutgoingMessage(queued("3EB0A", 1_000), row("3EB0A", 1_000))
        // e.g. the phone sent something newer and the other person read it.
        dao.markDmOutgoingStatusUpTo(chat, maxTs = 5_000, status = "READ", newRank = 3)
        dao.markDmChatLastStatusIfHigher(chat, maxTs = 5_000, status = "READ", newRank = 3)
        assertEquals(OutboxStatus.PENDING, status("3EB0A"))
        assertEquals(OutboxStatus.PENDING, dao.getChat(chat)?.lastMessageStatus)
    }

    @Test
    fun notSentAndBackToWaitingBothWork() = runBlocking {
        dao.enqueueOutgoingMessage(queued("3EB0A", 1_000), row("3EB0A", 1_000))
        dao.markUnsent("3EB0A", OutboxStatus.FAILED)
        assertEquals(OutboxStatus.FAILED, status("3EB0A"))
        assertEquals(OutboxStatus.FAILED, dao.getChat(chat)?.lastMessageStatus)
        dao.markUnsent("3EB0A", OutboxStatus.PENDING)
        assertEquals(OutboxStatus.PENDING, status("3EB0A"))
    }

    @Test
    fun markUnsentNeverTouchesAMessageThatAlreadyWentOut() = runBlocking {
        dao.enqueueOutgoingMessage(queued("3EB0A", 1_000), row("3EB0A", 1_000))
        dao.markOutboxSent("3EB0A")
        dao.markUnsent("3EB0A", OutboxStatus.FAILED)
        assertEquals("SENT", status("3EB0A"))
    }

    @Test
    fun deletingAQueuedMessageTakesItOutOfTheQueue() = runBlocking {
        dao.enqueueOutgoingMessage(queued("3EB0A", 1_000), row("3EB0A", 1_000))
        dao.deleteMessagePermanentlyFromDb("3EB0A")
        assertNull(dao.getMessage("3EB0A"))
        assertNull(dao.getOutboxRow("3EB0A"))
    }

    @Test
    fun theQueueKeepsTheOrderMessagesWereWritten() = runBlocking {
        dao.enqueueOutgoingMessage(queued("3EB0B", 2_000), row("3EB0B", 2_000))
        dao.enqueueOutgoingMessage(queued("3EB0A", 1_000), row("3EB0A", 1_000))
        dao.enqueueOutgoingMessage(queued("3EB0C", 3_000), row("3EB0C", 3_000))
        assertEquals(listOf("3EB0A", "3EB0B", "3EB0C"), dao.getOutbox().map { it.messageId })
    }
}
