package dolls.mind

import dolls.core.Dice
import dolls.core.clamp
import dolls.motion.Clip
import kotlin.math.abs

/** Everyone on screen. Runs the dolls and now and then sends two of them off to do something together. */
class Troupe(val world: World, seed: Long = System.nanoTime()) {
    private val dice = Dice(seed)
    val dolls = ArrayList<Critter>()
    init { world.crowd = dolls }
    private var nextMeeting = dice.range(14f, 30f)
    private var helper: Critter? = null; private var patience = 0f

    fun update(dt: Float) {
        for (i in dolls.indices.reversed()) dolls.getOrNull(i)?.update(dt)
        mingle(dt)
    }

    /** Everything except moving the dolls, for screens that move each one at its own rate. */
    fun mingle(dt: Float) {
        for (d in dolls) d.tick(dt)
        if (dolls.size < 2) return
        // Somebody is crying: the nearest one with time to spare goes over.
        val sad = dolls.firstOrNull { it.crying }
        if (sad == null) { helper = null; patience = 0f } else if (helper == null) { patience += dt; if (patience > 1.6f) helper = dolls.filter { it !== sad && it.sociable }.minByOrNull { abs(it.x - sad.x) }?.also { it.console(sad) } }
        nextMeeting -= dt
        if (nextMeeting > 0f) return
        nextMeeting = dice.range(24f, 60f)
        val free = dolls.filter { it.sociable && it.habits.roam != Roam.HOME }
        if (free.size < 2) { nextMeeting = 8f; return }
        val a = dice.pick(free); val b = free.filter { it !== a }.minByOrNull { abs(it.x - a.x) } ?: return
        meet(a, b, Duet.Kind.entries[dice.int(Duet.Kind.entries.size)])
    }

    fun meet(a: Critter, b: Critter, kind: Duet.Kind) {
        val duet = Duet(kind, a, b, world, dice)
        a.join(duet, true); b.join(duet, false)
    }

    val fps get() = dolls.maxOfOrNull { it.fps } ?: 10
}

/** Two dolls, one plan. Each runs its own half and waits for the other at the marks. */
class Duet(private val kind: Kind, private val a: Critter, private val b: Critter, private val world: World, private val dice: Dice) {
    enum class Kind { CHAT, DANCE, HIGH_FIVE, RACE, TAG, GIFT }

    private val at = IntArray(2)
    private val middle = clamp((a.x + b.x) / 2, 46f, maxOf(46f, world.w - 46f))
    private val left = if (a.x <= b.x) a else b
    private val dance = dice.pick(listOf(Clip.DANCE_BOUNCE, Clip.DANCE_SIDE, Clip.DANCE_TWIRL))

    /** Waits until both dolls have reached mark [n], or gives up if the partner was called away. */
    private suspend fun SequenceScope<Unit>.mark(me: Critter, n: Int): Boolean {
        val i = if (me === a) 0 else 1; at[i] = n
        val other = if (me === a) b else a
        var waited = 0f
        while (at[1 - i] < n) {
            yield(Unit); waited += me.step
            if (other.state != Critter.State.MEETING || waited > 14f) return false
        }
        return true
    }

    internal suspend fun SequenceScope<Unit>.play(me: Critter, first: Boolean) = with(me) {
        val other = if (first) b else a
        val mine = middle + if (me === left) -21f else 21f
        val towards = if (me === left) 1f else -1f
        when (kind) {
            Kind.RACE -> {
                val from = if (middle < world.w / 2) 24f else world.w - 24f; val to = world.w - from
                goThere(from + (if (first) 0f else (to - from) * 0.09f), false); puppet.face(if (to > from) 1f else -1f); doClip(Clip.STAND, 0.3f)
                if (!mark(me, 1)) return@with
                doClip(Clip.CROUCH, 0.6f); if (first) voice(Sound.YES)
                goThere(to - (if (first) 0f else (to - from) * 0.09f), true)
                val won = at[if (first) 1 else 0] < 2; at[if (first) 0 else 1] = 2
                if (won) { voice(Sound.TADA); doClip(Clip.JOY); doClip(Clip.PROUD) } else { voice(Sound.GRUMBLE); doClip(Clip.OOPS); doClip(Clip.CLAP) }
            }
            Kind.TAG -> {
                repeat(2) { round ->
                    val chaser = (round == 0) == first
                    val dir = if (me.x < world.w / 2) 1f else -1f
                    if (chaser) { rest(0.35f); voice(Sound.GIGGLE) } else voice(Sound.WHEE)
                    goThere(if (dir > 0) world.w - (if (chaser) 52f else 24f) else (if (chaser) 52f else 24f), true)
                    if (!mark(me, round + 1)) return@with
                }
                doClip(Clip.GIGGLE)
            }
            else -> {
                goThere(mine, false); puppet.face(towards); doClip(Clip.STAND, 0.25f)
                if (!mark(me, 1)) return@with
                puppet.watch = 0.9f; puppet.watchX = towards
                when (kind) {
                    Kind.DANCE -> { if (first) { voice(Sound.YES) }; doClip(dance, 6f); mark(me, 2); doClip(Clip.BOW) }
                    Kind.HIGH_FIVE -> { doClip(Clip.CROUCH, 0.22f); if (first) voice(Sound.YES); doClip(Clip.JOY); doClip(Clip.GIGGLE) }
                    Kind.GIFT -> if (first) { voice(Sound.HMM); doClip(Clip.EAT, 1.2f); doClip(Clip.WAVE, 1f); doClip(Clip.LOVE) } else { doClip(Clip.LOOK_AROUND, 1.2f); voice(Sound.GASP); doClip(Clip.LOVE); doClip(Clip.EAT) }
                    else -> {
                        // Take turns: one mumbles, the other nods along.
                        repeat(2) { turn ->
                            if (first) { tell(if (turn == 0) Topic.MEET else Topic.REPLY, other); voice(Sound.CHAT); doClip(if (turn == 0) Clip.WAVE else Clip.SHRUG, 2.3f); doClip(Clip.STAND, 0.4f); doClip(Clip.NOD); doClip(Clip.STAND, 1.6f) }
                            else { doClip(Clip.STAND, 1.2f); doClip(Clip.NOD, 1.3f); tell(Topic.REPLY, other); voice(Sound.CHAT); doClip(if (turn == 0) Clip.THINK else Clip.CLAP, 2f); doClip(Clip.STAND, 0.6f) }
                            if (!mark(me, 2 + turn)) return@with
                        }
                        doClip(Clip.GIGGLE)
                    }
                }
            }
        }
    }
}
