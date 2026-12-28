package dolls.scene

import dolls.art.Canvas
import dolls.art.Ink
import dolls.art.Paint
import dolls.art.Shape
import dolls.core.Dice
import dolls.core.Hue
import dolls.core.TAU
import dolls.core.Xf
import dolls.core.clamp
import dolls.core.clamp01
import dolls.core.fract
import dolls.core.lerp
import dolls.core.wave
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A steady random number for any position. */
private fun hash(v: Float): Float = dolls.core.hash(v.toRawBits(), 911)

/**
 * The little country the dolls live in: one long landscape with four places in it. Moving [camera] from 0 to 3
 * travels from the meadow to the blossom hill, the pond and the workshop. Everything is stored as material
 * numbers, so the light can change at any moment without redrawing the world.
 */
class Meadow(val w: Int, val h: Int, private val seed: Int = 7, level: Float = 0.592f) {
    val argb = IntArray(w * h)
    /** Row the dolls stand on. */
    val ground = (h * level).toInt()
    var camera = 0f
    private val pondY = ground + 33

    private class Layer(val w: Int, val h: Int, val top: Int, val speed: Float) { val px = ByteArray(w * h) }
    private class Sprite(val w: Int, val h: Int, val ox: Int, val oy: Int, val px: ByteArray)

    private val lut = IntArray(Mat.entries.size * TONES)
    private var litFor: Light? = null
    private val skyRow = IntArray(h * 2)
    private val layers = ArrayList<Layer>()
    private val clouds = ArrayList<Sprite>()
    private val reach = (GAP * 3 + w + 8)

    init { build() }

    // ---- Painting a frame ----------------------------------------------------------------------------

    fun draw(light: Light, t: Float) {
        if (light !== litFor) relight(light)
        sky(light, t)
        val pan = camera * GAP
        // Clouds pass behind the hills.
        for (i in 0 until 5) {
            val s = clouds[i % clouds.size]; val span = w + 90
            val x = ((hash(i * 7.3f + seed) * span + t * (1.3f + i * 0.37f) - pan * 0.10f) % span + span) % span - 45
            blit(s, x.toInt(), (ground * (0.17f + 0.105f * ((i * 3) % 5))).toInt() + (wave(t * 0.02f + i) * 2f).toInt())
        }
        for (l in layers) paint(l, (pan * l.speed))
        water(t, pan)
        if (light.lamps > 0.05f) fireflies(t, pan, light.lamps)
    }

    private fun relight(light: Light) {
        litFor = light
        for (m in Mat.entries) { val r = if (m == Mat.CLOUD) intArrayOf(0xB9D0D6, 0xC9DCE0, 0xDBE9EA, 0xEDF5F3, 0xFBFDFA, 0xFFFFFF, 0xB9D0D6) else Hue.ramp(m.rgb).let { it + Hue.mix(it[0], 0x10201E or Light.OPAQUE, 0.35f) }
            for (t in 0 until TONES) lut[m.ordinal * TONES + t] = light.lit(r[min(t, r.size - 1)], m.far, m.glow) }
        // The sky, in calm bands with a dithered seam between them.
        val horizon = ground * 0.90f
        for (y in 0 until h) { val u = clamp01(y / horizon); for (k in 0..1) { val v = floor(u * 13f + k * 0.5f) / 13f; val c = if (v < 0.55f) Hue.mix(light.skyTop or Light.OPAQUE, light.skyMid or Light.OPAQUE, v / 0.55f) else Hue.mix(light.skyMid or Light.OPAQUE, light.skyLow or Light.OPAQUE, (v - 0.55f) / 0.45f); skyRow[y * 2 + k] = c } }
    }

