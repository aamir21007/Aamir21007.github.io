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
        var stormedOff = 0
        override fun fedUp(doll: Critter) { stormedOff++ }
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
            val w = World(250f, 520f); val h = Habits(roam = Roam.entries[(seed % 3).toInt()], physics = seed % 2 == 0L); val dice = Dice(seed)
            val c = Critter(Cast.all[(seed * 3 % Cast.all.size).toInt()], Look(), w, h, Senses(night = seed % 2 == 0L, music = seed == 3L), Log(), seed)
            var held = 0f
            for (i in 0 until 3600 * 30) {
                if (c.state == Critter.State.HELD) {
                    held -= 1 / 30f
                    c.dragTo(dice.range(-20f, 270f), dice.range(-20f, 540f)); if (held <= 0f) c.drop()
                } else when (dice.int(900)) {
                    12 -> c.suitUp(dice.chance(0.5f)); 13 -> c.suitDown(dice.chance(0.5f)); in 14..18 -> if (c.rocket) c.press(dice.range(0f, w.w), dice.range(0f, w.h)) {}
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

    /** Lifts a doll by its middle to a spot and lets go of it there. */
    private fun Critter.carry(toX: Float, toY: Float) { grab(x, y + 20f); repeat(50) { dragTo(toX, toY + 20f); update(1 / 60f) }; drop() }

    @Test fun `without physics a doll stays on exactly the spot where it was put`() {
        for ((n, m) in Cast.all.withIndex()) {
            val w = World(); val h = Habits(roam = Roam.ZOOM, napAfter = 30f); val c = Critter(m, Look(), w, h, Senses(), Log(), n + 1L)
            val o = Critter(Cast.all[(n + 1) % Cast.all.size], Look(), w, h, Senses(), Log(), n + 40L); val t = Troupe(w, n.toLong()); t.dolls += c; t.dolls += o
            c.carry(60f + n * 12f, 90f + n * 33f); val x = c.x; val y = c.y
            assertEquals(60f + n * 12f, x, 0.01f, m.id); assertEquals(90f + n * 33f, y, 0.01f, m.id); assertTrue(c.pinned)
            val seen = HashSet<Clip>(); val dice = Dice(n + 9L)
            for (i in 0 until 30 * 60 * 15) {
                when (dice.int(1500)) { 0 -> c.poke(); 1 -> c.listen(); 2 -> c.succeed(); 3 -> c.release(); 4 -> c.sleepNow(); 5 -> c.perform(Trick.entries[dice.int(Trick.entries.size)]); 6 -> repeat(12) { c.poke() }; 7 -> w.tidy = !w.tidy; 8 -> c.react(Clip.CLAP); 9 -> c.wakeUp(); 10 -> c.fail() }
                if (c.state == Critter.State.SERVING && dice.int(200) == 0) c.release()
                t.update(1 / 30f); seen += c.puppet.clip
                assertTrue(kotlin.math.abs(c.x - x) < 0.001f && kotlin.math.abs(c.y - y) < 0.001f, "${m.id} moved from $x, $y to ${c.x}, ${c.y} (${c.state} ${c.puppet.clip})")
            }
            assertTrue(seen.size > 30, "${m.id} only used ${seen.size} clips on its spot")
        }
    }

    @Test fun `a quick flick without physics is not a throw`() {
        val w = World(); val c = Critter(Cast.quip, Look(), w, Habits(), Senses(), seed = 4)
        c.grab(c.x, c.y + 20f); var fx = c.x; repeat(8) { fx += 14f; c.dragTo(fx, 300f); c.update(1 / 60f) }; c.drop()
        repeat(600) { c.update(1 / 60f) }; assertEquals(fx, c.x, 0.01f); assertEquals(280f, c.y, 0.01f)
    }

    @Test fun `it only steps up while the keyboard is open, and comes back to the same spot`() {
        val w = World(); val c = Critter(Cast.boba, Look(), w, Habits(), Senses(), seed = 4); c.carry(80f, 40f)
        repeat(120) { c.update(1 / 60f) }; w.floor = 170f; repeat(120) { c.update(1 / 60f) }; assertEquals(170f, c.y, 0.5f); assertEquals(80f, c.x, 0.01f)
        w.floor = 0f; repeat(180) { c.update(1 / 60f) }; assertEquals(40f, c.y, 0.01f); assertEquals(80f, c.x, 0.01f)
        // Turning the phone keeps it in the same corner of the screen.
        val at = c.x / w.w; val up = c.y / w.h; w.w = 560f; w.h = 270f; repeat(60) { c.update(1 / 60f) }; assertEquals(at, c.x / w.w, 0.001f); assertEquals(up, c.y / w.h, 0.002f)
        w.w = 270f; w.h = 560f; repeat(120) { c.update(1 / 60f) }; assertEquals(80f, c.x, 0.01f); assertEquals(40f, c.y, 0.01f)
    }

    @Test fun `told to walk about, or when the physics come on, a placed doll floats down unharmed`() {
        for (told in listOf(true, false)) {
            val log = Log(); val h = Habits(); val c = Critter(Cast.lolo, Look(), World(), h, Senses(), log, 3); c.carry(130f, 400f); repeat(200) { c.update(1 / 60f) }
            if (told) c.roam() else h.physics = true
            repeat(60 * 14) { c.update(1 / 60f); assertTrue(!c.crying) }; assertTrue(!c.pinned && c.y < 60f, "still at ${c.y}")
        }
    }

    @Test fun `told to stay it stays on the ground, with or without physics`() {
        for (physics in listOf(false, true)) {
            val w = World(270f, 560f); val c = Critter(Cast.pom, Look(), w, Habits(physics = physics), Senses(), Log(), 8); val x = c.x
            c.stay(); assertTrue(c.pinned, "physics $physics")
            repeat(60 * 90) { c.tick(1 / 60f); c.update(1 / 60f); assertEquals(x, c.x, 0.01f, "physics $physics"); assertEquals(0f, c.y, 0.01f) }
            w.floor = 90f; repeat(120) { c.update(1 / 60f) }; assertEquals(90f, c.y, 0.5f)
            w.floor = 0f; repeat(120) { c.update(1 / 60f) }; assertEquals(0f, c.y, 0.5f)
            c.roam(); assertTrue(!c.pinned); var far = 0f; repeat(60 * 60) { c.tick(1 / 60f); c.update(1 / 60f); far = maxOf(far, kotlin.math.abs(c.x - x)) }; assertTrue(far > 15f, "walks again")
        }
        // In mid-air there is nothing to stand on once the physics are on.
        val h = Habits(physics = true); val c = Critter(Cast.pom, Look(), World(270f, 560f), h, Senses(), Log(), 8); c.stay(100f, 300f); assertTrue(!c.pinned)
    }

    @Test fun `with physics a fall hurts, makes it cry, and a pat helps`() {
        for (m in Cast.all) {
            val log = Log(); val w = World(); val c = Critter(m, Look(), w, Habits(physics = true), Senses(), log, 8)
            c.carry(140f, 330f); assertEquals(Critter.State.AIR, c.state)
            var t = 0f; while (!c.crying && t < 6f) { c.update(1 / 60f); t += 1 / 60f }
            assertTrue(c.crying, "${m.id} did not cry"); assertEquals(0f, c.y, 0.5f); assertTrue(c.puppet.sore && (log.sounds[Sound.OUCH] ?: 0) == 1 && (log.sounds[Sound.SOB] ?: 0) == 1 && log.topics[Topic.HURT] == 1)
            val before = c.temper; repeat(40) { c.update(1 / 60f) }; c.poke(); assertTrue(!c.crying && c.temper < before)
            repeat(60 * 8) { c.update(1 / 60f) }; assertEquals(1, log.topics[Topic.COMFORTED]); assertTrue(c.state != Critter.State.HURT)
            repeat(60 * 200) { c.update(1 / 60f) }; assertTrue(!c.puppet.sore && c.temper < 0.05f, "${m.id} bears a grudge: ${c.temper}")
        }
    }

    @Test fun `a hop off a finger does not hurt`() {
        val log = Log(); val c = Critter(Cast.dot, Look(), World(), Habits(physics = true), Senses(), log, 8); c.carry(140f, 28f)
        repeat(60 * 6) { c.update(1 / 60f); assertTrue(!c.crying) }; assertEquals(null, log.sounds[Sound.OUCH])
    }

    @Test fun `dropped again and again it has had enough, but not after one accident`() {
        for (m in Cast.all) {
            val log = Log(); val c = Critter(m, Look(), World(), Habits(physics = true), Senses(), log, 8); var falls = 0
            while (log.stormedOff == 0 && falls < 9) { c.carry(140f, 300f); falls++; var t = 0f; while (t < 5f && log.stormedOff == 0) { c.update(1 / 60f); t += 1 / 60f } }
            assertTrue(falls in 3..5, "${m.id} stormed off after $falls falls"); var gone = false; c.leave { gone = true }; repeat(60 * 4) { c.update(1 / 60f) }; assertTrue(gone)
        }
        val taps = Log(); val c = Critter(Cast.miso, Look(), World(), Habits(physics = true), Senses(), taps, 8); var n = 0
        while (taps.stormedOff == 0 && n < 60) { c.poke(); n++; repeat(20) { c.update(1 / 60f) } }; assertTrue(n in 12..22, "after $n taps")
        val calm = Log(); val d = Critter(Cast.miso, Look(), World(), Habits(), Senses(), calm, 8); repeat(200) { d.poke(); repeat(20) { d.update(1 / 60f) } }; assertEquals(0, calm.stormedOff)
    }

    @Test fun `somebody comes over when a friend cries`() {
        var helped = 0
        for (seed in 1L..12L) {
            val w = World(); val log = Log(); val h = Habits(physics = true); val t = Troupe(w, seed)
            val a = Critter(Cast.pom, Look(), w, h, Senses(), log, seed); val b = Critter(Cast.boba, Look(), w, h, Senses(), log, seed + 20); a.x = 70f; b.x = 210f; t.dolls += a; t.dolls += b
            repeat(60 * 7) { t.update(1 / 60f) }; a.grab(a.x, a.y + 20f); repeat(50) { a.dragTo(80f, 420f); t.update(1 / 60f) }; a.drop(); repeat(60 * 15) { t.update(1 / 60f) }
            if ((log.topics[Topic.COMFORT] ?: 0) > 0) { helped++; assertEquals(1, log.topics[Topic.COMFORTED]) }
        }
        assertTrue(helped >= 5, "helped $helped times out of 12")
    }

    @Test fun `with physics a gentle drop lands on the floor and a flick bounces off the wall`() {
        val w = World(); val c = Critter(Cast.pom, Look(), w, Habits(physics = true), Senses(), seed = 5)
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

    @Test fun `nothing holds back somebody who is leaving`() {
        for (hold in listOf<(Critter) -> Unit>({ it.poke() }, { it.wait() }, { it.listen() }, { it.grab(100f, 20f) }, { it.succeed() }, { it.perform(Trick.DANCE) }, { it.sleepNow() }, { it.work() })) {
            var gone = false; val c = Critter(Cast.dot, Look(), World(), Habits(), Senses(), seed = 2); c.enter(0.3f); repeat(60 * 4) { c.update(1 / 60f) }; c.leave { gone = true }
            repeat(60 * 6) { if (it == 20 || it == 60) hold(c); c.update(1 / 60f) }; assertTrue(gone)
        }
    }

    @Test fun `leaving calls back once it is out of sight`() {
        val w = World(); val c = Critter(Cast.dot, Look(), w, Habits(), Senses(), seed = 2); var gone = false
        c.enter(0.3f); repeat(60 * 4) { c.update(1 / 60f) }
        c.leave { gone = true }; repeat(60 * 5) { c.update(1 / 60f) }
        assertTrue(gone && c.y < -60f)
    }

    @Test fun `somebody else takes over for five minutes`() {
        val all = Cast.all.map { it.id }; val a = all[0]; val b = all[1]; val c = all[2]; val d = all[3]; val t = 1_000_000L
        val start = Rota(setOf(a, b)); assertEquals(all - a - b, start.free(all))
        val one = start.swap(a, c, t); assertEquals(setOf(b, c), one.out); assertEquals(listOf(Shift(a, c, t + 300_000)), one.shifts)
        assertTrue(a !in one.free(all) && c !in one.free(all), "whoever has a break does not have to stand in")
        assertEquals(one, one.turn(t + 299_999)); assertEquals(start, one.turn(t + 300_000))
        // The stand-in has enough as well: the next one does the rest of the same shift.
        val two = one.swap(c, d, t + 100_000); assertEquals(setOf(b, d), two.out); assertEquals(listOf(Shift(a, d, t + 300_000)), two.shifts); assertEquals(start, two.turn(t + 300_000))
        // Two breaks at once end one after the other.
        val both = one.swap(b, d, t + 60_000); assertEquals(setOf(c, d), both.out); assertEquals(setOf(a, d), both.turn(t + 300_000).out); assertEquals(setOf(a, b), both.turn(t + 400_000).out)
        // Nonsense changes nothing.
        assertEquals(start, start.swap(c, d, t)); assertEquals(start, start.swap(a, b, t)); assertEquals(start, start.swap(a, a, t))
    }

    @Test fun `a person can end a break by hand`() {
        val all = Cast.all.map { it.id }; val a = all[0]; val b = all[1]; val c = all[2]; val r = Rota(setOf(a, b)).swap(a, c, 0)
        assertEquals(r, r.tidy())
        // Called back early: the stand-in goes home.
        assertEquals(Rota(setOf(a, b)), r.copy(out = r.out + a).tidy())
        // Stand-in sent home: the place stays empty until the break is over.
        val empty = r.copy(out = r.out - c).tidy(); assertEquals(Rota(setOf(b), listOf(Shift(a, "", 300_000))), empty); assertEquals(empty, empty.tidy()); assertEquals(Rota(setOf(a, b)), empty.turn(300_000))
    }
}
