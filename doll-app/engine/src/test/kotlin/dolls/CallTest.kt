package dolls

import dolls.brain.Names
import dolls.voice.Reading
import dolls.voice.Sounds
import kotlin.test.*

class CallTest {
    private fun after(said: String, id: String = "miso", vararg names: String = arrayOf("Miso")) = Names.after(said, id, names.toList())

    @Test fun `a name that was written down differently takes no word of the wish with it`() {
        for ((said, name, want) in listOf(Triple("Hey duch scroll down a little", "Dot", "scroll down a little"), Triple("Hey da what's the weather like to-day", "Dot", "what's the weather like to-day"), Triple("Hey do send a message to sarah", "Dune", "send a message to sarah"),
            Triple("Hey pud dle call mom", "Puddle", "call mom"), Triple("Hey rump us open maps", "Rumpus", "open maps"), Triple("Hey do", "Dune", ""), Triple("Hay coral", "Coral", ""))) assertEquals(want, after(said, name.lowercase(), name).rest, said)
    }
    @Test fun `a call that nobody recognised is found by what comes after it`() {
        for ((said, wish, want) in listOf(Triple("Cape home turn on the light", "Turn on the light", "turn on the light"), Triple("Cape home ¦ turn on the light", "Turn on the light", "turn on the light"), Triple("hey bomb play some jazz", "Play some jazz", "play some jazz"), Triple("turn on the light", "Turn on the light", "turn on the light"),
            Triple("K-pop open youtube", "Open YouTube", "open youtube"), Triple("a palm stop", "Stop", "stop"), Triple("Cape home", "Turn on the light", "Cape home"), Triple("something else entirely", "", "something else entirely"), Triple("Cape home play despacito", "Turn on the light", "Cape home play despacito"))) assertEquals(want, Names.without(said, wish), said)
    }

    @Test fun `the call goes, the wish stays`() {
        assertEquals("open the camera", after("hey miso open the camera").rest)
        assertEquals("open the camera", after("Hey me so open the camera").rest)
        assertEquals("open the camera and play some music", after("so hey Miso, open the camera and play some music").rest)
        assertEquals("टॉर्च जलाओ", after("हे मीसो टॉर्च जलाओ").rest)
        assertEquals("", after("hey miso").rest); assertEquals("", after("hey").rest)
        assertEquals("turn on the torch", after("hey palm turn on the torch", "pom", "Pom").rest)
        assertEquals("call mom", after("hey chotu call mom", "pom", "Chhotu", "Pom").rest)
        assertEquals("what is the time", after("hi captain fluff what is the time", "pom", "Captain Fluff", "Pom").rest)
        for (t in listOf("hey miso open the camera", "hey me so stop", "hey miso")) assertTrue(after(t).sure, t)
    }

    @Test fun `a name nobody has called is noticed`() {
        assertFalse(after("the weather will be fine tomorrow").sure)
        assertEquals("open the camera", after("hey zebra open the camera").rest); assertFalse(after("hey zebra open the camera").sure)
        // Words that only look a little like the name stay where they are.
        assertEquals("music please", after("miso music please").rest)
    }

    private val words = Sounds("hello h\u0259l\u02c8o\u028a\nhey h\u02c8e\u026a\nmusic mj\u02c8u\u02d0z\u026ak\n".encodeToByteArray())

    @Test fun `every name can be listened for`() {
        val all = words.calls(mapOf("pom" to listOf("Pom"), "miso" to listOf("Miso"), "x" to listOf("Chintu"), "y" to listOf("Bo"), "z" to listOf("\u091b\u094b\u091f\u0942")))
        for (id in listOf("pom", "miso", "x", "y", "z")) { val mine = all.filter { it.endsWith("@$id") }; assertTrue(mine.any { it.startsWith("HH EY1 ") }, id); assertTrue(mine.any { it.startsWith("HH AY1 ") }, id) }
        assertTrue("HH EY1 M IY1 S OW0 :2.5 #0.1 @miso" in all, "$all")
        // One sound alone would be heard everywhere.
        assertTrue(words.calls(mapOf("a" to listOf("A"), "b" to listOf("7"), "c" to listOf(""))).isEmpty())
        val sound = Regex("(HH (EY1|AY1))( [A-Z]{1,2}[0-2]?)+ :2\\.5 #0\\.(1|25) @\\w+"); for (l in all) assertTrue(sound.matches(l), l)
    }

    @Test fun `words are found in the list`() { assertEquals("h\u02c8e\u026a", words.listed("Hey")); assertEquals("mj\u02c8u\u02d0z\u026ak", words.listed("music")); assertNull(words.listed("he")); assertNull(words.listed("heyy")); assertNull(words.listed("zoo")) }

    @Test fun `numbers and signs are read out`() {
        val r = Reading(words); fun said(t: String) = r.words(t).joinToString(" ")
        assertEquals("It's seven thirty P M", said("It's 7:30 PM."))
        assertTrue(said("That is ₹1,250.").contains("one thousand two hundred and fifty rupees"), said("That is ₹1,250."))
        assertTrue(said("In 1969").contains("nineteen sixty nine"), said("In 1969")); assertTrue(said("25%").contains("twenty five percent"), said("25%"))
        assertTrue(said("*Hello!*| How are ~you~?").startsWith("Hello !"), said("*Hello!*| How are ~you~?"))
    }

    @Test fun `long lines are taken in several breaths`() {
        val r = Reading(words); val a = r.aloud("This is one sentence with a few words. This is another one with a few more words in it! And a third?")
        assertTrue(a.size in 2..3, "${a.size}"); for (b in a) { assertTrue(b.size > 3); assertTrue(b.last() in listOf(".", "!", "?", "\u2026")); assertTrue(b.all { it.codePointCount(0, it.length) == 1 }) }
        assertTrue(r.aloud("").isEmpty()); assertTrue(r.aloud("...").isEmpty())
    }
}
