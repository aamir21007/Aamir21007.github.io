package dolls.motion

import dolls.art.*
import dolls.core.Dice
import dolls.core.Ease
import dolls.core.Spring
import dolls.core.TAU
import dolls.core.clamp
import kotlin.math.abs
import kotlin.math.floor

/**
 * One living doll: plays clips, blends between them, and adds everything that makes it feel alive —
 * breathing, blinking, glances, and springy ears, tail, hat and belly that follow a beat late.
 */
class Puppet(val model: DollModel, look: Look = Look(), gait: Gait = Gait.WALK, seed: Long = System.nanoTime()) {
    val dice = Dice(seed)
    val painter = DollPainter(model, look)
    val fx = FxLayer(dice)
    private val actor = Actor(model, gait, dice)

    var look: Look
        get() = painter.look
        set(v) { painter.look = v }

    var clip = Clip.STAND; private set
    var clipTime = 0f; private set
    /** True once a one-shot clip has played through (it then holds its last frame). */
    val over get() = !clip.loop && clipTime >= clip.length

    // What the outside world tells the doll.
    /** A point of interest, -1..1 on each axis; the eyes and head drift towards it. */
    var watchX = 0f; var watchY = 0f; var watch = 0f
    /** 0..1 mouth opening while it is mumbling. */
    var talk = 0f
    /** 0..1 microphone level. */
    var level = 0f
    /** Sideways and vertical acceleration of the doll on screen, for follow-through. */
    var pushX = 0f; var pushY = 0f
    /** Distance covered since last frame, in strides. */
    var stride = 0f
    var speed = 0f
    /** -1 = facing left, 1 = facing right; mirrors one-sided clips such as walking. */
    var facing = 1f
    var sleepy = false
    /** Out of temper: whatever it does, it does with a frown. */
    var cross = false
    /** Wears a plaster on its head. */
    var sore: Boolean get() = painter.sore; set(v) { painter.sore = v }

    /** What the doll is holding when no clip says otherwise. */
    var carrying = Prop.NONE

    val pose = Pose()
    val mood = Mood()
    private val from = Pose()
    private val raw = Pose()
    private var fade = 1f; private var fadeFor = 0.16f
    private var blinkIn = 2f; private var blink = 0f
    private var clock = dice.range(0f, 20f)

    private val earL = Spring(210f, 11f); private val earR = Spring(190f, 10f)
    private val tail = Spring(120f, 8f); private val hat = Spring(260f, 13f)
    private val squash = Spring(300f, 15f); private val lean = Spring(150f, 11f)
    private val headX = Spring(90f, 14f); private val headY = Spring(90f, 14f)
    private var lastLift = 0f; private var lastTilt = 0f

    var prop = Prop.NONE; private set
    var propArg = 0f; private set
    val time get() = clock

    fun play(next: Clip, blend: Float = 0.17f, restart: Boolean = false) {
        if (next == clip && !restart && (clip.loop || !over)) return
        from.set(raw)
        // A finished pirouette should not unwind.
        from.turn = wrap(from.turn); from.spin = wrap(from.spin)
        fade = 0f; fadeFor = blend.coerceAtLeast(0.01f)
        clip = next; clipTime = 0f
    }

    private fun wrap(r: Float): Float { var a = r; while (a > TAU / 2) a -= TAU; while (a < -TAU / 2) a += TAU; return a }

    /** Turns round smoothly instead of flipping. */
    fun face(dir: Float) {
        if (dir == 0f || dir == facing) return
        from.set(raw); fade = 0f; fadeFor = 0.2f; facing = dir
    }

    /** Starts the next walk on a clean first step. */
    fun freshStride() { actor.stride = 0f }

    /** Extra tumble (thrown) and pendulum swing (held by the head), added on top of any clip. */
    var tumble = 0f
    var pendulum = 0f
    /**
     * Moves the drawing about inside its picture, in whole art pixels, so that a flame below and a hat above both fit.
     * Whoever shows the picture has to put it that much lower ([raise]) and further left ([shift]).
     */
    var raise = 0f
    var shift = 0f
    val rocket get() = painter.rocket

    /** Gives the body a wobble, for example when it lands ([v] < 0) or gets poked. */
    fun jolt(v: Float) = squash.kick(v)

