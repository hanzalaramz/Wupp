package com.wa.beastclient.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object LocaleHelper {
    private const val PREFS_NAME = "wa_stealth_prefs"
    private const val KEY_APP_LANGUAGE = "app_language"

    const val LANG_SYSTEM = "system"
    const val LANG_EN = "en"
    const val LANG_TR = "tr"
    const val LANG_ES = "es"
    const val LANG_FR = "fr"
    const val LANG_IT = "it"
    const val LANG_DE = "de"
    const val LANG_AR = "ar"

    /** Languages the in-app picker offers, besides following the system. */
    val SUPPORTED_LANGUAGES = setOf(LANG_EN, LANG_TR, LANG_ES, LANG_FR, LANG_IT, LANG_DE, LANG_AR)

    /**
     * App language lives in one app-wide place. It used to be read from the first account's
     * settings only, so anyone on a second account lost their language on every restart.
     */
    private const val GLOBAL_PREFS = "wupp_app_locale"

    fun getSavedLanguage(context: Context): String {
        storedGlobalLanguage(context)?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_APP_LANGUAGE, LANG_SYSTEM) ?: LANG_SYSTEM
    }

    fun storedGlobalLanguage(context: Context): String? =
        context.getSharedPreferences(GLOBAL_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_APP_LANGUAGE, null)
            ?.takeIf { it == LANG_SYSTEM || it in SUPPORTED_LANGUAGES }

    fun saveGlobalLanguage(context: Context, language: String) {
        val clean = if (language in SUPPORTED_LANGUAGES) language else LANG_SYSTEM
        context.getSharedPreferences(GLOBAL_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_APP_LANGUAGE, clean).apply()
    }

    fun wrapContext(base: Context): Context {
        val lang = getSavedLanguage(base)
        if (lang == LANG_SYSTEM || lang.isBlank()) return base
        val targetLocale = Locale.forLanguageTag(lang)
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(targetLocale))
        } else {
            @Suppress("DEPRECATION")
            config.locale = targetLocale
        }
        return base.createConfigurationContext(config)
    }
}
