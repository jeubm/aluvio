package com.nuvio.tv.music

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicQueueOrderTest {
    @Test
    fun `play next goes right after the current position`() {
        assertEquals(listOf(2, 0, 3, 1), insertAfter(listOf(2, 0, 1), 1, 3))
        assertEquals(listOf(0, 1), insertAfter(listOf(0), 0, 1))
    }
}
