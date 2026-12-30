package com.nuvio.app.core.diagnostics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CrashReportTest {
    @Test
    fun removesPrivateDataAndKeepsTheTrace() {
        val secrets = listOf(
            "https://user:pw@host.tv/v.m3u8?sig=abc", "magnet:?xt=urn:btih:abc", "ana@example.com",
            "Bearer abc.def.ghi", "apikey=12345", "192.168.1.20:8096", "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6",
        )
        val clean = CrashReport.redact(secrets.joinToString("\n"))
        for (part in listOf("host.tv", "btih", "ana@", "abc.def", "12345", "192.168", "a1b2c3")) {
            assertFalse(part in clean, part)
        }
        val trace = "java.lang.IllegalStateException: boom\n\tat com.nuvio.app.features.player.PlayerScreenRuntimeKt.load(Player.kt:42)"
        assertEquals(trace, CrashReport.redact(trace))
    }
}
