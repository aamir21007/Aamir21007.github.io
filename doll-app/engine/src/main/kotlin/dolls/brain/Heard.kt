package dolls.brain

/**
 * Collects what somebody says until they are really done. Speech recognisers call it a day at the first pause. For a
 * doll a pause is only a breath ("¦"), and what has been said so far decides how long it is worth waiting for more.
 */
class Heard(/** One second of quiet always means "that was it", whatever has been said. */ private val brisk: Boolean = false, private val sense: (String) -> Sense = { Sense.WORDS }) {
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
    /** One stretch of speech is over, and this is what it was. Blank guesses: it was nothing, whatever it sounded like halfway. No guesses at all: nobody knows. */
    fun segment(guesses: List<String>, now: Long) { val g = guesses.map(::own).filter { it.isNotBlank() }.distinct(); if (g.isEmpty()) { if (guesses.isEmpty()) keep() else loose = ""; return }; if (loose.isBlank()) last = now; parts += g; loose = "" }
    /** The recogniser has given up in the middle of a stretch: what it had so far counts. */
    fun keep() { if (loose.isNotBlank()) parts += listOf(loose); loose = "" }
    /** How loud it is, from 0 to 1. Somebody who is speaking is not finished, even if the words lag behind. */
    fun level(value: Float, now: Long) { hush = minOf(value, hush * 0.985f + value * 0.015f); if (value > hush + 0.30f) loud = now }
    /** Somebody who can tell a voice from noise says that a voice was there until [until]. From then on nothing else counts: a fan or a street is no reason to go on waiting. */
    fun voice(until: Long) { voice = maxOf(voice, until) }
    /** What sounded like a voice after [since] was none: there were no words in it. */
    fun hushed(since: Long) { if (voice > since) voice = since }
    private var voice = 0L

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
        val t = text.lowercase().trim().trimEnd('.', ',', '!', '?', ' '); if (OVER.containsMatchIn(t)) return 400
        if (brisk) return SECOND
        if (JOINED.containsMatchIn(t)) return LONG
        return when (sense(guesses.firstOrNull() ?: t)) { Sense.WHOLE -> SECOND; Sense.TEXT -> 1700; Sense.OPEN -> LONG; Sense.WORDS -> if (HANGING.containsMatchIn(t)) LONG else 1900 }
    }
    /** How long nothing has been heard. */
    fun quiet(now: Long) = now - (if (voice > 0) voice else maxOf(last, minOf(loud, last + 2500)))
    /** Everything has been said. */
    fun over(now: Long) = !empty && quiet(now).let { it >= 400 && it >= patience() }

    companion object {
        private const val LONG = 3000L; private const val SECOND = 1000L
        /** Nobody stops here: something is about to follow. */
        private val JOINED = Regex("(?:^| )(?:and|then|and then|after that|also|but|because|while|aur|phir|fir|uske baad|iske baad|lekin|kyunki|और|फिर|उसके बाद|लेकिन)$")
        private val HANGING = Regex("(?:^| )(?:to|that|the|a|an|my|your|for|with|from|about|or|if|so|first|please|um|uh|hmm|ki|ko|ke|ka|mein|par|agar|ya|pehle|matlab|कि|को|के|का|में|पर|अगर|या|पहले)$")
        /** "… that's all": no need to wait. */
        private val OVER = Regex("(?:^| )(?:thats all|that's all|thats it|that's it|bas itna hi|bas itna|बस इतना ही|बस इतना)$")
        /** The closing words are for the listener only. */
        fun trimmed(text: String) = text.replace(Regex("(?i)[ ,¦]+(?:that'?s (?:all|it)|bas itna(?: hi)?|बस इतना(?: ही)?)[.! ]*$"), "")
    }
}
