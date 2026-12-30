package dolls.brain

/**
 * "Ask Ali if he is coming", "tell Mom to call me when she gets home": said about somebody, but the message has to
 * speak to them. Everything here is careful: what does not fit a known shape gives null and is not sent.
 */
object Relay {
    private val THEY = setOf("he", "she", "they")
    private val BE = setOf("is", "are", "was", "were")
    private val CAN = setOf("can", "could", "will", "would", "should", "might", "must", "may")
    private val AUX = BE + CAN + setOf("has", "have", "had", "does", "do", "did")
    private val SHORT = mapOf("he's" to "he is", "she's" to "she is", "they're" to "they are", "he'll" to "he will", "she'll" to "she will", "they'll" to "they will", "he'd" to "he would", "she'd" to "she would", "they'd" to "they would", "they've" to "they have",
        "it's" to "it is", "we're" to "we are", "i'm" to "I am", "i've" to "I have", "i'll" to "I will", "we've" to "we have", "we'll" to "we will", "you're" to "you are", "there's" to "there is", "that's" to "that is", "it'll" to "it will",
        "what's" to "what is", "whats" to "what is", "where's" to "where is", "wheres" to "where is", "who's" to "who is", "whos" to "who is", "how's" to "how is", "hows" to "how is", "when's" to "when is", "whens" to "when is", "why's" to "why is")
    /** After these "has" only helps another verb along: "he has finished". */
    private val DONE = setOf("got", "been", "had", "done", "seen", "eaten", "left", "sent", "made", "taken", "found", "gone", "come", "heard", "read", "paid", "slept", "bought", "met", "told", "written", "already", "ever", "just", "not")
    private val PAST = mapOf("got" to "get", "went" to "go", "came" to "come", "saw" to "see", "ate" to "eat", "took" to "take", "made" to "make", "found" to "find", "had" to "have", "did" to "do", "sent" to "send", "left" to "leave", "slept" to "sleep", "said" to "say", "bought" to "buy", "met" to "meet", "heard" to "hear", "told" to "tell", "knew" to "know", "wrote" to "write", "paid" to "pay", "forgot" to "forget", "gave" to "give", "felt" to "feel", "won" to "win", "read" to "read", "saved" to "save", "arrived" to "arrive", "liked" to "like", "used" to "use", "moved" to "move", "received" to "receive")
    /** What may follow "her" when it stands for a person and not for something of hers. */
    private val AFTER = setOf("to", "at", "in", "on", "for", "back", "up", "now", "please", "tomorrow", "today", "tonight", "later", "and", "that", "about", "when", "if", "with", "from", "the", "a", "an", "this", "some", "how", "what", "where", "so", "very", "again", "soon", "too", "because", "or", "but", "of", "as", "down", "out", "off", "by", "after", "before", "until", "off", "know", "there", "here")
    private val PLAIN = setOf("a", "an", "the", "any", "some", "my", "your", "his", "her", "their", "enough", "time", "money", "no", "more", "two", "one")

    /** Words that may stand between somebody and what they do: "if he still wants to come". */
    private val WHILE = setOf("still", "always", "also", "really", "just", "sometimes", "usually", "often", "never", "actually", "already")

    private fun low(w: String) = w.lowercase().trim { !it.isLetterOrDigit() }
    private fun tail(w: String) = w.takeLastWhile { !it.isLetterOrDigit() }
    private fun up(s: String) = s.trim().replaceFirstChar { it.uppercase() }
    private fun words(s: String): List<String> = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { w ->
        w.flatMapIndexed { i, x -> val l = low(x).let { k -> if (x.contains('\'')) x.lowercase().trim { !it.isLetterOrDigit() && it != '\'' } else k }; val full = SHORT[l]
            if (full == null) listOf(x) else { val next = w.getOrNull(i + 1)?.let(::low); (if (l in setOf("he's", "she's", "it's") && next != null && next in DONE && next != "not") full.replace(" is", " has") else full).split(' ').let { p -> p.dropLast(1) + (p.last() + tail(x)) } } }
    }
    /** "wants" → "want", "tries" → "try", "goes" → "go". */
    private fun base(v: String): String = when { v == "has" -> "have"; v == "is" -> "are"; v == "was" -> "were"; v.endsWith("ies") && v.length > 4 -> v.dropLast(3) + "y"; Regex(".*(ss|sh|ch|x|zz|o)es").matches(v) -> v.dropLast(2); v.endsWith("s") && !v.endsWith("ss") && v.length > 2 -> v.dropLast(1); else -> v }
    private fun past(v: String): String? = PAST[v] ?: when { !v.endsWith("ed") || v.length < 5 -> null; v.endsWith("ied") -> v.dropLast(3) + "y"; v.length > 5 && v[v.length - 3] == v[v.length - 4] && v[v.length - 3] !in "ls" -> v.dropLast(3); Regex(".*(ang|iv|ov|us|at|id|as|ir|in|uc|ar|os)ed").matches(v) && v !in setOf("asked", "cleaned", "joined", "explained", "rained", "cleared", "started") -> v.dropLast(1); else -> v.dropLast(2) }

