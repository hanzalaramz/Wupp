package com.wa.beastclient.ui

import com.wa.beastclient.data.db.ChatEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchivedScopeTest {

    private val dm = ChatEntity(jid = "alice@s.whatsapp.net", name = "Alice", isArchived = true, lastMessagePreview = "hi")
    private val group = ChatEntity(jid = "team@g.us", name = "Team", isGroup = true, isArchived = true, lastMessagePreview = "yo")
    private val threads = listOf(dm, group)

    @Test
    fun `combined tabs always show every archived thread`() {
        assertNull(resolveArchivedGroupFilter(separateGroupsAndChats = false, requested = true))
        assertNull(resolveArchivedGroupFilter(separateGroupsAndChats = false, requested = false))
        assertEquals(threads, archivedThreadsFor(threads, resolveArchivedGroupFilter(false, true)))
    }

    @Test
    fun `separate tabs split archived chats and groups`() {
        assertEquals(listOf(dm), archivedThreadsFor(threads, resolveArchivedGroupFilter(true, false)))
        assertEquals(listOf(group), archivedThreadsFor(threads, resolveArchivedGroupFilter(true, true)))
    }

    @Test
    fun `opening from a non-chat tab with separate tabs shows everything`() {
        assertEquals(threads, archivedThreadsFor(threads, resolveArchivedGroupFilter(true, null)))
    }
}
