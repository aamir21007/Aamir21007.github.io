package dolls.scene

import dolls.core.Hue
import dolls.core.clamp
import dolls.core.clamp01
import dolls.core.lerp

/** Daylight, moonlight and everything between, for one moment of the day. */
class Light(
    val skyTop: Int, val skyMid: Int, val skyLow: Int,
    /** Colour the light multiplies everything with. */
    val r: Float, val g: Float, val b: Float,
    val stars: Float, val lamps: Float,
) {
    /** 0 = pitch dark, 1 = noon; decides whether text over the scene should be light or dark. */
    val bright get() = clamp01((r + g + b) / 3f)

    companion object {
        private class Key(val hour: Float, val light: Light)
        private val night = Light(0x0D1F2C, 0x173845, 0x33605F, 0.40f, 0.55f, 0.66f, 1f, 1f)
        private val keys = listOf(
            Key(0f, night), Key(4.6f, night),
            Key(6.1f, Light(0x6E93A8, 0xE9BBA6, 0xFCDDB0, 0.98f, 0.86f, 0.80f, 0.10f, 0.5f)),
            Key(7.8f, Light(0x86C3D4, 0xC2E4DE, 0xFBF0D2, 1f, 0.98f, 0.92f, 0f, 0f)),
            Key(12f, Light(0x6FBBD0, 0xA9DDDC, 0xE6F5E3, 1f, 1f, 1f, 0f, 0f)),
            Key(16.6f, Light(0x80BBCB, 0xDFE0C6, 0xFFDFA6, 1.03f, 0.96f, 0.85f, 0f, 0f)),
            Key(18.6f, Light(0x587E98, 0xE99F86, 0xFFC784, 0.98f, 0.78f, 0.70f, 0.05f, 0.7f)),
            Key(20.2f, Light(0x1D3B50, 0x4C6B80, 0xC48F86, 0.58f, 0.62f, 0.72f, 0.7f, 1f)),
            Key(21.6f, night), Key(24f, night),
        )

        fun at(hour: Float): Light {
            val h = ((hour % 24f) + 24f) % 24f
            val i = keys.indexOfLast { it.hour <= h }.coerceIn(0, keys.size - 2)
            val a = keys[i]; val b = keys[i + 1]; val t = clamp01((h - a.hour) / (b.hour - a.hour)); return mix(a.light, b.light, t)
        }

        fun mix(a: Light, b: Light, t: Float) = if (t <= 0f) a else if (t >= 1f) b else Light(
            blend(a.skyTop, b.skyTop, t), blend(a.skyMid, b.skyMid, t), blend(a.skyLow, b.skyLow, t),
            lerp(a.r, b.r, t), lerp(a.g, b.g, t), lerp(a.b, b.b, t), lerp(a.stars, b.stars, t), lerp(a.lamps, b.lamps, t),
        )
        private fun blend(a: Int, b: Int, t: Float) = Hue.mix(a or OPAQUE, b or OPAQUE, t) and 0xFFFFFF
        internal const val OPAQUE = 0xFF000000.toInt()
    }

    internal fun lit(c: Int, far: Float, glow: Boolean): Int {
        var rr = (c shr 16 and 255).toFloat(); var gg = (c shr 8 and 255).toFloat(); var bb = (c and 255).toFloat()
        if (glow) { val k = lamps; rr = lerp(rr * r * 0.75f, 255f, k * 0.9f); gg = lerp(gg * g * 0.8f, 214f, k * 0.86f); bb = lerp(bb * b * 0.9f, 140f, k * 0.72f) }
        else { rr *= r; gg *= g; bb *= b }
        // Air between you and the hills.
        rr = lerp(rr, (skyLow shr 16 and 255).toFloat(), far); gg = lerp(gg, (skyLow shr 8 and 255).toFloat(), far); bb = lerp(bb, (skyLow and 255).toFloat(), far)
        return OPAQUE or (clamp(rr, 0f, 255f).toInt() shl 16) or (clamp(gg, 0f, 255f).toInt() shl 8) or clamp(bb, 0f, 255f).toInt()
    }
}

/** Everything the landscape is made of. */
internal enum class Mat(val rgb: Int, val far: Float = 0f, val glow: Boolean = false) {
    NONE(0), FAR(0x8FB4B4, 0.62f), RIDGE(0x7DAA9C, 0.42f), MID(0x79AE88, 0.24f), NEAR(0x6DA874, 0.09f), GRASS(0x79B466), DEEP(0x5B9A5F), PATH(0xE6CD9E),
    TRUNK(0x8E6248), LEAF(0x5B9F68), LEAF2(0x86B957), BLOSSOM(0xF6B3B4), PINE(0x3F8068), PINEFAR(0x5E9583, 0.30f), ROCK(0xAAB2AE), WALL(0xF4E6CC), ROOF(0xDB6B50), DOOR(0x82553F), WINDOW(0xBFDDE0, 0f, true),
    WATER(0x74BFC6), GLINT(0xE2F6F2), LILY(0x67AA66), PINK(0xF493A0), RED(0xE4574C), WHITE(0xFFF7EA), YELLOW(0xF9CF5C), BLUE(0x6F9FDB), WOOD(0xCB9E6E), LAMP(0xFFE9B8, 0f, true), IRON(0x55686C), CLOUD(0xFFFFFF, 0.16f), WALLFAR(0xF4E6CC, 0.18f), ROOFFAR(0xDB6B50, 0.18f),
}
