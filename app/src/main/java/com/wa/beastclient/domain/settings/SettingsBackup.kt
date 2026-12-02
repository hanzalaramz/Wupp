package com.wa.beastclient.domain.settings

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * JSON format for exporting and importing Wupp settings.
 *
 * Format v2 (v1 files have no `account` or `chats` and still import as before):
 * ```
 * {
 *   "format": "wupp-settings",
 *   "formatVersion": 2,
 *   "appVersion": "0.4.2",
 *   "exportedAt": "2026-11-30T14:30:00Z",
 *   "account": "15551234567",
 *   "settings":   { "ghost_presence": true, "chat_font_scale": 1.0, ... },
 *   "homeLayout": { "layoutPreset": "balanced", ... },
 *   "chats": {
 *     "15557654321@s.whatsapp.net": {
 *       "favorite": true, "locked": true, "archiveOverride": -1,
 *       "readReceipts": false, "playedReceipts": false, "presence": true,
 *       "autoDownload": 3, "gallery": "hidden"
 *     }
 *   }
 * }
 * ```
 * `account` and `chats` are optional. Every chat field is optional too, and chat entries only
 * list values that differ from the defaults. Left out on purpose: per-chat wallpapers (they point
 * at image files on this phone), pins, mutes and the real archive state (WhatsApp syncs those
 * again after relinking), the app lock PIN, secret code, vault lock, fonts and session data.
 */
internal object SettingsBackupFormat {
    const val FORMAT_ID = "wupp-settings"
    const val FORMAT_VERSION = 2

    /** Biggest file or pasted text we accept. Settings are a few KB; per-chat data can reach a few hundred KB. */
    const val MAX_INPUT_CHARS = 4 * 1024 * 1024

    /** Most chat entries we read from one file. Extra entries are ignored. */
    const val MAX_CHAT_ENTRIES = 5000

    const val GALLERY_HIDDEN = "hidden"
    const val GALLERY_VISIBLE = "visible"

    private const val MAX_JID_LENGTH = 256
    private const val MAX_AUTO_DOWNLOAD_MASK = 15

    private val prettyJson = Json { prettyPrint = true }
    private val lenientJson = Json { ignoreUnknownKeys = true }

