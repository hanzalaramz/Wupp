package com.wa.beastclient.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every text people can read exists in each finished language, with the same placeholders. */
class TranslationCoverageTest {

    // A language still being translated joins this list once it's complete.
    private val languages = listOf("ar", "es", "fr", "it", "tr")

    private val resDir = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    private fun texts(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(resDir, "$folder/strings.xml"))
        return listOf("string", "plurals").flatMap { tag ->
            val nodes = doc.getElementsByTagName(tag)
            (0 until nodes.length).map { nodes.item(it) as Element }
        }.filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private fun placeholders(text: String) = Regex("""%\d+\$[.\d]*[a-zA-Z]""").findAll(text).map { it.value }.toSet()

    @Test
    fun noLanguageIsMissingText() {
        val english = texts("values").keys
        for (language in languages) {
            assertEquals("missing in values-$language", emptySet<String>(), english - texts("values-$language").keys)
        }
    }

    @Test
    fun translationsKeepThePlaceholders() {
        val english = texts("values")
        val wrong = languages.flatMap { language ->
            texts("values-$language").filter { (name, text) ->
                english[name]?.let { placeholders(it) != placeholders(text) } == true
            }.keys.map { "$language/$it" }
        }
        assertTrue("placeholders differ: $wrong", wrong.isEmpty())
    }
}
