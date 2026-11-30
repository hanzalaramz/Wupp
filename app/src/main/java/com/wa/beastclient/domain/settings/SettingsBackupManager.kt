package com.wa.beastclient.domain.settings

import com.wa.beastclient.BuildConfig
import com.wa.beastclient.domain.appearance.HomeAppearanceManager
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exports the current Wupp settings to JSON and imports them back.
 *
 * Everything here stays on the phone: no network calls, no WhatsApp server traffic.
 * Left out on purpose: app lock PIN / secret code, vault lock, wallpaper image paths,
 * imported font files, per-chat overrides, and accounts/session data.
 */
object SettingsBackupManager {

    data class ImportSummary(
        val appliedCount: Int,
        val languageChanged: Boolean
    )

    fun exportJson(nowMs: Long = System.currentTimeMillis()): String =
        SettingsBackupFormat.build(
            settings = StealthMatrixManager.exportPortableSettings(),
            homeLayout = HomeAppearanceManager.exportPortable(),
            appVersion = BuildConfig.VERSION_NAME,
            exportedAtMs = nowMs
        )

    fun suggestedFileName(nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMs))
        return "wupp-settings-$stamp.json"
    }

    /** Checks the JSON without changing anything. */
    internal fun preview(raw: String): SettingsBackupParseResult = SettingsBackupFormat.parse(raw)

    /** Applies an already-checked backup. */
    internal fun apply(backup: SettingsBackupParseResult.Success): ImportSummary {
        val languageBefore = StealthMatrixManager.config.value.appLanguage
        val appliedSettings = StealthMatrixManager.importPortableSettings(backup.settings)
        val appliedLayout = HomeAppearanceManager.importPortable(backup.homeLayout)
        val languageAfter = StealthMatrixManager.config.value.appLanguage
        return ImportSummary(
            appliedCount = appliedSettings + appliedLayout,
            languageChanged = languageBefore != languageAfter
        )
    }
}
