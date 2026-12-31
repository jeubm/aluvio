package com.nuvio.app.features.settings

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Date

/**
 * A file with what the Nuvio account does not carry. It is a closed list on purpose: sign-ins, tokens
 * and anything the account syncs must never get in, so a new store is left out until it is added here.
 */
internal object LocalBackup {
    private const val VERSION = 1
    const val MAX_BYTES = 10 * 1024 * 1024
    private const val IDENTITY_STORE = "nuvio_sync_client_identity"

    private class Rule(store: String, keys: String? = null, profile: String? = null, val encrypted: Boolean = false) {
        val store = Regex(store)
        val keys = keys?.let(::Regex)
        /** Matched against "store/key"; its group is the profile that owns the value. */
        val profile = profile?.let(::Regex)

        fun ownedByAnother(store: String, key: String, profileId: Int): Boolean =
            profile?.matchEntire("$store/$key")?.let { it.groupValues[1] != profileId.toString() } == true
    }

    /** A rule without keys owns the whole store: restoring replaces it. With keys, only those are written. */
    private val rules = listOf(
        Rule("aluvio_player"),
        Rule("aluvio_saved", """p\d+""", profile = """aluvio_saved/p(\d+)"""),
        Rule("aluvio_salas", "recent|diary|themes"),
        Rule("nuvio_search_history", """.*_\d+""", profile = """.*_(\d+)"""),
        // Every other theme key comes from the account.
        Rule(
            "nuvio_theme_settings",
            """menu_layout_\d+|selected_app_language(_\d+)?""",
            profile = """.*/(?:menu_layout|selected_app_language)_(\d+)""",
        ),
        Rule("""youtube_(settings|progress)_\d+""", profile = """youtube_[a-z]+_(\d+)/.*"""),
        // Music keeps its download index and chosen folder here too; both die with the downloads.
        Rule(
            """nuvio_music_settings_p\d+""",
            """(?!download_owner$|song_folder).*""",
            profile = """nuvio_music_settings_p(\d+)/.*""",
        ),
        Rule("""nuvio_music_(listening|home_rows)_p\d+""", profile = """nuvio_music_[a-z_]+_p(\d+)/.*"""),
        // Encrypted with a key that dies with the app's data: travels decrypted, is encrypted again on return.
        Rule("""nuvio_music_library_p\d+""", profile = """nuvio_music_library_p(\d+)/.*""", encrypted = true),
        Rule("nuvio_music_library_view"),
        Rule(IDENTITY_STORE, "client_instance_id"),
    )

    private fun rule(store: String) = rules.firstOrNull { it.store.matches(store) }

    /** Opens an encrypted store. Only the builds with Music set it; without it those stores are left alone. */
    var encryptedStore: ((Context, String) -> SharedPreferences)? = null

    private fun open(context: Context, store: String, rule: Rule): SharedPreferences? =
        if (rule.encrypted) encryptedStore?.invoke(context, store)
        else context.getSharedPreferences(store, Context.MODE_PRIVATE)

    private fun storeNames(context: Context) = File(context.applicationInfo.dataDir, "shared_prefs").list().orEmpty()
        .map { it.removeSuffix(".xml") }

    class Contents(val createdAtMs: Long, val profileId: Int, val stores: Map<String, Map<String, Any>>)

    fun export(context: Context, nowMs: Long): String {
        val saved = storeNames(context)
        return buildJsonObject {
            put("app", JsonPrimitive("aluvio"))
            put("version", JsonPrimitive(VERSION))
            put("createdAt", JsonPrimitive(nowMs))
            put("device", JsonPrimitive(deviceId(context)))
            put(
                "stores",
                buildJsonObject {
                    saved.sorted().forEach { store ->
                        val rule = rule(store) ?: return@forEach
                        val values = (open(context, store, rule) ?: return@forEach).all
                            .filterKeys { rule.keys?.matches(it) != false }
                        val encoded = values.mapNotNull { (key, value) -> encode(value)?.let { key to it } }.toMap()
                        if (encoded.isNotEmpty()) put(store, JsonObject(encoded))
                    }
                },
            )
        }.toString()
    }

