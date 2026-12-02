package com.wa.beastclient.core.links

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * WhatsApp's domains can't be verified for Wupp, so Android 12+ won't open them here until the
 * user ticks them under "Open by default". Jump straight to that page (app info on older phones).
 */
fun openLinkDefaultsSettings(context: Context) {
    val pkg = Uri.parse("package:${context.packageName}")
    val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkg)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
    for (intent in listOf(primary, fallback)) {
        val ok = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (ok) return
    }
}

/**
 * How many of Wupp's WhatsApp link hosts Android will open in Wupp, or -1 when the phone can't
 * tell (Android 11 and older). Local check only, nothing is sent anywhere.
 */
fun enabledLinkHostCount(context: Context): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return -1
    return runCatching {
        val manager = context.getSystemService(android.content.pm.verify.domain.DomainVerificationManager::class.java)
            ?: return -1
        val state = manager.getDomainVerificationUserState(context.packageName) ?: return -1
        state.hostToStateMap.count { (host, value) ->
            host in WhatsAppLinks.HOSTS &&
                value != android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_NONE
        }
    }.getOrDefault(-1)
}
