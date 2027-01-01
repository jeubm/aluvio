// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** 12:40 or 1:02:05. */
internal fun shortDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
