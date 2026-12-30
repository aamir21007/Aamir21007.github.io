package dolls.voice

import dolls.talk.Marks

/** Reading aloud: turns a line of text into the sounds the speaking voice is made of, a few words at a time. */
class Reading(private val sounds: Sounds) {

    /** One list of sounds for every stretch that is spoken in one breath. */
    fun aloud(text: String): List<List<String>> = breaths(words(text)).map { b ->
        val out = StringBuilder()
        for ((i, w) in b.withIndex()) { if (w in PAUSES) { out.append(w); continue }; if (i > 0) out.append(' '); out.append(sound(w)) }
        if (out.isNotEmpty() && out.last().toString() !in PAUSES) out.append('.')
        out.toString().replace("ᵻ", "ɪ").codePoints().toArray().map { String(Character.toChars(it)) }
    }.filter { it.size > 1 }

    /** What will be spoken, written out in full. For the tests, and to see how long it takes. */
    fun words(text: String): List<String> {
        var s = " " + Marks.plain(text).replace('’', '\'').replace('‘', '\'').replace("|", " ").replace(Regex("https?://\\S+|www\\.\\S+"), " a link ") + " "
        s = s.replace(Regex("([\\d.,]+) ?°(?: ?([CF])\\b)?"), "$1 degrees").replace(Regex("(\\d) ?%"), "$1 percent").replace("&", " and ").replace(Regex(" [–—] "), ", ").replace("…", "... ")
        for ((sign, name) in MONEY) s = s.replace(Regex("${Regex.escape(sign)} ?([\\d.,]*\\d)")) { m -> "${full(m.groupValues[1])} ${if (m.groupValues[1] == "1") name.removeSuffix("s") else name}" }
        s = s.replace(Regex("(?<=\\d) ?(km/h|kmh)\\b"), " kilometers an hour").replace(Regex("(?<=\\d) ?mph\\b"), " miles an hour").replace(Regex("(?<=\\d) ?(km|kg|cm|mm|GB|MB)\\b")) { " " + UNITS.getValue(it.groupValues[1]) }
        s = s.replace(Regex("(?<=\\d) ?[×*x] ?(?=\\d)"), " times ").replace(Regex("(?<=[\\d)]) ?÷ ?(?=\\d)"), " divided by ").replace(Regex("(?<=[\\d)]) ?\\+ ?(?=\\d)"), " plus ").replace(Regex("(?<=[\\d)]) [-−] ?(?=\\d)"), " minus ").replace(Regex(" ?= ?"), " is ").replace(Regex("(?<= )[-−](?=\\d)"), "minus ")
        s = s.replace(Regex("\\b(\\d{1,2}):(\\d{2})(?: ?([AaPp])\\.?[Mm]\\b\\.?)?")) { m -> clock(m.groupValues[1].toInt(), m.groupValues[2].toInt()) + (if (m.groupValues[3].isEmpty()) "" else " ${m.groupValues[3].uppercase()} M") }.replace(Regex("(?<=\\d) ?([AaPp])\\.?[Mm]\\b\\.?")) { " ${it.groupValues[1].uppercase()} M" }
        s = s.replace(Regex("\\b(\\d+)(st|nd|rd|th)\\b")) { ordinal(it.groupValues[1].toLong()) }.replace(Regex("\\b\\d{1,3}(?:,\\d{2,3})+(?:\\.\\d+)?")) { full(it.value) }
        // A thing that is counted is no year: "1500 steps".
        s = s.replace(Regex("\\b(\\d{4})(?= (?:rupees|dollars|euros|pounds|yen|kilometers|kilos|miles|meters|percent|degrees|steps|people|times|minutes|hours|gigabytes|megabytes|points|words)\\b)")) { count(it.value.toLong()) }
        s = s.replace(Regex("\\+?\\d[\\d ]{6,}\\d")) { m -> m.value.filter(Char::isDigit).map { count(it.digitToInt().toLong()) }.joinToString(" ") }.replace(Regex("\\d+(?:\\.\\d+)?")) { number(it.value) }
        val out = ArrayList<String>()
        for (raw in s.split(Regex("\\s+"))) {
            // Punctuation stands on its own; hyphens and slashes fall apart into words.
            for (p in Regex("[\\p{L}][\\p{L}\\p{M}']*|\\.\\.\\.|[.,!?;:]").findAll(raw).map { it.value }) {
                if (p == "...") { if (out.isNotEmpty() && out.last() !in PAUSES) out += "…" } else if (p in PAUSES || p == ":") { if (out.isNotEmpty() && out.last() !in PAUSES) out += if (p == ":") "," else p }
                else { val w = p.trim('\''); if (w.length in 2..4 && w.all { it in 'A'..'Z' } && w.lowercase() !in SAID && (w.length < 4 || sounds.listed(w) == null)) out += w.map { it.toString() } else if (w.isNotEmpty()) out += w }
            }
        }
        return out
    }

