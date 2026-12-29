package dolls

import dolls.art.*
import dolls.core.Dice
import dolls.mind.*
import dolls.motion.*
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A doll with a rocket on its back. */
class SkydiveTest {
    private val w = 112; private val h = 124
    /** Outlines touching the border mean the drawing was cut off. */
    private fun edges(c: Canvas): String? {
        val g = c.group
        for (x in 0 until w) { if (g[x].toInt() != 0) return "top"; if (g[(h - 1) * w + x].toInt() != 0) return "bottom" }
        for (y in 0 until h) { if (g[y * w].toInt() != 0) return "left"; if (g[y * w + w - 1].toInt() != 0) return "right" }
        return null
    }
    private fun doll(m: DollModel, seed: Long, stage: Stage = object : Stage {}, habits: Habits = Habits()) = Critter(m, Look(), World(360f, 780f), habits, Senses(), stage, seed)
    private fun Critter.run(seconds: Float, each: () -> Unit = {}) { var t = 0f; while (t < seconds) { tick(1 / 60f); update(1 / 60f); each(); t += 1 / 60f } }

    @Test fun `it flies to any spot in well under a second, presses once and goes back to its place`() {
        for ((n, m) in Cast.all.withIndex()) for (place in listOf(null, 70f to 610f, 300f to 260f)) {
            val c = doll(m, n + 3L); if (place != null) c.stay(place.first, place.second) else c.stay(200f, 0f); c.run(1f); val x = c.x; val y = c.y; c.suitUp(false); c.run(0.3f)
            for ((tx, ty) in listOf(20f to 760f, 340f to 700f, 180f to 400f, 12f to 8f, 350f to 5f, c.x to c.y + 30f)) {
                var hits = 0; var after = -1f; var t = 0f; var fx = 0f; var fy = 0f; val fromX = c.x; val fromY = c.y
                c.press(tx, ty) { hits++; after = t; fx = c.x; fy = c.y }
                while (t < 0.9f) { c.tick(1 / 60f); c.update(1 / 60f); t += 1 / 60f }
                assertEquals(1, hits, "${m.id} $tx,$ty"); assertTrue(after < 0.55f, "${m.id} took $after s from $fromX,$fromY to $tx,$ty")
                // Its hand or its feet are on it.
                assertTrue(abs(fx - tx) < 23f && fy <= ty + 2f && fy > ty - 40f, "${m.id} stood at $fx,$fy to press $tx,$ty"); assertTrue(c.away)
            }
            c.run(4f); assertTrue(!c.away && !c.flying && c.puppet.rocket.strapped, "${m.id} ${c.state}")
            assertEquals(x, c.x, 0.01f, m.id); assertEquals(y, c.y, 0.01f, m.id)
        }
    }

    @Test fun `the rocket comes by itself, then a jump out of the sky, and it lands where it was`() {
        for ((n, m) in Cast.all.withIndex()) {
            val sounds = ArrayList<Sound>(); val clips = LinkedHashSet<Clip>(); val c = doll(m, n + 5L, object : Stage { override fun sound(doll: Critter, sound: Sound) { sounds += sound } })
            c.stay(80f + n * 18f, 300f); c.run(1f); val x = c.x; var top = 0f; c.suitUp(true); assertTrue(!c.puppet.rocket.strapped)
            c.run(8f) { clips += c.puppet.clip; top = maxOf(top, c.y) }
            assertTrue(c.rocket && c.puppet.rocket.strapped && !c.away, m.id); assertTrue(top > 780f, "${m.id} only got to $top")
            assertTrue(listOf(Clip.SUIT_UP, Clip.LAUNCH, Clip.ROCKET, Clip.SKYDIVE, Clip.HOVER).all { it in clips }, "${m.id} $clips"); assertTrue(Sound.BUCKLE in sounds && sounds.count { it == Sound.WHOOSH } >= 3)
            assertEquals(x, c.x, 0.01f, m.id); assertEquals(300f, c.y, 0.01f, m.id)
            c.suitDown(true); c.run(3f); assertTrue(!c.rocket && !c.puppet.rocket.on, m.id); assertEquals(300f, c.y, 0.01f, m.id)
        }
    }

