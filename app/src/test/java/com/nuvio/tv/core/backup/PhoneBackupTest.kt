package com.nuvio.tv.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PhoneBackupTest {
    private fun file(stores: String) = """{"app":"aluvio","version":1,"createdAt":5,"stores":{$stores}}"""

    @Test
    fun takesOnlyThisProfileAndWhatTheTvReads() {
        val contents = PhoneBackup.parse(
            file(
                """"nuvio_music_settings_p1":{"autoplay":["b",true],"download_index":["s","x"]},""" +
                    """"youtube_progress_1":{"v":["s","{}"]},"youtube_progress_2":{"w":["s","{}"]},""" +
                    """"aluvio_player":{"k":["i",1]}""",
            ),
            profile = 1,
        )
        assertEquals(setOf("music_settings_1", "youtube_progress_1"), contents.stores.keys)
        assertEquals(mapOf<String, Any>("autoplay" to true), contents.stores["music_settings_1"])
    }

    @Test
    fun rejectsOtherFilesAndEmptyOnes() {
        assertThrows(Exception::class.java) { PhoneBackup.parse("""{"app":"x"}""", 1) }
        assertThrows(IllegalArgumentException::class.java) { PhoneBackup.parse(file(""), 1) }
    }

    @Test
    fun `what the TV writes it can read back`() {
        val text = PhoneBackup.write(5L, mapOf("aluvio_player" to mapOf("seek_seconds" to 30)))
        val contents = PhoneBackup.parse(text, 1)
        assertEquals(5L, contents.createdAtMs)
        assertEquals(30, contents.stores.getValue("aluvio_player")["seek_seconds"])
    }
}