    private fun sound(w: String): String = SPECIAL[w.lowercase()] ?: (if (w.length == 1 && w[0] in 'A'..'Z' && w != "A" && w != "I") LETTERS[w[0]] else null) ?: sounds.listed(w) ?: whose(w) ?: sounds.ipa(dolls.brain.Hindi.roman(w))
    /** "Miso's", "friends'": the word itself is known, only the end is new. */
    private fun whose(w: String): String? { val l = w.lowercase(); val s = if (l.endsWith("'s")) l.dropLast(2) else if (l.length > 3 && l.endsWith("s") && sounds.listed(l.dropLast(1)) != null) l.dropLast(1) else return null; return (SPECIAL[s] ?: sounds.ipa(s)) + if (s.last() in "sxz" || s.endsWith("sh") || s.endsWith("ch")) "ɪz" else if (s.last() in "ptkf") "s" else "z" }

    /** Neither so short that it sounds clipped, nor so long that the voice runs out of breath. */
    private fun breaths(w: List<String>): List<List<String>> {
        val out = ArrayList<ArrayList<String>>(); var now = ArrayList<String>(); fun size(l: List<String>) = l.count { it !in PAUSES }
        for (x in w) { now += x; val n = size(now); if (x in ENDS && n >= 4 || x in PAUSES && n >= 14 || n >= 24) { out += now; now = ArrayList() } }
        if (size(now) > 0) { if (size(now) < 4 && out.isNotEmpty() && size(out.last()) < 20) out.last() += now else out += now }
        return out
    }

