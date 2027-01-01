package com.aluvio

/** Identity colours of both apps, as ARGB. */
object AluvioColors {
    const val MUSTARD = 0xFFC48A0C
    const val CREAM = 0xFFFFF6DC
    const val INK = 0xFF100909
    const val FUR = 0xFF403333
    const val COLLAR_PINK = 0xFFFA8892
    const val BLUSH = 0xFFFA858E
    const val CHEEK = 0xFF866F64
    const val BROW = 0xFFB28E6C
    const val IRIS = 0xFF432516
    const val SPARK = 0xFFFFFDF5
    const val TONGUE = 0xFFFF919B
    const val TONGUE_LINE = 0xFFCE5663
    const val TAG_GOLD = 0xFFFFDA8A
    const val RING_GOLD = 0xFFFFDB90
    const val MUSTARD_DARK = 0xFF9C6D09
    const val MUSTARD_FOCUS = 0xFF3A2C0C

    /** Akisha before and while she gets her colours, from line to light: evenly spaced by brightness. */
    val MUSTARD_TONES = longArrayOf(0xFF4D3502, 0xFF9C6D09, 0xFFD9A32A, 0xFFF2CD6B, 0xFFFFF6DC)
    val GOLD_TONES = longArrayOf(0xFF100909, 0xFFFFB62E, 0xFFFFD35C, 0xFFFFE08A, 0xFFFFFDF5)
}

/** The tone as bright as [argb]; the same maths as the mockup's SVG filter. */
fun tone(argb: Int, tones: LongArray): Int {
    fun channel(color: Long, shift: Int) = ((color shr shift) and 0xFF).toInt()
    val luma = (0.213f * channel(argb.toLong(), 16) + 0.715f * channel(argb.toLong(), 8) + 0.072f * channel(argb.toLong(), 0)) / 255f
    val at = luma.coerceIn(0f, 1f) * (tones.size - 1)
    val low = at.toInt().coerceAtMost(tones.size - 2)
    val part = at - low
    fun mix(shift: Int) = (channel(tones[low], shift) + (channel(tones[low + 1], shift) - channel(tones[low], shift)) * part + 0.5f).toInt()
    return (argb and 0xFF000000.toInt()) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}
