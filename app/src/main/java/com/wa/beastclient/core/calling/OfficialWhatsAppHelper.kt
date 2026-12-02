package com.wa.beastclient.core.calling

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.wa.beastclient.domain.stealth.AntiCallMode

internal object OfficialWhatsAppHelper {
    private val OFFICIAL_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** Returns the installed official WhatsApp (or Business) package name, or null if absent. */
    fun findInstalledPackage(context: Context): String? {
        val pm = context.packageManager
        return OFFICIAL_PACKAGES.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    /**
     * Opens [chatJid] in the installed official WhatsApp: straight to the chat for a one-to-one
     * chat with a phone number, otherwise just the app (groups and @lid chats can't be linked to).
     * Returns false when no official WhatsApp is installed or it couldn't be opened.
     */
    fun openChat(context: Context, chatJid: String): Boolean {
        val pkg = findInstalledPackage(context) ?: return false
        val newTask = { intent: Intent -> if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); intent }
        val digits = chatLinkDigits(chatJid)
        if (digits != null) {
            val opened = runCatching {
                context.startActivity(
                    newTask(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).setPackage(pkg))
                )
                true
            }.getOrDefault(false)
            if (opened) return true
        }
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching {
            context.startActivity(newTask(launch))
            true
        }.getOrDefault(false)
    }

    /** Phone digits for a one-to-one chat JID, or null for groups, channels and @lid chats. */
    internal fun chatLinkDigits(chatJid: String): String? {
        val jid = chatJid.trim()
        if (!jid.endsWith("@s.whatsapp.net")) return null
        val digits = jid.substringBefore("@").substringBefore(":").filter { it.isDigit() }
        return digits.takeIf { it.length in 6..15 }
    }

    /**
     * Opens Android's Notification settings directly for the installed official WhatsApp package,
     * falling back to App Details if a device OEM restricts notification deep links.
     */
    fun openNotificationSettings(context: Context, packageName: String): Boolean {
        val notifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedNotif = runCatching {
            context.startActivity(notifIntent)
            true
        }.getOrDefault(false)
        if (launchedNotif) return true

        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(detailsIntent)
            true
        }.getOrDefault(false)
    }
}

internal enum class IncomingCallPolicyAction {
    ALLOW,
    SILENCE,
    REJECT
}

/** Resolves whether an incoming call rings normally, stays silenced locally, or is auto-declined. */
internal fun resolveIncomingAntiCallAction(
    antiCallMode: AntiCallMode,
    isSavedContact: Boolean
): IncomingCallPolicyAction = when (antiCallMode) {
    AntiCallMode.OFF -> IncomingCallPolicyAction.ALLOW
    AntiCallMode.SILENCE_UNSAVED ->
        if (isSavedContact) IncomingCallPolicyAction.ALLOW else IncomingCallPolicyAction.SILENCE
    AntiCallMode.SILENCE_ALL -> IncomingCallPolicyAction.SILENCE
    AntiCallMode.REJECT_ALL -> IncomingCallPolicyAction.REJECT
    AntiCallMode.REJECT_UNSAVED ->
        if (isSavedContact) IncomingCallPolicyAction.ALLOW else IncomingCallPolicyAction.REJECT
}

/**
 * Pure policy check for whether Wupp should ring and show its incoming-call popup locally.
 * Suppression is strictly local so VoIP signaling never sends premature reject stanzas.
 */
internal fun shouldRingLocallyForIncomingCall(
    suppressWhenOfficialInstalled: Boolean,
    officialAppInstalled: Boolean
): Boolean = !(suppressWhenOfficialInstalled && officialAppInstalled)

/**
 * Shows the one-time coexistence setup dialog only after setup + login complete, when an
 * official WhatsApp app is installed on the device and the user has not resolved or dismissed it.
 */
internal fun shouldPromptOfficialCallCoexistence(
    setupDone: Boolean,
    isLoggedIn: Boolean,
    isAppLocked: Boolean,
    alreadyPrompted: Boolean,
    officialAppInstalled: Boolean,
    officialMuteConfirmed: Boolean,
    suppressWhenOfficialInstalled: Boolean
): Boolean = setupDone &&
    isLoggedIn &&
    !isAppLocked &&
    !alreadyPrompted &&
    officialAppInstalled &&
    !officialMuteConfirmed &&
    !suppressWhenOfficialInstalled
