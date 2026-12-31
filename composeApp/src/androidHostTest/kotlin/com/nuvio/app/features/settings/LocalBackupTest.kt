package com.nuvio.app.features.settings

import android.app.Application
import android.content.Context
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LocalBackupTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test
    fun restoresLocalDataAndLeavesAccountAndSignInsAlone() {
        prefs("aluvio_player").edit().putString("seek_seconds", "30").commit()
        prefs("nuvio_music_listening_p1").edit().putStringSet("set", setOf("a")).putInt("n", 2).putLong("l", 3L)
            .putFloat("f", 1.5f).putBoolean("b", true).commit()
        prefs("nuvio_theme_settings").edit().putString("menu_layout_1", "mine").putString("selected_theme_1", "old").commit()
        prefs("nuvio_trakt_auth").edit().putString("token", "secret-trakt").commit()

        val text = LocalBackup.export(context, 1_000L)
        assertFalse("secret-trakt" in text)
        assertFalse("selected_theme" in text)

        prefs("aluvio_player").edit().clear().putString("added_later", "x").commit()
        prefs("nuvio_music_listening_p1").edit().clear().commit()
        prefs("nuvio_theme_settings").edit().clear().putString("selected_theme_1", "new").commit()

        val contents = LocalBackup.parse(context, text, 1)
        assertEquals(1_000L, contents.createdAtMs)
        assertTrue(LocalBackup.apply(context, contents))

        assertEquals(mapOf("seek_seconds" to "30"), prefs("aluvio_player").all)
        assertEquals(
            mapOf("set" to setOf("a"), "n" to 2, "l" to 3L, "f" to 1.5f, "b" to true),
            prefs("nuvio_music_listening_p1").all,
        )
        assertEquals("new", prefs("nuvio_theme_settings").getString("selected_theme_1", null))
        assertEquals("mine", prefs("nuvio_theme_settings").getString("menu_layout_1", null))
    }

    @Test
    fun musicDownloadIndexStaysWithThisInstall() {
        val music = prefs("nuvio_music_settings_p1")
        music.edit().putString("quality", "high").putString("download_owner", "old").putString("song_folder", "uri").commit()
        val text = LocalBackup.export(context, 1L)
        music.edit().clear().putString("download_owner", "new").commit()

        assertTrue(LocalBackup.apply(context, LocalBackup.parse(context, text, 1)))

        assertEquals(mapOf("quality" to "high", "download_owner" to "new"), music.all)
    }

    @Test
    fun restoreNeverWritesAnotherProfile() {
        val saved = prefs("aluvio_saved")
        val history = prefs("nuvio_search_history")
        saved.edit().putString("p1", "mine").putString("p2", "theirs").commit()
        history.edit().putString("payload_1", "mine").putString("payload_2", "theirs").commit()
        prefs("nuvio_theme_settings").edit().putString("menu_layout_2", "theirs").commit()
        prefs("youtube_settings_2").edit().putString("region", "CR").commit()
        prefs("nuvio_music_listening_p2").edit().putString("playlists", "theirs").commit()
        val text = LocalBackup.export(context, 1L)
        saved.edit().putString("p1", "changed").putString("p2", "newer").commit()
        history.edit().putString("payload_2", "newer").commit()

        val contents = LocalBackup.parse(context, text, 1)
        assertEquals(setOf("aluvio_saved", "nuvio_search_history"), contents.stores.keys)
        assertTrue(LocalBackup.apply(context, contents))

        assertEquals(mapOf("p1" to "mine", "p2" to "newer"), saved.all)
        assertEquals("newer", history.getString("payload_2", null))
    }

    @Test
    fun whatTheFileLacksIsRemovedAndEncryptedStoresGoThroughTheirOpener() {
        LocalBackup.encryptedStore = { _, name -> prefs("plain_$name") }
        prefs("nuvio_music_library_p1").edit().putString("cipher", "text").commit()
        prefs("plain_nuvio_music_library_p1").edit().putString("liked_songs", "mine").commit()
        val text = LocalBackup.export(context, 1L)
        assertFalse("cipher" in text)
        prefs("plain_nuvio_music_library_p1").edit().clear().commit()
        prefs("aluvio_saved").edit().putString("p1", "added after the backup").commit()

        assertTrue(LocalBackup.apply(context, LocalBackup.parse(context, text, 1)))

        assertEquals("mine", prefs("plain_nuvio_music_library_p1").getString("liked_songs", null))
        assertEquals(emptyMap<String, Any>(), prefs("aluvio_saved").all)
        LocalBackup.encryptedStore = null
    }

    @Test
    fun identityOnlyReturnsToTheSamePhone() {
        prefs("aluvio_player").edit().putString("seek_seconds", "30").commit()
        prefs("nuvio_sync_client_identity").edit().putString("client_instance_id", "me").commit()
        val text = LocalBackup.export(context, 1L)

        assertTrue("nuvio_sync_client_identity" in LocalBackup.parse(context, text, 1).stores)
        val otherPhone = text.replace(Regex(""""device":"[0-9a-f]+""""), """"device":"other"""")
        assertFalse("nuvio_sync_client_identity" in LocalBackup.parse(context, otherPhone, 1).stores)
    }

    @Test
    fun rejectsForeignFilesAndSkipsUnlistedStores() {
        val crafted = """{"app":"aluvio","version":1,"createdAt":1,"device":"x","stores":{
            "nuvio_auth":{"session":["s","stolen"]},"aluvio_player":{"seek_seconds":["s","5"]}}}"""
        assertEquals(setOf("aluvio_player"), LocalBackup.parse(context, crafted, 1).stores.keys)
        listOf("", "hola", "{}", """{"app":"other"}""", crafted.replace("\"version\":1", "\"version\":2")).forEach {
            assertFailsWith<Exception> { LocalBackup.parse(context, it, 1) }
        }
    }
}
