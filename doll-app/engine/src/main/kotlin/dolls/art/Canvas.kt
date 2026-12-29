package dolls.art

import dolls.core.Hue
import dolls.core.Xf
import dolls.core.clamp01
import dolls.core.hash
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * One solid: a "superquadric". With [n]/[m] = 2 it is an egg, 4 is a pillow, 8 is nearly a box, and
 * [taper] narrows one end, which covers cones, caps, cups, ears and limbs with a single primitive.
 *
 * @param a half width, @param b half height, @param c half depth, in art pixels
 */
class Shape(
    @JvmField val a: Float,
    @JvmField val b: Float,
    @JvmField val c: Float = a,
    @JvmField val n: Int = 2,
    @JvmField val m: Int = 2,
    @JvmField val taper: Float = 0f,
)

/** Chooses another colour slot for part of a solid. Coordinates are -1..1 inside the shape. */
fun interface Paint {
    fun slot(x: Float, y: Float, z: Float): Int
}

/** How a solid draws a line over whatever is behind it. */
object Ink {
    const val NONE: Byte = 0
    const val SOFT: Byte = 1
    const val FULL: Byte = 2
    /** Outlined against the background, but blends into its neighbours (fluffy one-piece bodies). */
    const val MELT: Byte = 3
}

/** Small hand-drawn picture. Each character is a colour key; '.' and ' ' are see-through. */
class Stamp(art: String, @JvmField val ox: Int? = null, @JvmField val oy: Int? = null) {
    @JvmField val w: Int
    @JvmField val h: Int
    @JvmField val cells: CharArray

    init {
        val rows = art.trimIndent().trim('\n').split('\n')
        h = rows.size
        w = rows.maxOf { it.length }
        cells = CharArray(w * h) { ' ' }
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> cells[y * w + x] = ch } }
    }

    /** Anchor inside the picture; the centre unless given. */
    val ax get() = ox ?: (w / 2)
    val ay get() = oy ?: (h / 2)

    fun flipped(): Stamp {
        val rows = (0 until h).map { y -> String(CharArray(w) { x -> cells[y * w + (w - 1 - x)] }) }
        return Stamp(rows.joinToString("\n") { it.ifBlank { ".".repeat(w) } }, w - 1 - ax, ay)
    }
}

/**
 * Turns 3-D solids into shaded pixel art.
 *
 * Solids are ray-cast one art pixel at a time into depth, colour-slot and light buffers. [finish] then
 * does what a pixel artist would: contact shadows, a few flat tones with dithering between them, and
 * tinted outlines. Nothing here allocates per frame.
 */
class Canvas(@JvmField val w: Int, @JvmField val h: Int, @JvmField var ox: Int = w / 2, @JvmField var oy: Int = h - 8) {
    /** Finished picture, ARGB. */
    @JvmField val argb = IntArray(w * h)
    @JvmField val group = ByteArray(w * h)
    private val depth = FloatArray(w * h)
    private val slot = ByteArray(w * h)
    private val light = FloatArray(w * h)
    private val ink = ByteArray(w * h)
    private val flat = IntArray(w * h)
    private val dither = ByteArray(w * h)

    /** Working space for whoever draws here. It belongs to the canvas because several dolls are drawn at the same time, on different threads. */
    internal val spare = Xf(); internal val spare2 = Xf()

    /** Rim light colour (0 = none) used for "listening" and "working" glows. */
    @JvmField var rim = 0
    @JvmField var rimPower = 0f

    private var x0 = w; private var y0 = h; private var x1 = 0; private var y1 = 0

    fun clear() {
        argb.fill(0); group.fill(0); depth.fill(FAR); slot.fill(-1); light.fill(0f); ink.fill(0); flat.fill(0); dither.fill(0)
        x0 = w; y0 = h; x1 = 0; y1 = 0
        rim = 0; rimPower = 0f
    }

