package com.wa.beastclient.samples

import android.content.ContentProvider
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.wa.beastclient.domain.accounts.AccountManager
import com.wa.beastclient.core.calling.FullScreenCallAccess
import com.wa.beastclient.core.service.WaRealtimeService
import com.wa.beastclient.core.update.WuppUpdater
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.beastclient.ui.components.PREF_TELEGRAM_COMMUNITY_PROMPTED
import com.wa.beastclient.ui.components.PREF_TELEGRAM_SETTINGS_HIGHLIGHT_DONE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Lets the recording in `baselineprofile/` use Wupp without a WhatsApp account. Only the builds
 * used for that have this file; the released app doesn't.
 *
 * `adb shell content call --uri content://com.wupp.app.samples --method fill`
 */
class SampleChatsProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context).applicationContext
        val engine = ComponentName(app, WaRealtimeService::class.java)
        val found = app.packageManager.getServiceInfo(engine, PackageManager.MATCH_DISABLED_COMPONENTS)
        check(!found.enabled) { "The engine must be switched off in this build" }
        runBlocking(Dispatchers.IO) {
            val dao = WaUiDatabase.getInstance(app).waDao()
            when (method) {
                "fill" -> {
                    skipSetup(app)
                    SampleChats(app, dao).fill()
                }
                "message" -> SampleChats(app, dao).receiveOne()
                else -> error("Unknown method $method")
            }
        }
        return Bundle().apply { putString("done", method) }
    }

    /** As if the phone had been linked a while ago and every first-run question was answered. */
    private fun skipSetup(app: Context) {
        app.getSharedPreferences("wupp_setup_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("setup_completed_v1", true)
            .putBoolean("official_call_coexistence_prompted_v2", true)
            .putBoolean(PREF_TELEGRAM_COMMUNITY_PROMPTED, true)
            .putBoolean(PREF_TELEGRAM_SETTINGS_HIGHLIGHT_DONE, true)
            .commit()
        FullScreenCallAccess.dismissPrompt(app)
        WuppUpdater.setPromptEnabled(app, false)
        AccountManager.updateActiveIdentity(app, SampleChats.ME, "Me")
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0
}
