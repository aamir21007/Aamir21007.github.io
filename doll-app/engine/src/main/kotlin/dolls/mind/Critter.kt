package dolls.mind

import dolls.art.DollModel
import dolls.art.Hat
import dolls.art.Look
import dolls.core.Dice
import dolls.core.Ease
import dolls.core.Spring
import dolls.core.TAU
import dolls.core.approach
import dolls.core.clamp
import dolls.core.clamp01
import dolls.core.fract
import dolls.core.wave
import dolls.motion.Clip
import dolls.motion.Puff
import dolls.motion.Puppet
import dolls.motion.Souls
import dolls.motion.Where
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private typealias Flow = SequenceScope<Unit>

/**
 * One doll with a will of its own. It lives in a [World], decides what to do next, and moves itself.
 *
 * Every behaviour is a small script written top to bottom (`travel(…); act(…); pause(…)`), advanced one
 * frame at a time by [update]. Anything can interrupt it: a tap, a drag, a command, another doll.
 */
class Critter(
    val model: DollModel, look: Look, val world: World, val habits: Habits, val senses: Senses,
    private val stage: Stage = Stage.Empty, seed: Long = System.nanoTime(),
) {
    val soul = Souls.of(model.id)
    val puppet = Puppet(model, look, soul.gait, seed)
    private val dice = Dice(seed xor 0x5EEDL)

    /** Feet position in the world. */
    var x = world.w * 0.5f; var y = 0f
    private var vx = 0f; private var vy = 0f

    enum class State { FREE, HELD, AIR, EDGE, WALL, CEILING, ASLEEP, SERVING, MEETING, LEAVING, HURT }
    var state = State.FREE; private set

    /** What a person chose for this doll; sleeping dolls may borrow a nightcap on top of it. */
    var look: Look = look
        set(v) { field = v; dress() }

    /** Where it was last put down, as a fraction of the width; homebodies stay near it. */
    var home = 0.5f
    /** Dropped against an edge: -1 left, 1 right, 0 none. */
    var edge = 0; private set
    /** Put somewhere by hand with the physics off: it stays on exactly that spot, given by [home] and [high]. */
    var pinned = false; private set
    /** Height of that spot, as a fraction of the world's height. */
    var high = 0f; private set
    /** 0 = sweet as ever, 1 = has had enough. Only builds up while the physics are on. */
    var temper = 0f; private set
    private var sore = 0f; private var fuming = false

    private var dt = 0f
    private var script: Iterator<Unit>? = null
    private var energy = 0.8f
    /** Seconds since a person last paid attention. */
    var alone = 0f; private set
    private var thought = dice.range(25f, 60f)
    private var pokes = 0; private var pokeClock = 0f
    private val recent = ArrayDeque<Any>()
    val asleep get() = state == State.ASLEEP
    /** Free to be invited into something with another doll. */
    val sociable get() = state == State.FREE && !pinned && y <= world.floor + 1f && alone > 4f && energy > 0.2f && temper < 0.7f
    /** In tears, and nobody has come yet. */
    val crying get() = state == State.HURT && puppet.clip == Clip.CRY

    private val floorY get() = world.floor
    private val margin = 20f

    // Skydive Mode
    /** Has a rocket on its back, or is just getting one. */
    var rocket = false; private set
    /** In the middle of a flight: nothing for fingers. */
    var flying = false; private set
    /** Off its place because of a flight, and going back there by itself. */
    var away = false; private set
    private var nestX = 0f; private var nestY = 0f; private var fresh = false
    private fun inside(v: Float) = clamp(v, margin, max(margin, world.w - margin))

    /** How often this moment deserves a new frame. */
    val fps: Int get() = when {
        state == State.HELD || state == State.AIR || state == State.HURT || state == State.SERVING || moving || flying -> 60
        state == State.ASLEEP -> if (puppet.fx.alive > 0) 20 else 15
        puppet.talk > 0.02f || puppet.fx.alive > 0 -> 60
        puppet.clip == Clip.STAND || puppet.clip == Clip.SIT || puppet.clip == Clip.PEEK || puppet.clip == Clip.READ -> 30
        else -> 60
    }
    private var moving = false

    // ---- Every frame ---------------------------------------------------------------------------------

    fun update(step: Float) {
        dt = min(step, 0.05f)
        alone += dt
        if (pokeClock > 0f) { pokeClock -= dt; if (pokeClock <= 0f) pokes = 0 }
        // It never stays angry for long.
        temper = if (habits.physics) max(0f, temper - dt / CALM) else 0f; puppet.cross = temper > 0.62f
        if (sore > 0f) sore -= dt; puppet.sore = sore > 0f
        val ox = x; val oy = y; val ovx = seenVx; val ovy = seenVy
        if (state != State.HELD) {
            if (world.tidy != tidy) { tidy = world.tidy; if (tidy && !away && (state == State.WALL || state == State.CEILING || state == State.FREE && !pinned && edge == 0 && y > floorY + 40f)) { vx = 0f; vy = 0f; puppet.pendulum = 0f; run(State.AIR) { fall(false) } } }
            // With the physics on nobody hangs in the air. On the ground it may stay where it is.
            if (pinned && habits.physics && high * world.h > 3f && state != State.LEAVING && !away) roam()
            val s = script
            if (s != null && s.hasNext()) s.next() else { script = null; decide() }
            // The floor can move (keyboard); dolls on the ground ride along.
            // In the air beside a button, waiting for what comes next: the rocket keeps it up.
            if (away) { if (rocket && !flying) { val r = puppet.rocket; r.ready = approach(r.ready, 1f, 14f, dt); r.burn = approach(r.burn, 0.3f, 14f, dt) } }
            else if (pinned) hover()
            else if (state == State.FREE || state == State.ASLEEP || state == State.MEETING || state == State.SERVING || state == State.HURT) if (edge == 0) {
                if (y < floorY) y = approach(y, floorY, 16f, dt) else if (y > floorY + 3f && !lofty) run(State.AIR) { fall(false) }
            }
        } else hold()
        val d = dt.coerceAtLeast(0.004f)
        seenVx = (x - ox) / d; seenVy = (y - oy) / d
        moving = abs(seenVx) > 3f || abs(seenVy) > 3f
        puppet.pushX = clamp((seenVx - ovx) / d, -900f, 900f) * 0.35f; puppet.pushY = clamp((seenVy - ovy) / d, -900f, 900f) * 0.3f
        // Smoke stays where it was let go.
        if (!flying) fit(0f, puppet.rocket.burn, if (puppet.rocket.on && puppet.rocket.burn > 0.02f) 1f else 0f, dt)
        val far = flying && x - ox in -99f..99f; puppet.fx.leave((if (far) x - ox else 0f) - (puppet.shift - lastShift), (if (far) y - oy else 0f) - (puppet.raise - lastRaise)); lastRaise = puppet.raise; lastShift = puppet.shift
        puppet.update(dt)
    }
    private var seenVx = 0f; private var seenVy = 0f; private var tidy = false; private var lastRaise = 0f; private var lastShift = 0f

    /** Keeps a pinned doll on its spot. It only steps up while a keyboard would be underneath it, and only walks when told to. */
    private fun hover() {
        if (state == State.LEAVING || edge != 0) return
        if (bound.isNaN()) x = home * world.w else home = clamp01(x / world.w)
        val spot = high * world.h; val to = if (floorY > 0f) max(spot, floorY) else spot
        y = if (abs(to - y) < 0.4f) to else approach(y, to, 16f, dt)
    }
    /** True while a script has a good reason to be off the ground. */
    private var lofty = false

    /** On the way out for good. Nothing holds it back any more: neither a finger nor a word. */
    private var going = false
    private fun run(to: State, body: suspend Flow.() -> Unit) {
        if (going && to != State.LEAVING) return
        state = to; lofty = false; bound = Float.NaN; arriving = false
        puppet.stride = 0f; puppet.speed = 0f; puppet.sleepy = false; puppet.carrying = dolls.art.Prop.NONE; puppet.watch = 0f
        // Called away in the middle of a flight: it goes on from where it is, the right way up.
        flying = false; if (rocket && !fresh) settle() else puppet.rocket.off(); fresh = false
        if (to != State.AIR) puppet.tumble = 0f
        if (to != State.ASLEEP) undress()
        script = iterator(body)
    }

    // ---- Personal space ------------------------------------------------------------------------------

    private var bound = Float.NaN
    /** On its way out of the floor; whoever comes after it picks another spot. */
    private var arriving = false
    /** Where it is, or where it is walking to. */
    val place get() = if (bound.isNaN()) x else bound
    /** From [at] to the nearest other doll on the ground. */
    private fun room(at: Float): Float {
        var r = 999f; val all = world.crowd
        for (i in all.indices) { val o = all.getOrNull(i) ?: continue; if (o !== this && (o.state != State.LEAVING || o.arriving) && o.y < world.floor + 50f) r = min(r, abs(o.place - at)) }
        return r
    }
    /** The free spot closest to [want]: nobody likes to stand in front of somebody else. */
    private fun free(want: Float): Float {
        var best = inside(want); var top = room(best); if (top >= SPACE) return best
        for (k in 1..24) for (s in SIDES) { val t = want + s * k * 9f; if (t != inside(t)) continue; val r = room(t); if (r >= SPACE) return t; if (r > top) { top = r; best = t } }
        return best
    }

    // ---- Script vocabulary ---------------------------------------------------------------------------

    private suspend fun Flow.frame() = yield(Unit)
    private suspend fun Flow.pause(seconds: Float) { var t = 0f; while (t < seconds) { yield(Unit); t += dt } }
    private suspend fun Flow.act(c: Clip, seconds: Float = c.length) { puppet.play(c, restart = !c.loop); pause(seconds) }

    /** Walks to [to] in whole strides, easing in and out, with feet that stay planted. */
    private suspend fun Flow.travel(to: Float, run: Boolean = false) {
        val goal = inside(to); val far = abs(goal - x)
        if (far < 3f) return
        val dir = if (goal > x) 1f else -1f
        puppet.face(dir); bound = goal
        val n = max(1, (far / soul.stride).roundToInt()); val step = far / n
        val top = soul.pace / soul.stride * (if (run) 1.6f else dice.range(0.85f, 1.1f))
        val from = x; var phase = 0f; var rate = top * 0.35f
        puppet.freshStride(); puppet.play(if (run) Clip.RUN else Clip.WALK, blend = 0.2f)
        while (phase < n) {
            rate = min(top, rate + top * dt / 0.35f)
            val d = min(rate * (if (n - phase < 1f) 0.8f else 1f) * dt, n - phase)
            phase += d; puppet.stride = d; puppet.speed = rate
            x = from + dir * step * (floor(phase) + soul.gait.ground(fract(phase)))
            if (phase >= n) x = goal
            yield(Unit)
        }
        puppet.stride = 0f; puppet.speed = 0f; bound = Float.NaN
        energy -= far / world.w * 0.10f
    }

    /** Drops to the floor, straight down or drifting under an umbrella. */
    private suspend fun Flow.fall(umbrella: Boolean) {
        state = State.AIR
        puppet.play(if (umbrella) Clip.GLIDE else Clip.FALL, blend = 0.12f)
        var t = 0f; val x0 = x
        while (y > floorY) {
            t += dt
            if (umbrella) {
                vy = approach(vy, -62f, 3f, dt); x = inside(x0 + wave(t * 0.24f) * 17f * clamp01(t)); puppet.pendulum = wave(t * 0.24f + 0.25f) * 0.10f
            } else { vy = max(-560f, vy - GRAVITY * dt); x = inside(x + vx * dt); vx = approach(vx, 0f, 1.2f, dt) }
            y += vy * dt
            yield(Unit)
        }
        val hard = abs(vy) > 330f
        puppet.pendulum = 0f
        touchDown()
        if (hard && !umbrella) { stage.sound(this@Critter, Sound.OOF); stage.haptic(this@Critter, 0.5f); act(Clip.LAND); if (dice.chance(0.4f)) act(Clip.DIZZY, 1.6f) else act(if (dice.chance(0.5f)) Clip.OOPS else Clip.PROUD) }
        else act(Clip.LAND)
        state = State.FREE
    }

    private fun touchDown() {
        y = floorY; vy = 0f; vx = 0f; puppet.tumble = 0f
        puppet.burst(Puff.DUST, Where.FEET, side = -1f); puppet.burst(Puff.DUST, Where.FEET, side = 1f)
    }

    /** A proper jump: crouch, fly in an arc, land. */
    private suspend fun Flow.leap(toX: Float, toY: Float, high: Float = 34f, land: Boolean = true) {
        val x0 = x; val y0 = y
        if (abs(toX - x) > 2f) puppet.face(if (toX > x) 1f else -1f)
        act(Clip.CROUCH, 0.2f)
        lofty = true
        val peak = max(y0, toY) + high
        // Time from the height gained and lost under one gravity.
        val up = sqrt(2 * (peak - y0) / GRAVITY); val down = sqrt(2 * (peak - toY) / GRAVITY)
        val total = up + down; var t = 0f
        puppet.play(Clip.LEAP, blend = 0.08f)
        while (t < total) {
            t = min(total, t + dt)
            x = x0 + (toX - x0) * (t / total)
            val v0 = GRAVITY * up; y = y0 + v0 * t - GRAVITY * t * t / 2
            yield(Unit)
        }
        x = toX; y = toY
        if (land) { puppet.jolt(-2.4f); puppet.burst(Puff.DUST, Where.FEET, side = -1f); puppet.burst(Puff.DUST, Where.FEET, side = 1f); act(Clip.LAND, 0.35f) }
        if (toY <= floorY + 1f) lofty = false
    }

    private suspend fun Flow.climb(to: Float) {
        val rate = 1.15f + soul.energy * 0.5f; val step = 13f
        val dir = if (to > y) 1f else -1f; val n = max(1, (abs(to - y) / step).roundToInt()); val from = y; val size = abs(to - y) / n
        var phase = 0f
        puppet.freshStride(); puppet.play(Clip.CLIMB, blend = 0.2f)
        while (phase < n) {
            val d = min(rate * dt, n - phase); phase += d; puppet.stride = d * 0.5f * dir
            // Hand over hand: pull, then rest.
            y = from + dir * size * (floor(phase) + Ease.inOut(fract(phase) * 1.5f)); if (phase >= n) y = to
            yield(Unit)
        }
        puppet.stride = 0f
    }

    // ---- Deciding ------------------------------------------------------------------------------------

    private class Idea(val key: Any, val weight: Float, val calm: Float, val go: suspend Flow.() -> Unit)

    private fun love(c: Clip) = soul.loves[c] ?: 1f

    private fun decide() {
        energy = clamp01(energy)
        if (away) { run(State.FREE) { goHome() }; return }
        if (edge != 0) { perch(); return }
        if (!pinned && y <= floorY + 3f && room(x) < SPACE * 0.72f && dice.chance(0.85f)) { val to = free(x); if (room(to) > room(x) + 5f) { run(State.FREE) { travel(to); act(Clip.STAND, dice.range(0.7f, 1.8f)) }; return } }
        val tired = energy < 0.16f || alone > habits.napAfter
        if (tired && !senses.music && dice.chance(if (senses.night) 0.75f else if (habits.roam == Roam.ZOOM) 0.22f else 0.42f)) { nap(); return }
        if (thought <= 0f && habits.thinksAloud && alone > 12f) {
            thought = dice.range(55f, 140f)
            run(State.FREE) { act(if (dice.chance(0.5f)) Clip.THINK else Clip.LOOK_AROUND, 1.4f); stage.sound(this@Critter, Sound.CHAT); stage.say(this@Critter, Topic.THOUGHT); act(Clip.STAND, 3.4f) }
            return
        }
        val pool = ideas()
        var sum = 0f
        val weights = FloatArray(pool.size) { i ->
            val idea = pool[i]
            // Lively dolls lean towards lively ideas, tired ones towards quiet ones.
            val pep = clamp01(energy * 0.6f + soul.energy * 0.6f + (if (habits.roam == Roam.ZOOM) 0.25f else if (habits.roam == Roam.HOME) -0.2f else 0f))
            val fit = if (idea.calm > 0.5f) 1.35f - pep else 0.35f + pep
            val stale = if (idea.key in recent) 0.08f else 1f
            (idea.weight * fit * stale).also { sum += it }
        }
        var pick = dice.f() * sum; var chosen = pool.last()
        for (i in pool.indices) { pick -= weights[i]; if (pick <= 0f) { chosen = pool[i]; break } }
        recent.addLast(chosen.key); if (recent.size > 7) recent.removeFirst()
        energy += if (chosen.calm > 0.5f) 0.045f else -0.035f
        run(State.FREE, chosen.go)
    }

    private fun near(range: Float) = inside(home * world.w + dice.range(-range, range))
    /** Somewhere else to be, preferably where nobody is yet. */
    private fun spot(): Float {
        var best = x; var top = -1f
        repeat(8) { n ->
            val s = if (habits.roam == Roam.HOME) near(34f + n * 5f) else dice.range(margin, max(margin + 1f, world.w - margin))
            if (habits.roam == Roam.HOME || abs(s - x) >= 40f) { val r = min(room(s), SPACE); if (r > top) { top = r; best = s }; if (r >= SPACE) return s }
        }
        return best
    }

    private fun ideas(): List<Idea> {
        val out = ArrayList<Idea>(40)
        fun quiet(c: Clip, w: Float, lo: Float, hi: Float = lo, sound: Sound? = null) { out += Idea(c, w * love(c), 1f) { if (sound != null && dice.chance(0.6f)) stage.sound(this@Critter, sound); act(c, dice.range(lo, hi)); act(Clip.STAND, dice.range(0.6f, 2f)) } }
        fun show(c: Clip, w: Float, seconds: Float = c.length, sound: Sound? = null) { out += Idea(c, w * love(c), 0f) { if (sound != null && dice.chance(0.5f)) stage.sound(this@Critter, sound); act(c, seconds); act(Clip.STAND, dice.range(0.8f, 2.6f)) } }

        quiet(Clip.STAND, 2.2f, 2.5f, 5f); quiet(Clip.LOOK_AROUND, 2.2f, 3.4f); quiet(Clip.TAP_FOOT, 0.7f, 2.4f); quiet(Clip.SCRATCH, 0.8f, 1.6f, sound = Sound.HMM)
        quiet(Clip.SIT, 1.6f, 7f, 14f); quiet(Clip.MEDITATE, 0.35f, 8f, 13f); quiet(Clip.READ, 0.7f, 9f, 17.5f); quiet(Clip.EAT, 0.8f, 4f, sound = Sound.MUNCH); quiet(Clip.DRINK, 0.8f, 3.4f)
        quiet(Clip.HUM, 0.9f, 6.4f, 9.6f, Sound.HUM); quiet(Clip.GUM, 0.6f, 3.8f); quiet(Clip.FLY, 0.5f, 3.6f); quiet(Clip.THINK, 0.6f, 4f, sound = Sound.HMM); quiet(Clip.SNEEZE, 0.35f, 1.7f, sound = Sound.SNEEZE)
        if (senses.night) quiet(Clip.YAWN, 3f, 2.5f, sound = Sound.YAWN)
        if (pinned) { quiet(Clip.WAVE, 0.6f, 1.9f, sound = Sound.YES); quiet(Clip.WINK, 0.5f, 1.2f); quiet(Clip.LOVE, 0.4f, 1.9f, sound = Sound.AWW) }

        val beat = if (senses.music) 7f else 1f
        show(Clip.DANCE_BOUNCE, 0.6f * beat, 5f); show(Clip.DANCE_SIDE, 0.6f * beat, 6f); show(Clip.DANCE_TWIRL, 0.5f * beat, 4.8f); show(Clip.DANCE_ROBOT, 0.3f * beat, 5.3f)
        show(Clip.SPIN, 0.6f, sound = Sound.WHEE); show(Clip.FLIP, 0.5f, sound = Sound.WHEE); show(Clip.JOY, 0.6f, sound = Sound.YES); show(Clip.JACKS, 0.45f, 5f); show(Clip.JUGGLE, 0.5f, 6f); show(Clip.LIFT, 0.45f, 6.6f)
        show(Clip.MAGIC, 0.45f, sound = Sound.TADA); show(Clip.STRUM, 0.5f, 8f); show(Clip.SELFIE, 0.45f, sound = Sound.GIGGLE); show(Clip.SIGNATURE, 0.9f, sound = Sound.GIGGLE)

        // Put here by hand: plenty to do, but all of it on this very spot.
        if (pinned) return out
        // With a rocket on the back it stays within call.
        if (rocket) { out += Idea("stroll", 1.6f, 0.4f) { travel(spot()); act(Clip.LOOK_AROUND, dice.range(1f, 2.6f)) }; return out }

        val go = when (habits.roam) { Roam.HOME -> 0.5f; Roam.STROLL -> 1f; Roam.ZOOM -> 1.7f }
        out += Idea("stroll", 4.4f * go, 0.4f) {
            repeat(if (dice.chance(0.35f)) 2 else 1) { travel(spot()); act(if (dice.chance(0.5f)) Clip.LOOK_AROUND else Clip.STAND, dice.range(1f, 2.6f)) }
        }
        if (habits.roam != Roam.HOME) {
            out += Idea("dash", 1.1f * go, 0f) { stage.sound(this@Critter, Sound.WHEE); travel(if (x > world.w / 2) margin else world.w - margin, run = true); if (dice.chance(0.5f)) travel(if (x > world.w / 2) margin else world.w - margin, run = true); act(Clip.YAWN.takeIf { energy < 0.3f } ?: Clip.PROUD) }
            out += Idea("hops", 1.1f * go, 0f) { val dir = if (x > world.w / 2) -1f else 1f; repeat(3) { leap(inside(x + dir * dice.range(26f, 44f)), floorY, dice.range(18f, 40f)) }; act(Clip.JOY) }
            out += Idea("ride", 1.3f * go, 0f) { ride() }
            out += Idea("cruise", 0.9f * go, 0f) { cruise() }
            out += Idea("peek", 1.3f * go, 0.4f) { hideAndPeek() }
            if (!world.tidy) { out += Idea("balloon", 1.5f * go, 0f) { balloon() }; if (habits.climbs) out += Idea("climb", 2.2f * go, 0f) { climbing() } }
        }
        return out
    }

    // ---- Bigger adventures ---------------------------------------------------------------------------

    private suspend fun Flow.ride() {
        var dir = if (x > world.w / 2) -1f else 1f
        puppet.face(dir); act(Clip.CROUCH, 0.2f); puppet.play(Clip.RIDE)
        var speed = 0f; var laps = dice.int(2) + 1; var hop = dice.range(0.8f, 1.6f); lofty = true
        val base = y; var air = 0f
        while (laps > 0) {
            speed = min(speed + 90f * dt, 78f); x += dir * speed * dt
            hop -= dt
            if (hop <= 0f && air == 0f) { air = 0.0001f; stage.sound(this@Critter, Sound.WHEE); puppet.jolt(2.2f) }
            if (air > 0f) { air += dt / 0.62f; y = base + Ease.hump(air) * 30f; if (air >= 1f) { air = 0f; y = base; hop = dice.range(1.1f, 2.4f); puppet.jolt(-2.2f); puppet.burst(Puff.SPARK, Where.FEET) } }
            if ((dir > 0 && x > world.w - margin - 4f) || (dir < 0 && x < margin + 4f)) { laps--; if (laps > 0) { dir = -dir; puppet.face(dir); speed *= 0.3f } }
            yield(Unit)
        }
        y = base; lofty = false
        x = inside(x); act(Clip.LAND); act(Clip.PROUD)
    }

    private suspend fun Flow.cruise() {
        val dir = if (x > world.w / 2) -1f else 1f
        puppet.face(dir); puppet.play(Clip.CRUISE)
        pause(0.8f); stage.sound(this@Critter, Sound.POP)
        var speed = 0f; val goal = if (dir > 0) world.w - margin else margin
        while ((goal - x) * dir > 2f) { val far = abs(goal - x); speed = min(speed + 46f * dt, min(52f, 8f + far * 1.3f)); x += dir * speed * dt; yield(Unit) }
        pause(0.7f); act(Clip.WAVE)
    }

    private suspend fun Flow.hideAndPeek() {
        val right = x > world.w / 2; val side = if (right) 1f else -1f; val out = if (right) world.w + 34f else -34f
        travel(if (right) world.w - margin else margin)
        // Off stage…
        puppet.face(side); puppet.play(Clip.WALK); puppet.freshStride()
        while ((out - x) * side > 0f) { val d = soul.pace * 1.2f * dt; x += side * d; puppet.stride = d / soul.stride; puppet.speed = 1f; yield(Unit) }
        puppet.stride = 0f; pause(dice.range(1.2f, 3f))
        // …and back in, one eye first.
        puppet.face(side)
        repeat(dice.int(2) + 1) {
            puppet.play(Clip.PEEK, restart = true); slide(if (right) world.w + 3f else -3f, 0.5f)
            if (dice.chance(0.5f)) stage.sound(this@Critter, Sound.GIGGLE)
            pause(2.6f); slide(out, 0.3f); pause(dice.range(0.6f, 1.6f))
        }
        x = out; val back = free(if (right) world.w - dice.range(30f, 70f) else dice.range(30f, 70f))
        leap(back, floorY, 26f); act(Clip.JOY)
    }

    private suspend fun Flow.slide(to: Float, seconds: Float) {
        val from = x; var t = 0f
        while (t < seconds) { t += dt; x = from + (to - from) * Ease.back(t / seconds, 1.2f); yield(Unit) }
        x = to
    }

    private suspend fun Flow.balloon() {
        val top = world.h * dice.range(0.35f, 0.72f); val x0 = x
        act(Clip.LOOK_AROUND, 0.7f); lofty = true
        stage.sound(this@Critter, Sound.YES); puppet.play(Clip.FLOAT); puppet.jolt(1.6f)
        var t = 0f; val lean = dice.range(-22f, 22f); val speed = 30f
        while (y < top) {
            t += dt; y += speed * Ease.inOut(t / 1.4f) * dt
            x = inside(x0 + lean * (y / top) + wave(t * 0.21f) * 9f); puppet.pendulum = wave(t * 0.21f + 0.2f) * 0.07f
            yield(Unit)
        }
        var h = 0f; while (h < 1.8f) { h += dt; y = top + wave(h * 0.5f) * 3f; yield(Unit) }
        // Pop.
        puppet.pendulum = 0f; stage.sound(this@Critter, Sound.POP); puppet.burst(Puff.CONFETTI, Where.HEAD); repeat(7) { puppet.burst(Puff.CONFETTI, Where.HEAD) }
        puppet.play(Clip.SCARED, restart = true); pause(0.45f)
        vy = 0f; vx = 0f
        fall(umbrella = dice.chance(0.62f))
    }

    private suspend fun Flow.climbing() {
        val right = if (x > world.w / 2) dice.chance(0.8f) else dice.chance(0.2f)
        val wall = if (right) world.w - 17f else 17f
        travel(if (right) world.w - margin else margin)
        act(Clip.LOOK_AROUND, 1.2f)
        val tall = puppet.painter.standing()
        lofty = true; state = State.WALL
        leap(wall, y + 22f, 10f, land = false)
        val ceiling = max(80f, world.h - tall); val high = if (dice.chance(0.45f)) ceiling else dice.range(world.h * 0.3f, world.h * 0.75f).coerceAtMost(ceiling)
        while (y < high - 4f) {
            climb(min(high, y + dice.range(60f, 150f)))
            if (y < high - 4f && dice.chance(0.4f)) {
                // Loses its grip for a moment.
                stage.sound(this@Critter, Sound.GASP); puppet.burst(Puff.SWEAT, Where.HEAD); val from = y; val slip = dice.range(10f, 26f); var t = 0f
                while (t < 0.4f) { t += dt; y = from - slip * Ease.out(t / 0.4f); yield(Unit) }
                pause(0.4f)
            } else pause(dice.range(0.1f, 0.7f))
        }
        if (high >= ceiling - 1f && dice.chance(0.75f)) {
            // Hang about like a bat.
            state = State.CEILING; y = ceiling
            val to = inside(x + (if (right) -1f else 1f) * dice.range(30f, world.w * 0.5f)); val from = x; var t = 0f; val long = abs(to - from) / 26f
            puppet.play(Clip.HANG, blend = 0.35f)
            while (t < long) { t += dt; x = from + (to - from) * Ease.inOut(t / long); y = ceiling + abs(wave(t * 1.3f)) * -2f; yield(Unit) }
            y = ceiling
            if (dice.chance(0.5f)) stage.sound(this@Critter, Sound.GIGGLE)
            pause(dice.range(3f, 8f))
        } else {
            puppet.face(if (right) -1f else 1f); puppet.play(Clip.WAVE, restart = true); stage.sound(this@Critter, Sound.YES); pause(1.8f)
            leap(inside(if (right) x - 26f else x + 26f), y, 14f, land = false)
        }
        vy = 0f; vx = 0f
        fall(umbrella = y > floorY + 120f && dice.chance(0.6f))
    }

    // ---- Rest ----------------------------------------------------------------------------------------

    private fun nap() = run(State.FREE) {
        stage.sound(this@Critter, Sound.YAWN); act(Clip.YAWN)
        if (pinned) Unit
        else if (edge == 0 && habits.roam != Roam.HOME && dice.chance(0.6f)) travel(free(if (dice.chance(0.5f)) margin + dice.range(0f, 26f) else world.w - margin - dice.range(0f, 26f)))
        else if (edge == 0 && y <= floorY + 3f && room(x) < SPACE * 0.9f) travel(free(x))
        if (dice.chance(0.4f)) stage.say(this@Critter, Topic.SLEEPY)
        act(Clip.DOZE_OFF)
        state = State.ASLEEP; dress()
        puppet.play(Clip.SLEEP, blend = 0.5f)
        val until = (if (senses.night) dice.range(150f, 420f) else dice.range(28f, 75f)); var t = 0f; var snore = 3f
        while (t < until) {
            t += dt; energy = min(1f, energy + dt / 45f); snore -= dt
            if (snore <= 0f) { snore = dice.range(9f, 26f); stage.sound(this@Critter, Sound.SNORE) }
            yield(Unit)
        }
        state = State.FREE; undress(); alone = min(alone, habits.napAfter * 0.35f)
        act(Clip.WAKE); if (dice.chance(0.5f)) act(Clip.YAWN)
    }

    private fun dress() { puppet.look = if (state == State.ASLEEP && senses.night && (look.hat == Hat.OWN || look.hat == Hat.NONE)) look.copy(hat = Hat.NIGHTCAP) else look }
    private fun undress() { if (puppet.look != look) puppet.look = look }

    /** Tucked against the side of the screen, half out of sight, until someone takes it away. */
    private fun perch() = run(State.EDGE) {
        val s = edge.toFloat(); lofty = true
        val hidden = if (s > 0) world.w - 1f else 1f; val shy = if (s > 0) world.w + 11f else -11f; val outX = if (s > 0) world.w - 23f else 23f
        puppet.face(s); puppet.play(Clip.PEEK); slide(hidden, 0.45f)
        when (val r = dice.f()) {
            in 0f..0.45f -> { repeat(dice.int(3) + 1) { puppet.play(Clip.PEEK, restart = true); pause(4f) } }
            in 0.45f..0.62f -> { slide(shy, 0.5f); pause(dice.range(1.5f, 4f)); if (dice.chance(0.3f)) stage.say(this@Critter, Topic.HIDING); slide(hidden, 0.3f); pause(2f) }
            in 0.62f..0.86f -> {
                slide(outX, 0.4f); val c = dice.pick(listOf(Clip.LOOK_AROUND, Clip.HUM, Clip.GUM, Clip.DRINK, Clip.EAT, Clip.WAVE, Clip.THINK, Clip.SNEEZE, Clip.SIGNATURE)); act(c, if (c.loop) 5f else c.length); act(Clip.STAND, 1.5f)
            }
            else -> if (alone > habits.napAfter && r > 0.9f) {
                slide(outX, 0.4f); act(Clip.YAWN); act(Clip.DOZE_OFF); state = State.ASLEEP; dress(); puppet.play(Clip.SLEEP, blend = 0.5f); pause(dice.range(25f, 70f)); state = State.EDGE; undress(); act(Clip.WAKE)
            } else pause(4f)
        }
    }

    // ---- People --------------------------------------------------------------------------------------

    /** Tapped. Reacts and says something; the reaction depends on what it was doing. */
    fun poke() {
        if (state == State.HURT) { comfort(); return }
        val napping = asleep
        alone = 0f; pokes++; pokeClock = 5f; energy = min(1f, energy + 0.08f)
        // The odd tap is welcome. Drumming on it is not.
        if (habits.physics && pokes > 2) { temper += 0.075f; if (temper >= 1f) { storm(); return } }
        stage.haptic(this, 0.25f)
        puppet.jolt(-2.6f)
        val stay = edge
        if (napping) {
            run(State.FREE) { lofty = y > floorY + 3f; stage.sound(this@Critter, Sound.HUH); stage.say(this@Critter, Topic.WAKE); act(Clip.WAKE); act(Clip.STAND, 1.5f) }
        } else if (pokes == 6) {
            run(State.FREE) { lofty = y > floorY + 3f; stage.sound(this@Critter, Sound.GRUMBLE); stage.say(this@Critter, Topic.GRUMPY); act(Clip.GRUMPY); act(Clip.STAND, 1f) }
        } else if (pokes == 11) {
            pokes = 0
            run(State.FREE) { lofty = y > floorY + 3f; stage.sound(this@Critter, Sound.GASP); stage.say(this@Critter, Topic.DIZZY); act(Clip.DIZZY, 3f); act(Clip.STAND, 1f) }
        } else {
            val reply = dice.pick(REACTIONS)
            run(State.FREE) {
                lofty = y > floorY + 3f
                if (stay != 0) slide(if (stay > 0) world.w - 23f else 23f, 0.22f)
                stage.sound(this@Critter, if (dice.chance(0.3f)) Sound.GIGGLE else Sound.CHAT); stage.say(this@Critter, Topic.TAP)
                act(reply); act(Clip.STAND, dice.range(2.5f, 4.5f))
            }
        }
        wasAt = y
    }
    private var wasAt = 0f

    /** Offsets from the doll's feet to the finger while it is held. */
    private var gripX = 0f; private var gripY = 0f
    private var fingerX = 0f; private var fingerY = 0f; private var fvx = 0f; private var fvy = 0f
    private val swing = Spring(70f, 5.5f)
    private var shake = 0f; private var lastDir = 0f

    fun grab(atX: Float, atY: Float) {
        alone = 0f; edge = 0; pinned = false; away = false
        run(State.HELD) { while (true) yield(Unit) }
        gripX = atX - x; gripY = atY - y; fingerX = atX; fingerY = atY; fvx = 0f; fvy = 0f; shake = 0f; swing.snap(0f)
        puppet.play(Clip.DANGLE, blend = 0.12f); puppet.jolt(2.4f)
        stage.sound(this, if (dice.chance(0.5f)) Sound.WHEE else Sound.GASP); stage.haptic(this, 0.4f)
    }

    fun dragTo(atX: Float, atY: Float) { fingerX = atX; fingerY = atY }

    private fun hold() {
        val d = dt.coerceAtLeast(0.004f)
        val tx = fingerX - gripX; val ty = fingerY - gripY
        val nx = approach(x, tx, 38f, dt); val ny = approach(y, ty, 38f, dt)
        val ax = (nx - x) / d; val ay = (ny - y) / d
        val dir = if (ax > 90f) 1f else if (ax < -90f) -1f else 0f
        if (dir != 0f && dir != lastDir) { if (lastDir != 0f) shake += 1f; lastDir = dir }
        shake = max(0f, shake - dt * 1.5f)
        // Throw speed follows the finger with a little memory, so a flick counts even if the last move was slow.
        fvx = approach(fvx, ax, 14f, dt); fvy = approach(fvy, ay, 14f, dt)
        x = nx; y = ny
        puppet.pendulum = clamp(swing.step(clamp(-ax * 0.0021f, -0.95f, 0.95f), dt), -1.1f, 1.1f)
    }

    /** Let go. Against the side it stays there and peeks. Otherwise the physics decide: fall and fly, or stay put. */
    fun drop() {
        if (state != State.HELD) return
        alone = 0f; swing.snap(0f); puppet.pendulum = 0f
        val dizzy = shake > 4f; val sx = clamp(fvx, -760f, 760f); val sy = clamp(fvy, -760f, 760f)
        val speed = sqrt(sx * sx + sy * sy); val still = !habits.physics
        // It trails the finger a little while it swings; where it ends up is the finger's word.
        if (still) { x = fingerX - gripX; y = fingerY - gripY }
        val brink = if (still) 6f else 9f; val nearEdge = if (x < brink) -1 else if (x > world.w - brink) 1 else 0
        if (nearEdge != 0 && (still || speed < 330f) && y > floorY + 4f) { edge = nearEdge; y = min(y, world.h - 26f); high = y / world.h; stage.haptic(this, 0.35f); perch(); return }
        if (still) { put(x, y, dizzy); return }
        home = clamp01(x / world.w); vx = sx; vy = sy
        if (dizzy) temper += 0.12f
        if (speed > 330f) toss(dizzy) else run(State.AIR) { vx *= 0.4f; vy = min(vy, 60f); plunge(dizzy) }
    }

    /** Set down by hand with the physics off. This is where it stays, to the pixel. */
    private fun put(atX: Float, atY: Float, dizzy: Boolean) {
        stay(atX, atY); stage.haptic(this, 0.3f); puppet.jolt(-1.8f)
        run(State.FREE) {
            lofty = true; puppet.burst(Puff.SPARKLE, Where.FEET, side = -1f); puppet.burst(Puff.SPARKLE, Where.FEET, side = 1f); act(Clip.LAND, 0.4f)
            if (dizzy) { stage.sound(this@Critter, Sound.GASP); stage.say(this@Critter, Topic.DIZZY); act(Clip.DIZZY, 2.6f) }
            else { stage.sound(this@Critter, if (dice.chance(0.5f)) Sound.YES else Sound.AWW); if (dice.chance(0.22f)) stage.say(this@Critter, Topic.PUT); act(if (dice.chance(0.5f)) Clip.NOD else Clip.PROUD) }
            act(Clip.STAND, 1.5f)
        }
    }

    /** Pins it to a spot. At least half of it has to stay in sight. With the physics on that needs ground to stand on. */
    fun stay(atX: Float, atY: Float) {
        if (habits.physics && atY > floorY + 3f) return
        x = clamp(atX, 0f, world.w); y = clamp(atY, -26f, max(0f, world.h - 26f))
        pinned = true; edge = 0; home = x / world.w; high = y / world.h; vx = 0f; vy = 0f; away = false
    }

    /** Told to stay right here. On its feet that means on the ground, also when the ground moves. */
    fun stay() {
        if (state == State.HELD || state == State.LEAVING || edge != 0) return
        if (away) { x = nestX; y = nestY }
        val standing = y <= floorY + 3f; if (!standing && habits.physics) return
        stay(x, y); if (standing) high = 0f
    }

    /** Puts it back on a remembered spot, for example after the phone was off. */
    fun appear(home: Float, high: Float) {
        stay(home * world.w, high * world.h); if (!pinned) { enter(home); return }
        run(State.FREE) { lofty = true; stage.sound(this@Critter, Sound.POP); repeat(5) { puppet.burst(Puff.SPARKLE, Where.HEAD) }; puppet.jolt(4f); act(Clip.LAND, 0.4f); act(Clip.WAVE); act(Clip.STAND, 1f) }
    }

    /** Free to walk about again; from high up it takes the umbrella. */
    fun roam() {
        if (away) { x = nestX; y = nestY; away = false }
        if (edge != 0) { alone = 0f; edge = 0; pinned = false; run(State.AIR) { lofty = true; slide(if (x > world.w / 2) world.w - 24f else 24f, 0.3f); vx = 0f; vy = 0f; fall(y > floorY + 60f); act(Clip.LOOK_AROUND, 1.2f) }; return }
        if (!pinned) return
        pinned = false; alone = 0f
        if (state != State.HELD && state != State.LEAVING) if (y > floorY + 3f) run(State.AIR) { vx = 0f; vy = 0f; x = inside(x); fall(y > floorY + 60f) } else run(State.FREE) { act(Clip.JOY) }
    }

    // ---- Physics -------------------------------------------------------------------------------------

    /** Straight down, and it hurts, unless it was only a hand's breadth. */
    private suspend fun Flow.plunge(dizzy: Boolean) {
        state = State.AIR; puppet.play(Clip.FALL, blend = 0.1f); var spin = 0f; val lean = if (vx >= 0f) 1f else -1f
        while (y > floorY) {
            vy = max(-620f, vy - GRAVITY * dt); x = inside(x + vx * dt); vx = approach(vx, 0f, 1.2f, dt); y += vy * dt
            spin = min(0.5f, spin + dt * 0.8f); puppet.tumble = lean * spin * min(1f, abs(vy) / 420f)
            yield(Unit)
        }
        val hit = abs(vy); touchDown()
        if (hit > SAFE) hurt(hit)
        else { state = State.FREE; stage.sound(this@Critter, Sound.OOF); act(Clip.LAND); if (dizzy) { stage.say(this@Critter, Topic.DIZZY); act(Clip.DIZZY, 2.4f) } else if (dice.chance(0.4f)) stage.say(this@Critter, Topic.DROPPED) }
    }

    /** Ow. Stars, then tears, then a few brave sniffs; [hit] is how fast it met the floor. */
    private suspend fun Flow.hurt(hit: Float) {
        state = State.HURT; val bad = clamp01((hit - SAFE) / 420f)
        sore = 45f + 60f * bad; temper += 0.24f + bad * 0.16f
        stage.sound(this@Critter, Sound.OUCH); stage.haptic(this@Critter, 0.5f + bad * 0.5f); act(Clip.OUCH)
        if (temper >= 1f) { storm(); yield(Unit); return }
        stage.say(this@Critter, Topic.HURT); puppet.play(Clip.CRY, restart = true)
        repeat(1 + (bad * 2.4f).roundToInt()) { stage.sound(this@Critter, Sound.SOB); pause(Clip.CRY.length) }
        stage.sound(this@Critter, Sound.SNIFF); act(Clip.SNIFF); state = State.FREE; act(Clip.STAND, 1.5f)
    }

    /** A gentle tap while it cries is a pat on the head. */
    private fun comfort() {
        alone = 0f; temper = max(0f, temper - 0.35f); stage.haptic(this, 0.2f)
        run(State.FREE) { stage.sound(this@Critter, Sound.SNIFF); act(Clip.SNIFF); stage.sound(this@Critter, Sound.AWW); stage.say(this@Critter, Topic.COMFORTED); act(Clip.LOVE); act(Clip.STAND, 2f) }
    }
    /** Another doll has come over to help. */
    internal fun soothed() { if (state == State.HURT) comfort() }

    /** Enough is enough: stamps its feet, hands over to somebody else and goes. */
    private fun storm() {
        alone = 0f; pokes = 0; fuming = true
        run(State.SERVING) { lofty = y > floorY + 3f; stage.sound(this@Critter, Sound.GRUMBLE); stage.fedUp(this@Critter); act(Clip.HUFF); act(Clip.GRUMPY); fuming = false; temper = 0.5f; state = State.FREE }
    }

    /** Run into by somebody who was thrown. */
    private fun shove(push: Float) {
        if (pinned || edge != 0 || state != State.FREE && state != State.ASLEEP && state != State.MEETING) return
        run(State.AIR) { vx = clamp(push, -240f, 240f); vy = 150f; y += 1f; stage.sound(this@Critter, Sound.GASP); puppet.burst(Puff.STAR, Where.HEAD); while (vy > 0f) { vy -= GRAVITY * dt; y += vy * dt; x = inside(x + vx * dt); puppet.tumble += vx * 0.02f * dt; yield(Unit) }; fall(false) }
    }

    private fun toss(dizzy: Boolean) = run(State.AIR) {
        stage.sound(this@Critter, Sound.WHEE)
        puppet.play(Clip.FALL, blend = 0.08f)
        var spin = clamp(vx * 0.018f, -13f, 13f); var bounces = 0; val low = 12f; val hi = world.w - 12f; val top = world.h - 30f; var worst = 0f; var last: Critter? = null
        while (true) {
            vy -= GRAVITY * dt; x += vx * dt; y += vy * dt; puppet.tumble += spin * dt
            if (x < low) { x = low; vx = abs(vx) * 0.62f; spin = -spin * 0.7f; bump(vx) }
            if (x > hi) { x = hi; vx = -abs(vx) * 0.62f; spin = -spin * 0.7f; bump(vx) }
            if (y > top) { y = top; vy = -abs(vy) * 0.4f; bump(vy) }
            if (abs(vx) > 110f && y < floorY + 40f) { val o = world.crowd.firstOrNull { it !== this@Critter && it !== last && abs(it.x - x) < 17f && abs(it.y - y) < 34f }; if (o != null) { last = o; o.shove(vx * 0.6f); vx *= 0.55f; spin = -spin * 0.6f; bump(vx) } }
            if (y < floorY) {
                y = floorY; worst = max(worst, abs(vy))
                if (abs(vy) < 130f || bounces >= 4) break
                bounces++; bump(vy); vy = -vy * 0.5f; vx *= 0.72f; spin = clamp(vx * 0.03f, -9f, 9f); puppet.burst(Puff.DUST, Where.FEET, side = -1f); puppet.burst(Puff.DUST, Where.FEET, side = 1f)
            }
            yield(Unit)
        }
        // Roll out the last half turn instead of snapping upright.
        val from = puppet.tumble; val to = (from / TAU).roundToInt() * TAU; val v = vx; var t = 0f; val long = clamp(abs(to - from) * 0.12f, 0.08f, 0.4f)
        while (t < long) { t += dt; puppet.tumble = from + (to - from) * Ease.out(t / long); x = clamp(x + v * (1 - t / long) * dt * 0.6f, margin, world.w - margin); yield(Unit) }
        touchDown(); home = clamp01(x / world.w)
        if (worst > SAFE) { hurt(worst); return@run }
        state = State.FREE; stage.sound(this@Critter, Sound.OOF); act(Clip.LAND)
        if (dizzy || bounces >= 2) { stage.say(this@Critter, Topic.THROWN); act(Clip.DIZZY, 2.4f) } else { act(if (dice.chance(0.5f)) Clip.JOY else Clip.PROUD); if (dice.chance(0.5f)) stage.say(this@Critter, Topic.THROWN) }
        act(Clip.STAND, 1f)
    }

    private fun bump(v: Float) { puppet.jolt(-min(4.5f, abs(v) * 0.012f)); stage.haptic(this, clamp01(abs(v) / 700f)) }

    // ---- Working for a person ------------------------------------------------------------------------

    /** Stops whatever it was doing and pays attention. */
    fun listen() { alone = 0f; serve { comeOut(); stage.haptic(this@Critter, 0.3f); puppet.play(Clip.LISTEN, blend = 0.14f); while (true) yield(Unit) } }
    fun ponder() { alone = 0f; serve { comeOut(); puppet.play(Clip.THINK); while (true) yield(Unit) } }
    fun work() { alone = 0f; serve { comeOut(); puppet.play(Clip.WORK, blend = 0.14f); while (true) yield(Unit) } }
    fun search() { alone = 0f; serve { comeOut(); puppet.play(Clip.SEARCH, blend = 0.14f); while (true) yield(Unit) } }
    fun succeed(clip: Clip = Clip.DONE) { alone = 0f; serve { comeOut(); act(clip); act(Clip.STAND, 2.5f); state = State.FREE } }
    fun fail() { alone = 0f; serve { comeOut(); act(Clip.OOPS); act(Clip.STAND, 2f); state = State.FREE } }
    fun wait(clip: Clip = Clip.STAND) { alone = 0f; serve { comeOut(); puppet.play(clip); while (true) yield(Unit) } }
    /** Points at a spot in the world, for example the button it is about to press. */
    fun point(atX: Float) { alone = 0f; serve { comeOut(); puppet.face(if (atX >= x) 1f else -1f); act(Clip.POINT); puppet.play(Clip.WORK); while (true) yield(Unit) } }
    /** Rings a bell or holds up a sign until [release]d. */
    fun alert(clip: Clip) { alone = 0f; serve { comeOut(); while (true) act(clip, clip.length * 3) } }
    fun release() { if (state == State.SERVING) { script = null; state = State.FREE } }

    private fun serve(body: suspend Flow.() -> Unit) {
        if (state == State.HELD) return
        if (state == State.AIR || state == State.WALL || state == State.CEILING) { vy = 0f }
        run(State.SERVING) { lofty = y > floorY + 3f; body() }
    }
    private suspend fun Flow.comeOut() { if (away) goHome(linger = 0.55f); if (pinned) return; if (x < 22f) slide(23f, 0.25f) else if (x > world.w - 22f) slide(world.w - 23f, 0.25f) }

    fun perform(trick: Trick) { alone = 0f; run(State.FREE) { lofty = y > floorY + 3f; if (trick == Trick.MAGIC || trick == Trick.FANFARE) stage.sound(this@Critter, Sound.TADA) else if (trick == Trick.SING) stage.sound(this@Critter, Sound.HUM) else stage.sound(this@Critter, Sound.YES); act(trick.clip, trick.seconds); act(Clip.STAND, 2f) } }
    fun react(clip: Clip, sound: Sound? = null, topic: Topic? = null) {
        if (state != State.FREE && state != State.ASLEEP && state != State.EDGE) return
        run(State.FREE) { lofty = y > floorY + 3f; comeOut(); if (sound != null) stage.sound(this@Critter, sound); if (topic != null) stage.say(this@Critter, topic); act(clip, if (clip.loop) 4f else clip.length); act(Clip.STAND, 2f) }
    }
    fun goTo(place: Float) { alone = 0f; edge = 0; run(State.FREE) { if (away) goHome(); if (!pinned && y > floorY + 3f) { vy = 0f; vx = 0f; fall(false) }; travel(place * world.w, run = true); act(Clip.WAVE); if (!pinned) home = clamp01(x / world.w) } }
    /** Walks over to somebody who is crying and makes it better. */
    internal fun console(friend: Critter) { run(State.MEETING) { val side = if (x < friend.x) -1f else 1f; travel(friend.x + side * 25f, run = true); puppet.face(-side); if (friend.crying) { stage.sound(this@Critter, Sound.AWW); stage.say(this@Critter, Topic.COMFORT, friend); act(Clip.LOVE); friend.soothed() }; act(Clip.NOD); state = State.FREE } }
    fun sleepNow() { alone = habits.napAfter; energy = 0.1f; if (state != State.HELD) nap() }
    fun wakeUp() { if (asleep) { alone = 0f; run(State.FREE) { lofty = y > floorY + 3f; act(Clip.WAKE) } } }
    /** Half hidden at one side, at height [at] (a fraction of the world's) if that is known. */
    fun tuck(side: Int, at: Float = 0f) { alone = 0f; edge = side; pinned = false; away = false; if (at > 0f) y = at * world.h else if (y < floorY + 60f) y = world.h * 0.4f; high = y / world.h; perch() }

    /** Pops up out of the floor with a hop. */
    fun enter(at: Float) {
        x = free(at * world.w); y = floorY - 70f; home = clamp01(x / world.w); away = false
        run(State.LEAVING) {
            lofty = true; val x0 = x
            leap(x0, floorY, 46f, land = false); lofty = false; touchDown(); state = State.FREE; arriving = false
            stage.sound(this@Critter, Sound.YES); act(Clip.LAND, 0.35f); act(Clip.WAVE); act(Clip.STAND, 1f)
        }
        arriving = true
    }

    /** Waves goodbye and jumps out of the bottom of the screen; [gone] runs once it is out of sight. */
    fun leave(gone: () -> Unit) {
        val cross = fuming; edge = 0; going = true; away = false
        run(State.LEAVING) {
            lofty = true; comeOut(); if (!cross) act(Clip.WAVE, 1.1f); act(Clip.CROUCH, 0.2f)
            puppet.play(Clip.LEAP, blend = 0.08f); vy = 190f
            while (y > floorY - 90f) { vy -= GRAVITY * dt; y += vy * dt; puppet.tumble += 3f * dt; yield(Unit) }
            gone()
            while (true) yield(Unit)
        }
    }

    // ---- Skydive Mode --------------------------------------------------------------------------------

    /** The rocket hangs quietly on the back, wherever things were just now. */
    private fun settle() { val r = puppet.rocket; r.on = true; r.side = 0f; r.rise = 0f; r.size = 1f; r.roll = 0f; r.burn = 0f; r.ready = 0f }

    /** Gets its rocket. [show]: with everything that belongs to it, a jump out of the sky included. */
    fun suitUp(show: Boolean) {
        if (rocket || state == State.LEAVING) return
        alone = 0f; energy = max(energy, 0.7f)
        if (!show || state == State.HELD) { rocket = true; settle(); return }
        // From now on it counts as its own: whatever comes in between, it will be on its back afterwards.
        nest(); val r = puppet.rocket; rocket = true; fresh = true
        serve {
            comeOut(); r.off(); r.on = true; r.size = 0.12f; r.ready = 1f
            // It comes out of the distance in a curve, and backs up to where it belongs.
            puppet.play(Clip.SUIT_UP, blend = 0.1f, restart = true); stage.sound(this@Critter, Sound.WHOOSH)
            val from = puppet.facing; var t = 0f; val long = 0.80f
            while (t < long) {
                t = min(long, t + dt); val u = Ease.inOut(t / long); val v = 1f - u
                r.size = 0.12f + 0.88f * u; r.side = from * (25f * v * v + 13f * sin(v * TAU * 0.75f) * v); r.rise = 58f * v; r.roll = -from * (0.5f * sin(v * TAU) + 0.88f * u); r.burn = 0.8f * v
                yield(Unit)
            }
            settle(); puppet.jolt(-3.2f); stage.sound(this@Critter, Sound.BUCKLE); stage.haptic(this@Critter, 0.6f)
            pause(0.18f); stage.sound(this@Critter, Sound.YES); pause(Clip.SUIT_UP.length - long - 0.18f)
            skydive(); state = State.FREE; act(Clip.PROUD)
        }
    }

    /** Hands the rocket back. It leaves by itself. */
    fun suitDown(show: Boolean) {
        if (!rocket) return
        if (!show || state == State.HELD || state == State.LEAVING) { rocket = false; puppet.rocket.off(); if (away) decide(); return }
        alone = 0f; val r = puppet.rocket
        serve {
            comeOut(); puppet.play(Clip.WAVE, restart = true); stage.sound(this@Critter, Sound.BUCKLE); rocket = false
            r.on = true; val from = puppet.facing; var t = 0f; val long = 0.95f; var said = false
            while (t < long) {
                t = min(long, t + dt); val u = Ease.`in`(t / long)
                r.size = 1f - 0.86f * u; r.side = -from * (4f * min(1f, t * 9f) + 24f * u); r.rise = 54f * u; r.roll = from * 0.3f * u; r.ready = 1f; r.burn = min(0.35f + 0.5f * u, t * 4f)
                if (!said && t > 0.1f) { said = true; stage.sound(this@Critter, Sound.WHOOSH) }
                yield(Unit)
            }
            r.off(); pause(0.4f); act(Clip.STAND, 1.5f); state = State.FREE
        }
    }

    /** Remembers the place it goes back to. */
    private fun nest() { if (away) return; nestX = if (pinned) home * world.w else if (edge != 0) (if (edge > 0) world.w - 23f else 23f) else inside(x); nestY = if (pinned) high * world.h else y }
    private val homeY get() = if (nestY <= floorY + 3f) floorY else nestY

    /** Up through the top of the screen, and down again on its belly. */
    private suspend fun Flow.skydive() {
        nest(); away = true; lofty = true; val r = puppet.rocket; val x0 = x
        puppet.play(Clip.LAUNCH, blend = 0.08f, restart = true); var t = 0f
        while (t < 0.42f) { t += dt; r.ready = Ease.out(t / 0.2f); r.burn = clamp01((t - 0.14f) / 0.28f) * 0.8f; yield(Unit) }
        stage.sound(this@Critter, Sound.WHOOSH); stage.haptic(this@Critter, 0.5f); puppet.play(Clip.ROCKET, blend = 0.08f); flying = true; puppet.jolt(3.4f)
        var v = 140f; val top = world.h + 90f
        while (y < top) { v = min(1250f, v + 2300f * dt); y += v * dt; r.burn = 1f; r.ready = 1f; fit(0f, 1f, 1f, dt); smoke(v); yield(Unit) }
        r.burn = 0f; pause(0.22f)
        // And now the long way down.
        val goalX = nestX; val goalY = homeY; val from = y; val side = if (goalX > world.w / 2) -1f else 1f; val start = clamp(goalX + side * world.w * 0.34f, 30f, max(30f, world.w - 30f))
        puppet.play(Clip.SKYDIVE, blend = 0.05f); stage.sound(this@Critter, Sound.WHEE); t = 0f; val brake = goalY + min(120f, (from - goalY) * 0.3f); val long = clamp((from - brake) / 420f, 0.5f, 1.35f)
        while (t < long) {
            t = min(long, t + dt); val u = t / long; y = from + (brake - from) * (0.75f * u + 0.25f * u * u); x = start + (goalX - start) * Ease.inOut(u) + wave(u * 1.25f) * 16f * (1f - u)
            puppet.tumble = -side * (0.95f - 0.25f * u) * cos(u * TAU * 0.72f) * Ease.inOut((1f - u) * 6f); fit(puppet.tumble, 0f, 1f, 1f); yield(Unit)
        }
        puppet.tumble = 0f
        // Rocket on, just in time.
        stage.sound(this@Critter, Sound.WHOOSH); puppet.play(Clip.HOVER, blend = 0.1f); t = 0f; val at = x
        while (t < 0.55f) { t = min(0.55f, t + dt); val u = t / 0.55f; r.burn = 1f - u * 0.6f; r.ready = 1f; fit(0f, r.burn, 1f, 1f); y = brake + (goalY - brake) * Ease.out(u); x = at + (goalX - at) * Ease.inOut(u); smoke(220f); yield(Unit) }
        landed()
    }

    /** Back on its place, with both feet. */
    private fun landed() { x = nestX; y = homeY; away = false; flying = false; puppet.tumble = 0f; settle(); lofty = y > floorY + 3f; puppet.jolt(-2.6f); if (!lofty) { puppet.burst(Puff.DUST, Where.FEET, side = -1f); puppet.burst(Puff.DUST, Where.FEET, side = 1f) }; stage.haptic(this, 0.2f) }

    /** Keeps doll and flame in the middle of the picture, whichever way it flies. */
    private fun fit(lean: Float, burn: Float, on: Float, dt: Float) {
        val pivot = puppet.model.frame.spinY; val trail = 14f + 19f * burn; val half = (tall() - trail - 3f) / 2f - pivot; val most = max(1f, 170f * dt)
        val up = if (on <= 0f) 0f else (MIDDLE - pivot - half * cos(lean)).let { if (lean == 0f) min(it, trail - 8f) else it }; val across = if (on > 0f) -half * sin(lean) else 0f
        // Step by step: the picture and its window do not always move in the same instant.
        puppet.raise = round(puppet.raise + clamp(up - puppet.raise, -most, most)); puppet.shift = round(puppet.shift + clamp(across - puppet.shift, -most * 2f, most * 2f))
    }

    /** From the soles to the very tip of what it wears, stretched as it is in flight. */
    private fun tall() = puppet.painter.standing() * 1.05f + 11f

    private var smoked = 0f
    /** A cloud every so many pixels of the way, however fast it is. */
    private fun smoke(speed: Float) { smoked += speed * dt; var n = 0; while (smoked > SMOKE && n++ < 4) { smoked -= SMOKE; puppet.burst(Puff.SMOKE, Where.TAIL) }; if (smoked > SMOKE) smoked = 0f; if (dice.chance(dt * 30f)) puppet.burst(Puff.EMBER, Where.TAIL); stage.trail(this, puppet.rocket.tail[0], puppet.rocket.tail[1]) }

    /** As fast as a rocket gets a doll from here to there, head first, in a slight curve. */
    private suspend fun Flow.fly(toX: Float, toY: Float, hurry: Boolean) {
        val x0 = x; val y0 = y; val dx = toX - x0; val dy = toY - y0; val far = sqrt(dx * dx + dy * dy); if (far < 5f) { x = toX; y = toY; return }
        val r = puppet.rocket; flying = true; lofty = true; away = true
        val long = if (hurry) clamp(0.15f + far / 2100f, 0.17f, 0.44f) else clamp(0.26f + far / 1100f, 0.32f, 0.75f)
        // 0 is straight up; down it goes head first, but never quite upside down.
        val lean = clamp(atan2(dx, dy), -2.35f, 2.35f) * clamp01((far - 20f) / 60f); val bow = (if (dx * dy > 0f) 1f else -1f) * min(26f, far * 0.10f)
        if (abs(dx) > 4f) puppet.face(if (dx > 0f) 1f else -1f); puppet.play(Clip.ROCKET, blend = 0.05f); puppet.jolt(2.2f); stage.sound(this@Critter, Sound.WHOOSH)
        var t = 0f; var gone = 0f
        while (t < long) {
            t = min(long, t + dt); val u = t / long; val e = Ease.inOut(u) * 0.55f + Ease.outCubic(u) * 0.45f; val arc = Ease.hump(e) * bow; val k = clamp01(u * 5f) * clamp01((1f - u) * 4.2f)
            puppet.tumble = lean * Ease.inOut(k); val room = clamp01((91f - tall()) / 19f); x = x0 + dx * e + dy / far * arc; y = y0 + dy * e - dx / far * arc
            r.ready = clamp01(u * 8f); r.burn = min(0.35f + 0.65f * k, 1f - (1f - room) * abs(sin(puppet.tumble))); fit(puppet.tumble, r.burn, 1f, 1f); smoke((e - gone) * far / dt.coerceAtLeast(0.004f)); gone = e
            yield(Unit)
        }
        puppet.tumble = 0f; x = toX; y = toY; flying = false; r.burn = 0.3f
    }

    /** Back to where it belongs. For [linger] seconds it waits in the air, in case there is more to do around here. */
    private suspend fun Flow.goHome(linger: Float = 0f) {
        if (!away) return; val r = puppet.rocket; lofty = true
        if (rocket) { if (linger > 0f) { puppet.play(Clip.HOVER, blend = 0.12f); var t = 0f; while (t < linger) { t += dt; r.ready = 1f; r.burn = 0.30f; yield(Unit) } }; fly(nestX, homeY, hurry = false); puppet.play(Clip.LAND, restart = true); landed(); pause(0.16f) }
        else { away = false; lofty = false; if (pinned) lofty = high * world.h > floorY + 3f else if (y > floorY + 3f) { vx = 0f; vy = 0f; fall(umbrella = y > floorY + 60f) } }
    }

    /**
     * Flies to a spot on the screen and presses it. [there] is called at the very moment it touches it; then it waits a
     * little beside it and goes back to its place, unless there is something else to do.
     */
    fun press(atX: Float, atY: Float, there: () -> Unit) {
        if (state == State.HELD || state == State.LEAVING) { there(); return }
        alone = 0f; nest(); edge = 0
        serve {
            // What is right at the bottom gets both feet, everything else a finger, from the side it comes from.
            val low = atY < 14f; var side = if (atX >= x) -1f else 1f; if (atX + side * REACH < 13f) side = 1f; if (atX + side * REACH > world.w - 13f) side = -1f
            val toX = if (low) atX else atX + side * REACH; val toY = if (low) atY + 1f else atY - TIP
            fly(toX, toY, hurry = true); puppet.rocket.ready = 1f; puppet.rocket.burn = 0.3f
            if (!low) puppet.face(-side); puppet.play(if (low) Clip.LAND else Clip.POKE, blend = 0.03f, restart = true); pause(0.02f)
            there(); stage.haptic(this@Critter, 0.35f); stage.sound(this@Critter, Sound.POP); puppet.burst(Puff.SPARKLE, if (low) Where.FEET else if (side < 0f) Where.HAND_R else Where.HAND_L); puppet.jolt(-1.8f)
            pause(0.34f); goHome(linger = 0.75f); act(Clip.STAND, 2f); state = State.FREE
        }
    }

    // ---- With another doll ---------------------------------------------------------------------------

    internal fun join(duet: Duet, first: Boolean) = run(State.MEETING) { with(duet) { play(this@Critter, first) }; state = State.FREE }

    // Vocabulary the duets borrow.
    internal suspend fun SequenceScope<Unit>.goThere(to: Float, run: Boolean) = travel(to, run)
    internal suspend fun SequenceScope<Unit>.doClip(c: Clip, seconds: Float = c.length) = act(c, seconds)
    internal suspend fun SequenceScope<Unit>.rest(seconds: Float) = pause(seconds)
    internal fun voice(s: Sound) = stage.sound(this, s)
    internal fun tell(t: Topic, to: Critter?) = stage.say(this, t, to)
    internal val step get() = dt

    fun tick(seconds: Float) { thought -= seconds }

    companion object {
        const val GRAVITY = 620f
        /** Side by side without covering each other. */
        const val SPACE = 40f
        /** Meeting the floor faster than this hurts: a drop of about the doll's own height. */
        const val SAFE = 215f
        /** Seconds until a full temper has cooled down. */
        private const val CALM = 170f
        /** How far beside a button it stops, and how high its fingertip is then. */
        private const val REACH = 21f; private const val TIP = 24f
        /** Art pixels between two clouds of smoke, and from the feet to the middle of the picture. */
        private const val SMOKE = 13f; private const val MIDDLE = 46f
        private val SIDES = floatArrayOf(1f, -1f)
        private val REACTIONS = listOf(
            Clip.GIGGLE, Clip.GIGGLE, Clip.JOY, Clip.JOY, Clip.WAVE, Clip.WINK, Clip.LOVE, Clip.SPIN, Clip.PROUD, Clip.SHRUG, Clip.SCARED, Clip.FLIP, Clip.CLAP, Clip.NOD, Clip.BOW, Clip.SALUTE, Clip.SIGNATURE,
        )
    }
}
