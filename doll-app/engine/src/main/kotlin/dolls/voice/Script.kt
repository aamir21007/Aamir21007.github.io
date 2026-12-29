package dolls.voice

import dolls.brain.Hindi

/** Between the dolls' own writer of speech and everybody else: it writes in capitals, and it takes hints. */
object Script {
    private val MARK = Regex("<[^>]*>"); private val GAP = Regex("\\s+"); private val ME = Regex("\\bi\\b")
    /** Sounds people make while they think. A fan makes them too, as far as a recogniser is concerned. "Uh-huh" is an answer, though. */
    private val HUM = Regex("(?i)(?<![\\w'-])(?:um+|uhm+|erm|hm+|mm+|uh+(?![ -]*(?:huh|uh)\\b)(?<!(?:uh|huh)[ -]{0,3}uh{1,4}))(?![\\w'-])")
    /** "OPEN MY CAMERA" as people write it. */
    fun tidy(text: String): String = text.replace(MARK, " ").replace(HUM, " ").replace(GAP, " ").trim().lowercase().replace(ME, "I").replaceFirstChar { it.uppercase() }

    /** Little words that a scribe makes out in a hum or a rattle. Nobody says only that. */
    fun slip(text: String) = SLIP.matches(text)
    private val SLIP = Regex("(?i)(?:(?:oh|ah|o|so|the|a|and|i|it|is|in|to|of|but|you|that|or|he|she|we|they|was|be|for|on|at|as)(?:[ .,!?]+|$))+")

    /** What was written down, and how many seconds after the beginning each of its words was heard, if that is known. */
    class Line(val text: String, private val at: FloatArray = FloatArray(0), /** When the last of its words was heard; -1 if nobody knows. */ val last: Float = -1f) {
        /** When the first one was heard. */
        val first get() = at.firstOrNull() ?: 0f
        /** Only the words from that moment on, or all of them if nobody knows. */
        fun since(second: Float): String { val w = text.split(' '); if (at.size != w.size) return text; val n = at.indexOfFirst { it >= second }; return if (n < 0) "" else w.drop(n).joinToString(" ") }
    }
    /** Puts the [pieces] a recogniser writes in together again. A new word begins with a space. */
    fun line(pieces: Array<String>, times: FloatArray): Line {
        val raw = StringBuilder(); val starts = ArrayList<Pair<Int, Float>>(); val all = ArrayList<Pair<Int, Float>>()
        for ((i, p) in pieces.withIndex()) { val x = p.replace('▁', ' '); val t = times.getOrElse(i) { 0f }; if (raw.isEmpty() || x.startsWith(' ')) { raw.append(' '); starts += raw.length to t; all += starts.last(); raw.append(x.trimStart()) } else { all += raw.length to t; raw.append(x) } }
        // What does not count is blanked out, so that every other word stays in its place.
        val blank = { m: MatchResult -> " ".repeat(m.value.length) }; val words = WORD.findAll(raw.toString().replace(MARK, blank).replace(HUM, blank)).toList()
        if (words.isEmpty() || times.size < pieces.size) return Line(tidy(words.joinToString(" ") { it.value }))
        return Line(tidy(words.joinToString(" ") { it.value }), FloatArray(words.size) { n -> starts.last { it.first <= words[n].range.first }.second }, all.last { it.first <= words.last().range.last }.second)
    }
    private val WORD = Regex("\\S+")

    /**
     * Words that are likely right now, for example names and what stands on the buttons, so that "Sara" is not heard as
     * "Sarah" or "sorry". The first ones matter most; after [most] there are no more.
     */
    fun hints(all: Sequence<String>, most: Int = 120): String {
        val out = LinkedHashSet<String>()
        for (h in all) {
            if (out.size >= most) break
            if (h.length > 48 || h.any { it.isDigit() }) continue
            val plain = Hindi.roman(h).uppercase().replace('’', '\'').map { if (it in 'A'..'Z' || it == '\'') it else ' ' }.joinToString("").replace(GAP, " ").trim()
            if (plain.count { it != ' ' } >= 3 && plain.count { it == ' ' } < 4 && plain.split(' ').none { it.length > 14 }) out += plain
        }
        return out.joinToString("/")
    }
}
