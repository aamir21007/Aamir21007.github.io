package dolls.art

import dolls.core.Hue
import dolls.core.Xf
import dolls.core.wave

/** OWN is the doll's signature piece, if it has one. */
enum class Hat(val label: String) {
    OWN("Own"), NONE("None"), BEANIE("Beanie"), CAP("Cap"), CROWN("Crown"), PARTY("Party"), WIZARD("Wizard"),
    SPROUT("Sprout"), FLOWER("Flower"), BOW("Bow"), HEADPHONES("Headphones"), NIGHTCAP("Nightcap"), STRAW("Straw hat"), HALO("Halo")
}

enum class Glasses(val label: String) { OWN("Own"), NONE("None"), ROUND("Round"), SHADES("Shades"), STAR("Stars"), HEART("Hearts") }

enum class Neckwear(val label: String) { OWN("Own"), NONE("None"), SCARF("Scarf"), BOWTIE("Bow tie"), BANDANA("Bandana"), BELL("Bell"), MEDAL("Medal") }

enum class Backwear(val label: String) { OWN("Own"), NONE("None"), CAPE("Cape"), BACKPACK("Backpack"), WINGS("Wings") }

/** Clothes any doll can wear. Everything is sized from the doll's own head and body. */
internal object Wardrobe {
    private val t = Xf()
    private const val G = DollPainter.GEAR
    private const val W = DollPainter.GEAR2
    private const val M = DollPainter.METAL
    private const val L = DollPainter.LEAF

    private val ribs = arrayOf(Paints.below(W, -0.45f))
    private val dots = arrayOf(Paints.spots(W, 0.9f, 0.30f, 4))
    private val rings = arrayOf(Paints.stripes(W, 1.6f, 0.34f))
    private val band = arrayOf(Paints.below(W, -0.62f))
    private val badge = arrayOf(Paints.oval(W, 0f, -0.05f, 0.34f, 0.42f))

    // Shapes are cached per head size, so nothing is created while drawing.
    private class Fit(a: Float, c: Float) {
        val beanie = Shape(a * 0.92f, a * 0.62f, c * 0.96f, 2, 2, -0.10f)
        val cuff = Shape(a * 0.97f, 3.1f, c * 1.0f, 2, 4)
        val pom = Shape(4.2f, 4.0f, 4.2f)
        val cap = Shape(a * 0.90f, a * 0.55f, c * 0.95f, 2, 2, -0.08f)
        val brim = Shape(a * 0.62f, 1.5f, 8.5f, 2, 4)
        val cone = Shape(a * 0.44f, a * 0.62f, a * 0.44f, 2, 8, -0.94f)
        val tall = Shape(a * 0.50f, a * 0.86f, a * 0.50f, 2, 8, -0.95f)
        val disc = Shape(a * 0.98f, 1.7f, c * 1.05f, 2, 4)
        val crown = Shape(a * 0.50f, 4.4f, a * 0.50f, 2, 8, 0.14f)
        val straw = Shape(a * 0.60f, 5.6f, a * 0.60f, 2, 4, -0.10f)
        val strawBrim = Shape(a * 1.18f, 1.5f, c * 1.22f, 2, 4)
        val cup = Shape(3.2f, 5.8f, 5.6f, 2, 4)
        val halo = Shape(a * 0.52f, 1.3f, a * 0.40f, 2, 4)
        val sock = Shape(a * 0.86f, a * 0.60f, c * 0.92f, 2, 2, -0.18f)
        val sockTip = Shape(6.6f, 9.5f, 6.0f, 2, 2, -0.45f)
    }

    private val fits = HashMap<DollModel, Fit>()
    private fun fit(m: DollModel) = fits.getOrPut(m) { Fit(m.skull.a, m.skull.c) }

    private val scarf = HashMap<DollModel, Shape>()
    private val tailShape = Shape(3.0f, 6.0f, 1.6f, 2, 4, -0.12f)
    private val capeShape = HashMap<DollModel, Shape>()
    private val pack = Shape(8.5f, 9f, 4.2f, 4, 4)
    private val pocket = Shape(5.4f, 3.4f, 1.8f, 4, 4)
    private val wing = Shape(9.6f, 5.4f, 1.6f, 2, 2, 0f)
    private val leaf = Shape(4.3f, 2.3f, 1.1f, 2, 2)
    private val stem = Shape(0.9f, 3.4f, 0.9f)
    private val petal = Shape(2.5f, 2.5f, 1.2f)
    private val heart = Shape(2.1f, 2.1f, 1.7f)
    private val bead = Shape(1.6f, 1.5f, 1.6f)
    private val bowSide = Shape(4.8f, 3.7f, 2.2f, 2, 2, 0f)
    private val knot = Shape(1.9f, 2.2f, 2.4f, 4, 4)

