package dolls.art

import dolls.core.TAU
import dolls.core.Xf
import dolls.core.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Things a doll can hold, ride or play with. */
enum class Prop {
    NONE, COOKIE, CUP, BOOK, BALLS, GUM, UKULELE, PHONE, DUMBBELL, WAND, BALLOON, UMBRELLA, BOARD, SIGN, LAPTOP,
    LENS, SNOOZE, FLY, BELL, PILLOW, HEADSET, PAPER_PLANE, TRUMPET, CART
}

/** Draws props out of the same solids as the dolls, so they share light, outlines and turning. */
internal object Props {
    /** Height of the very top of the head, hat included. */
    private fun DollPainter.crownY() = bone(Bone.HAT).y + hatRise()

    private const val RED = DollPainter.P_RED
    private const val BLUE = DollPainter.P_BLUE
    private const val WOOD = DollPainter.P_WOOD
    private const val PAPER = DollPainter.P_PAPER
    private const val PINK = DollPainter.P_PINK
    private const val GREY = DollPainter.P_GREY
    private const val GOLD = DollPainter.P_GOLD
    private const val GLASS = DollPainter.P_GLASS
    private const val DARK = DollPainter.DARK

    private fun put(
        c: Canvas, s: Shape, slot: Int, x: Float, y: Float, z: Float, roll: Float = 0f, pitch: Float = 0f, yaw: Float = 0f,
        base: Xf? = null, team: Int = Team.PROP, line: Byte = Ink.FULL, paint: Array<Paint>? = null, gloss: Float = 0f,
    ) {
        val t = c.spare
        if (base != null) t.set(base).move(x, y, z) else { t.identity(); t.x = x; t.y = y; t.z = z }
        if (yaw != 0f) t.yaw(yaw)
        if (pitch != 0f) t.pitch(pitch)
        if (roll != 0f) t.roll(roll)
        c.solid(s, t, slot, team, line, 0f, paint, gloss)
    }

    private val cookie = Shape(5f, 5f, 1.8f, 2, 2)
    private val chips = arrayOf(Paints.spots(DARK, 0.55f, 0.24f, 3), Paints.oval(DARK, -0.35f, 0.3f, 0.16f, 0.16f), Paints.oval(DARK, 0.3f, -0.1f, 0.18f, 0.18f), Paints.oval(DARK, -0.1f, -0.45f, 0.16f, 0.16f))
    private val bite = Shape(3f, 3f, 3f)
    private val cup = Shape(3.8f, 5.2f, 3.8f, 2, 8, 0.12f)
    private val cupPaint = arrayOf(Paints.below(DARK, -0.55f), Paints.above(PAPER, 0.66f))
    private val straw = Shape(0.9f, 4.6f, 0.9f, 2, 8)
    private val page = Shape(5.2f, 4.3f, 0.9f, 8, 8)
    private val cover = Shape(5.7f, 4.7f, 0.8f, 8, 8)
    private val spine = Shape(1.2f, 4.7f, 1f, 4, 8)
    private val title = arrayOf(Paints.oval(GOLD, 0.05f, 0.12f, 0.34f, 0.36f), Paints.oval(RED, 0.05f, 0.12f, 0.14f, 0.15f))
    private val ball = Shape(3.1f, 3.1f, 3.1f)
    private val bead = Shape(1f, 1f, 1f)
    private val body = Shape(5.6f, 4.6f, 2f, 2, 4)
    private val bodyTop = Shape(4.4f, 3.8f, 2f, 2, 4)
    private val neck = Shape(1.1f, 6.4f, 1f, 8, 8)
    private val pegs = Shape(1.9f, 1.8f, 1f, 4, 4)
    private val slab = Shape(3.7f, 5.8f, 1f, 8, 8)
    private val phoneGlass = arrayOf(Paints.panel(GLASS, 0f, 0.02f, 0.74f, 0.80f))
    private val bar = Shape(0.9f, 5.6f, 0.9f, 2, 8)
    private val weight = Shape(3f, 1.7f, 3f, 2, 8)
    private val stick = Shape(0.8f, 5.4f, 0.8f, 2, 8)
    private val balloon = Shape(8.4f, 9.4f, 8.4f, 2, 2, 0.10f)
    private val canopy = Shape(14.5f, 7.2f, 14.5f, 2, 2, -0.30f)
    private val canopyPaint = arrayOf(Paints.upright(PAPER, 6f, 0.5f, 0.25f))
    private val deck = Shape(13f, 1.3f, 4.2f, 4, 8)
    private val wheel = Shape(1.9f, 1.9f, 1.6f)
    private val board = Shape(14f, 9f, 1.1f, 8, 8)
    private val boardEdge = arrayOf<Paint>(Paint { u, v, _ -> if (kotlin.math.abs(u) > 0.88f || kotlin.math.abs(v) > 0.82f) WOOD else -1 })
    private val screen = Shape(8.4f, 5.6f, 0.8f, 8, 8)
    private val lid = arrayOf(Paints.oval(PAPER, 0f, 0f, 0.18f, 0.24f))
    private val keys = Shape(8.6f, 0.9f, 4.6f, 8, 8)
    private val ring = Shape(1.1f, 1.1f, 1.1f)
    private val fly = Shape(1.6f, 1.3f, 1.3f)
    private val flyWing = Shape(1.9f, 1.1f, 0.6f)
    private val bell = Shape(5f, 5f, 5f, 2, 4, -0.34f)
    private val pillow = Shape(9.5f, 4.4f, 6.4f, 4, 2)
    private val horn = Shape(4.2f, 4.6f, 4.2f, 2, 8, 0.86f)
    private val cartBody = Shape(17f, 4.6f, 7.4f, 4, 4)
    private val cartSeat = Shape(5.6f, 4.4f, 6.4f, 4, 4)
    private val cartWheel = Shape(3.9f, 3.9f, 2.2f, 2, 2)
    private val hub = arrayOf(Paints.oval(PAPER, 0f, 0f, 0.42f, 0.42f))
    private val cartPaint = arrayOf(Paints.band(PAPER, -0.12f, 0.16f))