    fun build(
        settings: Map<String, Any>,
        homeLayout: Map<String, String>,
        appVersion: String,
        exportedAtMs: Long,
        account: String = "",
        chats: Map<String, ChatBackupEntry> = emptyMap()
    ): String {
        val validChats = chats.filter { (jid, entry) -> isValidChatJid(jid) && !entry.isEmpty }
        val root = buildJsonObject {
            put("format", FORMAT_ID)
            put("formatVersion", FORMAT_VERSION)
            put("appVersion", appVersion)
            put("exportedAt", Instant.ofEpochMilli(exportedAtMs).toString())
            if (account.isNotBlank()) put("account", account)
            put("settings", buildJsonObject {
                settings.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> put(key, value)
                        is Int -> put(key, value)
                        is Long -> put(key, value)
                        is Float -> put(key, value)
                        is Double -> put(key, value)
                        is String -> put(key, value)
                    }
                }
            })
            put("homeLayout", buildJsonObject {
                homeLayout.forEach { (key, value) -> put(key, value) }
            })
            if (validChats.isNotEmpty()) {
                put("chats", buildJsonObject {
                    validChats.toSortedMap().forEach { (jid, entry) ->
                        put(jid, buildJsonObject {
                            entry.favorite?.let { put("favorite", it) }
                            entry.locked?.let { put("locked", it) }
                            entry.archiveOverride?.let { put("archiveOverride", it) }
                            entry.readReceipts?.let { put("readReceipts", it) }
                            entry.playedReceipts?.let { put("playedReceipts", it) }
                            entry.presence?.let { put("presence", it) }
                            entry.autoDownload?.let { put("autoDownload", it) }
                            entry.gallery?.let { put("gallery", it) }
                        })
                    }
                })
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    fun parse(raw: String): SettingsBackupParseResult {
        val text = raw.trim().removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_the_json_is_empty))
        if (text.length > MAX_INPUT_CHARS) {
            return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_this_file_is_too_big_to))
        }
        val root = runCatching { lenientJson.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_this_isn_t_valid_json))

        val format = (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != FORMAT_ID) {
            return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_this_json_isn_t_a_wupp))
        }
        val version = (root["formatVersion"] as? JsonPrimitive)?.longOrNull
        if (version == null || version < 1) {
            return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_the_settings_file_is_missing_its))
        }
        if (version > FORMAT_VERSION) {
            return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_this_file_was_made_by_a))
        }

        val settings = (root["settings"] as? JsonObject)
            ?.mapNotNull { (key, element) -> element.toPlainValue()?.let { key to it } }
            ?.toMap()
            .orEmpty()
        val homeLayout = (root["homeLayout"] as? JsonObject)
            ?.mapNotNull { (key, element) ->
                (element as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.let { key to it }
            }
            ?.toMap()
            .orEmpty()
        val chats = parseChats(root["chats"])

        if (settings.isEmpty() && homeLayout.isEmpty() && chats.isEmpty()) {
            return SettingsBackupParseResult.Failure(appString(R.string.settings_backup_this_file_doesn_t_contain_any))
        }
        return SettingsBackupParseResult.Success(
            settings = settings,
            homeLayout = homeLayout,
            appVersion = (root["appVersion"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty(),
            exportedAt = (root["exportedAt"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty(),
            account = accountUser((root["account"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()),
            chats = chats
        )
    }

    /** User part of a WhatsApp JID or phone number ("123@s.whatsapp.net", "123:4@s..." -> "123"). Digits only, else "". */
    fun accountUser(jidOrUser: String): String {
        val user = jidOrUser.trim().substringBefore("@").substringBefore(":")
        return if (user.isNotEmpty() && user.length <= 32 && user.all { it in '0'..'9' }) user else ""
    }

    /**
     * Per-chat settings are only applied when the backup is not clearly from another account.
     * If either side is unknown we apply them.
     */
    fun shouldApplyChats(backupAccount: String, currentAccount: String): Boolean =
        backupAccount.isBlank() || currentAccount.isBlank() || backupAccount == currentAccount

    fun isValidChatJid(jid: String): Boolean =
        jid.isNotBlank() && jid.length <= MAX_JID_LENGTH && jid.contains('@') &&
            jid.none { it.isWhitespace() || it.isISOControl() }

    /** Keeps good chat entries and drops bad ones. Stops after [MAX_CHAT_ENTRIES] good entries. */
    private fun parseChats(element: JsonElement?): Map<String, ChatBackupEntry> {
        val obj = element as? JsonObject ?: return emptyMap()
        val out = LinkedHashMap<String, ChatBackupEntry>()
        for ((jid, value) in obj) {
            if (out.size >= MAX_CHAT_ENTRIES) break
            if (!isValidChatJid(jid)) continue
            val entryObj = value as? JsonObject ?: continue
            val entry = parseChatEntry(entryObj)
            if (!entry.isEmpty) out[jid] = entry
        }
        return out
    }

    private fun parseChatEntry(obj: JsonObject): ChatBackupEntry {
        fun bool(key: String): Boolean? =
            (obj[key] as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull }?.booleanOrNull

        fun int(key: String): Int? =
            (obj[key] as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull }?.longOrNull
                ?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

        return ChatBackupEntry(
            favorite = bool("favorite"),
            locked = bool("locked"),
            archiveOverride = int("archiveOverride")?.takeIf { it == 1 || it == -1 },
            readReceipts = bool("readReceipts"),
            playedReceipts = bool("playedReceipts"),
            presence = bool("presence"),
            autoDownload = int("autoDownload")?.takeIf { it in 0..MAX_AUTO_DOWNLOAD_MASK },
            gallery = (obj["gallery"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?.takeIf { it == GALLERY_HIDDEN || it == GALLERY_VISIBLE }
        )
    }

    /** JSON value → Boolean / Long / Double / String. Objects, arrays and null are skipped. */
    private fun JsonElement.toPlainValue(): Any? {
        val p = this as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        if (p.isString) return p.content
        p.booleanOrNull?.let { return it }
        p.longOrNull?.let { return it }
        return p.doubleOrNull
    }
}

/** One chat's own settings. A null field means "not in the backup" and the chat keeps what it has. */
internal data class ChatBackupEntry(
    val favorite: Boolean? = null,
    val locked: Boolean? = null,
    /** 1 = the user archived it in this app, -1 = the user unarchived it. */
    val archiveOverride: Int? = null,
    val readReceipts: Boolean? = null,
    val playedReceipts: Boolean? = null,
    val presence: Boolean? = null,
    /** Media type bit mask, 0..15. */
    val autoDownload: Int? = null,
    /** "hidden" or "visible". */
    val gallery: String? = null
) {
    val hasPrivacy: Boolean get() = readReceipts != null || playedReceipts != null || presence != null

    val isEmpty: Boolean
        get() = favorite == null && locked == null && archiveOverride == null && !hasPrivacy &&
            autoDownload == null && gallery == null

    /** The three privacy switches count as one setting. */
    val settingCount: Int
        get() = listOf(
            favorite != null,
            locked != null,
            archiveOverride != null,
            hasPrivacy,
            autoDownload != null,
            gallery != null
        ).count { it }
}

internal sealed interface SettingsBackupParseResult {
    data class Success(
        val settings: Map<String, Any>,
        val homeLayout: Map<String, String>,
        val appVersion: String,
        val exportedAt: String,
        /** User part of the account the backup came from, or "" for v1 files and unknown accounts. */
        val account: String = "",
        val chats: Map<String, ChatBackupEntry> = emptyMap()
    ) : SettingsBackupParseResult {
        val totalCount: Int get() = settings.size + homeLayout.size
        val chatSettingCount: Int get() = chats.values.sumOf { it.settingCount }
    }

    data class Failure(val message: String) : SettingsBackupParseResult
}