    private fun put(c: Canvas, s: Shape, slot: Int, team: Int, x: Float, y: Float, z: Float, pitch: Float = 0f, roll: Float = 0f,
                    line: Byte = Ink.SOFT, fur: Float = 0f, paint: Array<Paint>? = null, gloss: Float = 0f, base: Xf, yaw: Float = 0f) {
        t.set(base).move(x, y, z)
        if (yaw != 0f) t.yaw(yaw)
        if (pitch != 0f) t.pitch(pitch)
        if (roll != 0f) t.roll(roll)
        c.solid(s, t, slot, team, line, fur, paint, gloss)
    }

    fun solids(c: Canvas, d: DollPainter, look: Look, p: Pose, time: Float) {
        val m = d.model
        val h = d.bone(Bone.HAT)
        val b = d.bone(Bone.BODY)
        val f = fit(m)
        val f0 = m.frame
        val a = m.skull.a
        when (look.hat) {
            Hat.NONE, Hat.OWN -> {}
            Hat.BEANIE -> {
                put(c, f.beanie, G, Team.HAT, 0f, -1.5f, -0.5f, base = h, paint = rings)
                put(c, f.cuff, W, Team.HAT, 0f, -a * 0.36f, -0.2f, base = h)
                put(c, f.pom, W, Team.PROP, 0f, a * 0.60f, -1f, base = h, fur = 0.22f)
            }
            Hat.CAP -> {
                put(c, f.cap, G, Team.HAT, 0f, -1.5f, -0.5f, base = h, paint = badge)
                put(c, f.brim, G, Team.TRIM, 0f, -a * 0.30f, m.skull.c * 0.72f, base = h, pitch = 0.22f, line = Ink.FULL)
            }
            Hat.CROWN -> {
                put(c, f.crown, M, Team.HAT, 0f, 3.2f, 0f, base = h, gloss = 0.5f)
                for (k in -2..2) put(c, heart, M, Team.HAT, k * a * 0.23f, 8f - (if (k % 2 == 0) 0f else 1.6f), a * 0.40f - kotlin.math.abs(k) * 1.8f, base = h, gloss = 0.5f)
            }
            Hat.PARTY -> {
                put(c, f.cone, G, Team.HAT, 0f, a * 0.42f, 0f, base = h, roll = 0.10f, paint = dots)
                put(c, f.pom, W, Team.PROP, a * 0.11f, a * 1.03f, 0f, base = h, fur = 0.25f)
            }
            Hat.WIZARD -> {
                put(c, f.disc, G, Team.HAT, 0f, 0.4f, 0f, base = h)
                put(c, f.tall, G, Team.HAT, 0.8f, a * 0.72f, 0f, base = h, roll = 0.12f, paint = band)
            }
            Hat.SPROUT -> {
                val s = wave(time * 0.35f) * 0.10f
                put(c, stem, L, Team.HAT, 0f, 2.6f, 0f, base = h, roll = s)
                put(c, leaf, L, Team.HAT, -4.4f, 6.6f, 0f, base = h, roll = 0.42f + s)
                put(c, leaf, L, Team.PROP, 4.4f, 7.0f, 0f, base = h, roll = -0.46f + s)
            }
            Hat.FLOWER -> {
                val x = a * 0.52f; val y = -a * 0.10f; val z = m.skull.c * 0.55f
                for (k in 0 until 5) {
                    val ang = k * 1.2566f + 0.3f
                    put(c, petal, G, Team.HAT, x + kotlin.math.cos(ang) * 3.1f, y + kotlin.math.sin(ang) * 3.1f, z, base = h)
                }
                put(c, heart, M, Team.PROP, x, y, z + 1.4f, base = h, line = Ink.SOFT)
            }
            Hat.BOW -> {
                put(c, bowSide, G, Team.HAT, -4.7f, 1.8f, 3f, base = h, roll = 0.32f)
                put(c, bowSide, G, Team.HAT, 4.7f, 1.8f, 3f, base = h, roll = -0.32f)
                put(c, knot, G, Team.PROP, 0f, 1.6f, 4.6f, base = h)
            }
            Hat.HEADPHONES -> {
                val e = m.frame.hatY
                for (k in -13..13) {
                    val ang = k / 13f * 1.45f
                    put(c, bead, DollPainter.DARK, Team.HAT, kotlin.math.sin(ang) * (a + 1.5f), -e + kotlin.math.cos(ang) * (e + 1.6f), -1.5f, base = h)
                }
                put(c, f.cup, G, Team.PROP, -a - 1.0f, -e, 0f, base = h, gloss = 0.3f)
                put(c, f.cup, G, Team.PROP, a + 1.0f, -e, 0f, base = h, gloss = 0.3f)
            }
            Hat.NIGHTCAP -> {
                val s = wave(time * 0.22f) * 0.08f
                put(c, f.sock, G, Team.HAT, 0f, -1.2f, -0.5f, base = h, paint = rings)
                put(c, f.sockTip, G, Team.HAT, a * 0.62f, a * 0.34f, -1f, base = h, roll = 1.75f + s, paint = rings)
                put(c, f.pom, W, Team.PROP, a * 1.06f, a * 0.08f + s * 12f, 0f, base = h, fur = 0.2f)
                put(c, f.cuff, W, Team.HAT, 0f, -a * 0.34f, -0.2f, base = h, fur = 0.05f)
            }
            Hat.STRAW -> {
                put(c, f.strawBrim, M, Team.HAT, 0f, 0f, 0f, base = h, pitch = 0.10f)
                put(c, f.straw, M, Team.HAT, 0f, 5.0f, 0f, base = h, paint = arrayOf(Paints.below(G, -0.30f)))
            }
            Hat.HALO -> {
                val y = 7.5f + wave(time * 0.5f) * 0.8f
                for (k in 0 until 30) {
                    val ang = k / 30f * 6.2832f
                    put(c, bead, M, Team.HAT, kotlin.math.cos(ang) * a * 0.48f, y + kotlin.math.sin(ang) * 1.9f, kotlin.math.sin(ang) * -6f, base = h, gloss = 0.8f)
                }
            }
        }

        val neckY = f0.collarY - f0.hipY
        val shoulder = f0.collarR - 4.2f
        when (look.neck) {
            Neckwear.SCARF -> {
                val s = scarf.getOrPut(m) { Shape(shoulder + 4.2f, 3.3f, shoulder + 3.4f, 2, 4) }
                put(c, s, G, Team.NECK, 0f, neckY + 0.6f, 0.6f, base = b)
                put(c, tailShape, G, Team.PROP, shoulder * 0.52f, neckY - 6.2f, shoulder * 0.9f + 1.5f, base = b, roll = -0.10f + p.sway, paint = arrayOf(Paints.below(W, -0.72f)))
            }
            Neckwear.BANDANA -> {
                val s = scarf.getOrPut(m) { Shape(shoulder + 4.2f, 3.3f, shoulder + 3.4f, 2, 4) }
                put(c, s, G, Team.NECK, 0f, neckY + 0.4f, 0.4f, base = b)
                put(c, Shapes.bib, G, Team.NECK, 0f, neckY - 4.2f, shoulder * 0.9f + 1.2f, base = b, pitch = -0.15f, paint = dots)
            }
            else -> {}
        }
        when (look.back) {
            Backwear.CAPE -> {
                val top = if (f0.orbit > 0f) 30f else f0.neckY
                val s = capeShape.getOrPut(m) { Shape(shoulder + 5.5f, top * 0.46f, 1.8f, 4, 4, -0.26f) }
                put(c, s, G, Team.BACK, 0f, top * 0.56f - f0.hipY, -shoulder * 0.95f - 2f, base = b, pitch = -0.16f - p.bend * 0.6f + wave(time * 0.6f) * 0.05f)
            }
            Backwear.BACKPACK -> {
                put(c, pack, G, Team.BACK, 0f, neckY - 8.5f + (if (f0.orbit > 0f) 12f else 0f), -shoulder - 3f, base = b)
                put(c, pocket, W, Team.BACK, 0f, neckY - 11f + (if (f0.orbit > 0f) 12f else 0f), -shoulder - 6.8f, base = b)
            }
            Backwear.WINGS -> {
                val flap = wave(time * 1.1f) * 0.22f + p.lift * 0.02f
                val lift = if (f0.orbit > 0f) 12f else 0f
                for (s in floatArrayOf(-1f, 1f)) {
                    put(c, wing, W, Team.BACK, s * (shoulder + 8.5f), neckY - 2.5f + lift, -shoulder * 0.8f, base = b, roll = -s * (0.52f + flap))
                    put(c, wing, W, Team.BACK, s * (shoulder + 6.5f), neckY - 8.5f + lift, -shoulder * 0.8f, base = b, roll = -s * (0.10f + flap * 0.8f))
                }
            }
            else -> {}
        }
    }

