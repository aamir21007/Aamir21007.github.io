package dolls.art

import dolls.core.Hue
import dolls.core.TAU
import dolls.core.Xf
import dolls.core.clamp
import dolls.core.clamp01
import dolls.core.hash
import dolls.core.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** What a solid hangs from. */
enum class Bone { ROOT, BODY, HEAD, ARM_L, ARM_R, LEG_L, LEG_R, EAR_L, EAR_R, TAIL, HAT }

/** Outlines are drawn between teams; parts of one team melt together. */
object Team {
    const val BODY = 1; const val HEAD = 2; const val ARM_L = 3; const val ARM_R = 4
    const val LEG_L = 5; const val LEG_R = 6; const val TAIL = 7; const val EAR_L = 8; const val EAR_R = 9
    const val HAT = 10; const val NECK = 11; const val PROP = 12; const val MUZZLE = 13; const val TRIM = 14; const val BACK = 15
}

/** One solid attached to a bone. */
class Part(
    val bone: Bone, val shape: Shape, val colour: Int, val team: Int,
    val x: Float = 0f, val y: Float = 0f, val z: Float = 0f,
    val pitch: Float = 0f, val yaw: Float = 0f, val roll: Float = 0f,
    val line: Byte = Ink.SOFT, val fur: Float = 0f, val gloss: Float = 0f, val shade: Float = 0f, val bias: Float = 0f,
    val calm: Float = 0f,
    val paint: Array<Paint>? = null,
    /** Signature pieces vanish when a person dresses the doll in something else. */
    val worn: Worn = Worn.ALWAYS,
    /** How far this lock of hair slides down and in under a hat that covers the head. */
    val tuck: Float = 0f,
)

enum class Worn { ALWAYS, HAT, NECK, BACK,
    /** Hair on top of the head: there unless the doll's own hat or a hat that covers the crown is on. */
    CROWN }

/** A place where one thing can be worn. Everything worn has a colour of its own. */
enum class Spot { HAT, GLASSES, NECK, BACK }

/** A little drawing attached to a bone (badge, bell, flower…). */
class Decal(
    val bone: Bone, val art: Stamp, val x: Float, val y: Float, val z: Float,
    val on: Int = 0, val team: Int = Team.TRIM, val keys: Map<Char, Int>, val hideBeyond: Float = 1.2f,
    val worn: Worn = Worn.ALWAYS,
)

/** Joint positions, in art pixels from the ground up. */
class Frame(
    val hipY: Float, val hipX: Float,
    val bodyY: Float,
    val neckY: Float, val headY: Float,
    val shoulderX: Float, val shoulderY: Float, val shoulderZ: Float = 1f,
    val armLong: Float,
    val earX: Float = 0f, val earY: Float = 0f, val earZ: Float = 0f, val earRoll: Float = 0f,
    val tailY: Float = 0f, val tailZ: Float = 0f,
    val hatY: Float = 0f, val hatZ: Float = 0f,
    /** Resting arm angle; chubby bodies hold their arms out a little. */
    val armRest: Float = 0.35f,
    val legLong: Float = hipY,
    /** For round, neckless dolls: arms slide this far around the ball instead of hinging at a shoulder. */
    val orbit: Float = 0f,
    /** Where scarves, bow ties and capes go. */
    val collarY: Float = neckY,
    val collarR: Float = shoulderX + 4.2f,
    /** Somersaults, rolls and hanging upside down turn around this height. */
    val spinY: Float = neckY * 0.8f,
)

/** A colour a person can change. [slots] all follow it, each with its own lightness offset. [spot]: it colours the doll's own piece there. */
class Tint(val label: String, val slots: IntArray, val offsets: FloatArray = FloatArray(slots.size), val spot: Spot? = null)

