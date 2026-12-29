package dolls.voice

import dolls.brain.Hindi

/**
 * How words sound. Knows about 168,000 English words from a list, and works everything else out from the spelling:
 * names, app names, Hindi words written in Latin letters. The ears need this to know what a doll's name sounds like,
 * the speaking voice to say things nobody has put into a dictionary.
 */
class Sounds(private val words: ByteArray = ByteArray(0)) {

    /** A word as the voice says it, sound by sound, in phonetic letters. */
    fun ipa(word: String): String = listed(word) ?: spell(word).firstOrNull()?.split(' ')?.joinToString("") { IPA.getValue(it.trimEnd('0', '1', '2')).let { s -> if (it == "AH1") "ˈʌ" else if (it.endsWith("1")) "ˈ$s" else s } }.orEmpty()

    /** Looks a word up. The list is sorted, one word a line: "hey hˈeɪ". */
    fun listed(word: String): String? {
        val key = word.lowercase().replace('’', '\'').encodeToByteArray(); if (key.isEmpty()) return null
        var lo = 0; var hi = words.size
        while (lo < hi) {
            // The start of the line that the middle falls into.
            var at = (lo + hi) / 2; while (at > lo && words[at - 1] != LINE) at--
            var i = 0; var order = 0
            while (true) { val a = words.getOrElse(at + i) { LINE }; val end = a == SPACE || a == LINE; if (i == key.size) { order = if (end) 0 else 1; break }; if (end) { order = -1; break }; val d = (a.toInt() and 255) - (key[i].toInt() and 255); if (d != 0) { order = d; break }; i++ }
            var end = at; while (end < words.size && words[end] != LINE) end++
            when { order == 0 -> return words.decodeToString(at + key.size + 1, end); order < 0 -> lo = end + 1; else -> hi = at }
        }
        return null
    }

    /**
     * What to listen for, so that a doll notices "hey" or "hi" and its name: one line for every likely way of saying it, with the doll's
     * id at the end. [names] are the names as somebody has typed them.
     */
    fun calls(names: Map<String, Collection<String>>): List<String> = names.flatMap { (id, all) ->
        all.flatMap { ways(it).take(8) }.distinct().filter { it.count { c -> c == ' ' } > 0 }.flatMap { way ->
            // Two sounds alone are heard everywhere. Such a name has to be said clearly.
            val strict = if (way.count { it == ' ' } < 2) "#0.25" else "#0.1"
            listOf("HH EY1 $way :2.5 $strict @$id", "HH AY1 $way :2.5 $strict @$id")
        }
    }

    /** Likely ways of saying a name of one or more words, the best ones first. */
    fun ways(name: String): List<String> {
        val parts = Hindi.roman(name).lowercase().split(Regex("[^\\p{L}']+")).filter { it.any { c -> c in 'a'..'z' } }.take(3); if (parts.isEmpty()) return emptyList()
        return parts.map { w -> (listOfNotNull(listed(w)?.let(::arpa)) + spell(w)).distinct().take(if (parts.size > 1) 2 else 8) }.fold(listOf("")) { all, w -> all.flatMap { a -> w.map { b -> "$a $b".trim() } } }
    }