    private object Shapes { val bib = Shape(7.2f, 5.2f, 1.6f, 2, 8, 0.92f) }

    // ---- Things that are drawn rather than modelled ------------------------------------------------

    private val roundGlass = Stamp(
        """
        .#####.
        #.....#
        #.....#
        #.....#
        #.....#
        #.....#
        .#####.
        """)
    private val shade = Stamp(
        """
        ########
        #ggggsg#
        #gggsgg#
        #ggsggg#
        .######.
        """)
    private val starGlass = Stamp(
        """
        ....#....
        ...#g#...
        ####g####
        #ggggggg#
        .#ggggg#.
        .#gg#gg#.
        .##...##.
        """)
    private val heartGlass = Stamp(
        """
        .##..##.
        #gg##gg#
        #gggggg#
        #gggggg#
        .#gggg#.
        ..#gg#..
        ...##...
        """)
    private val tie = Stamp(
        """
        ##...##
        #gg#gg#
        #ggkgg#
        #gg#gg#
        ##...##
        """)
    private val bell = Stamp(
        """
        .####.
        #mMMm#
        #mMmm#
        ######
        #mkkm#
        .####.
        """)
    private val medal = Stamp(
        """
        g...g
        .g.g.
        .###.
        #mMm#
        #MMm#
        #mmm#
        .###.
        """)