class DollModel(
    val id: String,
    val name: String,
    val blurb: String,
    val frame: Frame,
    /** The solid that carries the face; used to find the surface under each feature. */
    val skull: Shape,
    val face: FaceSpec,
    /** Colour slots → 0xRRGGBB. */
    val colours: IntArray,
    val tints: List<Tint>,
    val parts: List<Part>,
    val decals: List<Decal> = emptyList(),
    val height: Int = 60,
    val brow: Boolean = false,
    val ownGlasses: Glasses = Glasses.NONE,
    /** Accessory colour before a person picks one. */
    val gear: Int = 0xE4574C,
    /** How far the ears (and the doll's own hat) stick up above the crown of the head. */
    val earRise: Float = 4f,
    val ownRise: Float = earRise,
    /** How thick the hair lies on the head, so that bows, flowers and headphones sit on it and not in it. */
    val mane: Float = 0f,
) {
    /** What is worn at [s], by name, or null if nothing is. */
    fun wearing(l: Look, s: Spot): String? = when (s) {
        Spot.HAT -> l.hat.name.takeIf { l.hat != Hat.NONE && (l.hat != Hat.OWN || has(Worn.HAT)) }
        Spot.GLASSES -> (if (l.glasses == Glasses.OWN) ownGlasses else l.glasses).takeIf { it != Glasses.NONE && it != Glasses.OWN }?.name
        Spot.NECK -> l.neck.name.takeIf { l.neck != Neckwear.NONE && (l.neck != Neckwear.OWN || has(Worn.NECK)) }
        Spot.BACK -> l.back.name.takeIf { l.back != Backwear.NONE && (l.back != Backwear.OWN || has(Worn.BACK)) }
    }
    private fun has(w: Worn) = parts.any { it.worn == w } || decals.any { it.worn == w }

    /** The doll's own piece at [s] is coloured by one of its [tints]; which one, or -1. */
    fun tintAt(l: Look, s: Spot): Int = if (wearing(l, s) == "OWN") tints.indexOfFirst { it.spot == s } else -1

    /** Whether what is worn at [s] has a colour to choose. */
    fun dyeable(l: Look, s: Spot): Boolean = when (wearing(l, s)) { null -> false; "OWN" -> tintAt(l, s) >= 0 || s == Spot.NECK && decals.any { it.worn == Worn.NECK }; else -> true }

    /** The colour of what is worn at [s] before a person picks one. */
    fun natural(l: Look, s: Spot): Int {
        val own = tintAt(l, s); if (own >= 0) return colours[tints[own].slots[0]]
        return when (wearing(l, s)) {
            "CROWN", "HALO", "STRAW", "BELL", "MEDAL" -> colours[DollPainter.METAL]
            "SPROUT" -> colours[DollPainter.LEAF]
            "ROUND" -> colours[DollPainter.DARK]
            "WINGS" -> DollPainter.partner(l.gear ?: gear)
            else -> l.gear ?: gear
        }
    }

    /** What to call it on a button. */
    fun label(l: Look, s: Spot): String = tintAt(l, s).let { own -> if (own >= 0) tints[own].label else when (s) {
        Spot.HAT -> l.hat.label
        Spot.GLASSES -> when (wearing(l, s)) { "ROUND" -> "Round glasses"; "STAR" -> "Star glasses"; "HEART" -> "Heart glasses"; else -> "Shades" }
        Spot.NECK -> if (l.neck == Neckwear.OWN) "Collar" else l.neck.label
        Spot.BACK -> l.back.label
    } }

    /** The colour of what is worn at [s] now. */
    fun shade(l: Look, s: Spot): Int = picked(l, s) ?: natural(l, s)
    fun picked(l: Look, s: Spot): Int? { val own = tintAt(l, s); return if (own >= 0) l.tints[own] else l.dyes[dye(l, s)] }

    /** [l] with only the thing worn at [s] in colour [c]; null gives it back its first colour. */
    fun dyed(l: Look, s: Spot, c: Int?): Look {
        val own = tintAt(l, s)
        if (own >= 0) return l.copy(tints = if (c == null) l.tints - own else l.tints + (own to c))
        val k = dye(l, s); return l.copy(dyes = if (c == null) l.dyes - k else l.dyes + (k to c))
    }
    private fun dye(l: Look, s: Spot) = "${s.name}.${wearing(l, s)}"
}

/** A person's own version of a doll. Plain data, so it can be saved and shared. */
data class Look(
    val tints: Map<Int, Int> = emptyMap(),
    val eyes: EyeStyle? = null,
    val cheeks: Boolean = true,
    val hat: Hat = Hat.OWN,
    val glasses: Glasses = Glasses.OWN,
    val neck: Neckwear = Neckwear.OWN,
    val back: Backwear = Backwear.OWN,
    /** Colour of every accessory that has none of its own in [dyes], or null for the doll's own. */
    val gear: Int? = null,
    /** Colours picked for single things, by "SPOT.THING", so that each keeps its own. */
    val dyes: Map<String, Int> = emptyMap(),
) {
    fun wears(w: Worn) = when (w) {
        Worn.ALWAYS -> true
        Worn.HAT -> hat == Hat.OWN
        Worn.NECK -> neck == Neckwear.OWN
        Worn.BACK -> back == Backwear.OWN
        Worn.CROWN -> hat != Hat.OWN && !hat.covers
    }
}

