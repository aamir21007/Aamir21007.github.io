package dolls

import dolls.art.Cast
import dolls.mind.Sound
import dolls.motion.Souls
import dolls.voice.Mumble
import dolls.voice.Wave
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class VoiceTest {
    private fun level(w: Wave): Float { var e = 0.0; for (s in w.pcm) e += (s / 32768.0) * (s / 32768.0); return sqrt(e / w.pcm.size).toFloat() }

    @Test fun `every sound of every doll is clean and evenly loud`() {
        for (m in Cast.all) for (s in Sound.entries) for (seed in 1L..3L) {
            val w = Mumble.make(s, Souls.of(m.id), seed, words = 4 + seed.toInt() * 3, question = seed == 2L, shift = (seed - 2) * 4f)
            val note = "${m.id} $s"
            assertTrue(w.seconds in 0.08f..3.2f, "$note lasts ${w.seconds}")
            assertTrue(level(w) in 0.02f..0.22f, "$note level ${level(w)}")
            assertTrue(w.pcm.maxOf { abs(it.toInt()) } < 32300, "$note clips")
            assertTrue(abs(w.pcm.first().toInt()) < 300 && abs(w.pcm.last().toInt()) < 300, "$note clicks at the ends")
            assertTrue(w.mouth.all { it in 0f..1f } && w.mouth.max() > 0.2f, "$note mouth")
        }
    }

    @Test fun `no two mumbles are the same and dolls sound different`() {
        val a = Mumble.make(Sound.CHAT, Souls.of("pom"), 1).pcm; val b = Mumble.make(Sound.CHAT, Souls.of("pom"), 2).pcm; val c = Mumble.make(Sound.CHAT, Souls.of("boba"), 1).pcm
        assertNotEquals(a.contentHashCode(), b.contentHashCode()); assertNotEquals(a.contentHashCode(), c.contentHashCode())
        assertTrue(a.contentEquals(Mumble.make(Sound.CHAT, Souls.of("pom"), 1).pcm), "same seed, same sound")
    }

    @Test fun `longer lines take longer to mumble`() {
        fun long(words: Int) = (1L..12L).map { Mumble.make(Sound.CHAT, Souls.of("miso"), it, words).seconds }.average()
        assertTrue(long(12) > long(3) * 1.6)
    }
}