    /** From phonetic letters to the ears' alphabet. */
    private fun arpa(ipa: String): String? {
        val out = ArrayList<String>(); var i = 0; var stress = '0'; val s = ipa.replace("ː", "")
        while (i < s.length) {
            if (s[i] == 'ˈ') { stress = '1'; i++; continue }; if (s[i] == 'ˌ') { stress = '2'; i++; continue }
            val hit = (minOf(2, s.length - i) downTo 1).firstNotNullOfOrNull { n -> ARPA[s.substring(i, i + n)]?.let { n to it } } ?: return null
            i += hit.first; for (x in hit.second.split(' ')) if (x in VOWELS) { out += x + stress; stress = '0' } else out += x
        }
        return out.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    companion object {
        private const val LINE = '\n'.code.toByte(); private const val SPACE = ' '.code.toByte()

        private val SOLID = mapOf("tch" to "CH", "sch" to "SH", "ch" to "CH", "sh" to "SH", "th" to "TH", "ph" to "F", "kh" to "K", "gh" to "G", "bh" to "B", "dh" to "D", "jh" to "JH", "zh" to "ZH", "ck" to "K", "qu" to "K W", "wh" to "W", "ng" to "NG", "b" to "B", "c" to "K", "d" to "D", "f" to "F", "g" to "G", "h" to "HH", "j" to "JH",
            "k" to "K", "l" to "L", "m" to "M", "n" to "N", "p" to "P", "q" to "K", "r" to "R", "s" to "S", "t" to "T", "v" to "V", "w" to "W", "x" to "K S", "y" to "Y", "z" to "Z")
        private val OPEN = mapOf("aa" to "AA", "ee" to "IY", "ea" to "IY", "ii" to "IY", "oo" to "UW", "uu" to "UW", "ou" to "UW AW", "ow" to "OW AW", "ai" to "EY AY", "ay" to "EY", "ei" to "EY AY", "ey" to "EY", "au" to "AO AW", "aw" to "AO", "oa" to "OW", "oe" to "OW", "oi" to "OY", "oy" to "OY", "ie" to "IY", "ue" to "UW", "ew" to "UW",
            "a" to "AA AE", "e" to "EH EY", "i" to "IH IY", "o" to "OW AA", "u" to "UW UH", "y" to "IY IH").mapValues { it.value.split(' ') }
        /** At the end of a word, and in a syllable that nobody stresses. */
        private val LAST = mapOf("a" to "AH", "o" to "OW", "i" to "IY", "y" to "IY", "u" to "UW1 UW", "oo" to "UW1 UW", "e" to "IY EY", "ie" to "IY").mapValues { it.value.split(' ') }
        private val WEAK = mapOf("a" to "AH", "e" to "AH", "i" to "IH", "o" to "AH", "u" to "AH")
        private val LONG = mapOf("a" to "EY", "e" to "IY", "i" to "AY", "o" to "OW", "u" to "UW")

        private class Bit(val s: String, val vowel: Boolean, var twice: Boolean = false)
        private fun split(word: String): List<Bit> {
            val w = word.lowercase(); val out = ArrayList<Bit>(); var i = 0
            while (i < w.length) {
                val hit = (3 downTo 1).filter { i + it <= w.length }.firstNotNullOfOrNull { n -> val g = w.substring(i, i + n); if (g in OPEN && !(g == "y" && (i == 0 || w.getOrNull(i + 1)?.let { it in "aeiou" } == true))) Bit(g, true) else if (g in SOLID) Bit(g, false) else null }
                if (hit == null) { i++; continue }; i += hit.s.length
                val before = out.lastOrNull(); if (before != null && !hit.vowel && before.s == hit.s) before.twice = true else out += hit
            }
            return out
        }

        /** Works out from its letters how a word may be said. */
        fun spell(word: String): List<String> {
            var t = split(word); var v = t.indices.filter { t[it].vowel }; var long = -1
            if (v.isEmpty()) return listOf(t.joinToString(" ") { SOLID.getValue(it.s) }).filter { it.isNotEmpty() }
            // A silent e at the end makes the vowel before it a long one: "dune". In "puddle" it is the l that is spoken.
            if (v.size > 1 && t.last().s == "e") {
                if (t.size > 3 && t[t.size - 2].s == "l" && !t[t.size - 3].vowel) { t = t.dropLast(2) + Bit("_", true) + Bit("l", false) }
                else if (v[v.size - 2] == t.size - 3 && !t[t.size - 2].twice) { t = t.dropLast(1); long = t.size - 2 }
                else if (!t[t.size - 2].vowel) t = t.dropLast(1)
                v = t.indices.filter { t[it].vowel }
            }
            var all = listOf(emptyList<String>()); var first = true
            for ((i, b) in t.withIndex()) {
                if (!b.vowel) { val s = if (b.s == "c" && t.getOrNull(i + 1)?.s?.get(0)?.let { it in "eiy" } == true) "S" else SOLID.getValue(b.s); all = all.map { it + s.split(' ') }; continue }
                val normal = OPEN[b.s] ?: listOf("AH"); val next = t.getOrNull(i + 1); val shut = next != null && !next.vowel && (next.twice || t.getOrNull(i + 2)?.vowel == false)
                val ways = when {
                    i == long -> listOf(LONG[b.s] ?: normal[0])
                    !first && i == t.size - 1 -> LAST[b.s] ?: normal.take(1)
                    !first -> listOf(WEAK[b.s] ?: normal[0])
                    b.s == "u" && (shut || v.size == 1) -> listOf("AH", "UH")
                    b.s == "o" && v.size == 1 -> listOf("AA", "AH")
                    b.s == "o" && shut -> listOf("AA", "OW")
                    b.s == "a" && next?.twice == true -> listOf("AE", "AA")
                    else -> normal
                }
                val mark = if (first) "1" else "0"; all = all.flatMap { a -> ways.map { a + if (it.last().isDigit()) it else it + mark } }.take(8); first = false
            }
            return all.map { it.joinToString(" ") }.distinct()
        }

        private val IPA = mapOf("AA" to "ɑː", "AE" to "æ", "AH" to "ə", "AO" to "ɔː", "AW" to "aʊ", "AY" to "aɪ", "B" to "b", "CH" to "tʃ", "D" to "d", "DH" to "ð", "EH" to "ɛ", "ER" to "ɚ", "EY" to "eɪ", "F" to "f", "G" to "ɡ", "HH" to "h", "IH" to "ɪ", "IY" to "iː", "JH" to "dʒ", "K" to "k", "L" to "l", "M" to "m", "N" to "n",
            "NG" to "ŋ", "OW" to "oʊ", "OY" to "ɔɪ", "P" to "p", "R" to "ɹ", "S" to "s", "SH" to "ʃ", "T" to "t", "TH" to "θ", "UH" to "ʊ", "UW" to "uː", "V" to "v", "W" to "w", "Y" to "j", "Z" to "z", "ZH" to "ʒ")
        private val VOWELS = setOf("AA", "AE", "AH", "AO", "AW", "AY", "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW")
        private val ARPA = IPA.entries.associate { (a, i) -> i.replace("ː", "") to a } + mapOf("ʌ" to "AH", "ɜ" to "ER", "ɐ" to "AH", "ɾ" to "T", "ʔ" to "T", "g" to "G", "ᵻ" to "IH", "o" to "OW", "r" to "R", "ɑɹ" to "AA R", "ɔɹ" to "AO R", "e" to "EH", "a" to "AA", "x" to "K", "ɬ" to "L", "i" to "IY", "u" to "UW", "əl" to "AH L", "n̩" to "AH N", "ts" to "T S")
    }
}