    private fun touch(px: Int, py: Int) {
        if (px < x0) x0 = px
        if (py < y0) y0 = py
        if (px >= x1) x1 = px + 1
        if (py >= y1) y1 = py + 1
    }

    // Scratch values for the solver.
    private var fv = 0f; private var gx = 0f; private var gy = 0f; private var gz = 0f

    /** Value and gradient of the shape function at a local point; the surface is where [fv] = 0. */
    private fun field(s: Shape, x: Float, y: Float, z: Float) {
        val t = y / s.b
        var wd = 1f + s.taper * t
        var dw = s.taper / s.b
        if (wd < 0.04f) { wd = 0.04f; dw = 0f }
        val ix = 1f / (s.a * wd); val iz = 1f / (s.c * wd)
        val ux = x * ix; val uz = z * iz
        var px = ux * ux; var pz = uz * uz
        var qx = ux; var qz = uz // |u|^(n-1) with sign
        if (s.n >= 4) { qx *= px; qz *= pz; px *= px; pz *= pz }
        if (s.n >= 8) { qx *= px; qz *= pz; px *= px; pz *= pz }
        val sum = px + pz + 1e-9f
        // raised = sum^(m/n); slope = m * sum^(m/n - 1)
        val raised: Float; val slope: Float
        if (s.m == s.n) { raised = sum; slope = s.m.toFloat() }
        else if (s.m == 2 * s.n) { raised = sum * sum; slope = s.m * sum }
        else if (s.m == 4 * s.n) { val q = sum * sum; raised = q * q; slope = s.m * q * sum }
        else if (s.n == 2 * s.m) { raised = sqrt(sum); slope = s.m / raised }
        else { val q = sqrt(sum); raised = sqrt(q); slope = s.m / (q * raised) }
        var py = t * t; var qy = t
        if (s.m >= 4) { qy *= py; py *= py }
        if (s.m >= 8) { qy *= py; py *= py }
        val f = raised + py + 1e-9f
        var root = sqrt(f)
        if (s.m >= 4) root = sqrt(root)
        if (s.m >= 8) root = sqrt(root)
        val dx = slope * qx; val dz = slope * qz
        val k = root / (f * s.m)
        fv = root - 1f
        gx = dx * ix * k
        gz = dz * iz * k
        gy = (s.m * qy / s.b - (dx * ux + dz * uz) * dw / wd) * k
    }

