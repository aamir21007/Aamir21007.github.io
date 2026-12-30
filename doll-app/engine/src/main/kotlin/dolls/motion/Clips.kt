package dolls.motion

import dolls.art.*
import dolls.core.DEG
import dolls.core.Dice
import dolls.core.Ease
import dolls.core.TAU
import dolls.core.clamp01
import dolls.core.drift
import dolls.core.lerp
import dolls.core.wave
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Everything a doll can act out. [length] is one play-through in seconds; looping clips repeat until
 * something else takes over.
 */
enum class Clip(val length: Float, val loop: Boolean = false) {
    // Resting
    STAND(4f, true), LOOK_AROUND(3.4f), TAP_FOOT(2.4f), HUM(3.2f, true), SCRATCH(1.6f), SIT(4f, true), MEDITATE(4f, true),
    // Feelings
    WAVE(1.9f), GIGGLE(1.5f), JOY(1.25f), LOVE(1.9f), SHRUG(1.5f), NOD(0.95f), NOPE(1.1f), THINK(3f, true), OOPS(1.8f),
    GRUMPY(1.9f), SCARED(1.1f), PROUD(1.6f), CLAP(1.5f), BOW(1.6f), SALUTE(1.3f), FACEPALM(1.6f), WINK(1.2f), SNEEZE(1.7f), DIZZY(1.8f, true),
    // Hard knocks
    OUCH(1.15f), CRY(2.6f, true), SNIFF(2.3f), HUFF(2.7f),
    // Showing off
    SPIN(1.1f), FLIP(1.25f), DANCE_BOUNCE(1f, true), DANCE_SIDE(2f, true), DANCE_ROBOT(4f, true), DANCE_TWIRL(2.4f, true),
    JACKS(1f, true), JUGGLE(2f, true), MAGIC(2.8f), GUM(3.8f), STRUM(1.6f, true), SELFIE(2.8f), LIFT(2.2f, true), FANFARE(1.8f),
    // Food and quiet time
    EAT(4f), DRINK(3.4f), READ(4.4f, true), FLY(3.6f),
    // Sleep
    YAWN(2.5f), DOZE_OFF(2.6f), SLEEP(3.6f, true), WAKE(1.9f),
    // Working for you
    LISTEN(2f, true), HEARD(0.85f), WORK(1.2f, true), SEARCH(2.6f, true), DONE(1.4f), POINT(1.5f), RING(1.2f, true), HOLD_SIGN(2f, true), SEND(1.4f),
    // Travel (the stage moves the doll; these move its body)
    WALK(1f, true), RUN(1f, true), CLIMB(1f, true), HANG(3f, true), FLOAT(3.4f, true), GLIDE(2.6f, true), RIDE(1.6f, true), CRUISE(1.2f, true),
    CROUCH(0.3f), LEAP(0.5f, true), FALL(0.6f, true), LAND(0.45f), DANGLE(1f, true), PEEK(4f, true),
    // Skydive Mode, with a rocket on the back
    SUIT_UP(2.1f), LAUNCH(0.5f), ROCKET(0.5f, true), SKYDIVE(2f, true), HOVER(2f, true), POKE(0.36f),
    // One of a kind
    SIGNATURE(3f),
}

/** How a doll gets from A to B. */
enum class Gait {
    HOP, WALK, WADDLE, TROT, LEAP, TICK, DASH, SKATE, STRUT;

    /**
     * Ground covered at phase [u] of one stride, 0..1. Hoppers only move while they are in the air, clockwork
     * moves in clicks and skaters surge with every push, so nobody ever just slides along.
     */
    fun ground(u: Float): Float = when (this) {
        HOP, LEAP -> clamp01((u - 0.20f) / 0.60f)
        TICK -> { val h = u * 2f; val k = floor(h).coerceAtMost(1f); (k + Ease.outCubic((h - k) * 1.9f)) / 2f }
        SKATE -> u - sin(u * TAU) / TAU * 0.55f
        WADDLE -> u - sin(u * TAU * 2f) / (TAU * 2f) * 0.45f
        else -> u - sin(u * TAU * 2f) / (TAU * 2f) * 0.25f
    }
}

/** What a clip may touch while it plays. */
class Actor(val model: DollModel, val gait: Gait, val dice: Dice) {
    val p = Pose()
    val m = Mood()
    var t = 0f; var dt = 0f
    /** Progress 0..1 through the clip (or the current loop). */
    var u = 0f
    /** Distance walked, in strides; drives feet so they never slide. */
    var stride = 0f
    var speed = 0f
    /** Standing height, hat included. */
    var tall = model.height.toFloat()
    /** Microphone level 0..1 while listening. */
    var level = 0f
    /** Seconds since the clip began, also while it loops. */
    var since = 0f
    var prop = Prop.NONE
    var propArg = 0f
    /** Particle requests, taken by the animator. */
    val puffs = ArrayList<PuffAsk>(8)
    var clock = 0f

    fun once(at: Float) = t >= at && t - dt < at
    /** Like [once], but only in the first round of a loop. */
    fun once2(at: Float) = since >= at && since - dt < at
    fun every(gap: Float, offset: Float = 0f) = floor((clock + offset) / gap) != floor((clock + offset - dt) / gap)
    fun puff(kind: Puff, where: Where = Where.HEAD, dx: Float = 0f, dy: Float = 0f, n: Int = 1, side: Float = 0f, tint: Int = 0) {
        repeat(n) { puffs.add(PuffAsk(kind, where, dx, dy, side, tint)) }
    }
}

enum class Where { HEAD, FACE, FEET, HAND_L, HAND_R, BODY,
    /** Where the rocket's smoke comes out. */ TAIL }
class PuffAsk(val kind: Puff, val where: Where, val dx: Float, val dy: Float, val side: Float, val tint: Int)

/** Smooth keyframes: `key(t, 0f, 0f, 0.3f, 1f, …)` as time, value pairs. */
internal fun key(t: Float, vararg k: Float): Float {
    if (t <= k[0]) return k[1]
    var i = 2
    while (i < k.size) {
        if (t < k[i]) return lerp(k[i - 1], k[i + 1], Ease.inOut((t - k[i - 2]) / (k[i] - k[i - 2])))
        i += 2
    }
    return k[k.size - 1]
}

private fun osc(t: Float, hz: Float, phase: Float = 0f) = sin((t * hz + phase) * TAU)
private fun clampSide(v: Float) = dolls.core.clamp(v, -1f, 1f)

