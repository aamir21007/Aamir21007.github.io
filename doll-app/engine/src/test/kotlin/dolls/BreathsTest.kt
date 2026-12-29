package dolls

import dolls.voice.Breaths
import kotlin.test.Test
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
    @Test fun `hints are plain words, the first ones first`() {
        assertEquals("SARA KHAN/WHATSAPP/MUMMY/OK'S", dolls.voice.Script.hints(sequenceOf("Sara Khan", "WhatsApp", "Mummy ❤️", "9:41", "X", "Room 101", "sara khan", "Ok’s", "This is a whole long sentence on a button")))
        assertEquals(2, dolls.voice.Script.hints(sequenceOf("Anna", "Berta", "Carla"), 2).split('/').size)
    }
}
