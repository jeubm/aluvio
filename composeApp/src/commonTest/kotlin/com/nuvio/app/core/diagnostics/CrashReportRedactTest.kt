package com.nuvio.app.core.diagnostics

import kotlin.test.Test
import kotlin.test.assertFalse

class CrashReportRedactTest {
    @Test
    fun quotedJsonAndBasicCredentialsAreHidden() {
        val text = CrashReport.redact("""{"access_token":"abc123","refresh_token": "def456"} Authorization: Basic dXNlcjpwYXNz password="hunter2"""")
        listOf("abc123", "def456", "dXNlcjpwYXNz", "hunter2").forEach { assertFalse(it in text, text) }
    }
}
