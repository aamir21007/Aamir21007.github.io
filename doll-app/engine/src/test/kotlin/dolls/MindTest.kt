package dolls

import dolls.art.*
import dolls.core.Dice
import dolls.mind.*
import dolls.motion.Clip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MindTest {
    private class Log : Stage {
        val sounds = HashMap<Sound, Int>(); val topics = HashMap<Topic, Int>()
        override fun sound(doll: Critter, sound: Sound) { sounds.merge(sound, 1, Int::plus) }
        override fun say(doll: Critter, topic: Topic, to: Critter?) { topics.merge(topic, 1, Int::plus) }
    }

    private fun check(c: Critter, w: World, note: String) {
        assertTrue(c.x.isFinite() && c.y.isFinite(), "$note lost position")
        assertTrue(c.x in -60f..w.w + 60f && c.y in -120f..w.h + 60f, "$note out of the world: ${c.x} ${c.y} ${c.state} ${c.puppet.clip}")
    }

    @Test fun `left alone for an hour, every doll keeps finding new things to do`() {
        for (m in Cast.all) {
            val w = World(270f, 580f); val log = Log(); val c = Critter(m, Look(), w, Habits(), Senses(), log, 11)
            val clips = HashSet<Clip>(); val states = HashSet<Critter.State>()
            var same = 0f; var last = c.puppet.clip
            for (i in 0 until 3600 * 30) {
                c.tick(1 / 30f); c.update(1 / 30f); check(c, w, m.id)
                clips += c.puppet.clip; states += c.state
                if (c.puppet.clip == last) same += 1 / 30f else { same = 0f; last = c.puppet.clip }
                assertTrue(same < if (c.asleep) 500f else 45f, "${m.id} stuck in $last (${c.state}) for $same s")
                if (c.state == Critter.State.FREE && c.puppet.clip == Clip.STAND && same > 1.5f) assertTrue(c.y < 4f, "${m.id} floats at ${c.y}")
            }
            assertTrue(clips.size > 34, "${m.id} only used ${clips.size} clips")
            assertTrue(Critter.State.ASLEEP in states && Critter.State.AIR in states && Critter.State.WALL in states, "${m.id} $states")
            assertTrue((log.topics[Topic.THOUGHT] ?: 0) > 5, "${m.id} never thinks aloud")
        }
    }

    @Test fun `survives an hour of rough play`() {
        for (seed in 1L..6L) {
            val w = World(250f, 520f); val h = Habits(roam = Roam.entries[(seed % 3).toInt()], gravity = seed % 2 == 0L); val dice = Dice(seed)
            val c = Critter(Cast.all[(seed * 3 % 10).toInt()], Look(), w, h, Senses(night = seed % 2 == 0L, music = seed == 3L), Log(), seed)
            var held = 0f
            for (i in 0 until 3600 * 30) {
                if (c.state == Critter.State.HELD) {
                    held -= 1 / 30f
                    c.dragTo(dice.range(-20f, 270f), dice.range(-20f, 540f)); if (held <= 0f) c.drop()
                } else when (dice.int(900)) {
                    0 -> c.poke(); 1 -> { c.grab(c.x, c.y + 20f); held = dice.range(0.1f, 2f) }; 2 -> repeat(7) { c.poke() }
                    3 -> w.floor = if (w.floor == 0f) 140f else 0f; 4 -> c.listen(); 5 -> c.succeed(); 6 -> c.release(); 7 -> c.goTo(dice.f()); 8 -> c.sleepNow()
                    9 -> c.perform(Trick.entries[dice.int(Trick.entries.size)]); 10 -> { w.w = dice.range(180f, 420f); w.h = dice.range(260f, 640f) }; 11 -> c.tuck(if (dice.chance(0.5f)) 1 else -1)
                }
                if (c.state == Critter.State.SERVING && dice.int(300) == 0) c.release()
                c.tick(1 / 30f); c.update(1 / 30f)
                assertTrue(c.x.isFinite() && c.y.isFinite() && c.x in -500f..900f && c.y in -400f..1100f, "seed $seed: ${c.x} ${c.y} ${c.state}")
            }
            // Left in peace, it settles somewhere sensible.
            if (c.state == Critter.State.HELD) c.drop(); c.release()
            repeat(30 * 60) { c.update(1 / 30f) }; check(c, w, "seed $seed")
        }
    }

    @Test fun `a gentle drop lands on the floor and a flick bounces off the wall`() {
        val w = World(); val c = Critter(Cast.pom, Look(), w, Habits(), Senses(), seed = 5)
        repeat(30) { c.update(1 / 60f) }
        c.grab(c.x, c.y + 30f); repeat(60) { c.dragTo(140f, 330f); c.update(1 / 60f) }; repeat(20) { c.update(1 / 60f) }; c.drop()
        repeat(60 * 14) { c.update(1 / 60f) }; assertEquals(0f, c.y, 40f)
        c.grab(c.x, c.y + 30f); var fx = c.x; repeat(20) { fx += 12f; c.dragTo(fx.coerceAtMost(230f), 200f); c.update(1 / 60f) }; c.drop()
        assertEquals(Critter.State.AIR, c.state)
        repeat(60 * 9) { c.update(1 / 60f); check(c, w, "thrown") }
        assertTrue(c.state != Critter.State.AIR)
    }

    @Test fun `dropped against the side it stays there and peeks`() {
        val w = World(); val c = Critter(Cast.miso, Look(), w, Habits(), Senses(), seed = 5)
        c.grab(c.x, c.y + 20f); repeat(90) { c.dragTo(w.w + 5f, 300f); c.update(1 / 60f) }; repeat(30) { c.update(1 / 60f) }; c.drop()
        repeat(60 * 90) { c.update(1 / 60f); assertTrue(c.y > 200f, "slid down to ${c.y}") }
        assertEquals(1, c.edge)
    }

    @Test fun `every duet finishes`() {
        for (kind in Duet.Kind.entries) for (seed in 1L..4L) {
            val w = World(); val t = Troupe(w, seed); val h = Habits(); val s = Senses()
            val a = Critter(Cast.all[(seed * 2).toInt()], Look(), w, h, s, seed = seed); val b = Critter(Cast.all[(seed * 2 + 1).toInt()], Look(), w, h, s, seed = seed + 50)
            a.x = 60f; b.x = 200f; t.dolls += a; t.dolls += b
            t.meet(a, b, kind)
            var left = 60f
            while (left > 0 && (a.state == Critter.State.MEETING || b.state == Critter.State.MEETING)) { a.update(1 / 30f); b.update(1 / 30f); left -= 1 / 30f }
            assertTrue(left > 0f, "$kind seed $seed never ends: ${a.state} ${a.puppet.clip} / ${b.state} ${b.puppet.clip}")
        }
    }

    @Test fun `three dolls share a screen for two hours`() {
        val w = World(); val t = Troupe(w, 9); val log = Log(); val h = Habits(roam = Roam.ZOOM); val s = Senses()
        listOf(Cast.quip, Cast.coral, Cast.dune).forEachIndexed { i, m -> t.dolls += Critter(m, Look(), w, h, s, log, i + 1L) }
        var met = 0; var was = false
        for (i in 0 until 7200 * 30) { t.update(1 / 30f); val now = t.dolls.any { it.state == Critter.State.MEETING }; if (now && !was) met++; was = now; t.dolls.forEach { check(it, w, it.model.id) } }
        assertTrue(met > 40, "only $met meetings")
        assertTrue((log.topics[Topic.MEET] ?: 0) > 3)
    }

    /** Share of the time in which some doll stands or naps in front of another one, out of the way of walks and games. */
    private fun crowding(width: Float, count: Int, seed: Long, minutes: Int, tidy: Boolean = false): Float {
        val w = World(width).also { it.tidy = tidy }; val t = Troupe(w, seed); val h = Habits(); val s = Senses(); var hidden = 0; var all = 0
        for (m in Cast.all.take(count)) { val c = Critter(m, Look(), w, h, s, seed = seed + m.id.hashCode()); t.dolls += c; c.enter(0.5f) }
        repeat(minutes * 60 * 30) { n ->
            t.update(1 / 30f); if (n < 200 || n % 10 != 0) return@repeat
            val still = t.dolls.filter { (it.state == Critter.State.FREE || it.state == Critter.State.ASLEEP) && it.y < 3f && it.place == it.x }
            all++; if (still.any { a -> still.any { b -> a !== b && kotlin.math.abs(a.x - b.x) < 22f } }) hidden++
        }
        return hidden / all.toFloat()
    }

    @Test fun `dolls that come out together land side by side`() {
        for (seed in 1L..12L) {
            val w = World(); val t = Troupe(w, seed); for (m in Cast.all.shuffled(java.util.Random(seed)).take(5)) { val c = Critter(m, Look(), w, Habits(), Senses(), seed = seed); t.dolls += c; c.enter(0.5f) }
            repeat(30) { t.update(1 / 30f) }
            val at = t.dolls.map { it.x }.sorted(); assertTrue(at.zipWithNext().all { (a, b) -> b - a >= 36f }, "$at")
        }
    }

    @Test fun `dolls make room for each other`() {
        val wide = (1..4).map { crowding(270f, 5, it * 77L, 5) }.average(); val home = (1..4).map { crowding(270f, 4, it * 31L, 5, true) }.average(); val narrow = (1..4).map { crowding(190f, 4, it * 13L, 5) }.average()
        println("standing in front of each other: five dolls %.0f %%, in the app %.0f %%, small screen %.0f %%".format(wide * 100, home * 100, narrow * 100))
        assertTrue(wide < 0.20 && home < 0.20 && narrow < 0.30, "$wide $home $narrow")
    }

    @Test fun `leaving calls back once it is out of sight`() {
        val w = World(); val c = Critter(Cast.dot, Look(), w, Habits(), Senses(), seed = 2); var gone = false
        c.enter(0.3f); repeat(60 * 4) { c.update(1 / 60f) }
        c.leave { gone = true }; repeat(60 * 5) { c.update(1 / 60f) }
        assertTrue(gone && c.y < -60f)
    }
}