    /** Speaks to the person instead of about them: "she gets her keys" → "you get your keys". */
    private fun you(w: List<String>, whom: Boolean = false): List<String> {
        val out = ArrayList<String>(); var i = 0
        while (i < w.size) {
            val l = low(w[i]); val t = tail(w[i]); val next = w.getOrNull(i + 1)?.let(::low)
            when {
                l in THEY -> { out += "you" + t; if (t.isEmpty()) { while (i + 2 < w.size && low(w[i + 1]) in WHILE) out += w[++i]; val v = w.getOrNull(i + 1); if (v != null) { val n = low(v); out += (if (n == "are" || l == "they" && n !in BE) n else base(n)) + tail(v); i++ } } }
                l == "himself" || l == "herself" || l == "themselves" -> out += "yourself$t"
                l == "his" || l == "their" -> out += (if (next == null || t.isNotEmpty()) "yours" else "your") + t
                l == "her" && next != null && t.isEmpty() && next !in AFTER -> out += "your"
                whom && (l == "him" || l == "her") -> out += "you$t"
                else -> out += w[i]
            }
            i++
        }
        return out
    }

    /** "to call me when she gets home" → "Please call me when you get home". */
    fun order(text: String): String? {
        var w = words(text); var no = false
        if (w.size > 1 && low(w[0]) == "not" && low(w[1]) == "to") { no = true; w = w.drop(2) } else if (w.isNotEmpty() && low(w[0]) == "to") { w = w.drop(1); if (w.size > 1 && low(w[0]) == "not") { no = true; w = w.drop(1) } } else return null
        if (w.isEmpty()) return null
        return (if (no) "Please don't " else "Please ") + you(w).joinToString(" ")
    }

    /** What to write for "ask Ali …": "where he is" → "Where are you?". Null if it is not clear how to put it. */
    fun question(text: String): String? {
        val w = words(text.trim().trimEnd('?', '.', '!')); if (w.isEmpty()) return null
        val first = low(w[0])
        return when {
            first == "to" || first == "not" && w.size > 1 && low(w[1]) == "to" -> order(w.joinToString(" "))
            first == "for" && w.size > 1 -> "Can I have ${you(w.drop(1)).joinToString(" ")}, please?"
            first == "if" || first == "whether" -> turn(w.drop(1))?.let { up(it) + "?" }
            // "Is he coming", "are you there": asked straight away.
            first in AUX && w.size > 2 -> if (low(w[1]) in THEY) turn(listOf(w[1], w[0]) + w.drop(2))?.let { up(it) + "?" } ?: "${up(if (first == "does") "do" else first)} you ${you(w.drop(2)).joinToString(" ")}?" else up(w.joinToString(" ")) + "?"
            first in setOf("what", "where", "when", "who", "why", "how", "which", "whose") -> open(w)?.let { up(it) + "?" }
            else -> null
        }
    }

