package com.nuvio.app.core.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Screens use the theme and the shared pieces (Docs/KIT.md). Each limit is what was there when
 * the rule was added: lower it when you migrate something, never raise it.
 */
class KitRulesTest {
    private val roots = listOf("src/commonMain/kotlin/com/nuvio/app/features", "../mobile-media/src/main/java")

    private fun check(pattern: String, limit: Int, advice: String) {
        val rule = Regex(pattern)
        val count = roots.sumOf { root ->
            val directory = File(root)
            assertTrue(directory.isDirectory, "missing $root")
            directory.walk().filter { it.extension == "kt" }.sumOf { rule.findAll(it.readText()).count() }
        }
        assertTrue(count <= limit, "$count of $limit: $advice")
    }

    @Test
    fun noNewHandWrittenColors() = check("""Color\(0x""", 120, "use MaterialTheme.nuvio.colors")

    @Test
    fun noNewHandWrittenTextSizes() = check("""\b\d+(\.\d+)?\.sp\b""", 448, "use MaterialTheme.typography")

    @Test
    fun noNewTinyText() = check("""(?<![\d.])([6-9]|10)(\.\d+)?\.sp\b""", 20, "text is at least 11.sp")
}
