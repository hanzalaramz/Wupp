package com.wa.beastclient.domain.settings

import com.wa.beastclient.domain.security.AppLockConfig
import com.wa.beastclient.domain.security.AppLockMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupPendingRulesTest {

    private val day = 24L * 60 * 60 * 1000

    @Test
    fun `pending entries expire after 14 days`() {
        val now = 100 * day
        assertFalse(SettingsBackupPendingRules.isExpired(now - 13 * day, now))
        assertTrue(SettingsBackupPendingRules.isExpired(now - 15 * day, now))
        // Entries without a valid timestamp are treated as expired.
        assertTrue(SettingsBackupPendingRules.isExpired(0L, now))
    }

    @Test
    fun `entries from another known account are dropped`() {
        assertTrue(SettingsBackupPendingRules.belongsToOtherAccount("15551234567", "15559999999"))
        assertFalse(SettingsBackupPendingRules.belongsToOtherAccount("15551234567", "15551234567"))
        assertFalse(SettingsBackupPendingRules.belongsToOtherAccount("", "15559999999"))
        assertFalse(SettingsBackupPendingRules.belongsToOtherAccount("15551234567", ""))
    }

    @Test
    fun `settings are re-keyed only when the row jid differs`() {
        assertFalse(SettingsBackupPendingRules.needsRekey("1@s.whatsapp.net", "1@s.whatsapp.net"))
        assertTrue(SettingsBackupPendingRules.needsRekey("99@lid", "1@s.whatsapp.net"))
    }

    @Test
    fun `alias pass only runs when a new one-to-one chat appeared`() {
        val seen = setOf("1@s.whatsapp.net", "2@lid")
        assertFalse(SettingsBackupPendingRules.shouldRunAliasPass(setOf("1@s.whatsapp.net"), seen, 5, 5))
        assertFalse(SettingsBackupPendingRules.shouldRunAliasPass(emptySet(), seen, 5, 5))
        assertTrue(SettingsBackupPendingRules.shouldRunAliasPass(setOf("1@s.whatsapp.net", "3@lid"), seen, 5, 5))
    }

    @Test
    fun `alias pass also runs on the first check and when the alias map changed`() {
        val seen = setOf("1@s.whatsapp.net")
        assertTrue(SettingsBackupPendingRules.shouldRunAliasPass(setOf("1@s.whatsapp.net"), seen, 5, null))
        assertTrue(SettingsBackupPendingRules.shouldRunAliasPass(setOf("1@s.whatsapp.net"), seen, 6, 5))
    }

    @Test
    fun `a newer entry is not removed by an older pass`() {
        assertTrue(SettingsBackupPendingRules.shouldRemove(1000L, 1000L))
        assertFalse(SettingsBackupPendingRules.shouldRemove(2000L, 1000L))
        assertFalse(SettingsBackupPendingRules.shouldRemove(null, 1000L))
    }

    @Test
    fun `only phone and lid jids count as one-to-one`() {
        assertTrue(SettingsBackupPendingRules.isDmJid("1@s.whatsapp.net"))
        assertTrue(SettingsBackupPendingRules.isDmJid("1@lid"))
        assertFalse(SettingsBackupPendingRules.isDmJid("1@g.us"))
        assertFalse(SettingsBackupPendingRules.isDmJid("1@newsletter"))
    }

    @Test
    fun `locked is not restored when the lock could not be opened again`() {
        assertTrue(SettingsBackupManager.canRestoreLocked(AppLockConfig(), deviceSecure = false))
        assertFalse(
            SettingsBackupManager.canRestoreLocked(
                AppLockConfig(mode = AppLockMode.CUSTOM_PIN, hasCustomPin = false), deviceSecure = true
            )
        )
        assertTrue(
            SettingsBackupManager.canRestoreLocked(
                AppLockConfig(mode = AppLockMode.CUSTOM_PIN, hasCustomPin = true), deviceSecure = false
            )
        )
        val deviceHide = AppLockConfig(mode = AppLockMode.DEVICE, hideLockedChatsBehindLock = true)
        assertFalse(SettingsBackupManager.canRestoreLocked(deviceHide, deviceSecure = false))
        assertTrue(SettingsBackupManager.canRestoreLocked(deviceHide, deviceSecure = true))
        assertTrue(
            SettingsBackupManager.canRestoreLocked(deviceHide.copy(hasSecretCode = true), deviceSecure = false)
        )
        assertTrue(
            SettingsBackupManager.canRestoreLocked(
                AppLockConfig(mode = AppLockMode.DEVICE, hideLockedChatsBehindLock = false), deviceSecure = false
            )
        )
    }
}