    /**
     * Casts a solid.
     *
     * @param at where it sits, in art pixels (x right, y up, z towards the viewer)
     * @param colour default colour slot; [paint] may override it per pixel
     * @param team outlines are drawn between different teams, not inside one
     * @param fur 0 = smooth, about 0.1 = visibly fluffy edges
     * @param gloss extra highlight, for metal and glass
     * @param calm 0..1 evens out the light, which keeps faces clean and readable
     */
    fun solid(
        s: Shape, at: Xf, colour: Int, team: Int, line: Byte = Ink.SOFT, fur: Float = 0f,
        paint: Array<Paint>? = null, gloss: Float = 0f, shade: Float = 0f, bias: Float = 0f,
        calm: Float = 0f,
    ) {
        val wide = 1f + abs(s.taper) + fur * 1.3f
        val ea = s.a * wide; val eb = s.b * (1f + fur * 1.3f); val ec = s.c * wide
        val hx = abs(at.a) * ea + abs(at.b) * eb + abs(at.c) * ec
        val hy = abs(at.d) * ea + abs(at.e) * eb + abs(at.f) * ec
        val hz = abs(at.g) * ea + abs(at.h) * eb + abs(at.i) * ec
        val left = max(0, floor(ox + at.x - hx).toInt()); val right = min(w - 1, floor(ox + at.x + hx).toInt() + 1)
        val top = max(0, floor(oy - at.y - hy).toInt()); val bottom = min(h - 1, floor(oy - at.y + hy).toInt() + 1)
        if (left > right || top > bottom) return

        // Inverse of the 3×3 part.
        val ca = at.e * at.i - at.f * at.h; val cb = at.f * at.g - at.d * at.i; val cc = at.d * at.h - at.e * at.g
        val det = at.a * ca + at.b * cb + at.c * cc
        if (abs(det) < 1e-6f) return
        val q = 1f / det
        val i00 = ca * q; val i01 = (at.c * at.h - at.b * at.i) * q; val i02 = (at.b * at.f - at.c * at.e) * q
        val i10 = cb * q; val i11 = (at.a * at.i - at.c * at.g) * q; val i12 = (at.c * at.d - at.a * at.f) * q
        val i20 = cc * q; val i21 = (at.b * at.g - at.a * at.h) * q; val i22 = (at.a * at.e - at.b * at.d) * q

        // Ellipsoid of the same size gives a good first guess and a quick miss test.
        val ex = i02 / s.a; val ey = i12 / s.b; val ez = i22 / s.c
        val ea2 = ex * ex + ey * ey + ez * ez
        val plain = s.n == 2 && s.m == 2 && s.taper == 0f
        val anchorX = (ox + at.x).toInt(); val anchorY = (oy - at.y).toInt()

        for (py in top..bottom) {
            val wy = oy - (py + 0.5f) - at.y
            for (px in left..right) {
                val wx = px + 0.5f - ox - at.x
                val lx = i00 * wx + i01 * wy; val ly = i10 * wx + i11 * wy; val lz = i20 * wx + i21 * wy
                var t: Float
                var edge = false
                if (plain) {
                    val bx = lx / s.a; val by = ly / s.b; val bz = lz / s.c
                    val hb = bx * ex + by * ey + bz * ez
                    val hc = bx * bx + by * by + bz * bz - 1f
                    val disc = hb * hb - ea2 * hc
                    if (disc < 0f) {
                        if (fur == 0f) continue
                        t = -hb / ea2; edge = true
                    } else t = (-hb + sqrt(disc)) / ea2
                } else {
                    t = hz
                    var hit = false
                    var last = Float.MAX_VALUE
                    for (k in 0 until 14) {
                        field(s, lx + i02 * t, ly + i12 * t, lz + i22 * t)
                        if (abs(fv) < 0.004f) { hit = true; break }
                        val slope = gx * i02 + gy * i12 + gz * i22
                        if (slope < 1e-5f) { if (fv < 0.02f) hit = true; break }
                        val step = fv / slope
                        t -= step
                        if (t < -hz - 1f) break
                        last = step
                    }
                    if (!hit) {
                        if (abs(last) < 0.05f) hit = true
                        else if (fur == 0f) continue
                        else {
                            val bx = lx / s.a; val by = ly / s.b; val bz = lz / s.c
                            t = -(bx * ex + by * ey + bz * ez) / ea2; edge = true
                        }
                    }
                }
                val x = lx + i02 * t; val y = ly + i12 * t; val z = lz + i22 * t
                val wz = at.z + t + bias
                val p = py * w + px
                if (wz <= depth[p]) continue
                field(s, x, y, z)
                var tuft = 0f
                if (fur > 0f) {
                    // Hair clumps are cells fixed to the body, so fluff moves with the doll and never crawls.
                    tuft = hash(floor(x * 0.42f).toInt() + 50, floor(y * 0.42f).toInt() + 50, floor(z * 0.42f).toInt() + 50)
                    if (edge && fv > fur * tuft) continue
                }
                val nx = i00 * gx + i10 * gy + i20 * gz
                val ny = i01 * gx + i11 * gy + i21 * gz
                val nz = i02 * gx + i12 * gy + i22 * gz
                val il = 1f / sqrt(nx * nx + ny * ny + nz * nz + 1e-12f)
                val dotL = (nx * LX + ny * LY + nz * LZ) * il
                val up = ny * il
                var v = 0.47f + 0.40f * dotL + 0.07f * up + shade
                if (calm > 0f && nz > 0f) v += (0.60f - v) * calm
                if (fur > 0f) v += (tuft - 0.5f) * 0.20f
                if (gloss > 0f) {
                    // Blinn highlight with the half vector between light and viewer.
                    val hl = (nx * HX + ny * HY + nz * HZ) * il
                    if (hl > 0.90f) v += gloss * (hl - 0.90f) * 10f
                }
                var c = colour
                if (paint != null) {
                    val wd = max(0.04f, 1f + s.taper * y / s.b)
                    val u = x / (s.a * wd); val vv = y / s.b; val ww = z / (s.c * wd)
                    for (layer in paint) { val r = layer.slot(u, vv, ww); if (r >= 0) c = r }
                }
                depth[p] = wz
                slot[p] = c.toByte()
                light[p] = v
                group[p] = team.toByte()
                ink[p] = line
                flat[p] = 0
                dither[p] = (((py - anchorY) and 3) * 4 + ((px - anchorX) and 3)).toByte()
                touch(px, py)
            }
        }
    }

