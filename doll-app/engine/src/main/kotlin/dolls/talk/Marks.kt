package dolls.talk

/** How a piece of a line moves on screen. */
enum class Move { PLAIN, POP, WAVE, SHAKE, WHISPER }

/** One stretch of text with its movement. [beat] holds the typing for a moment before it. */
class Bit(val text: String, val move: Move, val beat: Boolean)

/**
 * Lines carry light stage directions: `*pop*`, `~wavy~`, `^shaky^`, `_whispered_`, and `|` for a beat.
 */
object Marks {
    private val signs = mapOf('*' to Move.POP, '~' to Move.WAVE, '^' to Move.SHAKE, '_' to Move.WHISPER)

    fun read(line: String): List<Bit> {
        val out = ArrayList<Bit>(); val run = StringBuilder(); var move = Move.PLAIN; var beat = false
        fun flush() { if (run.isNotEmpty()) { out += Bit(run.toString(), move, beat); run.clear(); beat = false } }
        for (c in line) {
            val m = signs[c]
            if (c == '|') { flush(); beat = true } else if (m != null) { flush(); move = if (move == m) Move.PLAIN else m } else run.append(c)
        }
        flush(); return out
    }

    fun plain(line: String) = read(line).joinToString("") { it.text }.trim()
    fun words(line: String) = plain(line).split(' ').count { it.isNotEmpty() }
}