    private fun sky(light: Light, t: Float) {
        val end = min(h, ground + 4)
        for (y in 0 until end) { val a = skyRow[y * 2]; val b = skyRow[y * 2 + 1]; val o = y * w; if (a == b) java.util.Arrays.fill(argb, o, o + w, a) else for (x in 0 until w) argb[o + x] = if ((x + y) and 1 == 0) a else b }
        if (light.stars > 0.02f) for (i in 0 until 70) {
            val x = (hash(i * 3.17f) * w).toInt(); val y = (hash(i * 5.71f + 2f) * ground * 0.62f).toInt(); val tw = 0.55f + 0.45f * wave(t * (0.10f + hash(i * 1.3f) * 0.22f) + hash(i * 9.1f))
            val k = light.stars * tw * (0.35f + 0.65f * hash(i * 2.9f)); dot(x, y, 0xFFF4DA, k); if (i % 9 == 0) { dot(x - 1, y, 0xFFF4DA, k * 0.4f); dot(x + 1, y, 0xFFF4DA, k * 0.4f); dot(x, y - 1, 0xFFF4DA, k * 0.4f); dot(x, y + 1, 0xFFF4DA, k * 0.4f) }
        }
        // Sun by day, moon by night, sharing the same spot in the sky.
        val cx = (w * 0.77f - camera * 9f).toInt(); val cy = (ground * 0.44f).toInt(); val moon = light.stars > 0.35f; val r = if (moon) 9f else 11f
        val core = if (moon) 0xF7EFD8 else 0xFFF3C9; val halo = if (moon) 0xBFD6D2 else 0xFFE9B0
        for (y in -34..34) for (x in -34..34) {
            val d = sqrt((x * x + y * y).toFloat()); if (d > 33f) continue
            if (d <= r) { val bite = moon && sqrt((x - 4f) * (x - 4f) + (y + 3f) * (y + 3f)) < 7.4f; if (!bite) dot(cx + x, cy + y, if (moon && hash((x / 2) * 3.1f + (y / 2) * 7.7f) > 0.86f) 0xE3D9BE else core, 1f) else dot(cx + x, cy + y, halo, 0.10f) }
            else { val g = (1f - (d - r) / (33f - r)); if (g * 16f > BAYER[(y and 3) * 4 + (x and 3)] + 3) dot(cx + x, cy + y, halo, if (moon) 0.10f else 0.22f) }
        }
    }

    private fun dot(x: Int, y: Int, c: Int, k: Float) { if (x in 0 until w && y in 0 until h && k > 0f) { val p = y * w + x; argb[p] = if (k >= 1f) c or Light.OPAQUE else Hue.mix(argb[p], c or Light.OPAQUE, k) } }

    private fun blit(s: Sprite, x: Int, y: Int) {
        for (yy in 0 until s.h) { val py = y - s.oy + yy; if (py !in 0 until h) continue; for (xx in 0 until s.w) { val v = s.px[yy * s.w + xx].toInt() and 255; val px = x - s.ox + xx; if (v != 0 && px in 0 until w) argb[py * w + px] = lut[v] } }
    }

    private fun paint(l: Layer, pan: Float) {
        val off = pan.toInt()
        for (y in 0 until l.h) {
            val o = (l.top + y) * w; if (l.top + y >= h || l.top + y < 0) continue; val r = y * l.w
            for (x in 0 until w) { val sx = x + off; if (sx in 0 until l.w) { val v = l.px[r + sx].toInt() and 255; if (v != 0) argb[o + x] = lut[v] } }
        }
    }

    /** Slow glints on the pond. */
    private fun water(t: Float, pan: Float) {
        val cx = GAP + w / 2 - pan
        if (cx < -POND || cx > w + POND) return
        for (i in 0 until 16) {
            val u = hash(i * 4.7f) * 2 - 1; val v = hash(i * 8.3f + 1f) * 2 - 1; val long = 3 + (hash(i * 2.2f) * 7).toInt()
            val x = (cx + u * POND * 0.72f + wave(t * 0.05f + i * 0.31f) * 4f).toInt(); val y = pondY + (v * 13f).toInt()
            if (abs(u) * 0.9f + abs(v) * 0.5f > 0.95f) continue
            val k = clamp01(wave(t * 0.11f + hash(i * 6.1f)) * 0.9f)
            for (j in 0 until long) { val px = x + j; if (px in 0 until w && y in 0 until h && isWater(px + pan.toInt(), y)) dot(px, y, lut[Mat.GLINT.ordinal * TONES + 4] and 0xFFFFFF, k * 0.75f) }
        }
    }
    private fun isWater(x: Int, y: Int): Boolean { val l = layers.last(); val yy = y - l.top; if (x !in 0 until l.w || yy !in 0 until l.h) return false; return (l.px[yy * l.w + x].toInt() and 255) / TONES == Mat.WATER.ordinal }