/**
 * Draws one doll. Keep one instance per doll on screen; [draw] reuses every buffer.
 */
class DollPainter(val model: DollModel, look: Look = Look()) {
    var look: Look = look
        set(v) { field = v; recolour() }

    private val ramps = Array(SLOTS) { IntArray(Hue.TONES) }
    private val inks = IntArray(SLOTS)
    private var blushRgb = 0
    private var inkRgb = 0
    private var irisRamp = IntArray(Hue.TONES)

    private val root = Xf(); private val body = Xf(); private val head = Xf()
    private val armL = Xf(); private val armR = Xf(); private val legL = Xf(); private val legR = Xf()
    private val earL = Xf(); private val earR = Xf(); private val tail = Xf(); private val hat = Xf()
    private val work = Xf()

    /** Hand positions after the last [draw], in canvas pixels, for props and particles. */
    val handL = FloatArray(3); val handR = FloatArray(3)
    val headTop = FloatArray(2); val headMid = FloatArray(2)
    /** Has had a hard knock: wears a plaster until it is forgotten. */
    var sore = false
    /** What it carries in Skydive Mode, instead of anything else on its back. */
    val rocket = Rocket()

    init { recolour() }

    private fun recolour() {
        val rgb = IntArray(SLOTS) { if (it < model.colours.size) model.colours[it] else 0x888888 }
        for ((i, pick) in look.tints) {
            val tint = model.tints.getOrNull(i) ?: continue
            tint.slots.forEachIndexed { k, s ->
                val d = tint.offsets.getOrElse(k) { 0f }
                rgb[s] = if (d == 0f) pick else Hue.shift(pick, d)
            }
        }
        PROP_RGB.forEachIndexed { i, c -> rgb[P_RED + i] = c }
        val gear = look.gear ?: model.gear
        rgb[GEAR] = gear
        rgb[GEAR2] = partner(gear)
        rgb[HAT] = model.shade(look, Spot.HAT); rgb[HAT2] = partner(rgb[HAT]); rgb[SPECS] = model.shade(look, Spot.GLASSES)
        rgb[NECK] = model.shade(look, Spot.NECK); rgb[NECK2] = partner(rgb[NECK]); rgb[BACK] = model.shade(look, Spot.BACK); rgb[BACK2] = partner(rgb[BACK])
        rgb[FIRE] = 0xFF8A3C; rgb[GLOW] = 0xFFE07A
        for (i in 0 until SLOTS) {
            Hue.ramp(rgb[i]).copyInto(ramps[i])
            inks[i] = Hue.ink(rgb[i])
        }
        blushRgb = model.face.blush
        inkRgb = model.face.ink or OPAQUE
        irisRamp = Hue.ramp(model.face.iris)
    }

    fun colour(slot: Int) = ramps[slot][3]
    fun tone(slot: Int, t: Int) = ramps[slot][t]
    fun ink(slot: Int) = inks[slot]

    fun bone(b: Bone): Xf = when (b) {
        Bone.ROOT -> root; Bone.BODY -> body; Bone.HEAD -> head
        Bone.ARM_L -> armL; Bone.ARM_R -> armR; Bone.LEG_L -> legL; Bone.LEG_R -> legR
        Bone.EAR_L -> earL; Bone.EAR_R -> earR; Bone.TAIL -> tail; Bone.HAT -> hat
    }

    private fun pose(p: Pose) {
        val f = model.frame
        val sit = clamp01(p.sit)
        val tall = 1f + p.stretch
        val wide = 1f / sqrt(tall)
        root.identity().move(p.x.roundToInt().toFloat(), p.lift - sit * (f.hipY - 3.2f), 0f)
        root.roll(p.lean)
        if (p.spin != 0f) { val c = f.spinY; root.move(0f, c).roll(p.spin).move(0f, -c) }
        // In small steps, so that the outline does not crawl while it comes closer.
        val near = 1f + (p.near * 40f).roundToInt() / 40f
        root.scale(wide * near, tall * near, wide * near).yaw(p.turn)

        body.set(root).move(0f, f.hipY).pitch(p.bend).yaw(p.twist).roll(p.sway)
        snap(body)
        head.set(body).move(0f, f.neckY - f.hipY + p.headUp).yaw(p.look).roll(p.tilt).pitch(p.nod)
        snap(head)

        val nap = f.headY - f.neckY
        earL.set(head).move(-f.earX, nap + f.earY, f.earZ).roll(-f.earRoll - p.earL)
        earR.set(head).move(f.earX, nap + f.earY, f.earZ).roll(f.earRoll + p.earR)
        hat.set(head).move(0f, nap + f.hatY + p.hatUp, f.hatZ)
        // Tails sit to one side; swing them round so they always trail behind a walking doll.
        tail.set(body).move(0f, f.tailY - f.hipY, -f.tailZ).yaw(p.wag + max(0f, sin(p.turn)) * 1.72f).pitch(p.tailUp)

        arm(armL, -1f, f.armRest + p.armL, p.reachL)
        arm(armR, 1f, f.armRest + p.armR, p.reachR)
        leg(legL, -1f, p.legL, p.stepL, p.outL, sit)
        leg(legR, 1f, p.legR, p.stepR, p.outR, sit)

        reach(armL, f.armLong + p.longL, handL); reach(armR, f.armLong + p.longR, handR)
    }

