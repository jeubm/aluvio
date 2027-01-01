package com.nuvio.app

import com.aluvio.AluvioColors
import com.aluvio.tone
import kotlin.test.Test
import kotlin.test.assertEquals

class AluvioToneTest {
    @Test
    fun darkAndLightKeepTheEndsOfTheRamp() {
        val tones = AluvioColors.MUSTARD_TONES
        assertEquals(tones.first().toInt(), tone(0xFF000000.toInt(), tones))
        assertEquals(tones.last().toInt(), tone(0xFFFFFFFF.toInt(), tones))
    }
}