    @Test fun `called away, held or told to stop in the middle of a flight it never gets lost`() {
        for (seed in 1L..40L) {
            val dice = Dice(seed); val c = doll(Cast.all[(seed % Cast.all.size).toInt()], seed); val put = seed % 2 == 0L; if (put) c.stay(dice.range(30f, 330f), dice.range(100f, 700f)); c.run(0.5f); val x = c.x; val y = c.y
            if (dice.chance(0.5f)) c.suitUp(true) else c.suitUp(false); var held = false
            repeat(12) {
                c.run(dice.range(0f, 0.9f)) { assertTrue(c.x in -30f..390f && c.y in -30f..900f, "$seed: ${c.x} ${c.y}") }
                when (dice.int(9)) { 0 -> c.listen(); 1 -> c.work(); 2 -> c.release(); 3 -> c.succeed(); 4 -> c.fail(); 5 -> c.poke(); 6 -> if (dice.chance(0.3f)) { c.grab(c.x, c.y + 20f); c.run(0.3f) { c.dragTo(180f, 400f) }; c.drop(); held = true }; else -> c.press(dice.range(0f, 360f), dice.range(0f, 780f)) {} }
            }
            c.release(); c.run(9f); assertTrue(!c.away && !c.flying && c.puppet.raise == 0f && c.puppet.shift == 0f && c.puppet.tumble == 0f, "$seed ${c.state} ${c.puppet.clip}")
            if (!held && put) { assertEquals(x, c.x, 0.01f, "$seed"); assertEquals(y, c.y, 0.01f, "$seed") } else if (!held) assertEquals(0f, c.y, 0.01f, "$seed ${c.state}")
        }
    }

    @Test fun `every flight fits into the picture`() {
        val c = Canvas(w, h, w / 2, h - 16); val bad = ArrayList<String>()
        for ((n, m) in Cast.all.withIndex()) {
            val d = Critter(m, Look(), World(360f, 780f), Habits(), Senses(), seed = n + 1L); d.stay(180f, 380f); d.run(0.5f); var i = 0
            fun look(what: String) { if (i++ % 3 == 0) { d.puppet.draw(c); edges(c)?.let { bad += "${m.id} $what ${d.puppet.clip} $it t%.2f raise ${d.puppet.raise} shift ${d.puppet.shift} burn %.2f".format(d.puppet.tumble, d.puppet.rocket.burn) } } }
            d.suitUp(true); d.run(6.5f) { look("arrives") }
            for ((tx, ty) in listOf(330f to 700f, 30f to 60f, 340f to 400f, 20f to 390f, 180f to 770f, 200f to 4f)) { d.press(tx, ty) {}; d.run(0.8f) { look("to $tx,$ty") } }
            d.run(3f) { look("home") }; d.suitDown(true); d.run(2f) { look("leaves") }
        }
        assertTrue(bad.isEmpty(), bad.groupingBy { it }.eachCount().entries.joinToString("\n"))
    }

    /** Fingers beside a doll belong to the app below it, so the window has to stay as small as it was. */
    @Test fun `standing about with a rocket needs no bigger window`() {
        val c = Canvas(w, h, w / 2, h - 16); val bad = ArrayList<String>()
        for (m in Cast.all) for (turn in listOf(1f, -1f)) {
            val p = Puppet(m, seed = 2); p.facing = turn; p.rocket.on = true; p.play(Clip.STAND, 0.01f)
            for (i in 0 until 90) { p.update(1 / 30f); if (i % 6 != 0) continue; p.draw(c); val g = c.group; val l = 24; val r = 88; val t = 30; val b = 118
                val out = (0 until w * h).filter { g[it].toInt() != 0 && (it % w < l || it % w >= r || it / w < t || it / w >= b) }; if (out.isNotEmpty()) bad += "${m.id} $turn x${out.minOf { it % w }}..${out.maxOf { it % w }} y${out.minOf { it / w }}..${out.maxOf { it / w }}" }
        }
        assertTrue(bad.isEmpty(), bad.distinct().joinToString("\n"))
    }
}
