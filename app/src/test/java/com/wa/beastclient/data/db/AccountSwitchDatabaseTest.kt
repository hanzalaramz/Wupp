package com.wa.beastclient.data.db

import android.app.Application
import com.wa.beastclient.core.service.BusinessInfo
import com.wa.beastclient.core.service.BusinessInfoStore
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Switching accounts closed the old account's database under the lists still showing it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AccountSwitchDatabaseTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        WaUiDatabase.closeAndResetInstance()
        AccountManager.init(app)
        AccountManager.setActiveAccount(app, AccountManager.DEFAULT_ACCOUNT_ID)
    }

    @After
    fun tearDown() {
        AccountManager.setActiveAccount(app, AccountManager.DEFAULT_ACCOUNT_ID)
        AccountManager.accounts.value.forEach { AccountManager.removeInactiveAccount(app, it.id) }
        WaUiDatabase.closeAndResetInstance()
    }

    private fun dao() = WaUiDatabase.getInstance(app).waDao()

    private suspend fun addChat(dao: WaDao, jid: String) = dao.upsertChat(ChatEntity(jid = jid, name = jid))

    @Test
    fun aLiveListSurvivesARealAccountSwitch() = runBlocking {
        val other = AccountManager.createAccount(app, "Work")
        val oldDao = dao()
        addChat(oldDao, "1@s.whatsapp.net")

        val crash = CompletableDeferred<Throwable>()
        val seen = MutableStateFlow(0)
        val screen = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t -> crash.complete(t) })
        screen.launch { oldDao.observeChatList().collect { seen.value = it.size } }
        withTimeout(5_000) { seen.first { it == 1 } }

        assertTrue(WaRealtimeService.switchActiveAccount(app, other.id).isSuccess)
        assertEquals(other.id, AccountManager.activeAccountId.value)

        // Work from before the switch finishes, in the account it belongs to.
        addChat(oldDao, "2@s.whatsapp.net")
        withTimeout(5_000) { seen.first { it == 2 } }
        assertTrue("the list crashed", !crash.isCompleted)
        assertNull(dao().getChat("2@s.whatsapp.net"))
        screen.cancel()

        // Switching back finds the same open database, not a second one on the same file.
        assertTrue(WaRealtimeService.switchActiveAccount(app, AccountManager.DEFAULT_ACCOUNT_ID).isSuccess)
        assertNotNull(dao().getChat("2@s.whatsapp.net"))
        assertSame(oldDao, dao())
    }

    @Test
    fun askingForTheDatabaseMidSwitchNeverMixesAccounts() = runBlocking {
        val other = AccountManager.createAccount(app, "Work")
        addChat(dao(), "1@s.whatsapp.net")
        AccountManager.setActiveAccount(app, other.id)
        assertNull("the new account showed the old one's chat", dao().getChat("1@s.whatsapp.net"))
    }

    @Test
    fun aNewAccountWithAReusedIdStartsEmpty() = runBlocking {
        val first = AccountManager.createAccount(app, "Work")
        AccountManager.setActiveAccount(app, first.id)
        val firstDao = dao()
        addChat(firstDao, "1@s.whatsapp.net")
        AccountManager.setActiveAccount(app, AccountManager.DEFAULT_ACCOUNT_ID)
        assertTrue(AccountManager.removeInactiveAccount(app, first.id))

        val second = AccountManager.createAccount(app, "Shop")
        assertEquals(first.id, second.id)
        AccountManager.setActiveAccount(app, second.id)
        assertNotSame(firstDao, dao())
        assertNull(dao().getChat("1@s.whatsapp.net"))
    }

    @Test
    fun aBusinessThatStoppedBeingOneIsForgottenUnderBothNumbers() {
        val shop = BusinessInfo(verified = true, callable = false)
        BusinessInfoStore.remember("1@s.whatsapp.net", shop)
        BusinessInfoStore.remember("2@lid", shop)
        BusinessInfoStore.remember("3@lid", shop)
        val before = BusinessInfoStore.changes.value
        BusinessInfoStore.onChanged("1@s.whatsapp.net", "1@s.whatsapp.net", "2@lid")
        assertNull(BusinessInfoStore.cached("1@s.whatsapp.net"))
        assertNull(BusinessInfoStore.cached("2@lid"))
        assertEquals(shop, BusinessInfoStore.cached("3@lid"))
        assertEquals("open chats read it again", before + 1, BusinessInfoStore.changes.value)
        BusinessInfoStore.remember("3@lid", null)
    }
}