    companion object {
        private val ENDS = setOf(".", "!", "?", "…"); private val PAUSES = ENDS + setOf(",", ";")
        private val MONEY = mapOf("$" to "dollars", "€" to "euros", "£" to "pounds", "₹" to "rupees", "¥" to "yen")
        private val UNITS = mapOf("km" to "kilometers", "kg" to "kilos", "cm" to "centimeters", "mm" to "millimeters", "GB" to "gigabytes", "MB" to "megabytes")
        private val ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
        private val TENS = "- - twenty thirty forty fifty sixty seventy eighty ninety".split(' ')
        private val ODD = mapOf("one" to "first", "two" to "second", "three" to "third", "five" to "fifth", "eight" to "eighth", "nine" to "ninth", "twelve" to "twelfth")
        /** Short words in capitals that are words all the same. */
        private val SAID = setOf("ok", "no", "yes", "hey", "go", "stop", "oh", "wow", "hi", "you", "me", "my", "we", "it", "is", "am", "and", "the", "not", "all", "now", "so", "do", "ha", "yay", "new", "big", "one", "two", "off", "on", "ram", "sim", "pin", "asap")

        fun count(n: Long): String = when {
            n < 20 -> ONES[n.toInt()]; n < 100 -> TENS[(n / 10).toInt()] + if (n % 10 > 0) " " + ONES[(n % 10).toInt()] else ""
            n < 1000 -> ONES[(n / 100).toInt()] + " hundred" + if (n % 100 > 0) " and " + count(n % 100) else ""
            else -> { val (size, name) = listOf(1_000_000_000_000L to "trillion", 1_000_000_000L to "billion", 1_000_000L to "million", 1000L to "thousand").first { n >= it.first }; val rest = n % size; (if (n / size < 1_000_000) count(n / size) else "many") + " $name" + if (rest > 0) (if (rest < 100) " and " else " ") + count(rest) else "" }
        }
        fun ordinal(n: Long): String { val w = count(n).split(' '); val l = w.last(); return (w.dropLast(1) + (ODD[l] ?: if (l.endsWith("y")) l.dropLast(1) + "ieth" else l + "th")).joinToString(" ") }
        /** An amount: every digit counts. */
        private fun full(s: String): String { val t = s.replace(",", "").trimEnd('.'); val whole = t.substringBefore('.'); return (if (whole.length in 1..15) count(whole.toLong()) else whole) + if ('.' in t) " point " + t.substringAfter('.').map { ONES[it.digitToInt()] }.joinToString(" ") else "" }
        private fun number(s: String): String {
            if ('.' in s) { val (a, b) = s.split('.'); return "${number(a)} point ${b.map { ONES[it.digitToInt()] }.joinToString(" ")}" }
            if (s.length > 15) return s.map { ONES[it.digitToInt()] }.joinToString(" "); val n = s.toLong()
            // "1969" is a year more often than anything else.
            return if (s.length == 4 && n in 1100..2099 && n % 1000 >= 10) count(n / 100) + (if (n % 100 == 0L) " hundred" else if (n % 100 < 10) " oh " + count(n % 100) else " " + count(n % 100)) else count(n)
        }
        private fun clock(h: Int, m: Int) = count(h.toLong()) + if (m == 0) "" else if (m < 10) " oh " + count(m.toLong()) else " " + count(m.toLong())

        private val LETTERS = mapOf('B' to "bˈiː", 'C' to "sˈiː", 'D' to "dˈiː", 'E' to "ˈiː", 'F' to "ˈɛf", 'G' to "dʒˈiː", 'H' to "ˈeɪtʃ", 'J' to "dʒˈeɪ", 'K' to "kˈeɪ", 'L' to "ˈɛl", 'M' to "ˈɛm", 'N' to "ˈɛn", 'O' to "ˈoʊ", 'P' to "pˈiː", 'Q' to "kjˈuː", 'R' to "ˈɑːɹ", 'S' to "ˈɛs", 'T' to "tˈiː", 'U' to "jˈuː", 'V' to "vˈiː", 'W' to "dˈʌbəljˌuː", 'X' to "ˈɛks", 'Y' to "wˈaɪ", 'Z' to "zˈiː")
        /** Names of things on a phone, as people say them. */
        private val SPECIAL = mapOf("whatsapp" to "wˈʌtsæp", "youtube" to "jˈuːtuːb", "wifi" to "wˈaɪfaɪ", "wi" to "wˈaɪ", "fi" to "fˈaɪ", "spotify" to "spˈɑːtɪfˌaɪ", "gmail" to "dʒˈiːmeɪl", "jiohotstar" to "dʒˈiːoʊ hˈɑːtstɑːɹ", "hotstar" to "hˈɑːtstɑːɹ", "jio" to "dʒˈiːoʊ", "instagram" to "ˈɪnstəɡɹˌæm", "ok" to "oʊkˈeɪ", "hmm" to "hˈʌm", "hm" to "hˈʌm", "mm" to "ˈʌm", "aww" to "ˈɔː", "yay" to "jˈeɪ", "psst" to "pst", "ooh" to "ˈuː",
            "miso" to "mˈiːsoʊ", "lolo" to "lˈoʊloʊ", "boba" to "bˈoʊbə", "rumpus" to "ɹˈʌmpəs", "chapati" to "tʃəpˈɑːti", "lakh" to "lˈæk", "crore" to "kɹˈɔːɹ", "mummy" to "mˈʌmi", "namaste" to "nˈʌməstˌeɪ", "a" to "ɐ")
    }
}
