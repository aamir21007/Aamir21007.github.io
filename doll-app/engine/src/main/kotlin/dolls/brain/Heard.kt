package dolls.brain

/**
 * Collects what somebody says until they are really done. Speech recognisers call it a day at the first pause. For a
 * doll a pause is only a breath ("¦"), and what has been said so far decides how long it is worth waiting for more.
 */
class Heard(private val sense: (String) -> Sense = { Sense.WORDS }) {
    enum class Sense {
        /** A whole command. */
        WHOLE,
        /** Somebody's own words, which may go on: a message, a note, a question. */
        TEXT,
        /** Something is clearly still missing. */
        OPEN,
        /** Nothing that makes sense yet. */
        WORDS,
    }

    /** Finished stretches of speech with all guesses at them, best first. */
    private val parts = ArrayList<List<String>>()
    private var loose = ""
    private var last = 0L; private var loud = 0L; private var hush = 1f
    val empty get() = parts.isEmpty() && loose.isBlank()
    /** The words of right now are not certain yet: a recogniser can still make them better. */
    val open get() = loose.isNotBlank()

    /** The next guess at what is being said right now. */
    fun partial(text: String, now: Long) { val t = own(text); if (t.isBlank() || t == loose) return; loose = t; last = now }
    /** One stretch of speech is over, and this is what it was. */
    fun segment(guesses: List<String>, now: Long) { val g = guesses.map(::own).filter { it.isNotBlank() }.distinct(); if (g.isEmpty()) { keep(); return }; if (loose.isBlank()) last = now; parts += g; loose = "" }
    /** The recogniser has given up in the middle of a stretch: what it had so far counts. */
    fun keep() { if (loose.isNotBlank()) parts += listOf(loose); loose = "" }
    /** How loud it is, from 0 to 1. Somebody who is speaking is not finished, even if the words lag behind. */
    fun level(value: Float, now: Long) { hush = minOf(value, hush * 0.985f + value * 0.015f); if (value > hush + 0.30f) loud = now }

    /** Some recognisers begin every stretch with everything that was said before. */
    private fun own(text: String): String { val t = text.trim(); val before = parts.joinToString(" ") { it[0] }; return if (before.length > 3 && t.length > before.length && t.startsWith(before, true) && t[before.length] == ' ') t.substring(before.length).trim() else t }

    /** What has been said so far, for reading. */
    val text get() = (parts.map { it[0] } + loose).filter { it.isNotBlank() }.joinToString(" ")
    /** All of it for the brain, with a "¦" wherever there was a pause; the likeliest first. */
    val guesses: List<String> get() {
        val all = parts + (if (loose.isBlank()) emptyList() else listOf(listOf(loose))); if (all.isEmpty()) return emptyList(); val best = all.map { it[0] }; val out = LinkedHashSet<String>(); out += best.joinToString(" ¦ ")
        for (n in 1..4) for (i in all.indices) all[i].getOrNull(n)?.let { g -> out += best.toMutableList().also { it[i] = g }.joinToString(" ¦ ") }
        return out.take(6)
    }

    /** How long it may be quiet after these words before they count as finished, in milliseconds. */
    fun patience(): Long {
        val t = text.lowercase().trim().trimEnd('.', ',', '!', '?', ' '); if (JOINED.containsMatchIn(t)) return LONG
        if (OVER.containsMatchIn(t)) return 500
        return when (sense(guesses.firstOrNull() ?: t)) { Sense.WHOLE -> 1500; Sense.TEXT -> 2300; Sense.OPEN -> LONG; Sense.WORDS -> if (HANGING.containsMatchIn(t)) LONG else 2600 }
    }
    /** How long nothing has been heard. */
    fun quiet(now: Long) = now - maxOf(last, minOf(loud, last + 5000))
    /** Everything has been said. */
    fun over(now: Long) = !empty && quiet(now).let { it > 480 && it > patience() }

    companion object {
        private const val LONG = 3900L
        /** Nobody stops here: something is about to follow. */
        private val JOINED = Regex("(?:^| )(?:and|then|and then|after that|also|but|because|while|aur|phir|fir|uske baad|iske baad|lekin|kyunki|और|फिर|उसके बाद|लेकिन)$")
        private val HANGING = Regex("(?:^| )(?:to|that|the|a|an|my|your|for|with|from|about|or|if|so|first|please|um|uh|hmm|ki|ko|ke|ka|mein|par|agar|ya|pehle|matlab|कि|को|के|का|में|पर|अगर|या|पहले)$")
        /** "… that's all": no need to wait. */
        private val OVER = Regex("(?:^| )(?:thats all|that's all|thats it|that's it|bas itna hi|bas itna|बस इतना ही|बस इतना)$")
        /** The closing words are for the listener only. */
        fun trimmed(text: String) = text.replace(Regex("(?i)[ ,¦]+(?:that'?s (?:all|it)|bas itna(?: hi)?|बस इतना(?: ही)?)[.! ]*$"), "")
    }
}