    /** Whole-pixel joints: shapes keep the same outline while they move, so nothing shimmers. */
    private fun snap(t: Xf) { t.x = t.x.roundToInt().toFloat(); t.y = t.y.roundToInt().toFloat() }

    private fun arm(t: Xf, side: Float, up: Float, reach: Float) {
        val f = model.frame
        if (f.orbit > 0f) {
            val k = clamp01(reach / 1.5f)
            val a = lerp(1.26f, 0.62f, k); val r = reach + k * 0.85f
            t.set(body).move(side * f.orbit * sin(a), f.shoulderY - f.hipY - k * 9f, f.orbit * cos(a))
            t.aim(side * sin(up) * cos(r), -cos(up), sin(up) * sin(r))
            return
        }
        t.set(body).move(side * f.shoulderX, f.shoulderY - f.hipY, f.shoulderZ)
        t.aim(side * sin(up) * cos(reach), -cos(up), sin(up) * sin(reach))
    }

    private fun leg(t: Xf, side: Float, swing: Float, step: Float, out: Float, sit: Float) {
        val f = model.frame
        t.set(root).move(side * f.hipX, f.hipY + step, 0f)
        t.roll(side * -(out + sit * 0.32f)).pitch(-(swing + sit * 1.32f))
    }

    private fun reach(t: Xf, long: Float, out: FloatArray) {
        out[0] = t.px(0f, long, 0f); out[1] = t.py(0f, long, 0f); out[2] = t.pz(0f, long, 0f)
    }

    /** Draws the doll into [c] (which should be cleared first). */
    fun draw(
        c: Canvas, p: Pose, mood: Mood, time: Float = 0f, prop: Prop = Prop.NONE, propArg: Float = 0f, finish: Boolean = true,
    ) {
        pose(p); wet = (time * 7f).toInt() and 1 == 0
        for (part in model.parts) {
            if (!look.wears(part.worn) || part.worn == Worn.BACK && rocket.strapped) continue
            // Longer arms scale along their length only.
            val tuck = if (look.hat.snug) part.tuck else if (look.hat.covers) part.tuck * 0.22f else 0f
            work.set(bone(part.bone)).move(part.x, part.y - tuck, part.z - tuck * 0.45f)
            if (part.pitch != 0f) work.pitch(part.pitch)
            if (part.yaw != 0f) work.yaw(part.yaw)
            if (part.roll != 0f) work.roll(part.roll)
            if (part.bone == Bone.ARM_L && p.longL != 0f) stretchArm(armL, part, p.longL)
            if (part.bone == Bone.ARM_R && p.longR != 0f) stretchArm(armR, part, p.longR)
            c.solid(part.shape, work, part.colour, part.team, part.line, part.fur, part.paint, part.gloss, part.shade, part.bias, part.calm)
        }
        Wardrobe.solids(c, this, look, p, time)
        rocket.draw(c, this, time)
        face(c, p, mood)
        for (d in model.decals) if (look.wears(d.worn) && !(d.worn == Worn.BACK && rocket.strapped)) decal(c, d)
        if (sore) plaster(c)
        Wardrobe.stamps(c, this, look, p, time)
        if (prop != Prop.NONE) Props.draw(c, this, p, prop, propArg, time)
        val nap = model.frame.headY - model.frame.neckY
        headMid[0] = c.ox + head.px(0f, nap, 0f); headMid[1] = c.oy - head.py(0f, nap, 0f)
        headTop[0] = c.ox + hat.x; headTop[1] = c.oy - hat.y
        if (finish) c.finish(ramps, inks)
    }