    private fun open(w: List<String>): String? {
        val who = THEY + setOf("i", "we", "it", "you")
        // Already the way one asks: "what is for dinner", "where is he".
        if (w.size > 2 && low(w[1]) in AUX) return if (low(w[2]) in THEY) turn(listOf(w[2], w[1]) + w.drop(3))?.let { "${w[0]} $it" } else (listOf(w[0], w[1]) + you(w.drop(2))).joinToString(" ")
        val at = (1..minOf(4, w.size - 1)).firstOrNull { low(w[it]) in who }
        if (at != null && at < w.size - 1) return turn(w.drop(at))?.let { w.take(at).joinToString(" ") + " " + it }
        // "Where the keys are".
        if (w.size > 2 && low(w.last()) in BE) return "${w[0]} ${low(w.last())} ${you(w.subList(1, w.size - 1)).joinToString(" ")}"
        val aux = (2 until w.size).firstOrNull { low(w[it]) in BE + CAN }
        if (aux != null && low(w[1]) in PLAIN) return "${w[0]} ${turn(w.drop(1)) ?: return null}"
        // "What happened", "who won".
        return if (w.size <= 4 && low(w[1]) !in PLAIN && (past(low(w[1])) != null || low(w[1]) in setOf("happened", "won"))) w.joinToString(" ") else null
    }

    /** From telling to asking: "she wants tea" → "do you want tea", "dinner is ready" → "is dinner ready". */
    private fun turn(w: List<String>): String? {
        if (w.size < 2) return null
        val s = low(w[0]); val they = s in THEY; val alone = they || s in setOf("i", "we", "it", "you", "there", "everything", "everyone", "everybody", "someone", "somebody", "anyone", "anybody", "this", "that")
        var at = if (alone && s != "this" && s != "that") 1 else (1..minOf(5, w.size - 1)).firstOrNull { low(w[it]) in AUX } ?: return null
        val between = if (alone && at < w.size - 1 && low(w[at]) in WHILE) listOf(w[at]) else emptyList()
        val subject = if (they) "you" else if (s == "i") "I" else w.subList(0, at).let { p -> you(p) }.joinToString(" ").replaceFirstChar { c -> if (low(w[0]) in PLAIN + setOf("it", "we", "there", "everything", "everyone", "everybody", "someone", "somebody", "anyone", "anybody", "this", "that", "you")) c.lowercase() else c.toString() }
        at += between.size; val v = low(w[at]); val rest = w.drop(at + 1); val next = rest.firstOrNull()?.let(::low); fun say(a: String, r: List<String> = rest) = (listOf(a, subject) + between + you(r)).joinToString(" ")
        val many = they || s in setOf("i", "we", "you")
        return when {
            v in BE -> if (rest.isEmpty() && !they && !alone) null else say(if (they) (if (v == "was" || v == "were") "were" else "are") else v)
            v in CAN -> if (rest.isEmpty()) null else say(v)
            v == "has" || v == "have" -> if (next == null) null else if (next in DONE || past(next) != null && next !in PLAIN) say(if (many) "have" else "has") else say(if (many) "do" else "does", listOf("have") + rest)
            v == "had" && next != null -> say("did", listOf("have") + rest)
            v in setOf("does", "do", "did") && rest.isEmpty() -> say(if (v == "did") "did" else if (many) "do" else "does", listOf("do"))
            v in setOf("does", "do", "did") -> if (next == "not") null else say(if (v == "did") "did" else if (many) "do" else "does", listOf("do") + rest)
            !alone -> null
            past(v) != null -> say("did", listOf(past(v)!! + tail(w[at])) + rest)
            else -> say(if (many) "do" else "does", listOf((if (they || !many) base(v) else v) + tail(w[at])) + rest)
        }
    }

    /**
     * "Tell Mom I love her" → "I love you", "tell Ali he is late" → "You are late". Only if nobody else is mentioned
     * whom the sentence could be about.
     */
    fun toYou(text: String): String {
        val w = words(text); if (w.isEmpty()) return text
        val self = low(w[0]) in setOf("i", "we"); val they = low(w[0]) in THEY - "they"
        if (!self && !they) return text
        if (w.none { low(it) in setOf("he", "she", "him", "her", "his", "himself", "herself") }) return text
        // A name in the middle: "I met Sara and her dog".
        if (w.drop(1).any { it.first().isUpperCase() && low(it) != "i" } || w.any { low(it) in setOf("dad", "mom", "mum", "father", "mother", "brother", "sister", "uncle", "aunt", "wife", "husband", "friend", "boss", "teacher", "baby", "man", "woman", "guy", "girl", "boy", "everyone") }) return text
        return up(you(w, whom = true).joinToString(" "))
    }
}
