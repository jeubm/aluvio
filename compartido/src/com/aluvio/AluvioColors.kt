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

    /** The colour each launcher icon is drawn on, by the key of its option. */
    val ICONS: Map<String, Long> = mapOf(
        "original" to 0xFFC48A0C, "gold" to 0xFFE8A91C, "jade" to 0xFF22D37C, "rose_gold" to 0xFFEC70A9,
        "arctic_blue" to 0xFF3185F5, "graphite" to 0xFFAAB2BE, "crimson" to 0xFFE53935, "ocean" to 0xFF1E88E5,
        "violet" to 0xFF8E24AA, "emerald" to 0xFF43A047, "amber" to 0xFFFB8C00, "rose" to 0xFFD81B60,
    )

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

private fun blend(from: Int, to: Int, part: Float): Long {
    fun mix(shift: Int): Long {
        val a = (from shr shift) and 0xFF
        return (a + (((to shr shift) and 0xFF) - a) * part + 0.5f).toLong()
    }
    return 0xFF000000L or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

/** Akisha in tones of the theme's accent, for [tone]; mustard keeps the tones that were drawn for it. */
fun accentTones(accent: Int): LongArray =
    if (accent == AluvioColors.MUSTARD.toInt()) AluvioColors.MUSTARD_TONES
    else longArrayOf(
        blend(accent, 0, 0.6f), blend(accent, 0, 0.22f), blend(accent, 0xFFFFFF, 0.2f),
        blend(accent, 0xFFFFFF, 0.5f), blend(accent, 0xFFFFFF, 0.85f),
    )

/** Theme accents of the phone that sit closer to another icon's colour than to their own. */
private val ACCENT_ICONS = mapOf(0xFFC873DC.toInt() to "violet", 0xFFF0628F.toInt() to "rose")

/** The icon, among the [available] keys, closest to the theme's accent: a custom colour gets the nearest one. */
fun iconFor(accent: Int, available: Collection<String>): String =
    ACCENT_ICONS[accent]?.takeIf { it in available }
        ?: AluvioColors.ICONS.filterKeys { it in available }.minByOrNull { (_, color) ->
        intArrayOf(16, 8, 0).sumOf { shift ->
            val d = ((accent shr shift) and 0xFF) - ((color.toInt() shr shift) and 0xFF)
            d * d
        }
    }?.key ?: "original"

/** Text over the accent: dark on the light ones. */
fun inkOn(accent: Int): Long {
    val luma = 0.213f * ((accent shr 16) and 0xFF) + 0.715f * ((accent shr 8) and 0xFF) + 0.072f * (accent and 0xFF)
    return if (luma > 150f) AluvioColors.INK else AluvioColors.CREAM
}

/** The user's pick for the background gradient: how strong and from where. */
data class GradientLook(val strength: Int = 1, val direction: Int = 0) {
    val factor: Float get() = floatArrayOf(0.6f, 1f, 1.6f)[strength]

    /** Where each of the two or three glows sits, as fractions of the screen. */
    val spots: List<Pair<Float, Float>>
        get() = when (direction) {
            1 -> listOf(0.25f to 1.05f, 0.85f to 0.98f, 0.5f to 0.8f)
            2 -> listOf(0.2f to -0.05f, 0.9f to 0.02f, 0.5f to 0.2f)
            else -> listOf(0.06f to 0.18f, 0.95f to 0.72f, 0.08f to 0.97f)
        }

    fun encode() = "$strength,$direction"

    companion object {
        fun decode(value: String?): GradientLook {
            val parts = value?.split(',').orEmpty().mapNotNull { it.toIntOrNull() }
            return GradientLook(parts.getOrNull(0)?.coerceIn(0, 2) ?: 1, parts.getOrNull(1)?.coerceIn(0, 2) ?: 0)
        }
    }
}
