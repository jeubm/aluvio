package com.nuvio.app

import com.aluvio.GradientLook
import kotlin.test.Test
import kotlin.test.assertEquals

class GradientLookTest {
    @Test
    fun savedLookComesBackAndBadValuesFallBack() {
        assertEquals(GradientLook(2, 1), GradientLook.decode(GradientLook(2, 1).encode()))
        assertEquals(GradientLook(), GradientLook.decode(null))
        assertEquals(GradientLook(2, 0), GradientLook.decode("9,x"))
    }

    @Test
    fun iconFollowsTheAccent() {
        val all = com.aluvio.AluvioColors.ICONS.keys
        com.aluvio.AluvioColors.ICONS.forEach { (key, color) -> assertEquals(key, com.aluvio.iconFor(color.toInt(), all)) }
        assertEquals("amber", com.aluvio.iconFor(0xFFE8A91C.toInt(), all - "gold"))
        assertEquals("violet", com.aluvio.iconFor(0xFFC873DC.toInt(), all))
        assertEquals("rose", com.aluvio.iconFor(0xFFF0628F.toInt(), all))
    }
}
