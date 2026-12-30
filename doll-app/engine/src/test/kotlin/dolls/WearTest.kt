package dolls

import dolls.art.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Everything a doll wears has a colour of its own. */
class WearTest {
    private val red = 0xDE5A4E; private val blue = 0x4F86B8
    private fun picture(m: DollModel, l: Look, turn: Float = 0f): IntArray { val c = Canvas(110, 150).also { it.clear() }; DollPainter(m, l).draw(c, Pose().also { it.turn = turn }, Mood()); return c.argb.copyOf() }

    @Test fun colouringOneThingLeavesTheOthersAlone() {
        for (m in Cast.all) {
            val l = Look(hat = Hat.CAP, glasses = Glasses.HEART, neck = Neckwear.SCARF, back = Backwear.CAPE)
            for (s in Spot.values()) { val x = m.dyed(l, s, blue)
                assertEquals(blue, m.shade(x, s)); for (o in Spot.values()) if (o != s) assertEquals(m.shade(l, o), m.shade(x, o), "${m.id}: $o changed with $s")
                assertEquals(l, m.dyed(x, s, null)) }
        }
    }

    @Test fun everyThingKeepsItsOwnColour() {
        val m = Cast.dune
        var l = m.dyed(Look(neck = Neckwear.SCARF), Spot.NECK, red); l = m.dyed(l.copy(neck = Neckwear.BELL), Spot.NECK, blue)
        assertEquals(blue, m.shade(l, Spot.NECK)); assertEquals(red, m.shade(l.copy(neck = Neckwear.SCARF), Spot.NECK)); assertEquals(m.gear, m.shade(l.copy(neck = Neckwear.BOWTIE), Spot.NECK))
    }

    @Test fun everyThingShowsTheColourThatWasPicked() {
        for (m in Cast.all) {
            val all = Hat.values().map { Spot.HAT to Look(hat = it) } + Glasses.values().map { Spot.GLASSES to Look(glasses = it) } + Neckwear.values().map { Spot.NECK to Look(neck = it) } + Backwear.values().map { Spot.BACK to Look(back = it) }
            for ((s, l) in all) if (m.dyeable(l, s)) assertTrue(!picture(m, m.dyed(l, s, 0x3E8E66), if (s == Spot.BACK) 2.2f else 0f).contentEquals(picture(m, m.dyed(l, s, 0xC7A7D0), if (s == Spot.BACK) 2.2f else 0f)), "${m.id}: ${m.label(l, s)} does not take a colour")
        }
    }

    @Test fun theDollsOwnHatIsColouredToo() {
        val m = Cast.dune; val l = m.dyed(Look(), Spot.HAT, red)
        assertEquals(red, l.tints[m.tints.indexOfFirst { it.label == "Hat" }]); assertNotEquals(red, m.shade(l.copy(hat = Hat.CAP), Spot.HAT))
    }

    @Test fun noHairComesThroughATightHat() {
        // The middle of the cap shows only cap: paint the hair a colour nothing else has and look for it there.
        val m = Cast.dune; val hair = m.tints.indexOfFirst { it.label == "Hair" }
        for (h in Hat.values().filter { it.covers }) {
            val a = picture(m, Look(hat = h, glasses = Glasses.NONE)); val b = picture(m, Look(tints = mapOf(hair to 0x3355FF), hat = h, glasses = Glasses.NONE))
            val top = 150 - 8 - (m.frame.headY + m.frame.hatY + 1f).toInt()
            for (y in 0 until top) for (x in 0 until 110) assertEquals(a[y * 110 + x], b[y * 110 + x], "$h: hair at $x,$y")
        }
    }

    @Test fun dollsDrawnAtTheSameTimeDoNotDisturbEachOther() {
        // The dress-up page draws all its pictures at once, on several threads, while the big doll moves on another one.
        fun one(m: DollModel, h: Hat, p: Prop): Int { val c = Canvas(110, 150); c.clear(); DollPainter(m, Look(hat = h, neck = Neckwear.SCARF, back = Backwear.WINGS)).draw(c, Pose(), Mood(), prop = p); return c.argb.contentHashCode() }
        val all = Cast.all.flatMap { m -> Hat.values().mapIndexed { i, h -> Triple(m, h, Prop.values()[i % Prop.values().size]) } }
        val alone = all.map { (m, h, p) -> synchronized(this) { one(m, h, p) } }
        repeat(4) { val together = all.parallelStream().map { (m, h, p) -> one(m, h, p) }.toList(); for (i in all.indices) assertEquals(alone[i], together[i], "${all[i].first.id} with ${all[i].second} came out differently") }
    }
}
