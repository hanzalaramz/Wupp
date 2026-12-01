package com.wa.beastclient.core.i18n

import android.content.Context
import android.content.res.Resources
import androidx.annotation.StringRes
import com.wa.beastclient.R
import com.wa.beastclient.ui.theme.LocaleHelper
import java.io.File

/**
 * Looks up translated text from anywhere: composables, view models, services
 * and notification code.
 *
 * The application context is wrapped with the language picked at process
 * start, so it goes stale after the user changes App Language. This keeps the
 * raw base context and re-wraps it whenever the chosen language (or the system
 * language) changes.
 */
object AppStrings {
    @Volatile private var baseContext: Context? = null
    @Volatile private var cached: Pair<String, Context>? = null

    fun init(base: Context) {
        baseContext = base
        cached = null
    }

    fun localizedContext(): Context? {
        val base = baseContext ?: return null
        val key = LocaleHelper.getSavedLanguage(base) + "|" +
            Resources.getSystem().configuration.locales.toLanguageTags()
        cached?.let { (k, ctx) -> if (k == key) return ctx }
        val ctx = LocaleHelper.wrapContext(base)
        cached = key to ctx
        return ctx
    }

    fun get(@StringRes id: Int, vararg args: Any?): String {
        val ctx = localizedContext() ?: return JvmFallback.get(id, *args)
        return if (args.isEmpty()) ctx.getString(id) else ctx.getString(id, *args)
    }

    /**
     * Plain JVM unit tests have no Android context or resources. There we read
     * the English text straight from values/strings.xml so code under test
     * still returns real strings. The app itself never reaches this path.
     */
    private object JvmFallback {
        private val english: Map<String, String> by lazy { load() }
        private val names: Map<Int, String> by lazy {
            R.string::class.java.fields.associate { it.getInt(null) to it.name }
        }

        fun get(id: Int, vararg args: Any?): String {
            val raw = names[id]?.let { english[it] } ?: return ""
            return if (args.isEmpty()) raw else String.format(raw, *args)
        }

        private fun load(): Map<String, String> {
            val file = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml")
                .map(::File).firstOrNull { it.isFile } ?: return emptyMap()
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                .newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val out = HashMap<String, String>(nodes.length)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                val raw = el.textContent.let { if (it.length > 1 && it.startsWith("\"") && it.endsWith("\"")) it.substring(1, it.length - 1) else it }
                out[el.getAttribute("name")] = unescape(raw)
            }
            return out
        }

        private fun unescape(s: String): String {
            val sb = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (val n = s[i + 1]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        else -> sb.append(n)
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }
    }
}

/** Translated string for [id], formatted with [args] when given. */
fun appString(@StringRes id: Int, vararg args: Any?): String = AppStrings.get(id, *args)