    /**
     * Places a hand-drawn [stamp]. With [on] set, it only lands on that team's pixels (a face on a head),
     * so hats, hands and glasses cover it naturally.
     *
     * @param colour maps a character to ARGB; 0 skips the pixel
     */
    inline fun stamp(
        stamp: Stamp, cx: Int, cy: Int, z: Float = 0f, team: Int = 0, on: Int = 0, line: Byte = Ink.NONE,
        flip: Boolean = false, colour: (Char) -> Int,
    ) {
        val left = cx - if (flip) stamp.w - 1 - stamp.ax else stamp.ax
        val top = cy - stamp.ay
        for (y in 0 until stamp.h) for (x in 0 until stamp.w) {
            val ch = stamp.cells[y * stamp.w + if (flip) stamp.w - 1 - x else x]
            if (ch == '.' || ch == ' ') continue
            val c = colour(ch)
            if (c != 0) dot(left + x, top + y, c, z, team, on, line)
        }
    }

    fun dot(px: Int, py: Int, colour: Int, z: Float = 0f, team: Int = 0, on: Int = 0, line: Byte = Ink.NONE) {
        if (px < 0 || py < 0 || px >= w || py >= h) return
        val p = py * w + px
        if (on != 0) {
            if (group[p].toInt() != on) return
        } else {
            if (z < depth[p]) return
            depth[p] = z
            group[p] = team.toByte()
            ink[p] = line
            slot[p] = 0
        }
        val a = colour ushr 24
        flat[p] = if (a == 255) colour else if (flat[p] != 0) Hue.mix(flat[p], colour or OPAQUE_MASK, a / 255f) else colour
        touch(px, py)
    }

    fun teamAt(px: Int, py: Int) = if (px < 0 || py < 0 || px >= w || py >= h) 0 else group[py * w + px].toInt()

    /** Turns the buffers into the final picture. [ramps] is indexed by colour slot. */
    fun finish(ramps: Array<IntArray>, inks: IntArray, outline: Boolean = true) {
        if (x1 <= x0) return
        val left = max(0, x0 - 1); val right = min(w - 1, x1)
        val top = max(0, y0 - 1); val bottom = min(h - 1, y1)
        for (py in top..bottom) for (px in left..right) {
            val p = py * w + px
            val g = group[p]
            if (g.toInt() == 0) {
                if (outline) argb[p] = outerLine(px, py, p, ramps, inks)
                continue
            }
            val s = slot[p].toInt()
            val f = flat[p]
            if (f != 0 && f ushr 24 == 255) { argb[p] = f; continue }

            var v = light[p]
            // Things in front throw a soft shadow down and to the right.
            val sx = px - 1; val sy = py - 2
            if (sx >= 0 && sy >= 0) {
                val o = sy * w + sx
                if (casts(o, p, g)) v -= 0.13f
                else if (py >= 1) {
                    val o2 = (py - 1) * w + px
                    if (casts(o2, p, g)) v -= 0.13f
                }
            }
            val tone = tone(v, dither[p].toInt())
            var c = ramps[s][tone]
            if (rimPower > 0f && rim != 0) {
                val glow = rimAt(px, py, g) * rimPower
                if (glow > 0f && glow * 16f > BAYER[dither[p].toInt()]) c = Hue.mix(c, rim, 0.72f)
            }
            c = innerLine(px, py, p, g, c, ramps, inks)
            argb[p] = if (f != 0) Hue.mix(c, f or OPAQUE_MASK, (f ushr 24) / 255f) else c
        }
    }