    private fun stretchArm(bone: Xf, part: Part, long: Float) {
        val k = 1f + long / model.frame.armLong
        work.set(bone).move(part.x, part.y * k, part.z).scale(1f, lerp(1f, k, clamp01(part.shape.b / model.frame.armLong * 2f)), 1f)
    }

    fun finish(c: Canvas) = c.finish(ramps, inks)

    /** How far hats, ears and hair rise above the crown of the head. */
    fun hatRise(): Float = when (look.hat) {
        Hat.OWN -> model.ownRise
        Hat.NONE, Hat.HEADPHONES, Hat.FLOWER, Hat.SPROUT, Hat.BOW -> model.earRise
        Hat.WIZARD -> model.skull.a * 1.5f
        Hat.PARTY -> model.skull.a * 1.15f
        else -> maxOf(12f, model.earRise)
    }

    /** Height above the feet of everything the doll is and wears, standing still. */
    fun standing(): Float = model.frame.headY + model.frame.hatY + hatRise()

    fun decal(c: Canvas, d: Decal) {
        val t = bone(d.bone)
        // Hidden once the surface it sits on faces away.
        if (t.i < cos(d.hideBeyond)) return
        val px = (c.ox + t.px(d.x, d.y, d.z)).roundToInt(); val py = (c.oy - t.py(d.x, d.y, d.z)).roundToInt()
        c.stamp(d.art, px, py, t.pz(d.x, d.y, d.z), d.team, d.on, if (d.on == 0) Ink.SOFT else Ink.NONE) { ch ->
            val s = d.keys[ch] ?: return@stamp 0
            if (s >= 0x1000000 || s < 0) s else if (s >= TONE) ramps[(s - TONE) / 16][(s - TONE) % 16] else ramps[s][3]
        }
    }

    // ---- Face -------------------------------------------------------------------------------------

    private var fx = 0; private var fy = 0; private var facing = 0f; private var wet = false

    /** Finds the pixel and tilt of a face point given in art pixels from the head's centre. */
    private fun onFace(c: Canvas, x: Float, y: Float) {
        val s = model.skull
        val nap = model.frame.headY - model.frame.neckY
        val u = clamp(x / (s.a * (1f + s.taper * y / s.b)), -0.98f, 0.98f); val v = clamp(y / s.b, -0.98f, 0.98f)
        val uu = u * u; val vv = v * v
        val rest = when (s.n) {
            2 -> sqrt(clamp01(1f - uu - vv))
            else -> sqrt(sqrt(clamp01(1f - uu * uu - vv * vv)))
        }
        val z = rest * s.c
        val nx = if (s.n == 2) u / s.a else u * uu / s.a
        val nz = if (s.n == 2) rest / s.c else rest * rest * rest / s.c
        fx = (c.ox + head.px(x, nap + y, z) - 0.5f).roundToInt()
        fy = (c.oy - head.py(x, nap + y, z) - 0.5f).roundToInt()
        val len = sqrt(nx * nx + nz * nz).coerceAtLeast(1e-6f)
        facing = (head.g * nx + head.i * nz) / len
    }

    private fun plaster(c: Canvas) {
        if (head.i <= 0.05f) return
        onFace(c, -model.skull.a * 0.40f, model.skull.b * 0.56f)
        if (facing < 0.3f) return
        c.stamp(FaceArt.plaster, fx, fy, z = 99f, on = Team.HEAD) { ch -> when (ch) { '#' -> PLASTER_LINE; 'p' -> PLASTER; 'w' -> PLASTER_PAD; else -> 0 } }
    }

    /** For eyes that stand on their own bumps, like a frog's. */
    private fun onBump(c: Canvas, x: Float, y: Float, z: Float) {
        val nap = model.frame.headY - model.frame.neckY
        fx = (c.ox + head.px(x, nap + y, z) - 0.5f).roundToInt()
        fy = (c.oy - head.py(x, nap + y, z) - 0.5f).roundToInt()
        facing = head.i
    }