    fun update(dt: Float) {
        clock += dt; clipTime += dt
        val a = actor
        a.p.reset(); a.m.eyes = Eyes.OPEN; a.m.mouth = Mouth.SMILE; a.m.brows = Brows.NONE; a.m.blush = 0.55f
        a.prop = Prop.NONE; a.propArg = 0f; a.puffs.clear()
        a.t = if (clip.loop) clipTime % clip.length else clipTime.coerceAtMost(clip.length); a.since = clipTime
        a.dt = if (over) 0f else dt
        a.u = a.t / clip.length
        a.clock = clock; a.tall = painter.standing(); a.stride += stride; a.speed = speed; a.level = level
        Clips.play(clip, a)
        if (facing < 0) {
            a.p.mirror()
        }

        fade = (fade + dt / fadeFor).coerceAtMost(1f)
        raw.set(from).mix(a.p, Ease.inOut(fade))
        pose.set(raw)
        prop = if (a.prop != Prop.NONE) a.prop else carrying
        propArg = a.propArg
        mood.set(a.m)
        if (cross && clip in MOODY) { mood.brows = Brows.CROSS; mood.mouth = Mouth.FROWN; if (mood.eyes == Eyes.HAPPY) mood.eyes = Eyes.HALF }

        // Breathing never stops, it only gets slower.
        val breath = kotlin.math.sin(clock * TAU * (if (sleepy) 0.26f else 0.36f))
        if (clip != Clip.SLEEP) pose.stretch += breath * 0.014f
        pose.headUp += breath * 0.35f

        // Glance at whatever matters.
        val wx = headX.step(watchX * watch, dt); val wy = headY.step(watchY * watch, dt)
        pose.look += wx * 0.42f; pose.nod -= wy * 0.20f
        pose.gazeX = clamp(pose.gazeX + wx * 2.2f, -2f, 2f); pose.gazeY = clamp(pose.gazeY + wy * 2f, -2f, 2f)

        // Soft parts lag behind the hard ones.
        val rise = (pose.lift - lastLift) / dt.coerceAtLeast(0.004f); lastLift = pose.lift
        val swing = (pose.tilt + pose.sway - lastTilt) / dt.coerceAtLeast(0.004f); lastTilt = pose.tilt + pose.sway
        val drop = clamp(rise * 0.0032f + pushY * 0.0009f, -0.9f, 0.9f)
        pose.earL += earL.step(-drop - swing * 0.05f, dt)
        pose.earR += earR.step(-drop + swing * 0.05f, dt)
        pose.wag += tail.step(clamp(-swing * 0.11f - pushX * 0.0016f, -1f, 1f), dt); pose.tailUp += clamp(-drop * 0.8f, -0.7f, 0.7f)
        pose.hatUp += clamp(hat.step(clamp(-rise * 0.035f, -1f, 5f), dt), -0.8f, 6f)
        pose.stretch = clamp(pose.stretch + squash.step(0f, dt), -0.42f, 0.42f)
        pose.lean += clamp(lean.step(clamp(-pushX * 0.0011f, -0.5f, 0.5f), dt), -0.6f, 0.6f)

        if (tumble != 0f) pose.spin += tumble
        pose.lift += raise; pose.x += shift
        if (pendulum != 0f) {
            val high = painter.standing() * 0.86f
            pose.lean += pendulum; pose.x -= kotlin.math.sin(pendulum) * high; pose.lift += (1f - kotlin.math.cos(pendulum)) * high
        }

        if (talk > 0.02f) {
            pose.nod += talk * 0.07f; pose.stretch += talk * 0.025f
            if (mood.mouth != Mouth.NONE) mood.mouth = if (talk > 0.62f) Mouth.BIG_O else if (talk > 0.26f) Mouth.SMALL_O else mood.mouth
        }

        blinkIn -= dt
        if (blinkIn <= 0f) { blink = 0.13f; blinkIn = if (dice.chance(0.18f)) 0.26f else dice.range(1.9f, 5.2f) }
        if (blink > 0f) {
            blink -= dt
            if (mood.eyes == Eyes.OPEN || mood.eyes == Eyes.SPARK || mood.eyes == Eyes.SAD) mood.eyes = if (blink > 0.10f) Eyes.HALF else Eyes.SHUT
        }
        if (sleepy && mood.eyes == Eyes.OPEN) mood.eyes = Eyes.HALF

        for (q in a.puffs) burst(q.kind, q.where, q.dx * (if (facing < 0) -1f else 1f), q.dy, if (q.side == 0f) 0f else q.side * facing, q.tint)
        fx.step(dt)
    }

    /** Emits a particle from part of the body, using where it was last drawn. */
    fun burst(kind: Puff, where: Where = Where.HEAD, dx: Float = 0f, dy: Float = 0f, side: Float = 0f, tint: Int = 0) {
        val s = if (side == 0f) dice.sign() else side
        val c = drawnOn ?: return
        val x: Float; val y: Float
        when (where) {
            Where.HEAD -> { x = painter.headTop[0] + dice.range(-6f, 6f); y = painter.headTop[1] - 3f }
            Where.FACE -> { x = painter.headMid[0] + dice.range(-2f, 2f); y = painter.headMid[1] - model.face.mouthY }
            Where.FEET -> { x = c.ox + pose.x + s * 5f; y = c.oy - 2f - pose.lift.coerceAtLeast(0f) * 0f }
            Where.HAND_L -> { x = c.ox + painter.handL[0]; y = c.oy - painter.handL[1] }
            Where.HAND_R -> { x = c.ox + painter.handR[0]; y = c.oy - painter.handR[1] }
            Where.BODY -> { x = c.ox + dice.range(-9f, 9f); y = c.oy - model.frame.neckY * 0.6f }
            Where.TAIL -> { x = rocket.tail[0] + dice.range(-1.5f, 1.5f); y = rocket.tail[1] }
        }
        fx.add(kind, x + dx, y - dy, s, tint)
    }

    private companion object { val MOODY = setOf(Clip.STAND, Clip.WALK, Clip.RUN, Clip.SIT, Clip.DANGLE, Clip.LAND, Clip.LOOK_AROUND, Clip.TAP_FOOT) }

    private var drawnOn: Canvas? = null

    /** Draws the current moment. The canvas is cleared first. */
    fun draw(c: Canvas, rim: Int = 0, rimPower: Float = 0f) {
        drawnOn = c
        c.clear()
        c.rim = rim; c.rimPower = rimPower
        painter.draw(c, pose, mood, clock, prop, propArg)
        fx.draw(c)
    }

    /** Rough height of the drawing above the feet right now. */
    val headroom get() = c0(model.height + pose.lift - raise + abs(pose.stretch) * 20f)
    private fun c0(v: Float) = floor(v) + 1f

}