    private fun fireflies(t: Float, pan: Float, k: Float) {
        for (i in 0 until 22) {
            val x = hash(i * 3.3f + 5f) * reach + wave(t * 0.06f + i * 0.7f) * 14f - pan; val y = ground - 34f + hash(i * 7.7f) * 70f + wave(t * 0.09f + i * 0.37f) * 9f
            val a = clamp01(wave(t * 0.23f + hash(i * 1.9f)) * 1.3f) * k; val px = x.toInt(); val py = y.toInt()
            dot(px, py, 0xFFF1A6, a); dot(px - 1, py, 0xFFDD7A, a * 0.35f); dot(px + 1, py, 0xFFDD7A, a * 0.35f); dot(px, py - 1, 0xFFDD7A, a * 0.35f); dot(px, py + 1, 0xFFDD7A, a * 0.35f)
        }
    }

    // ---- Building the world once ---------------------------------------------------------------------

    private fun code(m: Mat, tone: Int) = (m.ordinal * TONES + tone).toByte()
    private fun shade(v: Float, x: Int, y: Int): Int { val f = clamp01(v) * 5f; val i = floor(f).toInt(); val r = clamp01((f - i - 0.5f) * 2.2f + 0.5f); return if (r * 16f > BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) min(5, i + 1) else i }

    private fun hills(top: Int, bottom: Int, speed: Float, m: Mat, light: Float, line: (Int) -> Float): Layer {
        val l = Layer((GAP * 3 * speed).toInt() + w + 8, bottom - top, top, speed)
        for (x in 0 until l.w) { val y0 = line(x) - top; for (y in max(0, y0.toInt()) until l.h) {
            val deep = y - y0; val patch = noise(x * 0.045f, (y + top) * 0.10f) * 0.20f - 0.10f
            val slope = clamp((line(x + 3) - line(x - 3)) * 0.05f, -0.16f, 0.16f)
            val v = light + (if (deep < 1.5f) 0.26f else 0.12f * (1 - clamp01(deep / 26f))) - slope + patch - clamp01(deep / 90f) * 0.16f
            l.px[y * l.w + x] = code(m, shade(v, x, y))
        } }
        return l
    }

