package dolls

import dolls.brain.Brain
import dolls.voice.Breaths
import dolls.voice.Script
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BreathsTest {
    private val step = Breaths.STEP / 16_000f
    /** Runs through a sound described as pairs of seconds and how likely a voice is in them. */
    private fun run(b: Breaths, vararg parts: Pair<Float, Float>): List<Breaths.Stretch> { val out = ArrayList<Breaths.Stretch>(); for ((s, p) in parts) repeat((s / step).toInt()) { b.step(p)?.let(out::add) }; return out }
    private fun s(n: Long) = n / 16_000f

    @Test fun `two sentences with a pause are two stretches, and nothing of them is lost`() {
        val b = Breaths(0); val all = run(b, 1f to 0.02f, 1.2f to 0.9f, 0.7f to 0.05f, 0.8f to 0.95f, 0.6f to 0f)
        assertEquals(2, all.size)
        assertTrue(s(all[0].from) in 0.6f..0.8f, "begins ${s(all[0].from)}"); assertTrue(s(all[0].to) in 2.2f..2.6f, "ends ${s(all[0].to)}")
        assertTrue(all[1].from >= all[0].to, "no sound is read twice"); assertTrue(s(all[1].from) in 2.4f..2.9f)
        assertTrue(!b.speaking); assertTrue(s(b.last) in 3.5f..3.75f)
    }
    @Test fun `a door is no voice, and a short dip is no pause`() {
        val b = Breaths(0); assertEquals(0, run(b, 0.5f to 0f, 0.04f to 0.9f, 1f to 0f).size); assertTrue(b.last < 0)
        assertEquals(1, run(b, 0.6f to 0.9f, 0.2f to 0.1f, 0.6f to 0.9f, 0.6f to 0f).size)
    }
    @Test fun `the end is known half a second after the last word`() {
        val b = Breaths(0); run(b, 0.3f to 0f, 1f to 0.9f); val end = b.at; var n = 0; while (b.step(0f) == null) n++
        assertTrue(s(b.at - end) < 0.45f, "${s(b.at - end)}"); assertTrue(b.last <= end)
    }
    @Test fun `somebody who never stops is cut at the quietest place`() {
        val b = Breaths(0); val all = run(b, 0.2f to 0f, 11f to 0.9f, 0.1f to 0.45f, 8f to 0.9f, 0.6f to 0f)
        assertEquals(2, all.size); assertEquals(all[0].to, all[1].from); assertTrue(s(all[0].to) in 11.1f..11.4f, "${s(all[0].to)}")
    }
    @Test fun `a fan never pauses, so the words say where a sentence ends`() {
        val s = 16_000L; val b = Breaths(0); repeat(200) { assertNull(b.step(0.9f)) }; assertTrue(b.speaking); val from = b.start; val to = b.at
        // Somebody is still speaking; the last word was a second ago; there has been none at all, for long or only just now.
        assertEquals(-1, Breaths.end(from, to, to - s / 2, true)); assertEquals(to - s + s / 4, Breaths.end(from, to, to - s, true)); assertEquals(to - s * 7 / 10, Breaths.end(from, to, -1, true)); assertEquals(-1, Breaths.end(to - s * 2, to, -1, true))
        // Where it has been quiet so far, a second without a word is only a slow speaker, and two are not.
        assertEquals(-1, Breaths.end(from, to, to - s, false)); assertEquals(to - 2 * s + s / 4, Breaths.end(from, to, to - 2 * s, false))
        // It is cut there, once, and what follows is a stretch of its own.
        val end = Breaths.end(from, to, to - s, true); assertTrue(b.cut(from, end)); assertTrue(!b.cut(from, end)); assertTrue(b.speaking); assertEquals(end, b.start)
        var next: Breaths.Stretch? = null; var n = 0; while (next == null && n++ < 40) next = b.step(0f); assertEquals(end, next!!.from)
        // A pause that came first has ended it already.
        assertTrue(!b.cut(end, b.at))
    }
    @Test fun `it can begin in the past and jump ahead`() {
        val b = Breaths(48_000); b.step(0f); b.skip(160_000); val all = run(b, 0.1f to 0f, 0.5f to 0.9f, 0.6f to 0f); assertEquals(1, all.size); assertTrue(all[0].from >= 160_000)
    }
}

