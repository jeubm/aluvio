package com.nuvio.tv.core.party

import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class PartyClock(
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
) {
    private var anchorServerMs: Long? = null
    private var anchorMark: TimeMark? = null
    private var bestRoundTripMs = Long.MAX_VALUE

    val isSynced: Boolean
        get() = anchorServerMs != null

    fun mark(): TimeMark = timeSource.markNow()

    fun nowMs(): Long {
        val server = anchorServerMs ?: return wallClockMs()
        val mark = anchorMark ?: return wallClockMs()
        return server + mark.elapsedNow().inWholeMilliseconds
    }

    fun addSample(serverMs: Long, sentAt: TimeMark) {
        val roundTripMs = sentAt.elapsedNow().inWholeMilliseconds.coerceAtLeast(0L)
        // A faster sample wins for a minute; after that the clock may have drifted.
        val stale = (anchorMark?.elapsedNow()?.inWholeSeconds ?: 0L) >= 60L
        if (roundTripMs > bestRoundTripMs && !stale) return
        bestRoundTripMs = roundTripMs
        anchorServerMs = serverMs + roundTripMs / 2
        anchorMark = timeSource.markNow()
    }

    fun reset() {
        anchorServerMs = null
        anchorMark = null
        bestRoundTripMs = Long.MAX_VALUE
    }

    /** After a reconnect the old best sample says nothing about now. */
    fun forgetBest() {
        bestRoundTripMs = Long.MAX_VALUE
    }
}
