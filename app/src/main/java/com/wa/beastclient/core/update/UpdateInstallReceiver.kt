package com.wa.beastclient.core.update

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Receives commit status callbacks from Android's [PackageInstaller.Session]
 * so system install confirmation dialogs launch cleanly and errors surface clearly.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }.onFailure { err ->
                        WuppUpdater.onPackageInstallFailed(
                            err.message ?: appString(R.string.update_install_receiver_unable_to_open_android_system_installer)
                        )
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                WuppUpdater.onPackageInstallSucceeded()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                WuppUpdater.onPackageInstallCancelled()
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                WuppUpdater.onPackageInstallFailed(
                    appString(R.string.update_install_receiver_app_signature_conflict_uninstall_your_current)
                )
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                WuppUpdater.onPackageInstallFailed(
                    appString(R.string.update_install_receiver_this_apk_is_incompatible_with_your)
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                WuppUpdater.onPackageInstallFailed(
                    appString(R.string.update_install_receiver_not_enough_free_storage_space_to)
                )
            }
            // Play Protect (or another verifier) refused the install. Explain how to get past the
            // warning instead of showing a raw installer error.
            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                WuppUpdater.onPackageInstallFailed(
                    appString(R.string.update_install_receiver_blocked_by_play_protect)
                )
            }
            else -> {
                if (status != Int.MIN_VALUE) {
                    WuppUpdater.onPackageInstallFailed(
                        statusMessage.ifBlank { appString(R.string.update_install_receiver_package_installer_failed_code_try_external, status) }
                    )
                }
            }
        }
    }
}