internal object Clips {
    fun play(clip: Clip, a: Actor) = with(a) {
        val p = p; val m = m
        when (clip) {
            // ---- Resting ---------------------------------------------------------------------------
            Clip.STAND -> {
                p.sway = osc(clock, 0.16f) * 0.025f
                p.armL = 0.04f + osc(clock, 0.32f) * 0.05f; p.armR = 0.04f + osc(clock, 0.32f, 0.12f) * 0.05f
                p.tilt = (drift(clock * 0.35f, 3) - 0.5f) * 0.14f
                p.look = (drift(clock * 0.28f, 7) - 0.5f) * 0.55f
                p.gazeX = p.look * 3f
                p.wag = osc(clock, 0.5f) * 0.18f
            }
            Clip.LOOK_AROUND -> {
                p.look = key(t, 0f, 0f, 0.35f, -0.62f, 1.3f, -0.62f, 1.75f, 0.66f, 2.8f, 0.66f, 3.2f, 0f)
                p.gazeX = p.look * 2.6f; p.nod = key(t, 0f, 0f, 0.4f, -0.10f, 2.8f, -0.10f, 3.2f, 0f)
                p.twist = p.look * 0.25f; p.headUp = abs(p.look) * 1.6f
                if (t in 1.3f..1.75f) m.eyes = Eyes.HALF
            }
            Clip.TAP_FOOT -> {
                val tap = max(0f, osc(t, 2.2f))
                p.legR = tap * 0.42f; p.stepR = tap * 1.2f
                p.armL = 0.75f; p.reachL = 1.9f; p.armR = 0.75f; p.reachR = 1.9f
                p.tilt = 0.10f; p.gazeX = key(t, 0f, 0f, 0.3f, 1f, 1.2f, 1f, 1.5f, -1f, 2.4f, -1f); p.gazeY = 1f
                m.mouth = Mouth.FLAT; if (every(1.1f)) puff(Puff.NOTE)
            }
            Clip.HUM -> {
                p.sway = osc(t, 0.625f) * 0.13f; p.tilt = -p.sway * 1.1f; p.lift = abs(osc(t, 0.625f)) * 1.2f
                p.armL = 0.35f + osc(t, 0.625f) * 0.2f; p.armR = 0.35f - osc(t, 0.625f) * 0.2f
                p.wag = osc(t, 0.625f) * 0.4f
                m.eyes = Eyes.HAPPY; m.mouth = if (osc(t, 1.25f) > 0) Mouth.SMALL_O else Mouth.SMILE
                if (every(0.8f)) puff(Puff.NOTE)
            }
            Clip.SCRATCH -> {
                val on = Ease.hump(t / 1.6f).let { clamp01(it * 2.2f) }
                p.armR = on * (2.22f + osc(t, 6f) * 0.15f); p.reachR = on * 1.22f; p.longR = on * 3.2f
                p.tilt = on * 0.22f; p.gazeY = on * 1.4f; p.gazeX = on * -1f
                m.mouth = Mouth.WOBBLE
            }
            Clip.SIT -> {
                p.sit = 1f
                p.legL = osc(clock, 0.85f) * 0.24f; p.legR = osc(clock, 0.85f, 0.5f) * 0.24f
                p.armL = 0.25f; p.armR = 0.25f; p.sway = osc(clock, 0.21f) * 0.05f
                p.look = (drift(clock * 0.3f, 11) - 0.5f) * 0.7f; p.gazeX = p.look * 3f
                p.tilt = osc(clock, 0.21f, 0.2f) * 0.07f; p.wag = osc(clock, 0.6f) * 0.3f
            }
            Clip.MEDITATE -> {
                p.sit = 1f; p.lift = 5.5f + osc(clock, 0.30f) * 2f
                p.armL = 0.95f; p.reachL = 0.7f; p.armR = 0.95f; p.reachR = 0.7f
                m.eyes = Eyes.SHUT; m.mouth = Mouth.SMILE
                if (every(0.7f)) puff(Puff.SPARKLE, Where.BODY, dx = dice.range(-18f, 18f), dy = dice.range(-6f, 14f))
            }

            // ---- Feelings --------------------------------------------------------------------------
            Clip.WAVE -> {
                val on = key(t, 0f, 0f, 0.25f, 1f, 1.55f, 1f, 1.85f, 0f)
                p.armR = on * (2.2f + osc(t, 2.9f) * 0.42f); p.reachR = on * 0.25f; p.longR = on * 1.5f
                p.tilt = on * -0.15f; p.sway = on * -0.05f; p.lift = on * abs(osc(t, 1.45f)) * 1.4f
                m.eyes = if (t < 0.3f) Eyes.OPEN else Eyes.HAPPY; m.mouth = Mouth.GRIN
            }
            Clip.GIGGLE -> {
                val on = Ease.hump(t / 1.5f).let { clamp01(it * 2f) }
                p.stretch = on * osc(t, 7f) * 0.045f; p.nod = on * 0.13f; p.sway = on * osc(t, 1.6f) * 0.06f
                p.armL = on * 1.5f; p.reachL = 1.75f; p.armR = on * 1.5f; p.reachR = 1.75f
                m.eyes = Eyes.HAPPY; m.mouth = if (osc(t, 7f) > 0) Mouth.GRIN else Mouth.SMILE; m.blush = 1f
            }
            Clip.JOY -> {
                p.stretch = key(t, 0f, 0f, 0.16f, -0.24f, 0.30f, 0.20f, 0.60f, 0.05f, 0.76f, -0.20f, 0.95f, 0.05f, 1.15f, 0f)
                p.lift = if (t in 0.20f..0.74f) Ease.hump((t - 0.20f) / 0.54f) * 17f else 0f
                val up = key(t, 0f, 0f, 0.16f, -0.25f, 0.32f, 2.5f, 0.74f, 2.4f, 1.1f, 0f)
                p.armL = up; p.armR = up; p.legL = key(t, 0.2f, 0f, 0.45f, -0.6f, 0.72f, 0f); p.legR = key(t, 0.2f, 0f, 0.45f, 0.5f, 0.72f, 0f)
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.GRIN; m.blush = 0.9f
                if (once(0.42f)) puff(Puff.SPARKLE, n = 4); if (once(0.76f)) { puff(Puff.DUST, Where.FEET, side = -1f, n = 2); puff(Puff.DUST, Where.FEET, side = 1f, n = 2) }
            }
            Clip.LOVE -> {
                val on = key(t, 0f, 0f, 0.3f, 1f, 1.6f, 1f, 1.9f, 0f)
                p.armL = on * 1.72f; p.reachL = 1.55f; p.armR = on * 1.72f; p.reachR = 1.55f
                p.sway = on * osc(t, 0.9f) * 0.12f; p.tilt = -p.sway; p.stretch = on * abs(osc(t, 1.8f)) * 0.05f
                m.eyes = if (t < 0.25f) Eyes.WIDE else Eyes.HEART; m.mouth = Mouth.SMILE; m.blush = 1f
                if (every(0.22f) && t < 1.5f) puff(Puff.HEART)
            }
            Clip.SHRUG -> {
                val on = key(t, 0f, 0f, 0.22f, 1f, 1.05f, 1f, 1.4f, 0f)
                p.armL = on * 1.25f; p.reachL = 0.55f; p.armR = on * 1.25f; p.reachR = 0.55f
                p.headUp = on * -1.6f; p.tilt = on * 0.2f; p.stretch = on * -0.03f
                m.mouth = Mouth.FLAT; m.brows = Brows.WORRY
            }
            Clip.NOD -> { p.nod = (osc(t, 2.4f, 0.75f) + 1f) * 0.15f * (1 - u); m.eyes = Eyes.HAPPY; p.headUp = -p.nod * 3f }
            Clip.NOPE -> { p.look = osc(t, 2.6f) * 0.5f * (1 - u * u); p.gazeX = p.look * 2f; m.mouth = Mouth.FROWN; m.eyes = Eyes.SHUT }
            Clip.THINK -> {
                p.armR = 1.95f; p.reachR = 1.85f; p.longR = 0.8f; p.armL = 0.72f; p.reachL = 2.0f
                p.tilt = 0.14f + osc(clock, 0.3f) * 0.04f; p.gazeX = 1.4f; p.gazeY = 2f; p.nod = -0.08f
                m.mouth = Mouth.FLAT; m.brows = Brows.ONE_UP
                if (every(1.5f)) puff(Puff.ASK, dx = 12f, side = 1f)
            }
            Clip.OOPS -> {
                val on = key(t, 0f, 0f, 0.2f, 1f, 1.4f, 1f, 1.75f, 0f)
                p.armR = on * (2.7f + osc(t, 5f) * 0.12f); p.reachR = on * 0.8f; p.longR = on * 2f
                p.tilt = on * -0.18f; p.sway = on * osc(t, 1.1f) * 0.05f; p.headUp = -on
                m.eyes = if (t < 0.5f) Eyes.WIDE else Eyes.SAD; m.mouth = Mouth.WOBBLE; m.brows = Brows.WORRY
                if (once(0.3f) || once(0.9f)) puff(Puff.SWEAT, side = -1f, dx = -10f)
            }
            Clip.GRUMPY -> {
                val stomp = max(0f, osc(t, 2.1f))
                p.armL = 0.95f; p.reachL = 2.05f; p.armR = 0.95f; p.reachR = 2.05f
                p.legR = stomp * 0.5f; p.stepR = stomp * 2f; p.stretch = -stomp * 0.05f; p.look = -0.3f; p.nod = 0.08f
                m.eyes = Eyes.HALF; m.mouth = Mouth.FROWN; m.brows = Brows.CROSS; m.blush = 1f
                if (every(0.48f)) { puff(Puff.DUST, Where.FEET, side = 1f) }; if (once(0.3f)) puff(Puff.ANGER, dx = 13f); if (once(0.8f)) { puff(Puff.STEAM, side = 1f, dx = 12f); puff(Puff.STEAM, side = -1f, dx = -12f) }
            }
            Clip.SCARED -> {
                p.lift = if (t < 0.42f) Ease.hump(t / 0.42f) * 14f else 0f
                p.stretch = key(t, 0f, 0f, 0.08f, 0.25f, 0.4f, 0.12f, 0.5f, -0.2f, 0.75f, 0f) + if (t > 0.5f) osc(t, 11f) * 0.02f else 0f
                p.armL = key(t, 0f, 0f, 0.1f, 2.4f, 0.5f, 1.2f, 1.1f, 0f); p.armR = p.armL
                p.earL = -0.3f; p.earR = -0.3f
                m.eyes = Eyes.WIDE; m.mouth = Mouth.BIG_O; if (once(0.04f)) puff(Puff.BANG, dy = 4f)
            }
            Clip.PROUD -> {
                val on = key(t, 0f, 0f, 0.25f, 1f, 1.3f, 1f, 1.6f, 0f)
                p.armL = on * 0.82f; p.reachL = 1.0f; p.longL = -on * 2f; p.armR = on * 0.82f; p.reachR = 1.0f; p.longR = -on * 2f
                p.bend = on * -0.13f; p.nod = on * -0.14f; p.stretch = on * 0.05f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.SMIRK; if (once(0.4f)) puff(Puff.SPARKLE, dx = 14f)
            }
            Clip.CLAP -> {
                val c = osc(t, 3.6f)
                p.armL = 1.35f; p.reachL = 1.45f + c * 0.32f; p.armR = 1.35f; p.reachR = 1.45f + c * 0.32f
                p.lift = abs(c) * 1.4f; p.tilt = osc(t, 0.9f) * 0.08f; m.eyes = Eyes.HAPPY; m.mouth = Mouth.GRIN
                if (every(0.28f)) puff(Puff.SPARK, Where.BODY, dy = 4f)
            }
            Clip.BOW -> {
                val on = key(t, 0f, 0f, 0.45f, 1f, 1f, 1f, 1.5f, 0f)
                p.bend = on * 0.62f; p.nod = on * 0.22f; p.armR = on * 1.2f; p.reachR = 1.9f; p.armL = on * 0.9f
                m.eyes = Eyes.SHUT
            }
            Clip.SALUTE -> {
                val on = key(t, 0f, 0f, 0.18f, 1f, 1f, 1f, 1.25f, 0f)
                p.armR = on * 2.45f; p.reachR = on * 0.95f; p.longR = on * 1.6f; p.stretch = on * 0.04f; p.nod = -0.05f * on
                m.brows = Brows.UP; m.mouth = Mouth.SMIRK
            }
            Clip.FACEPALM -> {
                val on = key(t, 0f, 0f, 0.25f, 1f, 1.2f, 1f, 1.55f, 0f)
                p.armR = on * 1.74f; p.reachR = 1.74f; p.longR = on * 7f; p.nod = on * 0.18f; p.look = if (t > 0.4f && t < 1.2f) osc(t, 1.6f) * 0.16f else 0f
                m.eyes = Eyes.SHUT; m.mouth = Mouth.FLAT
            }
            Clip.WINK -> {
                val on = key(t, 0f, 0f, 0.2f, 1f, 0.95f, 1f, 1.2f, 0f)
                p.tilt = on * 0.2f; p.armR = on * 1.5f; p.reachR = 0.9f; p.sway = on * 0.05f
                m.eyes = if (t in 0.2f..0.85f) Eyes.WINK else Eyes.OPEN; m.mouth = Mouth.SMIRK; if (once(0.3f)) puff(Puff.STAR, dx = 12f, side = 1f)
            }
            Clip.SNEEZE -> {
                val build = clamp01(t / 0.9f)
                p.nod = key(t, 0f, 0f, 0.9f, -0.34f, 1.0f, 0.42f, 1.3f, 0.2f, 1.7f, 0f); p.bend = key(t, 0.9f, -0.08f, 1.0f, 0.3f, 1.5f, 0f)
                p.x = key(t, 0.95f, 0f, 1.02f, -3f, 1.5f, 0f); p.stretch = key(t, 0f, 0f, 0.9f, 0.10f, 1.0f, -0.16f, 1.4f, 0f)
                m.eyes = if (t < 0.9f) (if (build > 0.4f) Eyes.HALF else Eyes.OPEN) else Eyes.SQUINT; m.mouth = if (t < 0.95f) Mouth.SMALL_O else Mouth.BIG_O
                if (once(1.0f)) { puff(Puff.DROP, Where.FACE, n = 4); puff(Puff.STEAM, Where.FACE, side = 1f); puff(Puff.STEAM, Where.FACE, side = -1f) }
            }
            Clip.DIZZY -> {
                p.sway = osc(t, 0.8f) * 0.14f; p.tilt = osc(t, 0.8f, 0.25f) * 0.18f; p.look = osc(t, 0.8f, 0.4f) * 0.3f; p.x = osc(t, 0.8f) * 1.6f
                p.armL = 0.7f; p.armR = 0.7f
                m.eyes = Eyes.DIZZY; m.mouth = Mouth.WOBBLE; if (every(0.34f)) puff(Puff.STAR, dy = 3f)
            }

            // ---- Hard knocks -----------------------------------------------------------------------
            Clip.OUCH -> {
                // Flat as a pancake, back up like a spring, and then it starts to hurt.
                p.stretch = key(t, 0f, -0.38f, 0.10f, -0.34f, 0.26f, 0.20f, 0.40f, -0.09f, 0.54f, 0.04f, 0.7f, 0f); p.lift = if (t in 0.14f..0.42f) Ease.hump((t - 0.14f) / 0.28f) * 6f else 0f
                p.sway = osc(t, 1.9f) * 0.12f * (1f - u); p.tilt = osc(t, 1.9f, 0.2f) * 0.16f * (1f - u)
                val up = key(t, 0f, 0.8f, 0.3f, 0.6f, 0.55f, 2.5f, 1.15f, 2.4f); p.armL = up; p.armR = up; val r = key(t, 0.3f, 0.2f, 0.6f, 0.95f); p.reachL = r; p.reachR = r
                p.earL = 0.35f; p.earR = 0.35f; p.nod = key(t, 0.5f, 0f, 1.1f, 0.12f)
                m.eyes = if (t < 0.32f) Eyes.SQUINT else if (t < 0.72f) Eyes.DIZZY else Eyes.SAD; m.mouth = if (t < 0.6f) Mouth.BIG_O else Mouth.WOBBLE; m.brows = Brows.WORRY
                if (once(0.03f)) { puff(Puff.STAR, n = 4); puff(Puff.DUST, Where.FEET, side = -1f, n = 2); puff(Puff.DUST, Where.FEET, side = 1f, n = 2) }; if (once(0.85f)) puff(Puff.TEAR, Where.FACE, side = -1f, dx = -7f, dy = 6f)
            }
            Clip.CRY -> {
                // Plumps down, wails at the sky, then rubs its eyes and draws breath for the next one.
                val down = Ease.inOut(since / 0.35f); val wail = t < 1.65f; val sob = osc(t, 6.5f)
                p.sit = down; p.stretch = sob * 0.028f + if (wail) Ease.hump(t / 1.65f) * 0.07f else 0f
                p.nod = key(t, 0f, 0.10f, 0.3f, -0.26f, 1.45f, -0.22f, 1.8f, 0.20f, 2.4f, 0.16f, 2.6f, 0.10f); p.sway = osc(t, 0.77f) * 0.06f; p.tilt = -p.sway * 1.5f
                val rub = key(t, 1.5f, 0f, 1.85f, 1f, 2.4f, 1f, 2.6f, 0f)
                p.armL = 0.75f + rub * (1.12f + osc(t, 4.5f) * 0.07f); p.reachL = 0.5f + rub * 1.05f; p.longL = rub * 3f; p.armR = 0.75f + rub * (1.12f - osc(t, 4.5f) * 0.07f); p.reachR = 0.5f + rub * 1.05f; p.longR = rub * 3f
                p.legL = max(0f, osc(t, 2.2f)) * (if (wail) 0.3f else 0f); p.legR = max(0f, -osc(t, 2.2f)) * (if (wail) 0.3f else 0f); p.earL = 0.45f; p.earR = 0.45f; p.wag = 0f; p.tailUp = -0.4f
                m.eyes = Eyes.CRY; m.mouth = if (wail && t > 0.2f) Mouth.BIG_O else Mouth.WOBBLE; m.brows = Brows.WORRY; m.blush = 1f
                if (wail && t > 0.25f && every(0.17f)) { puff(Puff.TEAR, Where.FACE, side = -1f, dx = -8f, dy = 7f); puff(Puff.TEAR, Where.FACE, side = 1f, dx = 8f, dy = 7f) }
            }
            Clip.SNIFF -> {
                // The last tear, two sniffs, back on its feet.
                p.sit = key(t, 0f, 1f, 1.5f, 1f, 1.9f, 0f); val s = Ease.hump((t - 0.35f) / 0.22f) + Ease.hump((t - 0.75f) / 0.22f)
                p.headUp = s * 1.8f; p.nod = 0.12f - s * 0.16f - key(t, 1.4f, 0f, 1.9f, 0.12f); p.stretch = s * 0.05f + key(t, 1.5f, 0f, 1.72f, -0.10f, 1.95f, 0.08f, 2.2f, 0f)
                val wipe = key(t, 0.9f, 0f, 1.1f, 1f, 1.4f, 1f, 1.65f, 0f); p.armR = wipe * (1.78f + osc(t, 3.5f) * 0.10f); p.reachR = 1.55f; p.longR = wipe * 3f; p.armL = 0.3f
                m.eyes = if (wipe > 0.4f) Eyes.SHUT else if (t > 1.9f) Eyes.OPEN else Eyes.SAD; m.mouth = if (t > 1.9f) Mouth.FLAT else Mouth.WOBBLE; m.brows = if (t > 1.9f) Brows.NONE else Brows.WORRY; m.blush = 0.9f
                if (once(0.12f)) puff(Puff.TEAR, Where.FACE, side = 1f, dx = 8f, dy = 6f)
            }
            Clip.HUFF -> {
                // Has had it: both feet, both arms, steam, and then the cold shoulder.
                val rage = 1f - Ease.inOut((t - 1.25f) / 0.3f); val s = osc(t, 3.2f)
                p.legL = max(0f, s) * 0.55f * rage; p.stepL = max(0f, s) * 2.6f * rage; p.legR = max(0f, -s) * 0.55f * rage; p.stepR = max(0f, -s) * 2.6f * rage; p.stretch = abs(s) * -0.05f * rage; p.lift = abs(s) * 1.6f * rage
                p.armL = 0.95f + rage * (1.35f + s * 0.35f); p.armR = 0.95f + rage * (1.35f - s * 0.35f); p.reachL = 2.05f - rage * 1.7f; p.reachR = 2.05f - rage * 1.7f
                p.turn = (1f - rage) * 0.75f; p.look = (1f - rage) * 0.25f; p.nod = (1f - rage) * -0.2f + rage * 0.05f
                m.eyes = if (rage > 0.5f) Eyes.SQUINT else Eyes.SHUT; m.mouth = if (rage > 0.5f) (if (s > 0) Mouth.BIG_O else Mouth.FROWN) else Mouth.FROWN; m.brows = Brows.CROSS; m.blush = 1f
                if (rage > 0.5f && every(0.26f)) { puff(Puff.STEAM, side = 1f, dx = 12f); puff(Puff.STEAM, side = -1f, dx = -12f); puff(Puff.DUST, Where.FEET, side = if (s > 0) 1f else -1f) }; if (once(0.15f)) puff(Puff.ANGER, dx = 13f); if (once(0.8f)) puff(Puff.ANGER, dx = -13f)
            }

            // ---- Showing off -----------------------------------------------------------------------
            Clip.SPIN -> {
                p.turn = Ease.inOut(t / 0.85f) * TAU; p.lift = Ease.hump(t / 0.85f) * 9f
                p.stretch = key(t, 0f, -0.12f, 0.15f, 0.10f, 0.8f, 0.04f, 0.9f, -0.14f, 1.1f, 0f); p.armL = 1.3f; p.armR = 1.3f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.GRIN; if (once(0.86f)) puff(Puff.SPARKLE, n = 3)
            }
            Clip.FLIP -> {
                p.spin = -Ease.inOut((t - 0.22f) / 0.62f) * TAU; p.lift = if (t in 0.2f..0.88f) Ease.hump((t - 0.2f) / 0.68f) * max(20f, tall - model.frame.spinY * 2f + 5f) else 0f
                p.stretch = key(t, 0f, 0f, 0.18f, -0.26f, 0.3f, 0.12f, 0.8f, 0f, 0.92f, -0.22f, 1.2f, 0f)
                val tuck = Ease.hump((t - 0.25f) / 0.55f); p.legL = tuck * 1.2f; p.legR = tuck * 1.2f; p.armL = 0.4f + tuck; p.armR = 0.4f + tuck; p.reachL = 1.2f; p.reachR = 1.2f
                m.eyes = if (t > 0.9f) Eyes.STAR else Eyes.OPEN; m.mouth = Mouth.GRIN
                if (once(0.90f)) { puff(Puff.DUST, Where.FEET, side = -1f, n = 2); puff(Puff.DUST, Where.FEET, side = 1f, n = 2); puff(Puff.SPARKLE, n = 3) }
            }
            Clip.DANCE_BOUNCE -> {
                val b = abs(osc(t, 1f)); val s = osc(t, 1f)
                p.lift = b * 4.5f; p.stretch = (b - 0.5f) * 0.16f; p.sway = s * 0.13f; p.tilt = -s * 0.16f; p.x = s * 2f
                p.armL = 1.2f + s * 1.1f; p.armR = 1.2f - s * 1.1f; p.legL = max(0f, s) * 0.4f; p.legR = max(0f, -s) * 0.4f; p.wag = s * 0.6f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.GRIN; if (every(0.5f)) puff(Puff.NOTE, side = if (s > 0) 1f else -1f)
            }
            Clip.DANCE_SIDE -> {
                val s = osc(t, 0.5f); val k = osc(t, 2f)
                p.x = s * 6f; p.turn = osc(t, 0.5f, 0.25f) * 0.5f; p.lift = abs(k) * 2f; p.sway = -s * 0.1f; p.twist = k * 0.22f
                p.armL = 1.35f; p.reachL = 1.3f + osc(t, 2f, 0.25f) * 0.5f; p.armR = 1.35f; p.reachR = 1.3f + osc(t, 2f, 0.75f) * 0.5f
                p.legL = k * 0.35f; p.legR = -k * 0.35f; p.look = -p.turn * 0.6f; p.wag = k * 0.5f
                m.mouth = Mouth.SMIRK; m.eyes = if (k > 0.7f) Eyes.WINK else Eyes.OPEN; if (every(0.5f)) puff(Puff.NOTE)
            }
            Clip.DANCE_ROBOT -> {
                // Poses that snap instead of flowing.
                val beat = floor(t * 3f).toInt(); val snap = Ease.outCubic((t * 3f - beat) * 3.4f)
                fun v(seed: Int, lo: Float, hi: Float) = lerp(lerp(lo, hi, dolls.core.hash(beat - 1, seed)), lerp(lo, hi, dolls.core.hash(beat, seed)), snap)
                p.armL = v(1, 0f, 2.6f); p.armR = v(2, 0f, 2.6f); p.reachL = v(3, 0f, 1.5f); p.reachR = v(4, 0f, 1.5f)
                p.look = v(5, -0.6f, 0.6f); p.sway = v(6, -0.12f, 0.12f); p.twist = v(7, -0.4f, 0.4f); p.lift = (1 - snap) * 1.5f
                m.eyes = Eyes.HALF; m.mouth = Mouth.FLAT; if (every(0.66f)) puff(Puff.NOTE)
            }
            Clip.DANCE_TWIRL -> {
                val spin = Ease.inOut((t - 1.4f) / 0.8f); p.turn = spin * TAU
                val s = osc(t, 1.25f); p.sway = s * 0.14f * (1 - Ease.hump((t - 1.4f) / 0.8f)); p.lift = abs(s) * 2.5f + Ease.hump((t - 1.4f) / 0.8f) * 5f
                p.armL = 2.1f + s * 0.5f; p.armR = 2.1f - s * 0.5f; p.tilt = -p.sway; p.wag = s * 0.5f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.GRIN; if (every(0.4f)) puff(if (dice.chance(0.5f)) Puff.NOTE else Puff.SPARKLE)
            }
            Clip.JACKS -> {
                val s = (1f - dolls.core.coswave(t)) / 2f
                p.armL = s * 2.7f; p.armR = s * 2.7f; p.outL = s * 0.45f; p.outR = s * 0.45f; p.lift = Ease.hump(t) * 5f; p.stretch = (Ease.hump(t) - 0.4f) * 0.12f
                m.mouth = if (s > 0.5f) Mouth.SMALL_O else Mouth.FLAT; m.brows = Brows.CROSS; m.blush = 0.9f; if (every(0.9f)) puff(Puff.SWEAT, dx = 9f)
            }
            Clip.JUGGLE -> {
                prop = Prop.BALLS
                p.armL = 1.05f + osc(clock, 3.15f) * 0.22f; p.reachL = 1.0f; p.armR = 1.05f - osc(clock, 3.15f) * 0.22f; p.reachR = 1.0f
                p.nod = -0.12f; p.gazeY = 2f; p.gazeX = osc(clock, 1.05f) * 1.6f; p.sway = osc(clock, 1.05f) * 0.03f
                m.mouth = Mouth.TONGUE
            }
            Clip.MAGIC -> {
                prop = Prop.WAND
                val on = key(t, 0f, 0f, 0.3f, 1f, 2.3f, 1f, 2.7f, 0f)
                val whirl = if (t < 1.4f) t else 1.4f
                p.armR = on * (1.75f + osc(whirl, 1.5f) * 0.45f); p.reachR = 0.9f + osc(whirl, 1.5f, 0.25f) * 0.5f; p.armL = on * 0.7f
                p.tilt = on * osc(whirl, 0.75f) * 0.12f; p.stretch = key(t, 1.3f, 0f, 1.45f, 0.14f, 1.7f, 0f)
                m.eyes = if (t < 1.4f) Eyes.OPEN else Eyes.STAR; m.mouth = if (t < 1.4f) Mouth.SMIRK else Mouth.GRIN; m.brows = if (t < 1.4f) Brows.ONE_UP else Brows.UP
                if (t < 1.4f && every(0.12f)) puff(Puff.SPARKLE, Where.HAND_R, dy = 9f); if (once(1.45f)) { puff(Puff.CONFETTI, n = 14); puff(Puff.STAR, n = 3) }
            }
            Clip.GUM -> {
                prop = Prop.GUM; propArg = if (t < 2.7f) Ease.inOut(t / 2.6f) * (1f + osc(t, 2f) * 0.05f) else 0f
                p.nod = -0.08f; p.tilt = osc(t, 0.4f) * 0.05f
                if (t < 2.7f) { m.eyes = if (propArg > 0.7f) Eyes.WIDE else Eyes.OPEN; m.mouth = Mouth.SMALL_O; p.gazeY = -1.6f * propArg }
                else { m.eyes = if (t < 3.3f) Eyes.WIDE else Eyes.HAPPY; m.mouth = if (t < 3.3f) Mouth.FLAT else Mouth.GRIN; p.stretch = key(t, 2.7f, 0.16f, 2.95f, -0.08f, 3.2f, 0f) }
                if (once(2.7f)) puff(Puff.PIXEL, Where.FACE, n = 9, tint = 0xFFF99BB4.toInt())
            }
            Clip.STRUM -> {
                prop = Prop.UKULELE
                p.armL = 0.80f + osc(t, 2.5f) * 0.18f; p.reachL = 1.65f; p.armR = 1.42f; p.reachR = 0.85f; p.longR = 2f
                p.sway = osc(t, 0.625f) * 0.08f; p.tilt = osc(t, 0.625f, 0.1f) * -0.14f; p.lift = abs(osc(t, 1.25f)) * 0.9f
                m.eyes = Eyes.SHUT; m.mouth = if (osc(t, 1.25f) > 0) Mouth.SMALL_O else Mouth.SMILE; if (every(0.42f)) puff(Puff.NOTE)
            }
            Clip.SELFIE -> {
                prop = Prop.PHONE
                val on = key(t, 0f, 0f, 0.35f, 1f, 2.4f, 1f, 2.75f, 0f)
                p.armR = on * 1.98f; p.reachR = 0.22f; p.longR = on * 5f; p.armL = on * 1.5f; p.reachL = 0.9f; p.tilt = on * -0.13f; p.x = on * -5f; p.look = on * 0.30f; p.gazeX = on * 2f; p.gazeY = on
                m.eyes = if (t in 1.0f..1.9f) Eyes.WINK else Eyes.HAPPY; m.mouth = if (t > 1f) Mouth.TONGUE else Mouth.GRIN; m.blush = 0.8f
                if (once(1.6f)) puff(Puff.SPARKLE, Where.HAND_R, n = 4)
            }
            Clip.LIFT -> {
                prop = Prop.DUMBBELL
                val up = Ease.inOut((1f - dolls.core.coswave(t / 2.2f)) / 2f)
                p.armL = lerp(0.62f, 1.66f, up); p.armR = p.armL; p.reachL = 1.32f; p.reachR = p.reachL
                p.stretch = lerp(-0.08f, 0.05f, up); p.sway = osc(t, 5f) * 0.02f * up
                m.eyes = Eyes.SQUINT; m.mouth = if (up > 0.5f) Mouth.FROWN else Mouth.WOBBLE; m.brows = Brows.CROSS; m.blush = up; if (every(0.7f)) puff(Puff.SWEAT, dx = 9f)
            }
            Clip.FANFARE -> {
                prop = Prop.TRUMPET
                p.turn = 1.12f * key(t, 0f, 0f, 0.25f, 1f, 1.5f, 1f, 1.8f, 0f); p.nod = -0.16f + osc(t, 3f) * 0.04f; p.armL = 1.5f; p.reachL = 1.45f; p.armR = 1.5f; p.reachR = 1.45f; p.stretch = abs(osc(t, 3f)) * 0.06f; p.bend = -0.06f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.NONE; m.blush = 1f; if (every(0.24f) && t > 0.25f) puff(Puff.NOTE, Where.HAND_R, dx = 13f, dy = 9f, side = 1f); if (once(0.9f)) puff(Puff.CONFETTI, n = 8)
            }

            // ---- Food and quiet time ---------------------------------------------------------------
            Clip.EAT -> {
                prop = Prop.COOKIE; propArg = if (t > 3.0f) 1f else 0f
                val chew = t > 0.5f && t < 3.2f
                val b = max(0f, osc(t, 0.9f, 0.7f))
                p.armL = 1.45f + b * 0.24f; p.reachL = 1.62f; p.armR = 1.45f + b * 0.24f; p.reachR = 1.62f
                p.nod = b * 0.12f; if (t > 3.0f) { p.armL = 0.8f; p.armR = 0.8f }
                m.mouth = if (chew) (if (osc(t, 3.4f) > 0) Mouth.CHEW else Mouth.FLAT) else Mouth.SMILE; m.eyes = if (t > 3.0f || b > 0.6f) Eyes.HAPPY else Eyes.OPEN; m.blush = 0.9f
                if (chew && every(0.34f)) puff(Puff.CRUMB, Where.FACE, dy = -5f); if (once(3.1f)) puff(Puff.HEART, n = 2)
            }
            Clip.DRINK -> {
                prop = Prop.CUP
                p.armL = 1.36f; p.reachL = 1.6f; p.armR = 1.36f; p.reachR = 1.6f; p.nod = 0.09f; p.gazeY = -1f
                val sip = t in 0.4f..2.2f; p.stretch = if (sip) osc(t, 2.4f) * 0.015f else 0f
                m.mouth = if (sip) Mouth.SMALL_O else Mouth.SMILE; m.eyes = if (t > 2.3f) Eyes.HAPPY else Eyes.OPEN; if (once(2.4f)) puff(Puff.HEART, n = 2)
            }
            Clip.READ -> {
                prop = Prop.BOOK; propArg = clamp01((t - 3.6f) / 0.6f)
                p.sit = 1f; p.armL = 1.25f; p.reachL = 1.42f; p.armR = 1.25f; p.reachR = 1.42f; p.nod = 0.16f
                p.gazeX = if (t < 3.6f) lerp(-1.6f, 1.6f, dolls.core.fract(t / 0.9f)) else 1f; p.gazeY = -1f; p.look = p.gazeX * 0.03f
                m.mouth = Mouth.FLAT; m.brows = if (t in 1.8f..2.7f) Brows.UP else Brows.NONE
            }
            Clip.FLY -> {
                prop = Prop.FLY
                val gotcha = t > 2.5f
                if (gotcha) prop = Prop.NONE
                p.gazeX = osc(clock, 0.52f) * 2f; p.gazeY = 1.4f; p.look = osc(clock, 0.52f) * 0.4f; p.tilt = osc(clock, 0.8f) * 0.08f
                p.armL = key(t, 2.2f, 0f, 2.4f, 1.8f, 2.7f, 1.6f, 3.4f, 0f); p.armR = p.armL; p.reachL = 1.5f; p.reachR = 1.5f
                p.lift = if (t in 2.2f..2.6f) Ease.hump((t - 2.2f) / 0.4f) * 8f else 0f
                m.eyes = if (gotcha) Eyes.HAPPY else Eyes.OPEN; m.mouth = if (gotcha) Mouth.GRIN else Mouth.SMALL_O; if (once(2.5f)) puff(Puff.SPARKLE, n = 3)
            }

            // ---- Sleep -----------------------------------------------------------------------------
            Clip.YAWN -> {
                val on = key(t, 0f, 0f, 0.7f, 1f, 1.7f, 1f, 2.3f, 0f)
                p.armL = on * 2.55f; p.armR = on * 2.3f; p.stretch = on * 0.09f; p.nod = on * -0.2f; p.bend = on * -0.07f
                m.eyes = if (on > 0.3f) Eyes.SHUT else Eyes.HALF; m.mouth = if (on > 0.5f) Mouth.BIG_O else Mouth.FLAT; if (once(1.9f)) puff(Puff.DROP, Where.FACE, dx = 7f, dy = 4f)
            }
            Clip.DOZE_OFF -> {
                p.sit = Ease.inOut(t / 0.7f)
                p.nod = key(t, 0.6f, 0f, 1.3f, 0.34f, 1.42f, 0.05f, 2.2f, 0.32f); p.sway = key(t, 1.4f, 0f, 2.4f, 0.07f); p.armL = 0.3f; p.armR = 0.3f
                m.eyes = if (t > 1.36f && t < 1.62f) Eyes.WIDE else if (t < 0.8f) Eyes.HALF else Eyes.SHUT; m.mouth = Mouth.FLAT
            }
            Clip.SLEEP -> {
                val b = osc(t, 1f / 3.6f)
                p.sit = 1f; p.nod = 0.30f + b * 0.05f; p.sway = 0.07f; p.tilt = 0.09f; p.stretch = b * 0.045f; p.armL = 0.3f; p.armR = 0.3f
                prop = Prop.SNOOZE; propArg = clamp01(0.5f + b * 0.55f)
                m.eyes = Eyes.SHUT; m.mouth = if (b > 0) Mouth.SMALL_O else Mouth.FLAT; m.blush = 0.8f; if (every(1.5f)) puff(Puff.ZZZ, dx = 9f, side = 1f)
            }
            Clip.WAKE -> {
                p.sit = key(t, 0.35f, 1f, 0.7f, 0f); p.nod = key(t, 0f, 0.3f, 0.12f, -0.1f, 0.4f, 0f)
                p.look = if (t in 0.5f..1.2f) osc(t, 3.6f) * 0.34f else 0f; p.stretch = key(t, 0f, 0f, 0.12f, 0.14f, 0.5f, 0f, 1.35f, 0.1f, 1.85f, 0f)
                val up = key(t, 1.1f, 0f, 1.4f, 2.4f, 1.6f, 2.3f, 1.9f, 0f); p.armL = up; p.armR = up
                m.eyes = if (t < 0.45f) Eyes.WIDE else if (t < 1.1f) Eyes.SQUINT else Eyes.HAPPY; m.mouth = if (t < 0.45f) Mouth.SMALL_O else Mouth.SMILE
                if (once(0.05f)) { puff(Puff.BANG, dy = 4f); puff(Puff.PIXEL, Where.FACE, n = 4, tint = 0xFFBFE8EC.toInt()) }
            }

            // ---- Working for you -------------------------------------------------------------------
            Clip.LISTEN -> {
                // Pricks up its ears, then leans right in towards you. The louder you speak, the closer it comes,
                // and every now and then it turns the other ear.
                val l = level; val perk = Ease.hump(clamp01(since / 0.34f)); val inn = Ease.back((since - 0.16f) / 0.46f, 1.3f)
                val ear = clampSide(osc(clock, 0.16f) * 4f)
                p.near = inn * (0.15f + l * 0.07f); p.bend = inn * (0.30f + l * 0.12f); p.nod = inn * (-0.12f - l * 0.05f) + max(0f, osc(clock, 0.9f)) * l * 0.10f
                p.headUp = inn * (0.6f + l * 1.6f); p.stretch = perk * 0.16f + l * 0.05f; p.lift = perk * 3f
                p.tilt = inn * 0.17f * ear; p.sway = inn * 0.05f * ear; p.x = inn * 1.4f * ear; p.look = inn * -0.16f * ear; p.gazeX = -p.look * 6f
                p.armR = inn * 2.35f; p.reachR = 0.35f; p.longR = inn * (0.6f + l * 1.2f)
                p.armL = inn * 0.62f; p.reachL = 1.42f; p.wag = osc(clock, 0.8f + l) * 0.3f
                p.earL = -0.18f - l * 0.24f; p.earR = -0.18f - l * 0.24f
                m.eyes = if (since < 0.26f) Eyes.WIDE else Eyes.SPARK; m.mouth = if (since < 0.26f || l > 0.45f) Mouth.SMALL_O else Mouth.SMILE; m.brows = Brows.UP; m.blush = 0.8f
                if (once2(0.05f)) puff(Puff.BANG, dy = 3f)
                if (since > 0.6f && every(0.42f)) { puff(Puff.WAVE, side = 1f, dx = 24f, dy = -14f); if (l > 0.2f) puff(Puff.WAVE, side = -1f, dx = -24f, dy = -14f) }
            }
            Clip.HEARD -> {
                // "Got it": leans back out with one firm nod.
                val out = 1f - Ease.inOut(t / 0.34f)
                p.near = out * 0.15f; p.bend = out * 0.30f; p.nod = key(t, 0f, -0.16f, 0.16f, -0.22f, 0.34f, 0.30f, 0.52f, -0.04f, 0.7f, 0f); p.headUp = -p.nod * 3f
                p.stretch = key(t, 0f, 0f, 0.2f, 0.07f, 0.36f, -0.08f, 0.55f, 0.03f, 0.8f, 0f)
                p.armR = key(t, 0f, 2.3f, 0.3f, 1.5f, 0.6f, 1.45f, 0.85f, 0f); p.reachR = 0.9f; p.armL = out * 0.6f; p.reachL = 1.4f
                m.eyes = if (t < 0.18f) Eyes.SPARK else Eyes.HAPPY; m.mouth = Mouth.GRIN; m.brows = Brows.UP; if (once(0.34f)) puff(Puff.SPARKLE, dx = 13f, side = 1f)
            }
            Clip.WORK -> {
                prop = Prop.LAPTOP
                p.armL = 1.02f + osc(t, 5f) * 0.10f; p.reachL = 1.5f; p.armR = 1.02f + osc(t, 5f, 0.5f) * 0.10f; p.reachR = 1.5f
                p.nod = 0.09f; p.gazeY = -1f; p.gazeX = osc(clock, 0.8f) * 1.3f; p.lift = abs(osc(t, 5f)) * 0.5f
                m.mouth = Mouth.TONGUE; m.brows = Brows.CROSS; if (every(0.55f)) puff(if (dice.chance(0.4f)) Puff.GEAR else Puff.SPARK, dx = dice.range(-10f, 10f))
            }
            Clip.SEARCH -> {
                prop = Prop.LENS
                p.x = osc(t, 1 / 2.6f) * 4f; p.look = osc(t, 1 / 2.6f) * 0.45f; p.armR = 1.5f; p.reachR = 0.95f; p.armL = 0.6f; p.bend = 0.12f; p.lift = abs(osc(t, 2f)) * 1f
                m.eyes = Eyes.SQUINT; m.mouth = Mouth.FLAT; if (every(1.3f)) puff(Puff.ASK, dx = 10f)
            }
            Clip.DONE -> {
                p.stretch = key(t, 0f, 0f, 0.14f, -0.2f, 0.28f, 0.18f, 0.6f, 0f, 0.72f, -0.12f, 0.95f, 0f); p.lift = if (t in 0.18f..0.68f) Ease.hump((t - 0.18f) / 0.5f) * 11f else 0f
                p.armR = key(t, 0.1f, 0f, 0.28f, 2.8f, 1.0f, 2.7f, 1.35f, 0f); p.longR = p.armR * 0.5f; p.armL = key(t, 0.1f, 0f, 0.28f, 0.8f, 1f, 0.8f, 1.35f, 0f); p.reachL = 1.2f
                m.eyes = if (t < 0.9f) Eyes.STAR else Eyes.HAPPY; m.mouth = Mouth.GRIN; m.blush = 0.9f; if (once(0.32f)) { puff(Puff.SPARKLE, n = 5); puff(Puff.HEART) }
            }
            Clip.POINT -> {
                val on = key(t, 0f, 0f, 0.2f, 1f, 1.2f, 1f, 1.5f, 0f)
                p.armR = on * 1.62f; p.longR = on * (3f + osc(t, 2.5f)); p.turn = on * 0.45f; p.look = on * 0.2f; p.lean = on * 0.05f; p.gazeX = on * 2f; m.mouth = Mouth.SMALL_O; m.brows = Brows.UP
            }
            Clip.RING -> {
                prop = Prop.BELL; propArg = 1f
                p.armR = 1.86f + osc(t, 5f) * 0.14f; p.reachR = 0.22f; p.longR = 4.4f; p.armL = 0.9f; p.lift = abs(osc(t, 2.5f)) * 3f; p.sway = osc(t, 1.25f) * 0.07f
                m.eyes = Eyes.SPARK; m.mouth = Mouth.GRIN; m.brows = Brows.UP; if (every(0.4f)) puff(Puff.WAVE, Where.HAND_R, side = 1f, dx = 9f, dy = 5f)
            }
            Clip.HOLD_SIGN -> {
                prop = Prop.SIGN
                p.armL = 1.18f; p.reachL = 1.12f; p.armR = 1.18f; p.reachR = 1.12f; p.lift = abs(osc(t, 1.5f)) * 2f; p.sway = osc(t, 0.5f) * 0.05f; m.mouth = Mouth.GRIN; m.eyes = Eyes.HAPPY
            }
            Clip.SEND -> {
                prop = if (t < 0.5f) Prop.PAPER_PLANE else Prop.NONE
                p.armR = key(t, 0f, 0f, 0.3f, 2.5f, 0.52f, 1.2f, 1.2f, 0f); p.reachR = 0.5f; p.longR = 2f; p.twist = key(t, 0f, 0f, 0.3f, -0.3f, 0.52f, 0.35f, 1.1f, 0f); p.gazeX = 2f; p.gazeY = 1f; m.mouth = Mouth.GRIN
                if (once(0.52f)) { puff(Puff.PLANE, Where.HAND_R, side = 1f); puff(Puff.STEAM, Where.HAND_R, side = 1f, n = 2) }
            }

            // ---- Travel ----------------------------------------------------------------------------
            Clip.WALK, Clip.RUN -> walk(this, clip == Clip.RUN)
            Clip.CLIMB -> {
                val s = osc(stride, 1f)
                p.turn = 3.14159f; p.armL = 2.5f + s * 0.35f; p.armR = 2.5f - s * 0.35f; p.longL = 1f + s * 1.6f; p.longR = 1f - s * 1.6f
                p.stepL = max(0f, -s) * 3f; p.stepR = max(0f, s) * 3f; p.outL = 0.3f; p.outR = 0.3f; p.sway = s * 0.08f; p.wag = s * 0.4f
            }
            Clip.HANG -> {
                // Upside down like a bat, toes on the ceiling.
                p.spin = 3.14159f; p.lift = tall - model.frame.spinY * 2f; p.sway = osc(clock, 0.42f) * 0.10f; p.tilt = p.sway * 0.6f
                p.armL = 2.35f + osc(clock, 0.42f, 0.1f) * 0.2f; p.armR = 2.35f + osc(clock, 0.42f, 0.6f) * 0.2f; p.stretch = 0.05f + osc(clock, 0.84f) * 0.012f
                p.earL = osc(clock, 0.42f, 0.2f) * 0.15f; p.earR = -p.earL; p.look = osc(clock, 0.21f) * 0.4f; p.gazeX = -p.look * 3f; p.wag = osc(clock, 0.42f, 0.2f) * 0.5f
                m.eyes = if (drift(clock * 0.3f, 8) > 0.6f) Eyes.HAPPY else Eyes.OPEN; m.mouth = if (drift(clock * 0.4f, 5) > 0.6f) Mouth.TONGUE else Mouth.GRIN; m.blush = 1f
            }
            Clip.FLOAT -> {
                prop = Prop.BALLOON
                p.armR = 2.85f; p.longR = 2.4f; p.armL = 0.7f + osc(clock, 0.4f) * 0.2f; p.sway = osc(clock, 0.29f) * 0.12f; p.stretch = 0.05f
                p.legL = 0.2f + osc(clock, 0.5f) * 0.25f; p.legR = 0.1f + osc(clock, 0.5f, 0.3f) * 0.25f; p.lift = 2f; m.eyes = if (drift(clock * 0.3f, 2) > 0.55f) Eyes.HAPPY else Eyes.OPEN; m.mouth = Mouth.GRIN
            }
            Clip.GLIDE -> {
                prop = Prop.UMBRELLA
                p.armR = 2.75f; p.longR = 1.4f; p.armL = 1.1f; p.sway = osc(clock, 0.38f) * 0.15f; p.legL = 0.25f; p.legR = -0.1f + osc(clock, 0.76f) * 0.15f; p.lift = 2f; m.mouth = Mouth.SMALL_O; m.brows = Brows.UP
            }
            Clip.RIDE -> {
                prop = Prop.BOARD
                p.lift = 5.4f + abs(osc(clock, 3f)) * 0.5f; p.turn = 0.62f; p.stretch = -0.06f; p.bend = 0.1f; p.armL = 1.2f + osc(clock, 0.7f) * 0.2f; p.armR = 1.35f - osc(clock, 0.7f) * 0.2f
                p.legL = 0.25f; p.legR = -0.25f; p.lean = 0.05f; m.mouth = Mouth.GRIN; m.eyes = Eyes.OPEN; if (every(0.2f)) puff(Puff.DUST, Where.FEET, side = -1f, dx = -10f)
            }
            Clip.CRUISE -> {
                prop = Prop.CART
                p.sit = 0.55f; p.lift = 7f + abs(osc(clock, 4f)) * 0.7f; p.armL = 1.2f; p.reachL = 1.4f; p.armR = 1.35f + osc(clock, 0.6f) * 0.1f; p.reachR = 0.3f
                p.tilt = osc(clock, 0.8f) * 0.06f; m.mouth = Mouth.GRIN; if (every(0.24f)) puff(Puff.STEAM, Where.FEET, side = -1f, dx = -17f, dy = 3f)
            }
            Clip.CROUCH -> { p.stretch = key(t, 0f, 0f, 0.2f, -0.24f); p.armL = -0.2f; p.armR = -0.2f; p.nod = 0.1f; p.gazeY = 1.5f }
            Clip.LEAP -> { p.stretch = 0.14f; p.armL = 2.2f; p.armR = 2.2f; p.legL = -0.5f; p.legR = 0.4f; p.lean = 0.08f; m.mouth = Mouth.GRIN }
            Clip.FALL -> {
                p.stretch = 0.12f; p.armL = 2.6f + osc(clock, 4f) * 0.25f; p.armR = 2.6f + osc(clock, 4f, 0.5f) * 0.25f; p.legL = 0.4f + osc(clock, 4f) * 0.3f; p.legR = 0.4f - osc(clock, 4f) * 0.3f
                p.earL = 0.4f; p.earR = 0.4f; m.eyes = Eyes.WIDE; m.mouth = Mouth.BIG_O
            }
            Clip.LAND -> { p.stretch = key(t, 0f, -0.30f, 0.16f, 0.09f, 0.30f, -0.03f, 0.45f, 0f); p.armL = key(t, 0f, 1.2f, 0.4f, 0f); p.armR = p.armL; m.eyes = if (t < 0.2f) Eyes.SQUINT else Eyes.OPEN }
            Clip.DANGLE -> {
                p.armL = 2.5f + osc(clock, 1.7f) * 0.2f; p.armR = 2.5f + osc(clock, 1.7f, 0.4f) * 0.2f; p.stretch = 0.10f
                p.legL = osc(clock, 1.7f) * 0.5f; p.legR = osc(clock, 1.7f, 0.5f) * 0.5f; m.eyes = if (drift(clock * 0.8f, 9) > 0.5f) Eyes.WIDE else Eyes.HAPPY; m.mouth = if (m.eyes == Eyes.WIDE) Mouth.SMALL_O else Mouth.GRIN
            }
            Clip.PEEK -> {
                val out = key(t, 0f, 0f, 0.5f, 1f, 3.2f, 1f, 3.8f, 0f)
                p.lean = -0.22f * out; p.x = -3f * out; p.look = -0.25f; p.gazeX = -1.6f + key(t, 1.4f, 0f, 1.7f, 2f, 2.4f, 2f, 2.7f, 0f); p.armL = 0.9f * out; p.reachL = 1.1f
                m.mouth = Mouth.SMALL_O; m.brows = Brows.UP
            }
            // ---- With a rocket ---------------------------------------------------------------------
            Clip.SUIT_UP -> { // Looks up, holds out its back, and is very pleased with what it got.
                val up = key(t, 0f, 0f, 0.18f, 1f, 0.72f, 1f, 0.84f, 0f); val hit = key(t, 0.78f, 0f, 0.86f, 1f, 1.02f, 0f); val yes = key(t, 1.02f, 0f, 1.24f, 1f, 1.85f, 1f, 2.08f, 0f)
                p.nod = -0.26f * up + 0.12f * hit; p.gazeY = 2f * up; p.gazeX = 1f * up; p.look = 0.30f * up; p.tilt = 0.10f * up
                p.armL = 0.75f * up + 0.9f * hit + 1.05f * yes; p.armR = 0.75f * up + 0.9f * hit + 2.35f * yes; p.reachR = 0.4f * yes; p.reachL = 1.5f * yes; p.longR = 1.6f * yes
                p.stretch = 0.06f * up - 0.24f * hit + 0.05f * yes; p.lift = Ease.hump((t - 1.02f) / 0.34f) * 7f; p.sway = 0.05f * yes
                m.eyes = if (t < 0.84f) (if (t < 0.3f) Eyes.WIDE else Eyes.SPARK) else if (t < 1.02f) Eyes.SQUINT else if (t < 1.8f) Eyes.STAR else Eyes.HAPPY; m.mouth = if (t < 0.8f) Mouth.SMALL_O else Mouth.GRIN; m.brows = Brows.UP; m.blush = 0.9f
                if (once(0.86f)) puff(Puff.SPARKLE, Where.BODY, n = 5)
            }
            Clip.LAUNCH -> { // Down into the knees, eyes shut, here goes.
                val shake = osc(t, 17f) * 0.7f; p.stretch = key(t, 0f, 0f, 0.2f, -0.24f, 0.5f, -0.20f); p.x = shake; p.armL = 0.55f; p.reachL = -0.7f; p.armR = 0.55f; p.reachR = -0.7f; p.nod = -0.12f; p.gazeY = 2f
                m.eyes = if (t < 0.2f) Eyes.OPEN else Eyes.SQUINT; m.mouth = Mouth.GRIN; m.brows = Brows.CROSS; if (t > 0.16f && every(0.06f)) puff(Puff.SMOKE, Where.FEET, dx = dice.range(-12f, 12f))
            }
            Clip.ROCKET -> { // One fist first, like everyone who has ever flown.
                p.turn = 0.62f; p.stretch = 0.06f + osc(clock, 11f) * 0.014f; p.armR = 2.96f + osc(clock, 7f) * 0.05f; p.longR = 3.4f; p.armL = 0.42f; p.reachL = -0.7f
                p.legL = -0.22f + osc(clock, 9f) * 0.10f; p.legR = -0.30f - osc(clock, 9f) * 0.10f; p.look = -0.10f; p.nod = -0.14f; p.gazeY = 1f; p.earL = -0.55f; p.earR = -0.55f; p.wag = osc(clock, 6f) * 0.25f; p.tailUp = -0.5f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.GRIN; m.brows = Brows.UP; m.blush = 1f
            }
            Clip.SKYDIVE -> { // On its belly in the air, like a star, and everything flutters.
                val f = osc(clock, 8.5f); val s = osc(clock, 0.55f)
                p.armL = 1.86f + f * 0.10f + s * 0.10f; p.armR = 1.86f - f * 0.10f - s * 0.10f; p.longL = 3.4f; p.longR = 3.4f; p.reachL = 0.10f; p.reachR = 0.10f
                p.outL = 1.12f + f * 0.08f; p.outR = 1.12f - f * 0.08f; p.stepL = 3.6f; p.stepR = 3.6f; p.nod = -0.10f
                p.tilt = -s * 0.12f; p.stretch = -0.03f + f * 0.016f; p.earL = 0.75f + f * 0.16f; p.earR = 0.75f - f * 0.16f; p.tailUp = 0.7f; p.wag = f * 0.35f; p.gazeX = s * 1.4f; p.gazeY = -1f
                m.eyes = if (drift(clock * 0.9f, 4) > 0.62f) Eyes.WIDE else Eyes.HAPPY; m.mouth = if (m.eyes == Eyes.WIDE) Mouth.BIG_O else Mouth.GRIN; m.brows = Brows.UP; m.blush = 1f
                if (every(0.05f)) puff(Puff.WIND, Where.BODY, dx = dice.range(-34f, 34f), dy = dice.range(4f, 34f))
            }
            Clip.HOVER -> {
                val b = osc(clock, 0.9f); p.lift = 1.6f + b * 1.5f; p.turn = 0.30f; p.stretch = 0.03f - b * 0.015f; p.armL = 0.95f + b * 0.12f; p.armR = 0.95f - b * 0.12f; p.legL = 0.10f + osc(clock, 0.9f, 0.2f) * 0.18f; p.legR = -0.12f + osc(clock, 0.9f, 0.55f) * 0.18f
                p.tilt = osc(clock, 0.45f) * 0.07f; p.wag = osc(clock, 1.2f) * 0.3f; p.look = (drift(clock * 0.8f, 6) - 0.5f) * 0.6f; p.gazeX = p.look * 3f; m.mouth = Mouth.SMILE; m.brows = Brows.UP
            }
            Clip.POKE -> { // Boop.
                val on = key(t, 0f, 0.55f, 0.05f, 1f, 0.16f, 1f, 0.34f, 0f); p.armR = on * 1.60f; p.longR = on * 5.4f; p.turn = 0.30f + on * 0.32f; p.lean = on * 0.13f; p.look = 0.12f; p.gazeX = 2f; p.armL = 0.5f; p.reachL = -0.5f; p.legL = -0.2f * on; p.stretch = key(t, 0f, 0.08f, 0.06f, -0.13f, 0.2f, 0.06f, 0.36f, 0f)
                m.eyes = if (t < 0.17f) Eyes.SQUINT else Eyes.HAPPY; m.mouth = if (t < 0.17f) Mouth.SMALL_O else Mouth.GRIN; m.brows = Brows.UP; m.blush = 1f
            }
            Clip.SIGNATURE -> signature(this)
        }
    }

