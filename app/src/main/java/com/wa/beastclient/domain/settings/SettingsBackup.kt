package com.wa.beastclient.domain.settings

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
 * ```
 * {
 *   "format": "wupp-settings",
 *   "formatVersion": 1,
 *   "appVersion": "0.4.2",
 *   "exportedAt": "2026-11-30T14:30:00Z",
 *   "settings":   { "ghost_presence": true, "chat_font_scale": 1.0, ... },
 *   "homeLayout": { "layoutPreset": "balanced", ... }
 * }
 * ```
 */
internal object SettingsBackupFormat {
    const val FORMAT_ID = "wupp-settings"
    const val FORMAT_VERSION = 1

    /** Biggest file or pasted text we accept. Real exports are only a few KB. */
    const val MAX_INPUT_CHARS = 512 * 1024

    private val prettyJson = Json { prettyPrint = true }
    private val lenientJson = Json { ignoreUnknownKeys = true }

    fun build(
        settings: Map<String, Any>,
        homeLayout: Map<String, String>,
        appVersion: String,
        exportedAtMs: Long
    ): String {
        val root = buildJsonObject {
            put("format", FORMAT_ID)
            put("formatVersion", FORMAT_VERSION)
            put("appVersion", appVersion)
            put("exportedAt", Instant.ofEpochMilli(exportedAtMs).toString())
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
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    fun parse(raw: String): SettingsBackupParseResult {
        val text = raw.trim().removePrefix("﻿")
        if (text.isEmpty()) return SettingsBackupParseResult.Failure("The JSON is empty.")
        if (text.length > MAX_INPUT_CHARS) {
            return SettingsBackupParseResult.Failure("This file is too big to be a Wupp settings export.")
        }
        val root = runCatching { lenientJson.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: return SettingsBackupParseResult.Failure("This isn't valid JSON.")

        val format = (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != FORMAT_ID) {
            return SettingsBackupParseResult.Failure("This JSON isn't a Wupp settings export.")
        }
        val version = (root["formatVersion"] as? JsonPrimitive)?.longOrNull
        if (version == null || version < 1) {
            return SettingsBackupParseResult.Failure("The settings file is missing its format version.")
        }
        if (version > FORMAT_VERSION) {
            return SettingsBackupParseResult.Failure("This file was made by a newer Wupp. Update the app, then try again.")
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

        if (settings.isEmpty() && homeLayout.isEmpty()) {
            return SettingsBackupParseResult.Failure("This file doesn't contain any settings.")
        }
        return SettingsBackupParseResult.Success(
            settings = settings,
            homeLayout = homeLayout,
            appVersion = (root["appVersion"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty(),
            exportedAt = (root["exportedAt"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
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

internal sealed interface SettingsBackupParseResult {
    data class Success(
        val settings: Map<String, Any>,
        val homeLayout: Map<String, String>,
        val appVersion: String,
        val exportedAt: String
    ) : SettingsBackupParseResult {
        val totalCount: Int get() = settings.size + homeLayout.size
    }

    data class Failure(val message: String) : SettingsBackupParseResult
}