    private fun face(c: Canvas, p: Pose, m: Mood) {
        val f = model.face
        if (head.i <= 0.05f) return // looking away
        val gx = p.gazeX.roundToInt(); val gy = p.gazeY.roundToInt()
        val on = Team.HEAD

        if (look.cheeks && m.blush > 0f && !f.lens) {
            val a = (clamp01(m.blush) * 255).roundToInt() shl 24
            for (side in SIDES) {
                onFace(c, side * f.cheekX, f.cheekY)
                if (facing < 0.22f) continue
                c.stamp(if (facing > 0.62f) FaceArt.cheek else FaceArt.cheekNarrow, fx, fy, on = on, flip = side > 0) { (blushRgb and 0xFFFFFF) or a }
            }
        }
        if (f.nose != null) {
            onFace(c, 0f, f.noseY)
            if (facing > 0.1f) c.stamp(f.nose, fx + gx / 2, fy, z = 99f, on = 0, team = Team.HEAD) { ch ->
                when (ch) { 'n' -> ramps[NOSE][2]; 'o' -> ramps[NOSE][5]; else -> 0 }
            }
        }
        if (f.whiskers) whiskers(c)

        for (side in SIDES) {
            if (f.eyeZ > 0f) onBump(c, side * f.eyeX, f.eyeY, f.eyeZ) else onFace(c, side * f.eyeX, f.eyeY)
            if (facing < 0.20f) continue
            val narrow = facing < 0.70f
            eye(c, side, narrow, m, fx + gx, fy - gy, on)
            brow(c, side, m.brows, fx + gx, fy - gy, on)
        }
        onFace(c, 0f, f.mouthY)
        if (facing > 0.12f) mouth(c, m.mouth, fx + (gx * 0.6f).roundToInt(), fy - (gy * 0.5f).roundToInt())
    }

    private fun eye(c: Canvas, side: Float, narrow: Boolean, m: Mood, x: Int, y: Int, on: Int) {
        val f = model.face
        val flip = side > 0
        val shine = if (f.screen) irisRamp[5] else WHITE
        val paint = { ch: Char ->
            when (ch) {
                '#' -> if (f.screen) irisRamp[4] else inkRgb
                'o' -> if (f.screen) irisRamp[5] else shine
                'q' -> if (f.screen) irisRamp[4] else Hue.mix(inkRgb, WHITE, 0.32f)
                'i' -> irisRamp[3]
                'j' -> irisRamp[5]
                'w' -> ramps[LENS][4]
                'h' -> HEART
                'y' -> GOLD
                't' -> TEAR
                'l' -> TEAR_LIGHT
                else -> 0
            }
        }
        if (f.lens) {
            // Mismatched goggles: big on the left, small on the right.
            val big = side < 0
            val art = when (m.eyes) {
                Eyes.HAPPY, Eyes.SPARK -> if (big) FaceArt.lensHappy else FaceArt.lensHappySmall
                Eyes.SHUT -> if (big) FaceArt.lensShut else FaceArt.lensShutSmall
                Eyes.HALF, Eyes.SQUINT, Eyes.SIDE -> if (big) FaceArt.lensHalf else FaceArt.lensHalfSmall
                Eyes.WINK -> if (big) FaceArt.lens else FaceArt.lensShutSmall
                Eyes.HEART -> FaceArt.heart
                Eyes.STAR -> FaceArt.star
                Eyes.DIZZY -> FaceArt.dizzy
                Eyes.WIDE -> FaceArt.lens
                Eyes.CRY -> if (wet) FaceArt.cryA else FaceArt.cryB
                else -> if (big) FaceArt.lens else FaceArt.lensSmall
            }
            c.stamp(art, x, y, on = on, flip = flip, colour = paint)
            return
        }
        val style = look.eyes ?: f.style
        val art = when (m.eyes) {
            Eyes.OPEN -> when (style) {
                EyeStyle.GLOSSY -> if (narrow) FaceArt.glossyNarrow else FaceArt.glossy
                EyeStyle.BUTTON -> if (narrow) FaceArt.buttonNarrow else FaceArt.button
                EyeStyle.IRIS -> if (narrow) FaceArt.irisNarrow else FaceArt.iris
                EyeStyle.PUPPY -> if (narrow) FaceArt.puppyNarrow else FaceArt.puppy
                EyeStyle.LASHES -> if (narrow) FaceArt.lashesNarrow else FaceArt.lashes
                EyeStyle.COOL -> if (narrow) FaceArt.coolNarrow else FaceArt.cool
                EyeStyle.TINY -> FaceArt.tiny
            }
            Eyes.SHUT -> FaceArt.shut
            Eyes.HALF, Eyes.SIDE -> FaceArt.half
            Eyes.HAPPY -> FaceArt.happy
            Eyes.WIDE -> FaceArt.wide
            Eyes.WINK -> if (side > 0) FaceArt.happy else FaceArt.glossy
            Eyes.SQUINT -> FaceArt.squintL
            Eyes.STAR -> FaceArt.star
            Eyes.HEART -> FaceArt.heart
            Eyes.DIZZY -> FaceArt.dizzy
            Eyes.SAD -> FaceArt.sad
            Eyes.SPARK -> FaceArt.spark
            Eyes.CRY -> if (wet) FaceArt.cryA else FaceArt.cryB
        }
        // Shines stay on the same side of both eyes, as real light would; only lashes and squints mirror.
        val mirrored = if (m.eyes == Eyes.OPEN && style == EyeStyle.LASHES) !flip else flip && (m.eyes == Eyes.SQUINT || m.eyes == Eyes.DIZZY)
        val lower = if (m.eyes == Eyes.SHUT || m.eyes == Eyes.HALF) 1 else if (m.eyes == Eyes.CRY) 4 else 0
        c.stamp(art, x, y + lower, on = on, flip = mirrored, colour = paint)
    }

