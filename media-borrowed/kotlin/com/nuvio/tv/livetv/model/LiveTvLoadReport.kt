package com.nuvio.tv.livetv.model

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The media screens log here; the reference app also shows it in a support report, Aluvio does not. */
object LiveTvLoadReport {
    private val _lines = MutableStateFlow(emptyList<String>())
    val lines = _lines.asStateFlow()

    fun fullText(): String = lines.value.joinToString("\n")

    fun add(line: String) {
        Log.d("AluvioMedia", line)
        _lines.update { (it + line).takeLast(50) }
    }
}