    private fun walk(a: Actor, run: Boolean) = with(a) {
        val p = p; val m = m
        val s = osc(stride, 1f); val c = osc(stride, 1f, 0.25f)
        when (gait) {
            Gait.HOP, Gait.LEAP -> {
                // One bounce per stride: crouch, fly, land.
                val u = dolls.core.fract(stride); val air = clamp01((u - 0.22f) / 0.58f)
                val high = if (gait == Gait.LEAP) 13f else 8f
                p.lift = if (u > 0.22f && u < 0.80f) Ease.hump(air) * high * (if (run) 1.25f else 1f) else 0f
                p.stretch = key(u, 0f, -0.10f, 0.16f, -0.20f, 0.30f, 0.15f, 0.62f, 0.04f, 0.80f, -0.02f, 0.88f, -0.17f, 1f, -0.10f)
                p.armL = 0.3f + Ease.hump(air) * 1.5f; p.armR = p.armL
                val tuck = Ease.hump(air); p.legL = if (gait == Gait.LEAP) -tuck * 1.0f else tuck * 0.35f; p.legR = p.legL; p.lean = 0.10f * tuck
                if (u >= 0.80f && dolls.core.fract(stride - dt * max(speed, 0.4f)) < 0.80f) puff(Puff.DUST, Where.FEET, side = -1f)
            }
            Gait.SKATE -> {
                // Long pushes and glides, never a step.
                val push = osc(stride * 0.5f, 1f)
                p.lean = 0.12f; p.sway = push * 0.12f; p.legL = max(0f, -push) * -0.9f; p.outL = max(0f, -push) * 0.35f; p.legR = max(0f, push) * -0.9f; p.outR = max(0f, push) * 0.35f
                p.armL = 0.7f - push * 0.6f; p.armR = 0.7f + push * 0.6f; p.stretch = -0.04f + abs(push) * 0.05f; p.lift = 0.6f; m.mouth = Mouth.GRIN
            }
            Gait.TICK -> {
                // Clockwork: quick step, short hold.
                val q = floor(stride * 2f); val f = Ease.outCubic((stride * 2f - q) * 2.6f); val side = if (q.toInt() % 2 == 0) 1f else -1f
                val v = lerp(-side, side, f)
                p.legL = v * 0.5f; p.legR = -v * 0.5f; p.stepL = max(0f, v) * 1.5f; p.stepR = max(0f, -v) * 1.5f; p.sway = v * 0.07f; p.tilt = -v * 0.08f; p.armL = 0.1f; p.armR = 0.1f; p.reachL = 1.57f; p.reachR = 1.57f
                p.armL = 0.15f + max(0f, -v) * 0.6f; p.armR = 0.15f + max(0f, v) * 0.6f; p.lift = Ease.hump(f) * 1.4f
            }
            Gait.DASH -> {
                p.lean = if (run) 0.34f else 0.20f; p.legL = s * 0.95f; p.legR = -s * 0.95f; p.stepL = max(0f, c) * 2.4f; p.stepR = max(0f, -c) * 2.4f; p.lift = abs(c) * 1.8f
                // Arms trail behind, cartoon-hero style.
                p.armL = 1.15f; p.reachL = -1.2f; p.armR = 1.15f; p.reachR = -1.2f; m.mouth = Mouth.GRIN; p.wag = osc(clock, 2.2f) * 0.25f; p.tailUp = -0.2f + osc(clock, 3f) * 0.1f
                if (every(0.16f)) puff(Puff.DUST, Where.FEET, side = -1f)
            }
            Gait.WADDLE -> {
                p.sway = s * 0.15f; p.tilt = -s * 0.10f; p.legL = s * 0.45f; p.legR = -s * 0.45f; p.stepL = max(0f, c) * 1.8f; p.stepR = max(0f, -c) * 1.8f
                p.lift = abs(c) * 1.2f; p.armL = 0.45f + s * 0.18f; p.armR = 0.45f - s * 0.18f; p.wag = s * 0.45f; p.twist = s * 0.10f
            }
            Gait.STRUT -> {
                p.lean = -0.05f; p.sway = s * 0.05f; p.legL = s * 0.62f; p.legR = -s * 0.62f; p.stepL = max(0f, c) * 1.6f; p.stepR = max(0f, -c) * 1.6f
                p.lift = abs(c) * 1.6f; p.armL = 0.35f; p.reachL = 1.57f * s; p.armR = 0.35f; p.reachR = -1.57f * s; p.nod = -0.05f + c * 0.05f; p.twist = -s * 0.16f; m.mouth = Mouth.SMIRK
            }
            Gait.TROT, Gait.WALK -> {
                val k = if (gait == Gait.TROT) 1.2f else 1f
                p.lean = (if (run) 0.18f else 0.07f) * k; p.legL = s * 0.72f * k; p.legR = -s * 0.72f * k; p.stepL = max(0f, c) * 1.9f * k; p.stepR = max(0f, -c) * 1.9f * k
                p.lift = abs(c) * 1.6f * k; p.armL = 0.42f + abs(s) * 0.1f; p.reachL = -s * 1.1f; p.armR = 0.42f + abs(s) * 0.1f; p.reachR = s * 1.1f
                p.sway = s * 0.04f; p.nod = c * 0.03f; p.wag = osc(stride, 1f, 0.1f) * 0.35f; p.tailUp = 0.15f
            }
        }
        p.turn += 0.95f
        p.look -= 0.18f
    }