    private fun brow(c: Canvas, side: Float, b: Brows, x: Int, y: Int, on: Int) {
        if (b == Brows.NONE && !model.brow) return
        val col = if (model.face.screen) irisRamp[4] else if (model.brow) ramps[HAIR][1] else inkRgb
        val dy = when (b) { Brows.UP -> -7; Brows.ONE_UP -> if (side > 0) -8 else -6; else -> -6 }
        when (b) {
            Brows.CROSS -> c.stamp(FaceArt.browInner, x, y + dy + 1, on = on, flip = side > 0) { ch -> if (ch == '#') col else 0 }
            Brows.WORRY -> c.stamp(FaceArt.browInner, x, y + dy, on = on, flip = side < 0) { ch -> if (ch == '#') col else 0 }
            else -> c.stamp(FaceArt.browFlat, x, y + dy, on = on) { ch -> if (ch == '#') col else 0 }
        }
    }

    private fun mouth(c: Canvas, m: Mouth, x: Int, y: Int) {
        val f = model.face
        val kind = if (m == Mouth.SMILE) f.rest else m
        val art = when (kind) {
            Mouth.SMILE -> FaceArt.smile
            Mouth.CAT -> FaceArt.cat
            Mouth.FLAT -> FaceArt.flat
            Mouth.SMALL_O -> FaceArt.smallO
            Mouth.BIG_O -> FaceArt.bigO
            Mouth.GRIN -> FaceArt.grin
            Mouth.FROWN -> FaceArt.frown
            Mouth.WOBBLE -> FaceArt.wobble
            Mouth.SMIRK -> FaceArt.smirk
            Mouth.CHEW -> FaceArt.chewA
            Mouth.TONGUE -> FaceArt.tongue
            Mouth.NONE -> return
        }
        c.stamp(art, x, y, on = Team.HEAD) { ch ->
            when (ch) {
                '#' -> if (f.screen) irisRamp[4] else inkRgb
                'd' -> if (f.screen) irisRamp[1] else 0xFF6B2433.toInt()
                'r' -> if (f.screen) irisRamp[3] else 0xFFE9717B.toInt()
                'w' -> if (f.screen) irisRamp[5] else WHITE
                else -> 0
            }
        }
    }

    private fun whiskers(c: Canvas) {
        val f = model.face
        val col = Hue.mix(inkRgb, colour(0), 0.35f)
        for (side in SIDES) for (k in 0..1) {
            onFace(c, side * (f.cheekX + 3f), f.cheekY + 1.5f - k * 3f)
            if (facing < 0.05f) continue
            val d = if (side > 0) 1 else -1
            for (i in 0..4) c.dot(fx + d * i, fy + if (i > 2) (if (k == 0) -1 else 1) else 0, col, 90f, Team.HEAD, 0, Ink.NONE)
        }
    }

