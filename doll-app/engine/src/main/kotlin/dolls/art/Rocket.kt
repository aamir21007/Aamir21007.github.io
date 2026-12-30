package dolls.art

import dolls.core.Xf
import dolls.core.clamp01
import dolls.core.lerp
import dolls.core.wave
import kotlin.math.abs
import kotlin.math.max

/**
 * The toy rocket of Skydive Mode. Nobody picks it in the wardrobe: it comes flying when the mode is switched on, and
 * leaves the same way. On the back it hangs crosswise, the nose on one side and the fins on the other, so that it can be
 * seen from the front as well; when it fires it swings upright. It takes the colour of the doll's accessories.
 *
 * Whoever moves the doll sets these values, [DollPainter] draws them.
 */
class Rocket {
    @JvmField var on = false
    /** How far away it still is, in art pixels. (0, 0) is its place on the back. */
    @JvmField var side = 0f
    @JvmField var rise = 0f
    /** 1 = full size. Smaller is further away. */
    @JvmField var size = 1f
    /** Its own turn while it is on the way, in radians. */
    @JvmField var roll = 0f
    /** 0 = slung across the back, 1 = upright and ready to push. */
    @JvmField var ready = 0f
    /** The flame, from nothing to 1. */
    @JvmField var burn = 0f
    val strapped get() = on && size > 0.99f && abs(side) < 0.5f && abs(rise) < 0.5f

    fun off() { on = false; side = 0f; rise = 0f; size = 1f; roll = 0f; ready = 0f; burn = 0f }

    /** The end the smoke comes out of, in canvas pixels, after it has been drawn. */
    @JvmField val tail = FloatArray(2)

    internal fun draw(c: Canvas, d: DollPainter, time: Float) {
        if (!on) return
        val f = d.model.frame; val round = f.orbit > 0f; val shoulder = f.collarR - 4.2f
        val at = if (strapped) 1f - ready else 0f; val big = lerp(if (round) 1.54f else 1.38f, if (round) 1.5f else 1.28f, ready); val k0 = big * size
        val t = c.spare2.set(d.bone(Bone.BODY)).move(side - at * 0.5f, (if (round) f.orbit * (0.62f - at * 0.02f) else f.collarY - f.hipY - 8f + at * 5f) + rise, -(if (round) f.orbit * 0.9f else shoulder) - 5.2f * big)
        t.roll(SLUNG * at + roll).scale(k0, k0, k0)
        fun put(s: Shape, slot: Int, x: Float, y: Float, z: Float, team: Int = Team.BACK, roll: Float = 0f, yaw: Float = 0f, line: Byte = Ink.SOFT, paint: Array<Paint>? = null, gloss: Float = 0f, shade: Float = 0f) {
            val w = c.spare.set(t).move(x, y, z); if (yaw != 0f) w.yaw(yaw); if (roll != 0f) w.roll(roll); c.solid(s, w, slot, team, line, 0f, paint, gloss, shade)
        }
        put(hull, DollPainter.P_PAPER, 0f, 0f, 0f, paint = marks, gloss = 0.35f)
        put(nose, DollPainter.GEAR, 0f, 13.4f, 0f, gloss = 0.4f)
        for (s in SIDES) put(fin, DollPainter.GEAR, s * 7.4f, -9.6f, 0f, roll = -s * 0.40f, line = Ink.FULL)
        put(keel, DollPainter.GEAR, 0f, -9.6f, -6.4f)
        put(nozzle, DollPainter.METAL, 0f, -13.6f, 0f)
        val k = clamp01(burn)
        if (k > 0.03f) {
            // It flickers in steps, like everything drawn with pixels.
            val flick = 1f + (wave(time * 13f) * 0.10f + wave(time * 21f + 0.3f) * 0.08f); val long = (3f + 6.5f * k) * flick; val wide = 2.5f + 1.6f * k
            put(flame(wide, long, 0), DollPainter.FIRE, 0f, -14.8f - long * 0.86f, 0f, Team.TRIM, line = Ink.NONE)
            put(flame(wide * 0.62f, long * 0.66f, 1), DollPainter.GLOW, 0f, -14.6f - long * 0.60f, 2.2f, Team.TRIM, line = Ink.NONE, shade = 0.30f)
        }
        tail[0] = c.ox + t.px(0f, -17f - 8f * k, 0f); tail[1] = c.oy - t.py(0f, -17f - 8f * k, 0f)
        // Straps, so that it shows from the front that it is carried.
        if (strapped && !round) for (s in SIDES) { val w = c.spare.set(d.bone(Bone.BODY)).move(s * shoulder * 0.62f, f.collarY - f.hipY - 4.6f, shoulder * 0.80f).pitch(-0.10f); c.solid(strap, w, DollPainter.GEAR2, Team.PROP, Ink.SOFT) }
    }

    /** Flames change all the time; their shapes are kept in steps, so that drawing makes nothing new. */
    private fun flame(wide: Float, long: Float, kind: Int): Shape { val i = max(0, (long * 2f).toInt().coerceAtMost(FLAMES - 1)); return flames[kind][i] ?: Shape(wide, long, wide, 2, 2, 0.62f).also { flames[kind][i] = it } }
    private val flames = Array(2) { arrayOfNulls<Shape>(FLAMES) }

    private companion object {
        const val SLUNG = -1.26f; const val FLAMES = 40
        val SIDES = floatArrayOf(-1f, 1f)
        val hull = Shape(6.4f, 12.4f, 6.4f, 2, 4, -0.16f)
        val nose = Shape(5.3f, 5.8f, 5.3f, 2, 2, -0.55f)
        val fin = Shape(4.2f, 5.6f, 1.3f, 2, 4, -0.62f)
        val keel = Shape(1.3f, 5.6f, 4.2f, 2, 4, -0.62f)
        val nozzle = Shape(4.1f, 2.4f, 4.1f, 2, 8, -0.24f)
        val strap = Shape(1.6f, 5.6f, 2.2f, 2, 4)
        /** A stripe round the belly and a round window on either side. */
        val marks = arrayOf(Paints.band(DollPainter.GEAR, -0.36f, -0.16f), Paints.patch(DollPainter.METAL, 1f, 0.42f, 0f, 0.86f), Paints.patch(DollPainter.P_GLASS, 1f, 0.42f, 0f, 0.93f), Paints.patch(DollPainter.METAL, -1f, 0.42f, 0f, 0.86f), Paints.patch(DollPainter.P_GLASS, -1f, 0.42f, 0f, 0.93f))
    }
}
