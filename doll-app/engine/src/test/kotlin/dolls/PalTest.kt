package dolls

import dolls.brain.Act
import dolls.brain.App
import dolls.brain.Brain
import dolls.brain.Book
import dolls.talk.Pal
import kotlin.test.*

class PalTest {
    private var n = 0
    private fun pal() = Pal { l -> l[n++ % l.size] }
    private val brain = Brain(Book(listOf(App("Camera", "c"), App("Spotify", "s"), App("YouTube", "y")), emptyList(), mapOf("pom" to listOf("Pom"))))

    @Test fun `it answers what it is told`() {
        val p = pal()
        for (t in listOf("I'm hungry", "main thak gaya hoon", "I'm so bored", "I have a lot of homework", "I have an exam tomorrow", "it's so hot today", "let's talk", "mujhse baat karo", "guess what", "I went to the cinema with my friends", "I lost my keys", "my boss was angry today", "I love pizza", "mujhe cricket pasand hai",
            "I hate mondays", "what do you think about cats", "do you like tea", "should I buy new shoes", "how was your day", "because it was late", "today was strange somehow", "I can't sleep", "that's funny", "bore ho raha hoon", "mujhe bhook lagi hai", "मुझे भूख लगी है", "aaj bahut garmi hai"))
            assertNotNull(p.reply(t, "Pom"), t).let { assertTrue(it.text.isNotBlank()); assertFalse("{" in it.text || "null" in it.text, it.text) }
    }

    @Test fun `an order is not small talk`() { for (t in listOf("flurble the wotsit", "open the pod bay", "make me a sandwich", "")) assertNull(pal().reply(t, "Pom"), t) }

    @Test fun `it remembers a name`() {
        val p = pal(); assertTrue("Ravi" in p.reply("my name is Ravi", "Pom")!!.text); assertEquals("Ravi", p.you); assertTrue("Ravi" in p.reply("what's my name", "Pom")!!.text)
        val q = pal(); q.reply("do you know my name?", "Pom"); assertTrue("Asha" in q.reply("Asha", "Pom")!!.text); assertEquals("Asha", q.you)
        val r = pal(); r.reply("mera naam Kabir hai", "Pom"); assertEquals("Kabir", r.you)
        val h = pal(); h.reply("mujhe bhook lagi hai", "Pom"); assertEquals("", h.you); h.reply("mujhe Ravi bulao", "Pom"); assertEquals("Ravi", h.you)
    }

    @Test fun `an offer is carried out after a yes`() {
        val p = pal(); val r = p.reply("I'm hungry", "Pom")!!; val o = assertNotNull(r.offer); assertEquals(o, p.taken("yes please")); assertNull(p.taken("yes"))
        p.reply("I'm hungry", "Pom"); assertNull(p.taken("no thanks")); assertTrue(p.refused("no thanks")); p.reply("I'm bored", "Pom"); assertNotNull(p.taken("haan kar do"))
    }

    @Test fun `everything it offers is something it can do`() {
        val seen = HashSet<String>()
        for (t in listOf("I'm hungry", "I'm bored", "I'm tired", "I have so much work", "I have an exam", "it's cold", "what should we do", "I can't sleep", "I have to go")) for (k in 0..5) { n = k; pal().reply(t, "Pom")?.offer?.let(seen::add) }
        assertTrue(seen.size >= 9, "$seen"); for (o in seen) { val plan = brain.understand(listOf(o)); assertNotNull(plan, o); assertFalse(brain.unsure(plan), o); assertTrue(plan.steps.none { it is Act.Huh || it is Act.Cannot || it is Act.Ask && "game" !in o }, "$o: ${plan.steps}") }
    }

    @Test fun `short answers belong to the question`() {
        val p = pal(); p.reply("how was your day", "Pom"); assertTrue(p.reply("it was good", "Pom")!!.text.let { "best" in it || "good" in it || "earned" in it }); p.reply("how was your day", "Pom"); assertTrue(p.reply("pretty bad", "Pom")!!.text.let { "sorry" in it || "lot" in it })
        assertNotNull(p.reply("my train was late", "Pom")); assertNotNull(p.reply("yes", "Pom"))
    }

    /** Speech recognition writes Hindi letters. The same words typed in Latin ones must get the same kind of answer. */
    @Test fun `small talk in Hindi letters`() {
        val same = listOf("मुझे भूख लगी है" to "mujhe bhook lagi hai", "मुझे बहुत प्यास लगी है" to "mujhe bahut pyaas lagi hai", "बोर हो रहा हूं" to "bore ho raha hoon", "मैं बहुत थक गया हूं" to "main bahut thak gaya hoon", "मुझे नींद आ रही है" to "mujhe neend aa rahi hai", "मुझे नींद नहीं आ रही" to "mujhe neend nahi aa rahi", "बहुत गर्मी है" to "bahut garmi hai", "मुझसे बात करो" to "mujhse baat karo", "मैं घर आ गया" to "main ghar aa gaya")
        fun said(s: String) = Pal { it[0] }.reply(s, "Pom")?.text
        val wrong = same.filter { (a, b) -> said(b) == null || said(a) != said(b) }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n") { (a, b) -> "$a / $b → ${said(a)} / ${said(b)}" })
    }
}