    private fun noise(x: Float, y: Float): Float {
        val ix = floor(x); val iy = floor(y); val fx = x - ix; val fy = y - iy; val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy)
        fun n(a: Float, b: Float) = hash(a * 1.31f + b * 57.7f + seed)
        return lerp(lerp(n(ix, iy), n(ix + 1, iy), u), lerp(n(ix, iy + 1), n(ix + 1, iy + 1), u), v)
    }

    private fun stick(l: Layer, s: Sprite, x: Int, y: Int, flip: Boolean = false) {
        for (yy in 0 until s.h) { val py = y - s.oy + yy - l.top; if (py !in 0 until l.h) continue; for (xx in 0 until s.w) { val v = s.px[yy * s.w + if (flip) s.w - 1 - xx else xx]; val px = x - (if (flip) s.w - 1 - s.ox else s.ox) + xx; if (v.toInt() != 0 && px in 0 until l.w) l.px[py * l.w + px] = v } }
    }

    /** Solids drawn with the dolls' own renderer, kept as material numbers. */
    private fun model(w: Int, h: Int, line: Boolean = true, body: Model.() -> Unit): Sprite {
        val c = Canvas(w, h, w / 2, h - 3); c.clear(); Model(c).body()
        val ramps = Array(Mat.entries.size) { m -> IntArray(Hue.TONES) { Light.OPAQUE or (m * TONES + it) } }; val inks = IntArray(Mat.entries.size) { Light.OPAQUE or (it * TONES + 6) }
        c.finish(ramps, inks, line)
        return Sprite(w, h, w / 2, h - 3, ByteArray(w * h) { if (c.argb[it] ushr 24 == 255) (c.argb[it] and 255).toByte() else 0 })
    }
    private class Model(val c: Canvas) {
        private var team = 1
        fun put(m: Mat, x: Float, y: Float, a: Float, b: Float, z: Float = 0f, d: Float = a, n: Int = 2, k: Int = 2, taper: Float = 0f, roll: Float = 0f, fur: Float = 0f, group: Int = 0, line: Byte = Ink.SOFT, turn: Float = 0f, paint: Paint? = null) {
            val at = Xf().identity().move(x, y, z); if (turn != 0f) at.yaw(turn); if (roll != 0f) at.roll(roll)
            c.solid(Shape(a, b, d, n, k, taper), at, m.ordinal, if (group != 0) 100 + group else team++, line, fur, paint = paint?.let { arrayOf(it) })
        }
    }

    private fun tree(leaf: Mat, d: Dice, big: Float = 1f) = model((78 * big).toInt(), (92 * big).toInt()) {
        put(Mat.TRUNK, 0f, 14f * big, 4.2f * big, 16f * big, taper = -0.25f, line = Ink.FULL)
        put(Mat.TRUNK, 8f * big, 30f * big, 1.8f * big, 8f * big, roll = -0.7f)
        val balls = listOf(floatArrayOf(-15f, 40f, 13f), floatArrayOf(14f, 42f, 14f), floatArrayOf(0f, 38f, 14f), floatArrayOf(-8f, 54f, 14f), floatArrayOf(9f, 57f, 13f), floatArrayOf(0f, 66f, 12f))
        for ((i, b) in balls.withIndex()) put(leaf, (b[0] + d.range(-2f, 2f)) * big, b[1] * big, b[2] * big, b[2] * 0.88f * big, z = (6 - i) * 1.5f + d.range(-2f, 2f), fur = 0.17f, line = Ink.SOFT)
    }
    private fun pine(m: Mat, high: Float) = model((high * 0.72f).toInt() + 6, high.toInt() + 8, line = m != Mat.PINEFAR) {
        put(Mat.TRUNK, 0f, high * 0.08f, high * 0.045f, high * 0.10f)
        for (i in 0 until 3) put(m, 0f, high * (0.28f + i * 0.21f), high * (0.29f - i * 0.065f), high * 0.17f, z = i * 1.2f, m = m, high = high)
    }
    private fun Model.put(mm: Mat, x: Float, y: Float, a: Float, b: Float, z: Float, m: Mat, high: Float) = put(mm, x, y, a, b, z, d = a, taper = -0.82f, fur = 0.10f)
    private fun bush(m: Mat, dots: Mat?, d: Dice) = model(46, 26) {
        for (i in 0 until 4) put(m, -13f + i * 8.6f + d.range(-1f, 1f), 7f + (i % 2) * 3f, 8f, 7.4f, z = d.range(-3f, 3f), fur = 0.16f)
        if (dots != null) for (i in 0 until 6) put(dots, d.range(-15f, 15f), d.range(5f, 15f), 1.3f, 1.3f, z = 12f, line = Ink.NONE)
    }
    private fun rock(d: Dice) = model(30, 20) { put(Mat.ROCK, 0f, 5f, 9f, 6.4f, n = 4, k = 4, roll = d.range(-0.15f, 0.15f), line = Ink.FULL); put(Mat.ROCK, 8f, 3f, 4.4f, 3.4f, z = 5f, n = 4, k = 4, line = Ink.FULL) }
    private fun mushroom(big: Float, d: Dice) = model((30 * big).toInt(), (30 * big).toInt()) {
        put(Mat.WHITE, 0f, 6f * big, 3f * big, 7f * big, taper = -0.2f, line = Ink.FULL)
        put(Mat.RED, 0f, 14f * big, 10f * big, 6.6f * big, z = 2f, line = Ink.FULL, taper = -0.25f, paint = Paint { x, y, z -> val u = fract(x * 1.5f + 0.2f) - 0.5f; val v = fract(y * 1.3f + z * 0.7f + floor(x * 1.5f + 0.2f) * 0.5f) - 0.5f; if (u * u + v * v < 0.075f) Mat.WHITE.ordinal else -1 })
    }
    private fun stump() = model(72, 34) {
        val bark = Paint { x, y, z -> val u = fract(kotlin.math.atan2(x, z) * 3.4f + 0.05f * sin(y * 7f) + 0.1f); if (u < 0.13f && y < 0.86f) Mat.DOOR.ordinal else -1 }
        put(Mat.TRUNK, 0f, 8.4f, 18.5f, 10f, n = 2, k = 8, group = 1, line = Ink.FULL, paint = bark)
        put(Mat.TRUNK, -17f, 2.7f, 7.5f, 3.4f, z = 7f, group = 1, line = Ink.FULL); put(Mat.TRUNK, 17.5f, 2.6f, 7.8f, 3.2f, z = 6f, group = 1, line = Ink.FULL); put(Mat.TRUNK, 4f, 1.9f, 6.6f, 2.9f, z = 17f, group = 1, line = Ink.FULL)
        put(Mat.WOOD, 0f, 18.4f, 20.5f, 2.6f, z = 0.5f, n = 2, k = 4, line = Ink.FULL)
    }
    private fun lamp() = model(24, 46) {
        put(Mat.IRON, 0f, 14f, 1.4f, 15f, n = 4, k = 8, line = Ink.FULL); put(Mat.IRON, 0f, 28f, 4.6f, 1.2f, n = 4, k = 4, line = Ink.FULL); put(Mat.LAMP, 0f, 33f, 4f, 4.6f, n = 4, k = 4, line = Ink.FULL); put(Mat.IRON, 0f, 38.6f, 5f, 2.2f, taper = -0.7f, line = Ink.FULL)
    }
    private fun fence() = model(66, 24) { for (i in 0 until 5) put(Mat.WOOD, -26f + i * 13f, 7f, 1.9f, 8.6f, n = 4, k = 4, line = Ink.FULL); for (y in intArrayOf(5, 11)) put(Mat.WOOD, 0f, y.toFloat(), 31f, 1.4f, z = 1.4f, n = 8, k = 8, line = Ink.FULL) }
    private fun sign() = model(40, 38) { put(Mat.WOOD, 0f, 11f, 1.7f, 13f, n = 4, k = 8, line = Ink.FULL); put(Mat.WOOD, 3f, 24f, 11f, 3.6f, z = 2f, d = 1.6f, n = 8, k = 8, line = Ink.FULL, roll = 0.05f); put(Mat.WOOD, -3f, 16f, 10f, 3.2f, z = 2f, d = 1.6f, n = 8, k = 8, line = Ink.FULL, roll = -0.06f) }

    /** The workshop: a round little cottage under an acorn cap. */
    private fun house(wall: Mat, roof: Mat, big: Float) = model((96 * big).toInt(), (92 * big).toInt()) {
        val t = 0.34f
        put(wall, 0f, 16f * big, 24f * big, 18f * big, d = 20f * big, n = 4, k = 4, line = Ink.FULL, turn = t, paint = Paint { x, y, z ->
            fun disc(cx: Float, cy: Float, r: Float) = (x - cx) * (x - cx) * 1.5f + (y - cy) * (y - cy)  < r * r
            if (z < 0.2f) -1
            else if (abs(x - 0.02f) < 0.25f && (y < -0.16f || disc(0.02f, -0.16f, 0.30f))) (if (abs(x - 0.02f) > 0.19f || (y > -0.16f && !disc(0.02f, -0.16f, 0.235f))) Mat.WOOD.ordinal else Mat.DOOR.ordinal)
            else if (disc(0.62f, 0.02f, 0.27f)) (if (!disc(0.62f, 0.02f, 0.20f) || abs(x - 0.62f) < 0.03f || abs(y - 0.02f) < 0.04f) Mat.DOOR.ordinal else Mat.WINDOW.ordinal)
            else if (disc(-0.60f, 0.02f, 0.27f)) (if (!disc(-0.60f, 0.02f, 0.20f) || abs(x + 0.60f) < 0.03f || abs(y - 0.02f) < 0.04f) Mat.DOOR.ordinal else Mat.WINDOW.ordinal)
            else -1 })
        put(roof, 0f, 38f * big, 35f * big, 20f * big, d = 30f * big, z = 2f, n = 2, k = 2, taper = -0.12f, line = Ink.FULL, turn = t, paint = Paint { x, y, z ->
            val row = y * 5.5f; val ang = kotlin.math.atan2(x, z) * 4.2f + (floor(row).toInt() and 1) * 0.5f; val u = fract(ang) - 0.5f; if (row - floor(row) < 0.16f + 0.5f * u * u * 4f * 0.5f && y > -0.5f) Mat.DOOR.ordinal else -1 })
        put(Mat.TRUNK, 1f * big, 62f * big, 2.6f * big, 6f * big, z = 2f, taper = -0.2f, roll = -0.28f, line = Ink.FULL)
        put(Mat.LEAF2, 7f * big, 66f * big, 5f * big, 2.6f * big, z = 3f, roll = 0.5f, line = Ink.FULL)
        put(Mat.ROCK, 23f * big, 52f * big, 3.4f * big, 9f * big, z = -6f, n = 4, k = 8, line = Ink.FULL, turn = t)
    }
    private fun cloud(d: Dice, n: Int) = model(20 + n * 13, 34, line = false) { for (i in 0 until n) { val u = i / (n - 1f) * 2 - 1; put(Mat.CLOUD, u * n * 5.2f, 8f + (1 - u * u) * 7f + d.range(-1f, 1f), 7f + (1 - u * u) * 4.6f, 6f + (1 - u * u) * 4f, z = d.range(-2f, 2f), fur = 0.05f, line = Ink.NONE, group = 1) } }

    private fun build() {
        val d = Dice(seed.toLong()); val g = ground.toFloat()
        for (n in intArrayOf(5, 7, 4, 6)) clouds += cloud(d, n)

        layers += hills((g - 118).toInt(), ground, 0.16f, Mat.FAR, 0.62f) { x -> g - 74 - 24 * sin(x * 0.021f + 1.1f) - 11 * sin(x * 0.053f + 0.4f) - 4 * sin(x * 0.12f) }
        layers += hills((g - 100).toInt(), ground, 0.28f, Mat.RIDGE, 0.58f) { x -> g - 52 - 15 * sin(x * 0.024f + 3.3f) - 8 * sin(x * 0.061f + 1.9f) }
        val mid = hills((g - 150).toInt(), ground, 0.46f, Mat.MID, 0.60f) { x -> g - 31 - 11 * sin(x * 0.028f + 5.0f) - 5 * sin(x * 0.07f) }
        val midLine = { x: Int -> (g - 31 - 11 * sin(x * 0.028f + 5.0f) - 5 * sin(x * 0.07f)).toInt() }
        for (i in 0 until 26) { val x = (hash(i * 2.3f + 4f) * mid.w).toInt(); stick(mid, pine(Mat.PINEFAR, 16f + hash(i * 1.7f) * 12f), x, midLine(x) + 3) }
        (w * 0.24f).toInt().let { x -> stick(mid, house(Mat.WALLFAR, Mat.ROOFFAR, 0.46f), x, midLine(x) + 4) }
        layers += mid

        val nearLine = { x: Int -> (g - 13 - 6 * sin(x * 0.030f + 0.7f) - 3 * sin(x * 0.083f + 2f)) }
        val near = hills((g - 110).toInt(), ground + 6, 0.74f, Mat.NEAR, 0.60f) { x -> nearLine(x) }
        for (i in 0 until 9) { val x = (near.w * (i + hash(i * 4.1f)) / 9f).toInt(); stick(near, pine(Mat.PINE, 30f + hash(i * 3.7f) * 20f), x, nearLine(x).toInt() + 5) }
        for (i in 0 until 9) { val x = (near.w * (i + hash(i * 8.1f + 1f)) / 9f).toInt(); stick(near, bush(if (i % 2 == 0) Mat.LEAF else Mat.LEAF2, null, d), x, nearLine(x).toInt() + 5) }
        layers += near

        // The ground the dolls stand on, all the way down to the bottom of the screen.
        val front = Layer(reach, h - (ground - 96), ground - 96, 1f); layers += front
        val edge = { x: Int -> (g - 5 - 2.2f * sin(x * 0.045f) - 1.2f * sin(x * 0.13f + 1f)) - front.top }
        val pond = GAP + w / 2
        for (x in 0 until front.w) for (y in max(0, edge(x).toInt()) until front.h) {
            val deep = y - edge(x); val wy = y + front.top; val along = clamp01(deep / (h - ground).toFloat())
            val patch = noise(x * 0.028f, wy * 0.052f); val m = if (patch + (hash((x / 2) * 3.3f + (y / 2) * 7.1f) - 0.5f) * 0.10f > 0.60f) Mat.DEEP else Mat.GRASS
            var v = 0.66f + (if (deep < 1.4f) 0.24f else 0f) + (noise(x * 0.08f, wy * 0.16f) - 0.5f) * 0.20f - along * 0.20f
            // A sandy path strolls through all four places.
            val py = ground + 74 + 13 * sin(x * 0.016f + 0.8f) + 5 * sin(x * 0.041f); val pw = 8.5f + 2.4f * sin(x * 0.05f); val off = abs(wy - py)
            var mat = m; if (off < pw) { mat = Mat.PATH; v = 0.70f + (noise(x * 0.14f, wy * 0.3f) - 0.5f) * 0.22f - (if (wy < py - pw + 1.6f) 0.24f else 0f) } else if (off < pw + 1.4f) v -= 0.16f
            // The pond, with a darker shore.
            val pu = (x - pond) / POND.toFloat(); val pv = (wy - pondY) / 18f; val pr = pu * pu + pv * pv + (noise(x * 0.07f, wy * 0.11f) - 0.5f) * 0.22f
            if (pr < 1f) { mat = Mat.WATER; v = 0.56f + pv * 0.18f + (noise(x * 0.05f, wy * 0.28f) - 0.5f) * 0.24f - (if (pr > 0.86f && pv < 0) 0.22f else 0f) } else if (pr < 1.16f) { mat = Mat.PATH; v = 0.62f }
            front.px[y * front.w + x] = code(mat, shade(v, x, wy))
        }
        fun solidGrass(x: Int, wy: Int): Boolean { val y = wy - front.top; if (x !in 0 until front.w || y !in 0 until front.h) return false; val m = (front.px[y * front.w + x].toInt() and 255) / TONES; return m == Mat.GRASS.ordinal || m == Mat.DEEP.ordinal }
        fun set(x: Int, wy: Int, m: Mat, tone: Int) { val y = wy - front.top; if (x in 0 until front.w && y in 0 until front.h) front.px[y * front.w + x] = code(m, tone) }
        // Tufts, then flowers in loose families.
        for (i in 0 until front.w * 2) { val x = d.int(front.w); val y = ground + 2 + d.int(h - ground - 4); if (!solidGrass(x, y) || !solidGrass(x, y - 3)) continue; val m = if (d.chance(0.5f)) Mat.DEEP else Mat.GRASS; val t = if (d.chance(0.55f)) 5 else 1; set(x, y, m, t); set(x, y - 1, m, t); if (d.chance(0.7f)) { set(x - 1, y - 2, m, t); set(x + 1, y - 2, m, t) } }
        for (i in 0 until front.w / 11) {
            val cx = d.int(front.w); val cy = ground + 8 + d.int(h - ground - 14); val m = d.pick(listOf(Mat.WHITE, Mat.YELLOW, Mat.PINK, Mat.RED, Mat.BLUE, Mat.WHITE)); val heart = if (m == Mat.YELLOW) Mat.RED else Mat.YELLOW
            repeat(3 + d.int(5)) { val x = cx + d.int(21) - 10; val y = cy + d.int(13) - 6; if (!solidGrass(x, y) || !solidGrass(x, y + 3) || !solidGrass(x + 2, y) || !solidGrass(x - 2, y)) return@repeat
                set(x, y + 2, Mat.DEEP, 1); set(x, y + 3, Mat.DEEP, 1); set(x - 1, y, m, 4); set(x + 1, y, m, 3); set(x, y - 1, m, 5); set(x, y + 1, m, 3); set(x, y, heart, 4) }
        }

        fun at(place: Int, u: Float) = GAP * place + (w * u).toInt()
        val floor = ground - 2
        // The meadow
        stick(front, tree(Mat.LEAF, d, 1.12f), at(0, 0.04f), floor + 2); stick(front, fence(), at(0, 0.90f), floor); stick(front, bush(Mat.LEAF2, Mat.WHITE, d), at(0, 0.70f), floor + 1); stick(front, rock(d), at(0, 0.27f), floor + 3)
        // The blossom hill
        stick(front, tree(Mat.BLOSSOM, d, 1.16f), at(1, 0.93f), floor + 2); stick(front, tree(Mat.BLOSSOM, d, 0.8f), at(1, 0.02f), floor + 1); stick(front, stump(), at(1, 0.5f), floor + 9); stick(front, bush(Mat.LEAF, Mat.PINK, d), at(1, 0.20f), floor + 2)
        // The pond
        stick(front, mushroom(1.35f, d), at(2, 0.10f), floor + 3); stick(front, mushroom(0.8f, d), at(2, 0.19f), floor + 5); stick(front, lamp(), at(2, 0.84f), floor + 2); stick(front, bush(Mat.LEAF, null, d), at(2, 0.96f), floor + 1); stick(front, rock(d), at(2, 0.72f), floor + 6)
        for (i in 0 until 7) { val x = pond + (d.range(-0.66f, 0.66f) * POND).toInt(); val y = pondY + d.range(-6f, 11f).toInt(); for (yy in -2..2) for (xx in -6..6) if (xx * xx / 36f + yy * yy / 5f <= 1f && !(xx > 1 && abs(yy) < 1)) set(x + xx, y + yy, Mat.LILY, if (yy < 0) 4 else 3); if (i % 3 == 0) { set(x, y - 2, Mat.PINK, 4); set(x - 1, y - 3, Mat.PINK, 5); set(x + 1, y - 3, Mat.PINK, 4); set(x, y - 4, Mat.WHITE, 4); set(x, y - 3, Mat.YELLOW, 4) } }
        // The workshop
        stick(front, house(Mat.WALL, Mat.ROOF, 1.05f), at(3, 0.76f), floor + 3); stick(front, lamp(), at(3, 0.40f), floor + 2); stick(front, sign(), at(3, 0.14f), floor + 2); stick(front, bush(Mat.LEAF2, Mat.YELLOW, d), at(3, 0.99f), floor + 5); stick(front, tree(Mat.LEAF2, d, 0.9f), at(3, -0.10f), floor + 1)
    }

    companion object {
        /** Distance between two places, in art pixels. */
        const val GAP = 236
        private const val POND = 74
        private const val TONES = 7
        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    }
}
