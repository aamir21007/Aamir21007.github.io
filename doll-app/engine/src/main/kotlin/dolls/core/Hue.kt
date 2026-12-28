package dolls.core

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Colour work happens in OKLCH, where "a bit darker" and "a bit warmer" look even across hues.
 * Every doll colour becomes a six-step ramp here, so any colour a person picks still shades well.
 */
class Lch(val l: Float, val c: Float, val h: Float) {
    fun toRgb(): Int {
        // Pull chroma in until the colour fits sRGB, instead of clipping channels (which shifts hue).
        var k = c
        repeat(12) {
            val v = linear(l, k, h)
            if (v[0] in -0.001f..1.001f && v[1] in -0.001f..1.001f && v[2] in -0.001f..1.001f) return pack(v)
            k *= 0.88f
        }
        return pack(linear(l, 0f, h))
    }

    companion object {
        fun of(rgb: Int): Lch {
            val r = toLinear((rgb shr 16 and 255) / 255f)
            val g = toLinear((rgb shr 8 and 255) / 255f)
            val b = toLinear((rgb and 255) / 255f)
            val l = cbrt(0.41222146f * r + 0.53633255f * g + 0.051445995f * b)
            val m = cbrt(0.2119035f * r + 0.6806995f * g + 0.10739696f * b)
            val s = cbrt(0.08830246f * r + 0.28171885f * g + 0.6299787f * b)
            val oa = 1.9779985f * l - 2.4285922f * m + 0.4505937f * s
            val ob = 0.025904037f * l + 0.78277177f * m - 0.80867577f * s
            return Lch(0.21045426f * l + 0.7936178f * m - 0.004072047f * s, sqrt(oa * oa + ob * ob), atan2(ob, oa))
        }

        private fun linear(l: Float, c: Float, h: Float): FloatArray {
            val oa = c * cos(h); val ob = c * sin(h)
            val x = l + 0.39633778f * oa + 0.21580376f * ob
            val y = l - 0.105561346f * oa - 0.06385417f * ob
            val z = l - 0.08948418f * oa - 1.2914855f * ob
            val lx = x * x * x; val ly = y * y * y; val lz = z * z * z
            return floatArrayOf(
                4.0767417f * lx - 3.3077116f * ly + 0.23096994f * lz,
                -1.268438f * lx + 2.6097574f * ly - 0.34131938f * lz,
                -0.0041960863f * lx - 0.7034186f * ly + 1.7076147f * lz,
            )
        }

        private fun toLinear(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
        private fun toSrgb(v: Float): Int {
            val u = clamp01(v)
            val s = if (u <= 0.0031308f) u * 12.92f else 1.055f * u.pow(1 / 2.4f) - 0.055f
            return (s * 255).roundToInt().coerceIn(0, 255)
        }

        private fun pack(v: FloatArray) = OPAQUE or (toSrgb(v[0]) shl 16) or (toSrgb(v[1]) shl 8) or toSrgb(v[2])
    }
}

const val OPAQUE = 0xFF000000.toInt()

object Hue {
    const val TONES = 6
    private const val WARM = 1.75f   // where highlights drift: sunlight
    private const val COOL = -1.75f  // where shadows of cool colours drift: evening blue
    private const val EMBER = 0.42f  // where shadows of skin, sand and gold drift: warm brown, never green

    /** Moves hue [h] towards [to] by at most [by] radians, the short way round. */
    private fun bend(h: Float, to: Float, by: Float): Float {
        var d = to - h
        while (d > TAU / 2) d -= TAU
        while (d < -TAU / 2) d += TAU
        return h + clamp(d, -by, by)
    }

    private fun dusk(h: Float) = if (h > -0.7f && h < 2.05f) EMBER else COOL

    /** Deepest shade first, brightest last; the picked colour itself sits at index 3. */
    fun ramp(rgb: Int): IntArray {
        val k = Lch.of(rgb)
        // Near-white and near-black need their steps squeezed so they do not leave the range.
        val up = (1f - k.l).coerceIn(0.03f, 0.24f)
        val down = (k.l - 0.08f).coerceIn(0.06f, 0.42f)
        fun dark(t: Float, turn: Float) =
            Lch(k.l - down * t, k.c * (1f + 0.22f * t) + 0.006f * t, bend(k.h, dusk(k.h), turn)).toRgb()
        fun light(t: Float, turn: Float) =
            Lch(k.l + up * t, k.c * (1f - 0.35f * t), bend(k.h, WARM, turn)).toRgb()
        return intArrayOf(dark(0.80f, 0.55f), dark(0.50f, 0.36f), dark(0.24f, 0.16f), rgb or OPAQUE, light(0.40f, 0.10f), light(0.78f, 0.18f))
    }

    /** Tinted near-black for outlines: never pure black, always related to the fill. */
    fun ink(rgb: Int): Int {
        val k = Lch.of(rgb)
        return Lch(lerp(0.235f, 0.20f, clamp01(1 - k.l)), (k.c * 0.55f).coerceIn(0.012f, 0.06f), bend(k.h, dusk(k.h), 0.35f)).toRgb()
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        val u = clamp01(t)
        fun ch(s: Int) = lerp((a shr s and 255).toFloat(), (b shr s and 255).toFloat(), u).roundToInt()
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun lightness(rgb: Int) = Lch.of(rgb).l
    fun shift(rgb: Int, dl: Float = 0f, dc: Float = 1f, dh: Float = 0f): Int {
        val k = Lch.of(rgb)
        return Lch(clamp01(k.l + dl), k.c * dc, k.h + dh).toRgb()
    }
}
