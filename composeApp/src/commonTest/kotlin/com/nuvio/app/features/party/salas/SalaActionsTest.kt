package com.nuvio.app.features.party.salas

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SalaActionsTest {
    @Test
    fun theGroupButtonHidesOnlyForWhatTheRoomIsOn() {
        val third = SalaMedia("episode", "stremio", "series:tt1", season = 1, episode = 3)
        assertTrue(third.isSameAs(third.copy(editionId = "host-file")))
        assertFalse(third.isSameAs(third.copy(episode = 4)))
        assertFalse(third.isSameAs(null))
    }
}
