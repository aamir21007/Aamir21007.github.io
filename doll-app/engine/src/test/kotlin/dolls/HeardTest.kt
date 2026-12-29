package dolls

import dolls.brain.*
import java.time.LocalDateTime
import kotlin.test.*

/** Listening until everything has been said, and not much longer. */
class HeardTest {
    @Test fun `a noise without words does not count as a voice`() {
        val h = Heard(brisk = true); h.voice(1000); h.partial("open the settings", 1100); h.voice(5000); assertEquals(false, h.over(5100))
        // What went on after the last word was a fan.
        h.hushed(1200); assertEquals(false, h.over(2100)); assertEquals(true, h.over(2300)); h.hushed(4000); assertEquals(true, h.over(2300))
    }
    private val mom = Person("Mom", "+911"); private val app = App("YouTube", "yt")
    private val brain = Brain(Book(listOf(app), listOf(mom), mapOf("pom" to listOf("Pom")))); private val now = LocalDateTime.of(2026, 12, 29, 10, 0)
    private fun heard() = Heard { brain.sense(it, now) }

    @Test fun `a pause does not end the sentence`() {
        val h = heard(); h.partial("open", 100); h.partial("open YouTube", 700); h.segment(listOf("open YouTube", "open you tube"), 1500); assertFalse(h.over(1600)); assertFalse(h.open)
        h.partial("and then", 2000); assertTrue(h.open); h.segment(listOf("and then"), 2600)
        // "And then …": somebody is thinking about the rest.
        assertFalse(h.over(4900)); h.partial("play despacito", 5200); h.segment(listOf("play despacito", "play the spacito"), 6000)
        assertEquals("open YouTube and then play despacito", h.text); assertEquals("open YouTube ¦ and then ¦ play despacito", h.guesses[0]); assertEquals(3, h.guesses.size)
        assertFalse(h.over(6800)); assertTrue(h.over(9000)); assertEquals(listOf<Act>(Act.Watch("despacito", app)), brain.understand(h.guesses, now)!!.steps)
    }

    @Test fun `what has been said decides how long it waits`() {
        fun wait(s: String): Long { val h = heard(); h.segment(listOf(s), 0); return h.patience() }
        val whole = wait("turn on the torch"); assertEquals(1000, whole)
        for (s in listOf("turn on the torch and", "text Mom that", "torch jalao aur", "call", "open YouTube and then", "text Mom", "पहले टॉर्च जलाओ फिर")) assertTrue(wait(s) >= 3000, s)
        for (s in listOf("text Mom I'm on my way", "note that the gas is empty")) assertTrue(wait(s) in 1400..2000, "$s ${wait(s)}")
        assertTrue(wait("turn on the torch that's all") < 500); assertEquals(listOf<Act>(Act.Torch(true)), brain.understand(listOf("turn on the torch that's all"), now)!!.steps)
    }

    @Test fun `a stretch that turns out to be nothing leaves nothing behind`() {
        // "Hey Pom" looked like "Cape home" halfway, and was cut away in the end.
        val h = heard(); h.partial("Cape home", 200); h.segment(listOf(""), 500); assertTrue(h.empty); assertEquals("", h.text); assertEquals(emptyList(), h.guesses)
        h.partial("turn on", 900); h.segment(listOf("turn on the light"), 1500); assertEquals("turn on the light", h.text)
        // Nobody knows any more what it was: then the draft is better than nothing.
        val k = heard(); k.partial("open YouTube", 200); k.segment(emptyList(), 500); assertEquals("open YouTube", k.text)
    }

    @Test fun `somebody who is still speaking is never cut off`() {
        val h = heard(); for (i in 0..20) h.level(0.1f, i * 100L); h.partial("turn on the torch", 2000)
        // The words lag behind, but the voice goes on.
        for (i in 21..50) h.level(0.8f, i * 100L); assertFalse(h.over(5000)); assertTrue(h.over(6600))
        // A noisy room does not keep it listening for ever.
        for (i in 51..120) h.level(if (i % 2 == 0) 0.9f else 0.1f, i * 100L); assertTrue(h.over(12000))
    }

    @Test fun `recognisers that repeat themselves`() {
        val h = heard(); h.segment(listOf("turn on the torch"), 0); h.partial("turn on the torch and call Mom", 900); assertEquals("turn on the torch and call Mom", h.text)
        h.segment(listOf("turn on the torch and call Mom"), 1500); assertEquals("turn on the torch ¦ and call Mom", h.guesses[0]); assertEquals(listOf(Act.Torch(true), Act.Call(mom)), brain.understand(h.guesses, now)!!.steps)
        // The line went dead half-way: what was there still counts.
        val b = heard(); b.partial("call Mom", 0); b.keep(); assertFalse(b.open); assertEquals("call Mom", b.text); b.segment(emptyList(), 100); assertEquals(listOf("call Mom"), b.guesses); assertTrue(heard().empty); assertFalse(heard().over(99_999))
    }

    @Test fun `no sentence can trip the brain up`() {
        val words = ("open YouTube turn on the torch and then play some music set a timer for ten minutes half an hour after that text Mom that I am late call at 5 pm in to with half quarter past tomorrow every day first " +
            "torch jalao aur phir gaana bajao subah saade 7 baje ka alarm lagao mummy ko message karo ki main uske baad minute ke liye band karo kal raat dedh ghante mein yaad dilana number 3 50 percent volume ¦ ¦ , . ? search for on").split(' ')
        val r = java.util.Random(7); val b = Brain(Book(listOf(app), listOf(mom, Person("Mummy", "+912")), mapOf("pom" to listOf("Pom"))))
        repeat(2500) { val s = List(1 + r.nextInt(11)) { words[r.nextInt(words.size)] }.joinToString(" "); try { b.open = null; b.understand(listOf(s), now); b.sense(s, now) } catch (x: Exception) { throw AssertionError("“$s” $x", x) } }
    }
}
