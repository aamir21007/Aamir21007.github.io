package dolls.voice

import dolls.brain.Hindi

/** Between the dolls' own writer of speech and everybody else: it writes in capitals, and it takes hints. */
object Script {
    private val MARK = Regex("<[^>]*>"); private val GAP = Regex("\\s+"); private val ME = Regex("\\bi\\b")
    /** Sounds people make while they think. A fan makes them too, as far as a recogniser is concerned. "Uh-huh" is an answer, though. */
    private val HUM = Regex("(?i)(?<![\\w'-])(?:um+|uhm+|erm|hm+|mm+|uh+(?![ -]*(?:huh|uh)\\b)(?<!(?:uh|huh)[ -]{0,3}uh{1,4}))(?![\\w'-])")
    /** "OPEN MY CAMERA" as people write it. */
    fun tidy(text: String): String = text.replace(MARK, " ").replace(HUM, " ").replace(GAP, " ").trim().lowercase().replace(ME, "I").replace(OLD, "to$1").replaceFirstChar { it.uppercase() }
    /** It has learned from old books: "to-day", "to-morrow". */
    private val OLD = Regex("\\bto-(day|morrow|night)\\b")

    /**
     * Where in [words] an order begins, or -1. That is what a doll's own sounds never look like: to a scribe a mumble is
     * "so", "who", "seven" or "true", a signal tone is always the same little word, and of eight hundred sounds none was an order.
     */
    fun order(words: List<String>): Int {
        val w = words.map { it.lowercase().trim('.', ',', '!', '?') }
        return w.indices.firstOrNull { i -> w[i] in ALONE || w.getOrNull(i + 1).let { it != null && w[i] + " " + it in PAIRS } || w[i] in VERBS && (i + 1 until w.size).any { w[it].length > 2 && w[it] !in FILL } } ?: -1
    }
    private val ALONE = "stop cancel quiet enough pause resume continue next back skip scroll".split(' ').toSet()
    private val PAIRS = setOf("shut up", "never mind", "go back", "go home", "go to", "go up", "go down", "set alarm", "set timer", "set an", "set the", "set my", "set volume", "set brightness")
    private val VERBS = "open close launch call send text message whatsapp reply ask tell play watch tap click press select type write add search google look find scroll swipe turn switch start mute unmute increase decrease raise lower take record show read make put remind lock unlock".split(' ').toSet()
    private val FILL = "and the this that ooh ohh oops who how why for but huh hey you her him out off too two through".split(' ').toSet()
    /** With these a question begins. */
    private val ASKING = "what what's whats how how's when where who's which is are will can could do does did".split(' ').toSet()
    /** What the signal tones are written down as. */
    private val TONES = "so hey why right wish fresh wow question oh ooh who what".split(' ').toSet()

    /** Little words that a scribe makes out in a hum or a rattle. Nobody says only that. */
    fun slip(text: String) = SLIP.matches(text)
    private val SLIP = Regex("(?i)(?:(?:oh|ah|o|so|the|a|and|i|it|is|in|to|of|but|you|that|or|he|she|we|they|was|be|for|on|at|as)(?:[ .,!?]+|$))+")

    /** What was written down, and how many seconds after the beginning each of its words was heard, if that is known. */
    class Line(val text: String, private val at: FloatArray = FloatArray(0), /** When the last of its words was heard; -1 if nobody knows. */ val last: Float = -1f) {
        /** When the first one was heard. */
        val first get() = at.firstOrNull() ?: 0f
        /** Only the words from that moment on, or all of them if nobody knows. */
        fun since(second: Float): String { val w = text.split(' '); if (at.size != w.size) return text; val n = at.indexOfFirst { it >= second }; return if (n < 0) "" else w.drop(n).joinToString(" ") }
        private fun from(n: Int): Line = if (n == 0) this else Line(text.split(' ').drop(n).joinToString(" ").replaceFirstChar { it.uppercase() }, at.copyOfRange(n, at.size), last)
        /**
         * What somebody may have said, the likeliest first, if a doll could be heard at the same time: [own] holds for
         * every moment at which one was mumbling, [tone] for the signal tones. Their sounds look like a little word or
         * two at the beginning. Where the first real word comes after that, only the meaning can tell, and that is up to
         * the brain. Empty: this was nobody but a doll.
         *
         * Whoever says "yes" as soon as a doll has asked is written down as if it had been said by the doll. But then the
         * voice goes on until [end], when the doll is silent already. And if an answer is being waited for, [reply] knows
         * what one looks like.
         */
        fun ways(own: (Float) -> Boolean, tone: (Float) -> Boolean = { false }, end: Float = -1f, reply: (String) -> Boolean = { false }): List<Line> {
            val w = text.split(' '); if (text.isBlank() || at.size != w.size) return listOf(this)
            fun doll(t: Float) = own(t) || tone(t)
            fun mine(i: Int) = own(at[i]) || w[i].lowercase() in TONES && tone(at[i])
            val lead = w.indices.firstOrNull { !doll(at[it]) } ?: w.size; if (lead == 0) return listOf(this)
            // A mumble can sound like "yes". It never sounds like something and then "yes".
            val o = order(w); val r = (1 until w.size).firstOrNull { reply(w.drop(it).joinToString(" ")) } ?: -1
            val sure = w.indices.firstOrNull { !mine(it) } ?: w.size; if (o < 0 && r < 0 && sure == w.size && (end < 0 || doll(end))) return emptyList()
            val cuts = LinkedHashSet<Int>(); if (o in 0..lead) cuts += o; if (r > 0) cuts += r; cuts += sure; for (n in 1..3) { cuts += sure - n; if (w.getOrNull(sure + n)?.lowercase() in ASKING) cuts += sure + n }
            return (cuts.filter { it in 1..minOf(lead, w.size - 1) || it == 0 && it == o }.take(5) + 0).distinct().map(::from)
        }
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