    /** Something only this doll does. */
    private fun signature(a: Actor) = with(a) {
        val p = p; val m = m
        when (model.id) {
            "pom" -> { // Rolls up and rolls on the spot like a dropped pom-pom.
                val on = key(t, 0.2f, 0f, 0.5f, 1f, 2.2f, 1f, 2.5f, 0f)
                p.spin = Ease.inOut((t - 0.5f) / 1.7f) * TAU * 2; p.x = osc(t, 0.45f) * 10f * on; p.lift = -on * 3f; p.legL = on * 1.4f; p.legR = on * 1.4f; p.armL = on * 0.6f; p.armR = on * 0.6f; p.reachL = 1.6f; p.reachR = 1.6f
                p.stretch = key(t, 0f, 0f, 0.2f, -0.2f, 0.5f, 0f, 2.5f, 0f, 2.6f, 0.15f, 2.9f, 0f); m.eyes = if (t > 2.5f) Eyes.DIZZY else Eyes.HAPPY; m.mouth = Mouth.GRIN; if (once(2.55f)) puff(Puff.STAR, n = 3)
            }
            "miso" -> { // Washes a paw, then notices you watching.
                p.sit = 1f; val lick = t < 2.0f; p.armR = if (lick) 1.75f + osc(t, 1.6f) * 0.16f else key(t, 2f, 1.7f, 2.4f, 0.3f); p.reachR = 1.75f; p.longR = 1f; p.nod = if (lick) 0.12f + osc(t, 1.6f) * 0.07f else 0f; p.wag = osc(t, 0.5f) * 0.5f
                m.eyes = if (lick) Eyes.SHUT else if (t < 2.5f) Eyes.WIDE else Eyes.HALF; m.mouth = if (lick) Mouth.TONGUE else Mouth.CAT; if (once(2.05f)) puff(Puff.BANG)
            }
            "lolo" -> { // Blows bubbles and wiggles.
                p.sway = osc(t, 1.4f) * 0.14f; p.tilt = -p.sway; p.earL = osc(t, 3f) * 0.2f; p.earR = osc(t, 3f, 0.2f) * 0.2f; p.armL = 1f + osc(t, 2.8f) * 0.4f; p.armR = 1f - osc(t, 2.8f) * 0.4f; p.wag = osc(t, 2f) * 0.6f; p.lift = abs(osc(t, 1.4f)) * 2f
                m.eyes = Eyes.HAPPY; m.mouth = Mouth.SMALL_O; if (every(0.2f)) puff(Puff.BUBBLE, Where.FACE)
            }
            "boba" -> { // Hugs itself, tea sloshes.
                val on = key(t, 0f, 0f, 0.4f, 1f, 2.5f, 1f, 2.9f, 0f); p.armL = on * 1.05f; p.reachL = 2.1f; p.armR = on * 1.05f; p.reachR = 2.1f; p.sway = on * osc(t, 0.7f) * 0.15f; p.stretch = on * osc(t, 1.4f) * 0.04f; p.tilt = -p.sway * 0.8f
                m.eyes = Eyes.HAPPY; m.blush = 1f; if (every(0.45f)) puff(Puff.HEART)
            }
            "puddle" -> { // Tongue shoots out for a passing fly.
                val zap = t in 1.7f..1.95f; prop = if (t < 1.85f) Prop.FLY else Prop.NONE; p.gazeX = osc(clock, 0.52f) * 1.6f; p.gazeY = 1f; p.look = osc(clock, 0.52f) * 0.3f; p.stretch = key(t, 1.5f, 0f, 1.7f, -0.12f, 1.8f, 0.12f, 2.1f, 0f)
                m.mouth = if (zap) Mouth.BIG_O else if (t > 1.95f) Mouth.CHEW else Mouth.CAT; m.eyes = if (t > 2.1f) Eyes.HAPPY else Eyes.OPEN; if (once(1.85f)) puff(Puff.PIXEL, dy = 2f, n = 4, tint = 0xFFE9717B.toInt()); if (once(2.4f)) puff(Puff.HEART)
            }
            "ember" -> { // A very dramatic faint, and an encore.
                p.lean = key(t, 0.7f, 0f, 1.1f, 1.35f, 2.1f, 1.35f, 2.35f, 0f); p.x = -p.lean * 17f; p.armR = key(t, 0f, 0f, 0.3f, 2.3f, 2.1f, 2.3f, 2.4f, 0f); p.reachR = 1.2f; p.tilt = key(t, 0f, 0f, 0.4f, -0.25f, 0.8f, 0f); p.lift = key(t, 0.75f, 0f, 1.1f, 15f, 2.1f, 15f, 2.3f, 0f)
                m.eyes = if (t < 0.9f) Eyes.SHUT else if (t < 1.7f) Eyes.DIZZY else Eyes.WINK; m.mouth = if (t < 0.9f) Mouth.BIG_O else Mouth.TONGUE; if (once(1.1f)) puff(Puff.DUST, Where.FEET, n = 4); if (once(2.5f)) puff(Puff.STAR, n = 3)
            }
            "dot" -> { // Glitches, reboots, pretends nothing happened.
                val g = t in 0.4f..1.5f; if (g) { p.x = (dice.f() * 4f).toInt() - 2f; p.look = dice.range(-0.4f, 0.4f); p.sway = dice.range(-0.1f, 0.1f) }
                p.nod = key(t, 1.4f, 0f, 1.6f, 0.35f, 2.1f, 0.35f, 2.3f, 0f); m.eyes = if (g) (if ((t * 14).toInt() % 2 == 0) Eyes.DIZZY else Eyes.SQUINT) else if (t in 1.5f..2.2f) Eyes.SHUT else Eyes.HAPPY; m.mouth = if (g) Mouth.WOBBLE else Mouth.SMILE
                if (g && every(0.12f)) puff(Puff.PIXEL, tint = 0xFF5FD6C4.toInt()); if (once(2.3f)) puff(Puff.SPARKLE, n = 3)
            }
            "quip" -> { // Double finger-guns straight at you.
                val shot = if (t > 1.0f && t < 2.2f) max(0f, osc(t, 1.9f)) else 0f; val on = key(t, 0.1f, 0f, 0.5f, 1f, 2.5f, 1f, 2.9f, 0f)
                p.turn = (1 - Ease.inOut(t / 0.5f)) * TAU; p.armL = on * (1.35f + shot * 0.5f); p.reachL = 1.25f; p.armR = on * (1.35f + shot * 0.5f); p.reachR = 1.25f; p.tilt = on * 0.14f; p.lift = Ease.hump(t / 0.5f) * 6f
                m.eyes = if (t > 1.3f) Eyes.WINK else Eyes.OPEN; m.mouth = Mouth.GRIN; if (once(1.05f) || once(1.6f)) { puff(Puff.STAR, Where.HAND_L, side = -1f); puff(Puff.STAR, Where.HAND_R, side = 1f) }
            }
            "rumpus" -> { // Marches up to the glass, knocks, and peers out at you.
                val close = key(t, 0f, 0f, 0.45f, 1f, 2.45f, 1f, 2.85f, 0f); val knock = if (t in 0.6f..1.35f) max(0f, osc(t - 0.6f, 4f)) else 0f; val peer = key(t, 1.4f, 0f, 1.65f, 1f, 2.4f, 1f, 2.6f, 0f)
                p.near = close * 0.16f; p.bend = close * 0.14f + peer * 0.12f; p.nod = close * -0.08f - peer * 0.08f; p.headUp = close
                p.armR = close * (1.62f + knock * 0.34f) + peer * 0.75f; p.reachR = 1.50f - peer * 0.45f; p.longR = close * 2.5f - peer; p.armL = close * 0.5f + peer * 1.86f; p.reachL = 1.4f - peer * 0.35f
                p.tilt = peer * osc(t, 0.7f) * 0.18f; p.look = peer * osc(t, 0.7f, 0.2f) * 0.3f; p.gazeX = peer * osc(t, 0.7f, 0.2f) * 2f; p.wag = osc(t, 1.4f) * 0.4f
                m.eyes = if (peer > 0.5f) Eyes.WIDE else if (t > 2.6f) Eyes.WINK else Eyes.OPEN; m.brows = if (peer > 0.5f) Brows.ONE_UP else Brows.UP; m.mouth = if (peer > 0.5f) Mouth.SMALL_O else Mouth.SMIRK
                if (once(0.66f) || once(0.91f) || once(1.16f)) puff(Puff.KNOCK, Where.HAND_R)
            }
            "coral" -> { // Pirouette on skates.
                p.turn = Ease.inOut((t - 0.3f) / 2f) * TAU * 3; val up = Ease.hump((t - 0.2f) / 2.2f); p.armL = up * 2.8f; p.armR = up * 2.8f; p.legL = up * 0.5f; p.stepL = up * 2.5f; p.stretch = up * 0.08f; p.lift = up * 2f
                m.eyes = if (t > 2.3f) Eyes.STAR else Eyes.HAPPY; m.mouth = Mouth.GRIN; if (every(0.18f)) puff(Puff.SPARKLE, Where.BODY)
            }
            else -> { // Dune: leans back, tips the hat.
                val on = key(t, 0f, 0f, 0.4f, 1f, 2.3f, 1f, 2.8f, 0f); p.armR = on * 2.62f; p.reachR = 0.9f; p.longR = on * 2.6f; p.lean = -on * 0.09f; p.nod = key(t, 0.6f, 0f, 0.9f, 0.22f, 1.7f, 0.22f, 2f, 0f); p.hatUp = key(t, 0.6f, 0f, 0.9f, 2f, 1.8f, 2f, 2.1f, 0f); p.armL = on * 0.5f; p.reachL = 1.8f; p.legL = on * 0.2f
                m.mouth = Mouth.SMIRK; m.brows = Brows.ONE_UP; m.eyes = if (t > 1f) Eyes.WINK else Eyes.OPEN; if (once(1f)) puff(Puff.SPARKLE, dx = 12f, side = 1f)
            }
        }
        Unit
    }

    @Suppress("unused") private const val D = DEG
}