    /**
     * Throws on anything that is not a backup of ours, before a single preference is touched.
     * Only [profileId] and the phone-wide values come back: other profiles are never overwritten.
     */
    fun parse(context: Context, text: String, profileId: Int): Contents {
        val root = Json.parseToJsonElement(text).jsonObject
        require(root["app"]?.jsonPrimitive?.content == "aluvio")
        require(root.getValue("version").jsonPrimitive.content.toInt() == VERSION)
        // The identity is who this phone is in salas and sync: on a second phone both would be one person.
        val samePhone = root["device"]?.jsonPrimitive?.content == deviceId(context)
        val stores = root.getValue("stores").jsonObject.mapNotNull { (store, entries) ->
            val rule = rule(store) ?: return@mapNotNull null
            if (store == IDENTITY_STORE && !samePhone) return@mapNotNull null
            val values = entries.jsonObject
                .filterKeys { rule.keys?.matches(it) != false && !rule.ownedByAnother(store, it, profileId) }
                .mapValues { (_, value) -> decode(value) }
            if (values.isEmpty()) null else store to values
        }.toMap()
        require(stores.isNotEmpty())
        return Contents(root.getValue("createdAt").jsonPrimitive.content.toLong(), profileId, stores)
    }

    /**
     * What a rule covers is replaced, so what the file lacks goes away too.
     * The caller must restart the process: repositories still hold the old values and would save them back.
     */
    fun apply(context: Context, contents: Contents): Boolean = (storeNames(context) + contents.stores.keys).distinct().map { store ->
        val rule = rule(store) ?: return@map true
        val values = contents.stores[store].orEmpty()
        // A file from another phone brings no identity; this phone keeps its own.
        if (store == IDENTITY_STORE && values.isEmpty()) return@map true
        if (rule.ownedByAnother(store, "", contents.profileId)) return@map true
        val preferences = open(context, store, rule) ?: return@map true
        val editor = preferences.edit()
        preferences.all.keys
            .filter { rule.keys?.matches(it) != false && !rule.ownedByAnother(store, it, contents.profileId) }
            .forEach(editor::remove)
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

    private fun encode(value: Any?): JsonElement? {
        val (type, json) = when (value) {
            is String -> "s" to JsonPrimitive(value)
            is Boolean -> "b" to JsonPrimitive(value)
            is Int -> "i" to JsonPrimitive(value)
            is Long -> "l" to JsonPrimitive(value)
            is Float -> "f" to JsonPrimitive(value)
            is Set<*> -> "set" to JsonArray(value.map { JsonPrimitive(it as String) })
            else -> return null
        }
        return JsonArray(listOf(JsonPrimitive(type), json))
    }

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

    /** Stable across a data wipe for the same signing key, different on every phone. */
    private fun deviceId(context: Context): String {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        return MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

private fun formatDate(context: Context, ms: Long) =
    "${DateFormat.getMediumDateFormat(context).format(Date(ms))}, ${DateFormat.getTimeFormat(context).format(Date(ms))}"

private fun restart(context: Context) {
    val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    Process.killProcess(Process.myPid())
}

@Composable
internal actual fun rememberBackupActions(
    onSaved: (Boolean) -> Unit,
    onPicked: (BackupPreview?) -> Unit,
): BackupActions {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val saved by rememberUpdatedState(onSaved)
    val picked by rememberUpdatedState(onPicked)
    val own = remember { context.getSharedPreferences("aluvio_backup", Context.MODE_PRIVATE) }
    var lastSaved by remember { mutableStateOf(own.getLong("last_saved", 0L)) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val now = System.currentTimeMillis()
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = LocalBackup.export(context, now).toByteArray()
                    require(bytes.size <= LocalBackup.MAX_BYTES)
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                }.isSuccess
            }
            if (ok) {
                own.edit().putLong("last_saved", now).apply()
                lastSaved = now
            }
            saved(ok)
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val preview = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val bytes = requireNotNull(resolver.openInputStream(uri)).use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= LocalBackup.MAX_BYTES)
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    val contents = LocalBackup.parse(context, bytes.decodeToString(), ProfileRepository.activeProfileId)
                    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: uri.lastPathSegment.orEmpty()
                    BackupPreview(name, formatDate(context, contents.createdAtMs)) {
                        runCatching { LocalBackup.apply(context, contents).also { if (it) restart(context) } }
                            .getOrDefault(false)
                    }
                }.getOrNull()
            }
            picked(preview)
        }
    }

    return BackupActions(
        lastSaved = lastSaved.takeIf { it > 0L }?.let { formatDate(context, it) },
        save = { create.launch("aluvio-copia-${DateFormat.format("yyyy-MM-dd", Date())}.json") },
        pick = { open.launch(arrayOf("*/*")) },
    )
}
