package com.wa.beastclient.domain.settings

import com.wa.beastclient.domain.appearance.HomeAppearanceConfig
import com.wa.beastclient.domain.appearance.homeAppearanceFromMap
import com.wa.beastclient.domain.appearance.homeAppearanceToMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackupFormatTest {

    private fun buildSample(): String = SettingsBackupFormat.build(
        settings = mapOf(
            "ghost_presence" to true,
            "chat_font_scale" to 1.1f,
            "bubble_corner_radius_dp" to 18,
            "custom_outgoing_bubble_argb" to 4278190335L,
            "app_theme_mode" to "dark"
        ),
        homeLayout = mapOf("layoutPreset" to "compact", "avatarSizeDp" to "44"),
        appVersion = "0.4.2",
        exportedAtMs = 0L
    )

    @Test
    fun `export then parse keeps every value and its type`() {
        val result = SettingsBackupFormat.parse(buildSample())
        assertTrue(result is SettingsBackupParseResult.Success)
        result as SettingsBackupParseResult.Success

        assertEquals(true, result.settings["ghost_presence"])
        assertEquals(18L, result.settings["bubble_corner_radius_dp"])
        assertEquals(4278190335L, result.settings["custom_outgoing_bubble_argb"])
        assertEquals(1.1, (result.settings["chat_font_scale"] as Number).toDouble(), 0.0001)
        assertEquals("dark", result.settings["app_theme_mode"])
        assertEquals(mapOf("layoutPreset" to "compact", "avatarSizeDp" to "44"), result.homeLayout)
        assertEquals("0.4.2", result.appVersion)
        assertEquals("1970-01-01T00:00:00Z", result.exportedAt)
        assertEquals(7, result.totalCount)
    }

    @Test
    fun `rejects empty, broken and foreign JSON`() {
        listOf("", "   ", "not json", "[1,2,3]", "{\"settings\":{\"a\":true}}", "{\"format\":\"other\",\"formatVersion\":1}")
            .forEach { input ->
                assertTrue("should reject: $input", SettingsBackupFormat.parse(input) is SettingsBackupParseResult.Failure)
            }
    }

    @Test
    fun `rejects files from a newer format version`() {
        val newer = """{"format":"wupp-settings","formatVersion":99,"settings":{"ghost_presence":true}}"""
        val result = SettingsBackupFormat.parse(newer)
        assertTrue(result is SettingsBackupParseResult.Failure)
        assertTrue((result as SettingsBackupParseResult.Failure).message.contains("newer"))
    }

    @Test
    fun `rejects a file with no settings in it`() {
        val empty = """{"format":"wupp-settings","formatVersion":1,"settings":{},"homeLayout":{}}"""
        assertTrue(SettingsBackupFormat.parse(empty) is SettingsBackupParseResult.Failure)
    }

    @Test
    fun `skips nested objects, arrays and nulls instead of failing`() {
        val mixed = """
            {"format":"wupp-settings","formatVersion":1,
             "settings":{"ghost_presence":false,"weird":{"x":1},"list":[1],"nothing":null},
             "extraTopLevelField":"ignored"}
        """.trimIndent()
        val result = SettingsBackupFormat.parse(mixed) as SettingsBackupParseResult.Success
        assertEquals(mapOf<String, Any>("ghost_presence" to false), result.settings)
    }

    @Test
    fun `rejects input larger than the size limit`() {
        val huge = "{\"format\":\"wupp-settings\",\"formatVersion\":1,\"settings\":{\"a\":\"" +
            "x".repeat(SettingsBackupFormat.MAX_INPUT_CHARS) + "\"}}"
        assertTrue(SettingsBackupFormat.parse(huge) is SettingsBackupParseResult.Failure)
    }

    @Test
    fun `home layout survives a map round trip`() {
        val original = HomeAppearanceConfig(avatarSizeDp = 50, showRowDividers = false, reducedMotion = true)
        val restored = homeAppearanceFromMap(homeAppearanceToMap(original))
        assertEquals(homeAppearanceToMap(original), homeAppearanceToMap(restored))
    }

    @Test
    fun `home layout clamps out of range imported values`() {
        val restored = homeAppearanceFromMap(mapOf("avatarSizeDp" to "999", "titleScale" to "abc"))
        assertEquals(58, restored.avatarSizeDp)
    }
}
