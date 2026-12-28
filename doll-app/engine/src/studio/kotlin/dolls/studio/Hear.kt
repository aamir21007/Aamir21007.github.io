package dolls.studio

import dolls.mind.Sound
import dolls.motion.Souls
import dolls.voice.Mumble
import dolls.voice.Wave
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes sample sounds as WAV files. */
fun hear(dir: String) {
    File(dir).mkdirs()
    fun put(name: String, w: Wave) {
        val b = ByteBuffer.allocate(44 + w.pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + w.pcm.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(Wave.RATE).putInt(Wave.RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(w.pcm.size * 2)
        for (s in w.pcm) b.putShort(s)
        File(dir, "$name.wav").writeBytes(b.array())
    }
    for (id in dolls.art.Cast.all.map { it.id }) { put("chat_$id", Mumble.make(Sound.CHAT, Souls.of(id), 3, 8)); put("ask_$id", Mumble.make(Sound.CHAT, Souls.of(id), 4, 5, question = true)) }
    for (s in Sound.entries) put("s_${s.name.lowercase()}", Mumble.make(s, Souls.of("pom"), 7))
    val t = System.nanoTime(); repeat(50) { Mumble.make(Sound.CHAT, Souls.of("quip"), it.toLong(), 9) }; println("average ${(System.nanoTime() - t) / 50_000_000f} ms")
}
