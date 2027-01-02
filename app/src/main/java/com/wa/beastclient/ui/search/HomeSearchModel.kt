package com.wa.beastclient.ui.search

import com.wa.beastclient.data.db.ChatEntity
import com.wa.beastclient.data.db.ContactEntity
import com.wa.beastclient.data.db.MessageEntity
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.domain.contacts.ParticipantDisplayResolver
import com.wa.beastclient.ui.inheritCommunityAvatars
import com.wa.beastclient.ui.searchContactsWithoutChat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** What a search found. [request] says which one these results belong to. */
data class HomeSearchResults(
    val request: SearchRequest = SearchRequest(),
    val chats: List<ChatEntity> = emptyList(),
    val contacts: List<ContactEntity> = emptyList(),
    val messages: List<MessageEntity> = emptyList(),
    /** More messages can be loaded with [HomeSearchModel.loadMore]. */
    val hasMore: Boolean = false,
    /** The messages shown are still the ones for what was typed a moment ago. */
    val searching: Boolean = false
) {
    val isEmpty: Boolean get() = chats.isEmpty() && contacts.isEmpty() && messages.isEmpty()
}

/**
 * The search page that opens from the Chats search bar. Everything is looked up in the phone's own
 * database; nothing is asked from WhatsApp.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeSearchModel(
    scope: CoroutineScope,
    private val dao: () -> WaDao,
    allChats: Flow<List<ChatEntity>>,
    contacts: Flow<List<ContactEntity>>,
    private val hiddenLockedJids: Flow<Set<String>>,
    lidToPn: Flow<Map<String, String>>,
    recentJids: Flow<List<String>>
) {
    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    private val _request = MutableStateFlow(SearchRequest())
    val request: StateFlow<SearchRequest> = _request.asStateFlow()

    private class Found(val request: SearchRequest, val messages: List<MessageEntity>, val hasMore: Boolean)

    private val more = Channel<Unit>(Channel.CONFLATED)

    /** What was found last. The page stops looking while a chat covers it, and looks again after. */
    @Volatile
    private var lastFound: Found? = null

    /** Each new request drops the one before it, so a slow older search can't land on top of it. */
    private val found: Flow<Found> = _request.transformLatest { req ->
        if (!req.looksThroughMessages()) {
            lastFound = null
            emit(Found(req, emptyList(), hasMore = false))
            return@transformLatest
        }
        // Coming back to the same search loads as much as there was, so the list keeps its place.
        val before = lastFound?.takeIf { it.request == req }?.messages?.size ?: 0
        var limit = maxOf(before, PAGE_SIZE)
        if (req.query.isNotBlank() && before == 0) delay(TYPING_PAUSE_MS)
        more.tryReceive()
        val all = LinkedHashMap<String, MessageEntity>()
        var offset = 0
        while (true) {
            val page = runCatching { loadPage(req, offset, limit) }.getOrElse {
                if (it is kotlinx.coroutines.CancellationException) throw it
                emptyList()
            }
            offset += page.size
            page.forEach { all.putIfAbsent(it.id, it) }
            val hasMore = page.size == limit
            limit = PAGE_SIZE
            emit(Found(req, all.values.toList(), hasMore).also { lastFound = it })
            if (!hasMore) break
            more.receive()
        }
    }.flowOn(Dispatchers.IO)

    private val contactsByJid = contacts.map { list ->
        list to list.associateBy { ParticipantDisplayResolver.stripDevice(it.jid) }
    }

    /** Chats and contacts follow every letter; messages a short pause later. */
    private val people = combine(_request, allChats, contactsByJid, hiddenLockedJids, lidToPn) { req, chats, (list, byJid), hidden, lids ->
        val matches = searchHomeChats(inheritCommunityAvatars(chats), req, hidden, byJid, lids)
        val others = if (req.filter != null || req.query.isBlank()) emptyList() else {
            val known = HashSet<String>(chats.size * 2)
            chats.forEach { c ->
                known += c.jid
                lids[c.jid]?.let { known += it }
            }
            searchContactsWithoutChat(list.filter { lids[it.jid] !in known }, known, req.query, limit = MAX_CONTACTS)
        }
        Triple(req, matches, others)
    }

    val results: StateFlow<HomeSearchResults> = combine(people, found, hiddenLockedJids) { (req, chats, others), hits, hidden ->
        // Results of another filter would be drawn the wrong way; older words are fine for a moment.
        val current = hits.request == req
        val usable = current || (hits.request.filter == req.filter && req.looksThroughMessages())
        HomeSearchResults(
            request = req,
            chats = chats,
            contacts = others,
            messages = when {
                !usable -> emptyList()
                hidden.isEmpty() -> hits.messages
                else -> hits.messages.filterNot { isHiddenChat(it.chatJid, hidden) }
            },
            hasMore = current && hits.hasMore,
            searching = !current
        )
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), HomeSearchResults())

    /** "Recent searches": chats only, and never a locked one, also while locked chats are showing. */
    val recents: StateFlow<List<ChatEntity>> = combine(recentJids, allChats, contacts) { jids, chats, people ->
        if (jids.isEmpty()) return@combine emptyList()
        val byJid = inheritCommunityAvatars(chats).associateBy { it.jid }
        val people2 = people.associateBy { it.jid }
        jids.mapNotNull { jid ->
            byJid[jid]?.takeIf { !it.isLocked }
                ?: people2[jid]?.takeIf { jid !in byJid }?.let { ChatEntity(jid = it.jid, name = it.name, avatarPath = it.avatarPath) }
        }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), emptyList())

    fun open() {
        _isOpen.value = true
    }

    /** Starts the page closing. What was typed stays until [reset], so it doesn't blink away first. */
    fun close() {
        _isOpen.value = false
    }

    fun reset() {
        _request.value = SearchRequest()
    }

    fun setQuery(query: String) {
        _request.value = _request.value.copy(query = query)
    }

    fun setFilter(filter: SearchFilter?) {
        _request.value = _request.value.copy(filter = filter)
    }

    fun loadMore() {
        more.trySend(Unit)
    }

    private suspend fun loadPage(req: SearchRequest, offset: Int, limit: Int): List<MessageEntity> {
        val types = req.filter?.types.orEmpty()
        val links = req.filter == SearchFilter.LINKS
        if (req.query.isBlank()) {
            // A link always starts with one of these words, and the word index finds them fast.
            return if (links) {
                dao().searchMessagesPage("http", "https", "www", true, types, true, limit, offset)
            } else {
                dao().messagesOfTypesPage(types, limit, offset)
            }
        }
        val fts = buildFtsQuery(req.query) ?: return emptyList()
        return dao().searchMessagesPage(
            fts.asTyped, fts.lower, fts.title,
            anyType = types.isEmpty(), types = types, linksOnly = links,
            limit = limit, offset = offset
        )
    }

    private fun SearchRequest.looksThroughMessages(): Boolean = when (filter) {
        SearchFilter.UNREAD -> false
        null -> buildFtsQuery(query) != null
        else -> query.isBlank() || buildFtsQuery(query) != null
    }

    internal companion object {
        const val PAGE_SIZE = 60
        const val TYPING_PAUSE_MS = 120L
        private const val MAX_CONTACTS = 30
        internal const val STOP_AFTER_MS = 5_000L
    }
}