    /**
     * @param arg 0..1 progress that a few props use (bites taken, bubble size, board angle…)
     */
    fun draw(c: Canvas, d: DollPainter, p: Pose, kind: Prop, arg: Float, time: Float) {
        val l = d.handL; val r = d.handR
        val mx = (l[0] + r[0]) / 2; val my = (l[1] + r[1]) / 2; val mz = maxOf(l[2], r[2])
        val f = d.model.frame
        val head = d.bone(Bone.HEAD)
        val nap = f.headY - f.neckY
        when (kind) {
            Prop.NONE -> {}
            Prop.COOKIE -> if (arg < 0.98f) {
                put(c, cookie, WOOD, mx, my + 1f, mz + 2.4f, paint = chips)
            }
            Prop.CUP -> {
                put(c, cup, PINK, mx, my + 1f, mz + 1.6f, paint = cupPaint, gloss = 0.3f)
                put(c, straw, RED, mx + 0.8f, my + 8.6f, mz + 1.6f, roll = 0.14f, line = Ink.SOFT)
            }
            Prop.BOOK -> {
                // Seen from the front, so we get the cover and the doll gets the story.
                val open = 0.42f; val by = my - 3.5f
                for (q in SIDE) {
                    put(c, page, PAPER, mx + q * 4.8f, by + 1.5f, mz + 1.2f, yaw = q * open, pitch = 0.16f, line = Ink.SOFT)
                    put(c, cover, RED, mx + q * 5.1f, by, mz + 2.6f, yaw = q * open, pitch = 0.16f, paint = if (q > 0) title else null)
                }
                put(c, spine, RED, mx, by, mz + 4.4f, pitch = 0.16f, line = Ink.SOFT)
                if (arg > 0f && arg < 1f) put(c, page, PAPER, mx + cos(arg * PI.toFloat()) * 5f, by + 3f + sin(arg * PI.toFloat()) * 4f, mz + 0.4f, roll = cos(arg * PI.toFloat()) * -0.35f, line = Ink.SOFT)
            }
            Prop.BALLS -> for (k in 0 until 3) {
                // Three balls on one arc, a third of a loop apart.
                val u = (time * 1.05f + k / 3f) % 1f
                val across = lerp(l[0], r[0], u)
                val h = my + 4f + sin(u * PI.toFloat()) * (d.model.height + 9f - my)
                put(c, ball, intArrayOf(RED, GOLD, BLUE)[k], across, h, mz + 5f, gloss = 0.4f)
            }
            Prop.GUM -> if (arg > 0.02f) {
                val y = nap + d.model.face.mouthY
                val s = 1.4f + arg * 8.4f
                val t = c.spare; t.set(head).move(0f, y, d.model.skull.c + s * 0.7f)
                c.solid(gum(s), t, PINK, Team.PROP, Ink.FULL, 0f, null, 0.7f)
            }
            Prop.UKULELE -> {
                val b = d.bone(Bone.BODY)
                val y = f.shoulderY - f.hipY - 6f; val z = f.shoulderX + 6.5f
                val tilt = -1.12f
                put(c, neck, DARK, 9.6f, y + 4.6f, z + 0.6f, roll = -tilt, base = b)
                put(c, pegs, WOOD, 16.4f, y + 7.9f, z + 0.6f, roll = -tilt, base = b)
                put(c, bodyTop, WOOD, 1.8f, y + 0.8f, z, roll = -tilt, base = b)
                put(c, body, WOOD, -2.6f, y - 1.4f, z, roll = -tilt, base = b, paint = arrayOf(Paints.oval(DARK, 0f, 0.62f, 0.30f, 0.30f)))
            }
            Prop.PHONE -> put(c, slab, DARK, r[0] + 1.5f, r[1] + 3.5f, r[2] + 3f, roll = 0.16f, yaw = -0.35f, paint = phoneGlass)
            Prop.DUMBBELL -> {
                put(c, bar, GREY, mx, my + 1f, mz + 1f, roll = 1.5708f)
                put(c, weight, DARK, mx - 9f, my + 1f, mz + 1f, roll = 1.5708f, gloss = 0.3f)
                put(c, weight, DARK, mx + 9f, my + 1f, mz + 1f, roll = 1.5708f, gloss = 0.3f)
            }
            Prop.WAND -> {
                put(c, stick, DARK, r[0] + 1.2f, r[1] + 5f, r[2] + 1.5f, roll = 0.3f)
                put(c, ring, PAPER, r[0] + 2.8f, r[1] + 10.2f, r[2] + 1.6f)
            }
            Prop.BALLOON -> {
                val sw = sin(time * 1.7f) * 2.2f
                // Always clear of the head, whatever hat is on it.
                val bx = r[0] + 1f + sw; val by = maxOf(r[1] + 25f, d.crownY() + 11f)
                for (k in 1..13) { val u = k / 14f; c.dot((c.ox + lerp(r[0], bx, u)).toInt(), (c.oy - lerp(r[1], by - 9f, u)).toInt(), 0xFFF3EBDC.toInt(), r[2] - 0.5f, Team.PROP) }
                put(c, bead, RED, bx - sw * 0.1f, by - 9.6f, r[2], line = Ink.FULL)
                put(c, balloon, RED, bx, by, r[2], roll = sw * 0.03f, gloss = 0.8f)
            }
            Prop.UMBRELLA -> {
                val ux = r[0]; val uy = r[1]
                val sw = sin(time * 2.1f) * 0.10f
                val top = maxOf(uy + 18f, d.crownY() + 7f)
                val pole = top - uy
                val t = c.spare; t.identity(); t.x = ux + sw * pole * 0.5f; t.y = uy + pole * 0.5f; t.z = r[2]; t.roll(sw).scale(1f, pole / 22f + 0.12f, 1f)
                c.solid(Shape12, t, WOOD, Team.PROP, Ink.FULL)
                put(c, canopy, BLUE, ux + sw * pole - 5f, top, r[2] - 1f, roll = sw, paint = canopyPaint)
            }
            Prop.BOARD -> {
                val root = d.bone(Bone.ROOT)
                put(c, deck, WOOD, 0f, -1.2f, 2f, base = root, team = Team.BACK, paint = arrayOf(Paints.below(RED, 0f)))
                for (s in SIDE) for (q in SIDE) put(c, wheel, GOLD, s * 8f, -3.6f, 2f + q * 2.6f, base = root)
            }
            Prop.SIGN -> {
                // Held low and in front, so the face stays visible above it.
                put(c, board, PAPER, mx, my - 6.5f, maxOf(mz, d.model.skull.c + 2f) + 2f, roll = sin(time * 2f) * 0.04f, paint = boardEdge)
            }
            Prop.LAPTOP -> {
                put(c, keys, GREY, mx, my - 1.6f, mz + 3f)
                put(c, screen, GREY, mx, my + 3.4f, mz + 8.2f, pitch = 0.20f, paint = lid)
            }
            Prop.LENS -> {
                put(c, stick, WOOD, r[0] + 1.5f, r[1] + 1f, r[2] + 1f, roll = 0.4f)
                val cx = r[0] + 5.6f; val cy = r[1] + 9.6f
                for (k in 0 until 12) { val a = k / 12f * TAU; put(c, ring, GOLD, cx + cos(a) * 5f, cy + sin(a) * 5f, r[2] + 2f) }
                put(c, glassDisc, GLASS, cx, cy, r[2] + 1.2f, line = Ink.NONE, gloss = 0.9f)
            }
            Prop.SNOOZE -> if (arg > 0.03f) {
                // Sleep bubble at the nose.
                val s = 0.8f + arg * 4.6f
                val t = c.spare; t.set(head).move(4.4f + s * 0.7f, nap + d.model.face.mouthY + 3.4f, d.model.skull.c + 1f)
                c.solid(gum(s), t, GLASS, Team.PROP, Ink.SOFT, 0f, null, 0.9f)
            }
            Prop.FLY -> {
                val a = time * 5.2f
                val fx = head.x + sin(a * 0.63f) * 20f + 4f; val fy = head.y + nap + 6f + cos(a) * 6f
                val flap = if ((time * 24).toInt() % 2 == 0) 0.6f else -0.2f
                put(c, fly, DARK, fx, fy, 20f, line = Ink.NONE)
                put(c, flyWing, GLASS, fx - 1.2f, fy + 1.6f, 19f, roll = flap, line = Ink.NONE)
                put(c, flyWing, GLASS, fx + 1.4f, fy + 1.6f, 19f, roll = -flap, line = Ink.NONE)
            }
            Prop.BELL -> {
                val sw = sin(time * 15f) * 0.5f * arg
                put(c, bell, GOLD, r[0] + 1f, r[1] + 5.4f, r[2] + 1.6f, roll = sw, gloss = 0.7f)
                put(c, bead, DARK, r[0] + 1f - sw * 6f, r[1] + 0.2f, r[2] + 1.6f)
                put(c, ring, GOLD, r[0] + 1f + sw * 3f, r[1] + 11f, r[2] + 1.6f)
            }
            Prop.PILLOW -> put(c, pillow, PAPER, p.x + 2f, 4f, -8f, team = Team.BACK)
            Prop.HEADSET -> {}
            Prop.PAPER_PLANE -> {
                put(c, plane, PAPER, r[0] + 3.5f, r[1] + 3.5f, r[2] + 6f, roll = 0.95f, paint = fold)
            }
            Prop.TRUMPET -> {
                val y = nap + d.model.face.mouthY
                put(c, stick, GOLD, 0f, y - 0.4f, d.model.skull.c + 6.5f, base = head, pitch = 1.42f, gloss = 0.6f)
                put(c, horn, GOLD, 0f, y + 0.6f, d.model.skull.c + 13.5f, base = head, pitch = 1.42f, gloss = 0.6f)
            }
            Prop.CART -> {
                // A tiny convertible: the doll sits in it.
                val root = d.bone(Bone.ROOT)
                put(c, cartSeat, RED, 0f, 5f, -5f, base = root, team = Team.BACK)
                put(c, cartBody, RED, 0f, 1.6f, 7f, base = root, paint = cartPaint, gloss = 0.35f)
                for (s in SIDE) {
                    put(c, cartWheel, DARK, s * 9.6f, -3.2f, 13f, base = root, team = Team.NECK, paint = hub)
                    put(c, bead, GOLD, s * 15.4f, 3f, 12.6f, base = root, team = Team.TRIM)
                }
            }
        }
    }

    private val Shape12 = Shape(0.9f, 11f, 0.9f, 2, 8)
    private val glassDisc = Shape(4.4f, 4.4f, 0.6f)
    private val plane = Shape(4.4f, 6f, 0.8f, 2, 8, -0.95f)
    private val fold = arrayOf(Paints.only(Paints.oval(GREY, 0f, -0.2f, 0.16f, 1.2f)) { _, _, w -> w > 0f })
    private val SIDE = floatArrayOf(-1f, 1f)
    private val gums = arrayOfNulls<Shape>(48)
    private fun gum(s: Float): Shape {
        val i = (s * 4).toInt().coerceIn(1, 47)
        return gums[i] ?: Shape(i / 4f, i / 4f, i / 4f).also { gums[i] = it }
    }
}