    fun stamps(c: Canvas, d: DollPainter, look: Look, p: Pose, time: Float) {
        val m = d.model
        val head = d.bone(Bone.HEAD)
        val body = d.bone(Bone.BODY)
        val specs = if (look.glasses == Glasses.OWN) m.ownGlasses else look.glasses
        if (specs != Glasses.NONE && specs != Glasses.OWN && head.i > 0.25f) {
            val art = when (specs) {
                Glasses.ROUND -> roundGlass; Glasses.SHADES -> shade; Glasses.STAR -> starGlass; else -> heartGlass
            }
            val nap = m.frame.headY - m.frame.neckY
            val f = m.face
            val z = m.skull.c * 0.96f
            var lx = 0; var rx = 0; var gy = 0
            for (s in floatArrayOf(-1f, 1f)) {
                val x = Math.round(c.ox + head.px(s * f.eyeX, nap + f.eyeY, z) - 0.5f)
                gy = Math.round(c.oy - head.py(s * f.eyeX, nap + f.eyeY, z) - 0.5f)
                if (s < 0) lx = x else rx = x
                c.stamp(art, x, gy, head.pz(s * f.eyeX, nap + f.eyeY, z) + 3f, Team.TRIM, flip = false) { ch ->
                    when (ch) {
                        '#' -> if (specs == Glasses.ROUND) d.tone(DollPainter.DARK, 1) else d.tone(G, 0)
                        'g' -> if (specs == Glasses.SHADES) d.tone(DollPainter.DARK, 0) else d.tone(G, 3)
                        's' -> if (specs == Glasses.SHADES) d.tone(DollPainter.DARK, 3) else d.tone(G, 5)
                        else -> 0
                    }
                }
            }
            val half = art.w / 2
            for (x in lx + half until rx - half + 1) c.dot(x, gy - (if (specs == Glasses.SHADES) 2 else 1), if (specs == Glasses.ROUND || specs == Glasses.SHADES) d.tone(DollPainter.DARK, 1) else d.tone(G, 0), 60f, Team.TRIM)
        }
        if (body.i > 0.3f) {
            val y = m.frame.collarY - m.frame.hipY - 3f
            val z = m.frame.collarR - 1.2f
            val art = when (look.neck) { Neckwear.BOWTIE -> tie; Neckwear.BELL -> bell; Neckwear.MEDAL -> medal; else -> null }
            if (art != null) {
                val down = if (look.neck == Neckwear.MEDAL) 4f else 0f
                c.stamp(art, Math.round(c.ox + body.px(0f, y - down, z) - 0.5f), Math.round(c.oy - body.py(0f, y - down, z)), body.pz(0f, y, z) + 2f, Team.TRIM) { ch ->
                    when (ch) {
                        '#' -> d.ink(if (look.neck == Neckwear.BOWTIE) G else M)
                        'g' -> d.tone(G, 3); 'k' -> d.tone(G, 1)
                        'm' -> d.tone(M, 3); 'M' -> d.tone(M, 5)
                        else -> 0
                    }
                }
            }
        }
    }
}