    private fun casts(o: Int, p: Int, g: Byte) =
        group[o] != g && group[o].toInt() != 0 && ink[o] != Ink.MELT && depth[o] > depth[p] + 1.5f

    private fun tone(v: Float, d: Int): Int {
        val x = clamp01(v) * (Hue.TONES - 1)
        val i = floor(x).toInt()
        // Only the middle of each step is dithered, so tones stay mostly flat and clean.
        val f = clamp01((x - i - 0.5f) * 2.7f + 0.5f)
        return if (f * 16f > BAYER[d] + 0.5f) min(i + 1, Hue.TONES - 1) else i
    }

    /** 0..1 near the lower right edge of the silhouette. */
    private fun rimAt(px: Int, py: Int, g: Byte): Float {
        for (k in 1..4) {
            val x = px + k; val y = py + k / 2
            if (x >= w || y >= h) return 1f
            if (group[y * w + x].toInt() == 0) return 1f - (k - 1) * 0.24f
        }
        return 0f
    }

    private fun outerLine(px: Int, py: Int, p: Int, ramps: Array<IntArray>, inks: IntArray): Int {
        // The neighbour nearest the viewer decides the tint.
        var best = -1; var z = FAR
        if (px > 0 && group[p - 1].toInt() != 0 && ink[p - 1] != Ink.NONE && depth[p - 1] > z) { best = p - 1; z = depth[p - 1] }
        if (px < w - 1 && group[p + 1].toInt() != 0 && ink[p + 1] != Ink.NONE && depth[p + 1] > z) { best = p + 1; z = depth[p + 1] }
        if (py > 0 && group[p - w].toInt() != 0 && ink[p - w] != Ink.NONE && depth[p - w] > z) { best = p - w; z = depth[p - w] }
        if (py < h - 1 && group[p + w].toInt() != 0 && ink[p + w] != Ink.NONE && depth[p + w] > z) { best = p + w }
        return if (best < 0) 0 else inks[slot[best].toInt()]
    }

    private fun innerLine(px: Int, py: Int, p: Int, g: Byte, c: Int, ramps: Array<IntArray>, inks: IntArray): Int {
        var hard = false; var soft = false
        val z = depth[p]
        for (k in 0 until 4) {
            val x = px + NX[k]; val y = py + NY[k]
            if (x < 0 || y < 0 || x >= w || y >= h) continue
            val o = y * w + x
            if (group[o] == g || group[o].toInt() == 0) continue
            if (depth[o] > z + 0.6f) { if (ink[o] == Ink.FULL) hard = true else if (ink[o] == Ink.SOFT) soft = true }
        }
        val s = slot[p].toInt()
        return if (hard) inks[s] else if (soft) ramps[s][0] else c
    }

    companion object {
        const val FAR = -1e9f
        const val OPAQUE_MASK = 0xFF000000.toInt()
        private val NX = intArrayOf(-1, 1, 0, 0)
        private val NY = intArrayOf(0, 0, -1, 1)
        private val BAYER = floatArrayOf(0f, 8f, 2f, 10f, 12f, 4f, 14f, 6f, 3f, 11f, 1f, 9f, 15f, 7f, 13f, 5f)

        // Key light: high, a little left, in front.
        private const val LX = -0.44f; private const val LY = 0.68f; private const val LZ = 0.585f
        private const val HX = -0.247f; private const val HY = 0.382f; private const val HZ = 0.890f
    }
}