class ScriptTest {
    @Test fun `what was heard looks like something a person wrote`() {
        assertEquals("Tell mom I'm late and I will call", dolls.voice.Script.tidy("  TELL MOM I'M LATE  AND I WILL CALL <UNK>")); assertEquals("", dolls.voice.Script.tidy("<NOISE>"))
    }
    @Test fun `sounds that people make while they think are no words`() {
        for ((a, b) in listOf("UM TURN ON THE UH TORCH" to "Turn on the torch", "UM" to "", "HMM" to "", "UHH UMM" to "", "UH HUH" to "Uh huh", "UH-HUH" to "Uh-huh", "UH UH" to "Uh uh", "MHM" to "Mhm", "THE HUMMER SONG" to "The hummer song", "CALL UMA" to "Call uma", "PLAY MMMBOP" to "Play mmmbop", "ER DIAGRAM" to "Er diagram")) assertEquals(b, dolls.voice.Script.tidy(a), a)
    }
    @Test fun `knows when each word was said`() {
        val l = dolls.voice.Script.line(arrayOf(" CA", "PE", " HOME", " UM", " TURN", " ON", " THE", " LI", "GHT", "<unk>"), floatArrayOf(0.1f, 0.2f, 0.4f, 0.9f, 1.2f, 1.5f, 1.6f, 1.8f, 1.9f, 2.2f))
        assertEquals("Cape home turn on the light", l.text); assertEquals("turn on the light", l.since(0.8f)); assertEquals("Cape home turn on the light", l.since(0f)); assertEquals("light", l.since(1.7f)); assertEquals("", l.since(2.0f))
        // The pieces of some models carry the sign for a space themselves.
        assertEquals("Hey pom", dolls.voice.Script.line(arrayOf("▁HEY", "▁P", "OM"), floatArrayOf(0f, 0.3f, 0.4f)).text)
        // Without any times all of it is kept.
        assertEquals("Open maps", dolls.voice.Script.line(arrayOf(" OPEN", " MAPS"), FloatArray(0)).since(5f)); assertEquals("", dolls.voice.Script.line(emptyArray(), FloatArray(0)).text); assertEquals("", dolls.voice.Script.line(arrayOf(" UM"), floatArrayOf(0.2f)).since(0f))
    }
    @Test fun `knows when the first and the last word were said`() {
        val l = Script.line(arrayOf("▁UM", "▁O", "PEN", "▁CAME", "RA", "▁UH"), floatArrayOf(0.1f, 0.5f, 0.6f, 1.0f, 1.3f, 2.4f)); assertEquals("Open camera", l.text); assertEquals(0.5f, l.first); assertEquals(1.3f, l.last)
        assertEquals(-1f, Script.line(arrayOf("▁UM"), floatArrayOf(0.1f)).last); assertEquals(-1f, Script.Line("Open camera").last)
    }
    @Test fun `little words out of a rattle are no command, but answers are`() {
        for (t in listOf("Oh", "So", "The", "Oh so", "And the", "Oh, the")) assertTrue(Script.slip(t), t)
        for (t in listOf("Yes", "No", "Stop", "Go", "Go back", "OK", "Yeah", "The first one", "So open the camera", "Theatre", "Android", "")) assertTrue(!Script.slip(t), t)
    }
    @Test fun `what a doll mumbled itself is taken out, and in doubt the brain gets every way to read it`() {
        fun Script.Line.all(own: (Float) -> Boolean, tone: (Float) -> Boolean = { false }) = ways(own, tone).map { it.text }
        val l = Script.line(arrayOf("▁SO", "▁O", "PEN", "▁THE", "▁CAME", "RA"), floatArrayOf(0.2f, 1.5f, 1.6f, 1.8f, 2.0f, 2.3f)); assertEquals("So open the camera", l.text)
        assertEquals(listOf("Open the camera", "So open the camera"), l.all({ it < 1f })); assertEquals(listOf(l.text), l.all({ false }))
        val w = l.ways({ it < 1f })[0]; assertEquals(1.5f, w.first); assertEquals(2.3f, w.last); assertEquals("the camera", w.since(1.7f))
        // Even somebody who has not waited for the end of a mumble gets what they asked for.
        assertEquals("Open the camera", l.all({ true })[0]); assertEquals(listOf("Open camera"), Script.Line("Open camera").all({ true }))
        // The first word of a question may have been taken for the end of the mumble.
        val q = Script.line(arrayOf("▁WHO", "A", "▁IS", "▁IT", "▁GOING", "▁TO", "▁RAIN"), floatArrayOf(0f, 0.1f, 0.9f, 1.1f, 1.3f, 1.5f, 1.7f)); assertEquals(listOf("It going to rain", "Is it going to rain", "Whoa is it going to rain"), q.all({ it < 1f }))
        val m = Script.line(arrayOf("▁SO", "▁THIRD", "▁MY", "▁MOM"), floatArrayOf(0.2f, 0.6f, 1.5f, 1.8f)); assertEquals("My mom", m.all({ it < 1f })[0]); assertEquals(emptyList(), m.all({ true }))
        // A signal tone is always the same little word. Everything else at that moment was said by somebody.
        val t = Script.line(arrayOf("▁SO", "▁YES"), floatArrayOf(0.1f, 0.4f)); assertEquals(listOf("Yes", "So yes"), t.all({ false }, { it < 0.6f })); assertEquals(listOf("So yes"), t.all({ false }, { false }))
        assertEquals(emptyList(), Script.line(arrayOf("▁SO"), floatArrayOf(0.1f)).all({ false }, { true })); assertEquals(listOf("Yes"), Script.line(arrayOf("▁YES"), floatArrayOf(0.1f)).all({ false }, { true }))
        val g = Script.line(arrayOf("▁GREAT", "▁ADD", "▁MILK"), floatArrayOf(0.1f, 0.6f, 0.9f)); assertEquals("Add milk", g.all({ false }, { it < 0.5f })[0])
        // Never cut any further than to a question or an order: "cute the phone" is not about calling somebody.
        assertEquals(listOf("Cute the phone"), Script.line(arrayOf("▁CUTE", "▁THE", "▁PHONE"), floatArrayOf(0.1f, 0.3f, 0.5f)).all({ false }, { true })); assertEquals("What's the time", Script.line(arrayOf("▁WISH", "▁WHAT'S", "▁THE", "▁TIME"), floatArrayOf(0.1f, 0.4f, 0.8f, 1f)).all({ false }, { it < 0.5f })[0])
        assertEquals("What's the weather like today", Script.tidy("WHAT'S THE WEATHER LIKE TO-DAY"))
    }
    @Test fun `somebody who says yes as soon as a doll has asked is heard`() {
        fun Script.Line.all(end: Float, asked: Boolean = false) = ways({ it < 1f }, end = end) { asked && Brain.replies(it) }.map { it.text }
        val yes = Script.line(arrayOf("▁YES"), floatArrayOf(0f)); val so = Script.line(arrayOf("▁SO", "▁YES"), floatArrayOf(0f, 0.8f)); val no = Script.line(arrayOf("▁OH", "▁NO", "▁THANKS"), floatArrayOf(0f, 0.6f, 0.8f))
        // Nobody but the doll: the voice is over when the doll is.
        assertEquals(emptyList(), yes.all(0.9f)); assertEquals(emptyList(), yes.all(0.9f, true)); assertEquals(emptyList(), so.all(0.9f)); assertEquals(emptyList(), so.all(-1f))
        // The voice goes on when the doll is silent already, so somebody else had the last word.
        assertEquals(listOf("Yes"), yes.all(1.2f)); assertEquals(listOf("Yes", "So yes"), so.all(1.2f)); assertTrue("No thanks" in no.all(1.4f))
        // In the middle of the question.
        assertEquals("Yes", so.all(0.9f, true)[0]); assertEquals("No thanks", no.all(0.9f, true)[0])
    }
    @Test fun `an order is never taken for a mumble, and a mumble never for an order`() {
        for (t in listOf("Stop", "So stop it", "Never mind", "Be quiet", "Go back", "Open the camera", "So open YouTube", "Send hello to mom", "Call mom", "Text Sam I am late", "Pause", "Set an alarm for seven", "Turn on the torch", "Play some music", "Scroll down")) assertTrue(Script.order(t.split(' ')) >= 0, t)
        assertEquals(1, Script.order("So open the camera".split(' ')))
        // This is what the scribe has really written down for the sounds of our dolls.
        for (t in listOf("So", "Ah", "Who", "Oh", "I", "True", "Hey", "But", "How", "Hello", "Oops", "Ooh", "Why", "X", "The", "Seven", "Set", "Two", "Right", "Shoo", "Move", "Whoop", "Yes", "What", "Long", "Through the", "Fifth", "Sure", "Third", "First", "Flip", "Set up and", "Set of moves", "Seven moved", "So approved",
            "Send and ooh", "So that move", "So they won't", "So for a long long", "Close", "Room", "Senators", "Favorites", "Question", "Set of since", "So thanks", "That oops", "Yeah and", "So that's")) assertEquals(-1, Script.order(t.split(' ')), t)
    }
    @Test fun `hints are plain words, the first ones first`() {
        assertEquals("SARA KHAN/WHATSAPP/MUMMY/OK'S", dolls.voice.Script.hints(sequenceOf("Sara Khan", "WhatsApp", "Mummy ❤️", "9:41", "X", "Room 101", "sara khan", "Ok’s", "This is a whole long sentence on a button")))
        assertEquals(2, dolls.voice.Script.hints(sequenceOf("Anna", "Berta", "Carla"), 2).split('/').size)
    }
}
