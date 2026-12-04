package com.wa.beastclient.domain.storage

import com.wa.beastclient.data.db.MessageMediaRef
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadedMediaCleanupTest {

    private fun ref(id: String, chat: String, path: String, viewOnce: Boolean = false, deletedBySender: Boolean = false) =
        MessageMediaRef(id = id, chatJid = chat, localMediaPath = path, isViewOnce = viewOnce, isDeletedBySender = deletedBySender)

    private val alice = "111@s.whatsapp.net"
    private val group = "222@g.us"

    @Test
    fun allChatsClearsEveryOrdinaryDownload() {
        val plan = planDownloadedMediaCleanup(
            listOf(ref("a", alice, "/v/a.jpg"), ref("b", group, "/v/b.mp4")),
            chatJid = null
        )
        assertEquals(listOf("a", "b"), plan.messageIds)
        assertEquals(setOf("/v/a.jpg", "/v/b.mp4"), plan.files)
    }

    @Test
    fun viewOnceAndStatusesAreNeverTouched() {
        val plan = planDownloadedMediaCleanup(
            listOf(
                ref("vo", alice, "/v/vo.jpg", viewOnce = true),
                ref("st", "status@broadcast", "/v/st.jpg"),
                ref("a", alice, "/v/a.jpg")
            ),
            chatJid = null
        )
        assertEquals(listOf("a"), plan.messageIds)
        assertEquals(setOf("/v/a.jpg"), plan.files)
    }

    @Test
    fun mediaFromMessagesDeletedBySenderIsKept() {
        // WhatsApp has already dropped these, so the file here can't be downloaded again.
        val plan = planDownloadedMediaCleanup(
            listOf(
                ref("gone", alice, "/v/gone.jpg", deletedBySender = true),
                ref("a", alice, "/v/a.jpg")
            ),
            chatJid = alice
        )
        assertEquals(listOf("a"), plan.messageIds)
        assertEquals(setOf("/v/a.jpg"), plan.files)
    }

    @Test
    fun oneChatOnlyClearsThatChat() {
        val plan = planDownloadedMediaCleanup(
            listOf(ref("a", alice, "/v/a.jpg"), ref("b", group, "/v/b.jpg")),
            chatJid = alice
        )
        assertEquals(listOf("a"), plan.messageIds)
        assertEquals(setOf("/v/a.jpg"), plan.files)
    }

    @Test
    fun aFileSharedWithAnotherChatIsKept() {
        // Forwarded photo: both chats point at the same file. Clearing one chat keeps it for the other.
        val plan = planDownloadedMediaCleanup(
            listOf(ref("a", alice, "/v/shared.jpg"), ref("b", group, "/v/shared.jpg"), ref("c", alice, "/v/c.jpg")),
            chatJid = alice
        )
        assertEquals(listOf("c"), plan.messageIds)
        assertEquals(setOf("/v/c.jpg"), plan.files)
    }

    @Test
    fun aFileSharedWithViewOnceIsKept() {
        val plan = planDownloadedMediaCleanup(
            listOf(ref("vo", alice, "/v/x.jpg", viewOnce = true), ref("a", alice, "/v/x.jpg")),
            chatJid = null
        )
        assertEquals(emptyList<String>(), plan.messageIds)
        assertEquals(emptySet<String>(), plan.files)
    }

    @Test
    fun duplicatesInTheSameChatGoTogether() {
        val plan = planDownloadedMediaCleanup(
            listOf(ref("a", alice, "/v/same.jpg"), ref("b", alice, "/v/same.jpg")),
            chatJid = alice
        )
        assertEquals(listOf("a", "b"), plan.messageIds)
        assertEquals(setOf("/v/same.jpg"), plan.files)
    }
}
