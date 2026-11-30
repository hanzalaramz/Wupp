package com.wa.beastclient.domain.settings

import com.wa.beastclient.domain.appearance.HomeAppearanceConfig
import com.wa.beastclient.domain.appearance.homeAppearanceFromMap
import com.wa.beastclient.domain.appearance.homeAppearanceToMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private val sampleChats = mapOf(
        "15557654321@s.whatsapp.net" to ChatBackupEntry(
            favorite = true,
            locked = true,
            archiveOverride = -1,
            readReceipts = false,
            playedReceipts = true,
            presence = false,
            autoDownload = 3,
            gallery = "hidden"
        ),
        "120363000000000000@g.us" to ChatBackupEntry(archiveOverride = 1, gallery = "visible")
    )

    private fun buildV2(account: String = "15551234567", chats: Map<String, ChatBackupEntry> = sampleChats) =
        SettingsBackupFormat.build(
            settings = mapOf("ghost_presence" to true),
            homeLayout = mapOf("layoutPreset" to "compact"),
            appVersion = "0.5.0",
            exportedAtMs = 0L,
            account = account,
            chats = chats
        )

    @Test
    fun `v2 export then parse keeps account and chats`() {
        val result = SettingsBackupFormat.parse(buildV2()) as SettingsBackupParseResult.Success
        assertEquals("15551234567", result.account)
        assertEquals(sampleChats, result.chats)
        assertEquals(2, result.chats.size)
        // First chat: favorite, locked, archive, privacy (as one), auto download, gallery.
        assertEquals(6, result.chats.getValue("15557654321@s.whatsapp.net").settingCount)
        assertEquals(8, result.chatSettingCount)
        assertTrue(buildV2().contains("\"formatVersion\": 2"))
    }

    @Test
    fun `account is written as the user part only`() {
        assertEquals("15551234567", SettingsBackupFormat.accountUser("15551234567:12@s.whatsapp.net"))
        assertEquals("15551234567", SettingsBackupFormat.accountUser(" 15551234567@s.whatsapp.net "))
        assertEquals("", SettingsBackupFormat.accountUser("not-a-number@s.whatsapp.net"))
        assertEquals("", SettingsBackupFormat.accountUser(""))
    }

    @Test
    fun `v1 files still parse and have no chats`() {
        val v1 = """{"format":"wupp-settings","formatVersion":1,"appVersion":"0.4.2",
            "settings":{"ghost_presence":true},"homeLayout":{"layoutPreset":"compact"}}"""
        val result = SettingsBackupFormat.parse(v1) as SettingsBackupParseResult.Success
        assertTrue(result.chats.isEmpty())
        assertEquals("", result.account)
        assertEquals(2, result.totalCount)
        assertEquals(0, result.chatSettingCount)
    }

    @Test
    fun `invalid chat entries are dropped and valid ones survive`() {
        val json = """
            {"format":"wupp-settings","formatVersion":2,"settings":{"ghost_presence":true},
             "chats":{
               "good@s.whatsapp.net":{"favorite":true,"archiveOverride":1,"autoDownload":15,"gallery":"visible"},
               "":{"favorite":true},
               "no-at-sign":{"favorite":true},
               "has space@s.whatsapp.net":{"favorite":true},
               "notanobject@s.whatsapp.net":"yes",
               "empty@s.whatsapp.net":{},
               "badvalues@s.whatsapp.net":{"favorite":"true","locked":1,"archiveOverride":0,"autoDownload":99,"gallery":"maybe"},
               "partial@s.whatsapp.net":{"favorite":false,"archiveOverride":7,"autoDownload":-1,"readReceipts":true}
             }}
        """.trimIndent()
        val result = SettingsBackupFormat.parse(json) as SettingsBackupParseResult.Success
        assertEquals(setOf("good@s.whatsapp.net", "partial@s.whatsapp.net"), result.chats.keys)
        assertEquals(
            ChatBackupEntry(favorite = true, archiveOverride = 1, autoDownload = 15, gallery = "visible"),
            result.chats.getValue("good@s.whatsapp.net")
        )
        // Bad fields inside an otherwise fine entry are ignored one by one.
        assertEquals(
            ChatBackupEntry(favorite = false, readReceipts = true),
            result.chats.getValue("partial@s.whatsapp.net")
        )
    }

    @Test
    fun `a file with only chats is accepted`() {
        val json = """{"format":"wupp-settings","formatVersion":2,"chats":{"a@s.whatsapp.net":{"favorite":true}}}"""
        assertTrue(SettingsBackupFormat.parse(json) is SettingsBackupParseResult.Success)
    }

    @Test
    fun `per-chat settings are skipped only when both accounts are known and differ`() {
        assertTrue(SettingsBackupFormat.shouldApplyChats("15551234567", "15551234567"))
        assertFalse(SettingsBackupFormat.shouldApplyChats("15551234567", "15559999999"))
        assertTrue(SettingsBackupFormat.shouldApplyChats("", "15559999999"))
        assertTrue(SettingsBackupFormat.shouldApplyChats("15551234567", ""))
        assertTrue(SettingsBackupFormat.shouldApplyChats("", ""))
    }

    @Test
    fun `chat entries are capped`() {
        val total = SettingsBackupFormat.MAX_CHAT_ENTRIES + 25
        val chats = (1..total).joinToString(",") { "\"u$it@s.whatsapp.net\":{\"favorite\":true}" }
        val json = """{"format":"wupp-settings","formatVersion":2,"chats":{$chats}}"""
        val result = SettingsBackupFormat.parse(json) as SettingsBackupParseResult.Success
        assertEquals(SettingsBackupFormat.MAX_CHAT_ENTRIES, result.chats.size)
    }

    @Test
    fun `export skips empty entries and bad jids`() {
        val json = buildV2(
            chats = mapOf(
                "ok@s.whatsapp.net" to ChatBackupEntry(favorite = true),
                "empty@s.whatsapp.net" to ChatBackupEntry(),
                "__GLOBAL__" to ChatBackupEntry(readReceipts = true)
            )
        )
        val result = SettingsBackupFormat.parse(json) as SettingsBackupParseResult.Success
        assertEquals(setOf("ok@s.whatsapp.net"), result.chats.keys)
    }

    @Test
    fun `a settings-only export has no account or chats`() {
        val json = SettingsBackupFormat.build(
            settings = mapOf("ghost_presence" to true),
            homeLayout = emptyMap(),
            appVersion = "0.5.0",
            exportedAtMs = 0L
        )
        assertFalse(json.contains("\"account\""))
        assertFalse(json.contains("\"chats\""))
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
