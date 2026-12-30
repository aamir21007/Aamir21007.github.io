package dolls

import dolls.art.Cast
import dolls.mind.Topic
import dolls.talk.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TalkTest {
    private val all = Lines.facts + Lines.jokes + Lines.thoughts + Lines.tips + Lines.own.values.flatten() + Lines.topics.values.flatten() + Lines.chats.flatten() + Lines.pairs.values.flatten().flatten() + Lines.who.values +
        Lines.how + Lines.thanks + Lines.praise + Lines.love + Lines.sorry + Lines.bye + Lines.night + Lines.unknown + Lines.still + Lines.learned + Lines.given + Lines.quit + Lines.nothing + Lines.cancel + Lines.done + Lines.oops + Lines.winning + Lines.beaten + Lines.even + Lines.asked.filterKeys { it != "HEAVY" }.values.flatten() + Days.all

    @Test fun `there is plenty to say and nothing twice`() {
        assertTrue(Lines.facts.size >= 95 && Lines.jokes.size >= 45 && Lines.thoughts.size >= 55, "${Lines.facts.size} ${Lines.jokes.size} ${Lines.thoughts.size}")
        val once = Lines.facts + Lines.jokes + Lines.thoughts + Lines.own.values.flatten()
        assertEquals(once.size, once.map { Marks.plain(it).lowercase() }.toSet().size)
        for (m in Cast.all) { assertTrue(Lines.own.getValue(m.id).size >= 10, m.id); assertNotNull(Lines.who[m.id]) }
        println("${all.size} lines")
    }

    @Test fun `every line fits a bubble and its marks are closed`() {
        for (l in all) {
            assertTrue(Marks.plain(l).length <= 112, "${Marks.plain(l).length}: $l")
            for (c in "*~^_") assertEquals(0, l.count { it == c } % 2, "open $c in: $l")
            assertTrue(Marks.plain(l).none { it in "*~^_|" }, l); assertTrue("  " !in Marks.plain(l), l)
        }
    }

    @Test fun `marks`() {
        val b = Marks.read("I'm *very* small.| _Hi._")
        assertEquals(listOf(Move.PLAIN, Move.POP, Move.PLAIN, Move.PLAIN, Move.WHISPER), b.map { it.move }); assertEquals("I'm very small. Hi.", Marks.plain("I'm *very* small.| _Hi._")); assertTrue(b[3].beat && !b[4].beat && !b[2].beat)
    }

    @Test fun `taps stay fresh and respect the settings`() {
        val c = Chatter(seed = 4); val seen = ArrayList<String>()
        repeat(200) { seen += c.line(Topic.TAP, "pom")!! }
        assertEquals(200, seen.size); assertTrue(seen.toSet().size > 175, "${seen.toSet().size}")
        val quiet = Chatter(Taste(facts = false, jokes = false, thoughts = false), 5); repeat(60) { val l = quiet.line(Topic.TAP, "dune")!!; assertTrue(l in Lines.own.getValue("dune") || l in Lines.tips, l) }
        val mine = Chatter(Taste(own = listOf("Go, team!")), 6); assertTrue((1..120).any { mine.line(Topic.TAP, "dot") == "Go, team!" })
    }

    @Test fun `special days are noticed once and mentioned later`() {
        val first = java.time.LocalDate.of(2027, 1, 1); var now = first; val c = Chatter(seed = 3, today = { now })
        val l = c.line(Topic.HELLO, "pom")!!; assertTrue(l in Days.on(first)!!, l); assertTrue(c.party()); assertTrue(!c.party())
        val rest = (1..150).map { c.line(Topic.TAP, "pom")!! }; assertTrue(rest.count { it in Days.on(first)!! } in 5..45); assertTrue(!c.party())
        now = java.time.LocalDate.of(2027, 1, 2); val plain = (1..300).map { c.line(Topic.TAP, "pom")!! }; assertTrue(plain.none { it in Days.on(first)!! }); assertTrue(plain.count { it in Days.week.getValue(now.dayOfWeek) } in 1..30)
        for (d in java.time.DayOfWeek.entries) assertTrue(Days.week.getValue(d).isNotEmpty())
        assertEquals(null, Days.on(java.time.LocalDate.of(2027, 7, 14)))
    }

    @Test fun `conversations go back and forth and then end`() {
        val c = Chatter(seed = 8)
        repeat(30) { assertNotNull(c.line(Topic.MEET, "coral", "dune")); var n = 1; while (c.line(Topic.REPLY, "dune", "coral") != null) n++; assertTrue(n in 2..4) }
        for (t in Topic.entries) if (t != Topic.REPLY) assertNotNull(Chatter(seed = 1).line(t, "miso", "pom"), "$t")
        assertTrue("7 percent" in (1..40).mapNotNull { Chatter(seed = it.toLong()).line(Topic.LOW, "pom", battery = 7) }.map(Marks::plain).joinToString())
    }
}
