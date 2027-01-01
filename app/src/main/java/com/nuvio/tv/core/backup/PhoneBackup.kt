package com.nuvio.tv.core.backup

import android.content.Context
import com.nuvio.tv.music.MusicSecurePreferencesStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * The part of the phone's backup file that the TV reads and writes: Music and YouTube of one profile,
 * the room diary, skip seconds and saved videos. The rest has no counterpart here and is left alone.
 */
object PhoneBackup {
    const val MAX_BYTES = 10 * 1024 * 1024

    class Contents(val createdAtMs: Long, val profile: Int, val stores: Map<String, Map<String, Any>>)

    private val settingsKeys = setOf(
        "audio_quality", "autoplay", "skip_silence", "playback_speed", "fade_seconds", "equalizer_preset",
        "download_quality", "wifi_only_downloads", "prefer_addon_sources",
    )

    private fun partialKeys(store: String, profile: Int): Set<String>? = when {
        store == "aluvio_saved" -> setOf("p$profile")
        store.startsWith("music_settings_") -> settingsKeys
        store == "aluvio_sala" -> setOf("diary")
        store == "aluvio_player" -> setOf("seek_seconds")
        else -> null
    }

    /** Each store's name in the file, and here. */
    private fun names(profile: Int) = mapOf(
        "youtube_settings_$profile" to "youtube_settings_$profile",
        "youtube_progress_$profile" to "youtube_progress_$profile",
        "nuvio_music_library_p$profile" to "nuvio_music_library_p$profile",
        "nuvio_music_listening_p$profile" to "nuvio_music_listening_p$profile",
        "nuvio_music_settings_p$profile" to "music_settings_$profile",
        "nuvio_music_home_rows_p$profile" to "nuvio_music_home_rows_p$profile",
        "aluvio_salas" to "aluvio_sala",
        "aluvio_player" to "aluvio_player",
        "aluvio_saved" to "aluvio_saved",
    )

    private fun open(context: Context, store: String) =
        if (store.startsWith("nuvio_music_library_")) MusicSecurePreferencesStore.create(context, store)
        else context.getSharedPreferences(store, Context.MODE_PRIVATE)

    /** This TV's copy of one profile, as a file the phone's format understands. */
    fun export(context: Context, profile: Int): String {
        val stores = names(profile).entries.mapNotNull { (phone, tv) ->
            var values: Map<String, Any?> = open(context, tv).all
            partialKeys(tv, profile)?.let { keys -> values = values.filterKeys { it in keys } }
            if (values.isEmpty()) null else phone to values
        }.toMap()
        return write(System.currentTimeMillis(), stores)
    }

    fun write(createdAtMs: Long, stores: Map<String, Map<String, Any?>>): String = buildJsonObject {
        put("app", "aluvio")
        put("version", 1)
        put("createdAt", createdAtMs)
        putJsonObject("stores") {
            stores.forEach { (store, values) ->
                putJsonObject(store) { values.forEach { (key, value) -> encode(value)?.let { put(key, it) } } }
            }
        }
    }.toString()

    private fun encode(value: Any?): JsonArray? = when (value) {
        is String -> "s" to JsonPrimitive(value)
        is Boolean -> "b" to JsonPrimitive(value)
        is Int -> "i" to JsonPrimitive(value)
        is Long -> "l" to JsonPrimitive(value)
        is Float -> "f" to JsonPrimitive(value)
        is Set<*> -> "set" to JsonArray(value.map { JsonPrimitive(it.toString()) })
        else -> null
    }?.let { (type, encoded) -> JsonArray(listOf(JsonPrimitive(type), encoded)) }

    /** Throws, before anything is written, on a file that is not ours or brings nothing for [profile]. */
    fun parse(text: String, profile: Int): Contents {
        val root = Json.parseToJsonElement(text).jsonObject
        require(root["app"]?.jsonPrimitive?.content == "aluvio")
        require(root.getValue("version").jsonPrimitive.content == "1")
        val file = root.getValue("stores").jsonObject
        val stores = names(profile).entries.mapNotNull { (phone, tv) ->
            var values = file[phone]?.jsonObject?.mapValues { decode(it.value) } ?: return@mapNotNull null
            // The phone keeps its download index in the same store.
            partialKeys(tv, profile)?.let { keys -> values = values.filterKeys { it in keys } }
            if (values.isEmpty()) null else tv to values
        }.toMap()
        require(stores.isNotEmpty())
        return Contents(root.getValue("createdAt").jsonPrimitive.content.toLong(), profile, stores)
    }

    /** Replaces what the file brings. The process must restart after: live stores hold the old values. */
    fun apply(context: Context, contents: Contents): Boolean = contents.stores.map { (store, values) ->
        val preferences = open(context, store)
        val editor = preferences.edit()
        // Stores the TV also keeps its own things in only get the copied keys replaced.
        if (partialKeys(store, contents.profile) == null) preferences.all.keys.forEach(editor::remove)
        values.forEach { (key, value) ->
            @Suppress("UNCHECKED_CAST")
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value as Set<String>)
            }
        }
        editor.commit()
    }.all { it }

    private fun decode(element: JsonElement): Any {
        val (type, value) = element.jsonArray
        return when (type.jsonPrimitive.content) {
            "s" -> value.jsonPrimitive.content
            "b" -> value.jsonPrimitive.content.toBooleanStrict()
            "i" -> value.jsonPrimitive.content.toInt()
            "l" -> value.jsonPrimitive.content.toLong()
            "f" -> value.jsonPrimitive.content.toFloat()
            "set" -> value.jsonArray.map { it.jsonPrimitive.content }.toSet()
            else -> error("Unknown value type")
        }
    }
}
