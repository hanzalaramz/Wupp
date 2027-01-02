package com.wa.beastclient.core.service

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.wa.beastclient.R
import com.wa.beastclient.data.db.WaDao
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn

/** WhatsApp hides one-time codes from linked devices. Wupp dropped the notice, so nothing showed at all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CodeOnPhoneNoticeTest {
    private val shop = "15550100002@s.whatsapp.net"
    private lateinit var app: Application
    private lateinit var service: WaRealtimeService
    private lateinit var dao: WaDao

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WaUiDatabase.closeAndResetInstance()
        AccountManager.init(app)
        dao = WaUiDatabase.getInstance(app).waDao()
        service = Robolectric.buildService(WaRealtimeService::class.java).get()
        WaRealtimeService::class.java.getDeclaredField("dao").apply { isAccessible = true }.set(service, dao)
    }

    @After
    fun tearDown() = WaUiDatabase.closeAndResetInstance()

    /** The path a message from the bridge takes. */
    private suspend fun arrive(id: String, type: String) {
        val dispatch = WaRealtimeService::class.java.getDeclaredMethod(
            "dispatchEvent", String::class.java, JSONObject::class.java, Continuation::class.java
        ).apply { isAccessible = true }
        val json = JSONObject()
            .put("id", id).put("chatJid", shop).put("senderJid", shop).put("senderName", "Shop")
            .put("timestamp", System.currentTimeMillis()).put("body", "").put("msgType", type)
        suspendCoroutineUninterceptedOrReturn<Any?> { dispatch.invoke(service, "MESSAGE_UPSERT", json, it) }
    }

    @Test
    fun aHiddenCodeShowsInTheChatTheListAndANotification() = runBlocking {
        val notice = app.getString(R.string.code_on_phone_note)
        arrive("C1", MSG_TYPE_CODE_ON_PHONE)

        val saved = dao.getMessage("C1")
        assertEquals(notice, saved?.body)
        assertEquals(MSG_TYPE_CODE_ON_PHONE, saved?.msgType)
        val chat = dao.getChat(shop)
        assertNotNull(chat)
        assertEquals(1, chat!!.unreadCount)
        assertEquals(notice, chat.lastMessagePreview)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
            .mapNotNull { it.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }
        assertTrue("notifications: $shown", shown.any { notice in it })

        // The same notice again is not a second message.
        arrive("C1", MSG_TYPE_CODE_ON_PHONE)
        assertEquals(1, dao.getChat(shop)!!.unreadCount)
    }

    @Test
    fun otherUnknownMessagesStillStayHidden() = runBlocking {
        arrive("U1", "UNKNOWN")
        assertNull(dao.getMessage("U1"))
    }
}
