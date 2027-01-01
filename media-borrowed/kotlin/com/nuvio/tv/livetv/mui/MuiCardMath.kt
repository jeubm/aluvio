// Only what YouTube and Music use, taken from NuvioPlusIPTV (GPL-3.0).
package com.nuvio.tv.livetv.mui

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ------------------------------------------------------------------ format 1: gradient (the bridge and two blooms)

private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

private const val GOLD = 0xFFF2B705.toInt()