    companion object {
        const val SLOTS = 37
        // Shared slot numbers. 0..11 are free for each doll.
        const val HAIR = 12; const val NOSE = 13; const val LENS = 14
        const val GEAR = 15; const val GEAR2 = 16; const val METAL = 17; const val DARK = 18; const val LEAF = 19
        // Colours for the things dolls hold.
        const val P_RED = 20; const val P_BLUE = 21; const val P_WOOD = 22; const val P_PAPER = 23
        const val P_PINK = 24; const val P_GREY = 25; const val P_GOLD = 26; const val P_GLASS = 27
        // Each thing worn has a colour of its own, and a second one that goes with it.
        const val HAT = 28; const val HAT2 = 29; const val SPECS = 30; const val NECK = 31; const val NECK2 = 32; const val BACK = 33; const val BACK2 = 34
        /** The flame of the rocket. */
        const val FIRE = 35; const val GLOW = 36
        fun partner(c: Int) = if (Hue.lightness(c) > 0.90f) 0xF2747A else 0xFFF6E4
        private val PROP_RGB = intArrayOf(0xE8574A, 0x3FA7C4, 0xC58A54, 0xFFF7E6, 0xF99BB4, 0xB9C3C6, 0xF5BE4B, 0xBFE8EC)

        /** Refers to one exact tone of a slot inside [Decal.keys]. */
        const val TONE = 1000
        fun exact(slot: Int, t: Int) = TONE + slot * 16 + t

        const val OPAQUE = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val HEART = 0xFFF0506E.toInt()
        const val GOLD = 0xFFFFC94D.toInt()
        const val TEAR = 0xFF74C6E8.toInt()
        const val TEAR_LIGHT = 0xFFD9F3FC.toInt()
        private const val PLASTER = 0xFFF2C79B.toInt()
        private const val PLASTER_PAD = 0xFFFFF0DC.toInt()
        private const val PLASTER_LINE = 0xFFB07F55.toInt()
        private val SIDES = floatArrayOf(-1f, 1f)
    }
}

/** Ready-made ways to colour part of a solid. Coordinates run -1..1. */
object Paints {
    /** An oval on the front (or back). */
    fun oval(slot: Int, x: Float, y: Float, rx: Float, ry: Float, front: Boolean = true) = Paint { u, v, w ->
        val dx = (u - x) / rx; val dy = (v - y) / ry
        if (dx * dx + dy * dy < 1f && (w > 0f) == front) slot else -1
    }

    /** A rounded rectangle on the front: hoods, screens, windows. */
    fun panel(slot: Int, x: Float, y: Float, rx: Float, ry: Float) = Paint { u, v, w ->
        val dx = abs((u - x) / rx); val dy = abs((v - y) / ry)
        if (w > 0f && dx * dx * dx * dx + dy * dy * dy * dy < 1f) slot else -1
    }

    fun below(slot: Int, y: Float) = Paint { _, v, _ -> if (v < y) slot else -1 }
    fun above(slot: Int, y: Float) = Paint { _, v, _ -> if (v > y) slot else -1 }
    fun band(slot: Int, from: Float, to: Float) = Paint { _, v, _ -> if (v > from && v < to) slot else -1 }

    /** A round patch around a direction, wrapping over the form. */
    fun patch(slot: Int, x: Float, y: Float, z: Float, size: Float): Paint {
        val n = 1f / sqrt(x * x + y * y + z * z)
        val px = x * n; val py = y * n; val pz = z * n
        return Paint { u, v, w ->
            val l = sqrt(u * u + v * v + w * w).coerceAtLeast(1e-4f)
            if ((u * px + v * py + w * pz) / l > size) slot else -1
        }
    }

    fun spots(slot: Int, cell: Float, size: Float, seed: Int, minY: Float = -2f) = Paint { u, v, w ->
        if (v < minY) return@Paint -1
        val ang = kotlin.math.atan2(u, w)
        val gx = ang / cell; val gy = v / (cell * 0.9f)
        val ix = kotlin.math.floor(gx).toInt(); val iy = kotlin.math.floor(gy).toInt()
        val cx = ix + 0.3f + 0.4f * hash(ix, iy, seed); val cy = iy + 0.3f + 0.4f * hash(ix, iy, seed + 9)
        val dx = gx - cx; val dy = gy - cy
        if (hash(ix, iy, seed + 3) > 0.25f && dx * dx + dy * dy < size * size) slot else -1
    }

    fun stripes(slot: Int, count: Float, duty: Float, phase: Float = 0f) = Paint { _, v, _ ->
        val t = v * count + phase
        if (t - kotlin.math.floor(t) < duty) slot else -1
    }

    fun upright(slot: Int, count: Float, duty: Float, phase: Float = 0f) = Paint { u, _, w ->
        val t = (kotlin.math.atan2(u, w) / TAU) * count + phase
        if (t - kotlin.math.floor(t) < duty) slot else -1
    }

    fun only(p: Paint, test: (Float, Float, Float) -> Boolean) = Paint { u, v, w -> if (test(u, v, w)) p.slot(u, v, w) else -1 }
}

const val HALF_TURN = PI.toFloat()
const val QUARTER = (PI / 2).toFloat()
