package dolls.brain

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/** Something a person said: the words as heard, and a plain line to match commands against. */
class Phrase internal constructor(private val heard: List<String>, private val plain: List<String>) {
    constructor(raw: String) : this(split(raw), split(raw).map(::clean))

    val size get() = plain.size
    val line = plain.joinToString(" ")
    val text get() = heard.joinToString(" ")
    val words: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { plain.toHashSet() }
    fun word(i: Int) = plain[i]

    fun part(from: Int, to: Int = size) = Phrase(heard.subList(from, to), plain.subList(from, to))
    /** The words behind a range of characters in [line]. */
    fun slice(range: IntRange): Phrase {
        var at = 0; var a = -1; var b = 0
        for (i in plain.indices) { val end = at + plain[i].length; if (a < 0 && end > range.first) a = i; if (at <= range.last) b = i + 1; at = end + 1 }
        return if (a < 0 || b < a) part(0, 0) else part(a, b)
    }

    /** Without "hey", "can you", "please" and friends at the front, and small talk at the end. */
    fun trimmed(names: List<String> = emptyList()): Phrase {
        var p = this
        loop@ while (p.size > 1) {
            for (l in LEAD) { val n = l.count { it == ' ' } + 1; if (p.size > n && (p.line.startsWith("$l "))) { p = p.part(n); continue@loop } }
            if (p.plain[0] in names && p.size > 1) { p = p.part(1); continue }
            break
        }
        return p
    }
    fun withoutTail(): Phrase {
        var p = this
        loop@ while (p.size > 1) { for (t in TAIL) { val n = t.count { it == ' ' } + 1; if (p.size > n && p.line.endsWith(" $t")) { p = p.part(0, p.size - n); continue@loop } }; break }
        return p
    }
    override fun toString() = text

    companion object {
        private val LEAD = listOf(
            "hey", "hi", "hello", "ok", "okay", "yo", "um", "uh", "so", "please", "now", "well", "just", "then", "and", "also", "kindly", "quickly", "alright",
            "can you please", "could you please", "can you", "could you", "would you", "will you", "can i", "i want you to", "i want to", "i would like to", "id like to", "i need you to", "i need to", "lets", "let us", "go ahead and", "you should", "you can", "try to",
        ).sortedByDescending { it.length }
        private val TAIL = listOf("a bit", "a little", "a little bit", "a bit more", "a little more", "a tad", "slightly", "some more", "a lot", "please", "for me", "thanks", "thank you", "right now", "now", "ok", "okay", "real quick", "quickly", "will you", "would you", "can you", "buddy", "when you can", "when you get a chance", "when you get the chance", "when you have time", "when youre free", "if you can", "if possible", "as soon as possible", "asap", "right away", "immediately", "straight away", "at once", "after that", "afterwards", "while waiting", "while i wait", "while im waiting", "in the meantime", "meanwhile").sortedByDescending { it.length }

        private fun split(raw: String) = raw.replace('’', '\'').replace("×", " x ").replace("÷", " divided by ").replace(Regex("(?<=\\d)\\s*\\+\\s*(?=\\d)"), " plus ")
            .replace(Regex("(?<=\\d)\\s*[*]\\s*(?=\\d)"), " times ").replace(Regex("(?<=[0-9])\\s+[-−]\\s+(?=[0-9])"), " minus ").replace(Regex("(?<=[0-9])\\s+/\\s+(?=[0-9])"), " divided by ")
            .trim().split(Regex("\\s+")).filter { w -> w.any { it.isLetterOrDigit() || it == '&' || it == '%' } }

        private fun clean(w: String): String {
            if (w == "&") return "and"
            val s = w.lowercase().trim { !(it.isLetterOrDigit() || it == '%' || it == '°') }.replace("'", "")
            // p.m. → pm, but 3.5 and 7:30 stay as they are.
            return if (s.any { it.isDigit() }) s else s.replace(".", "")
        }
    }
}

/** How alike two names sound or look, 0..1. */
object Like {
    /** A name as it is compared. The same few hundred contacts and apps come up again and again, so they are only taken apart once. */
    private class Known(name: String) { val plain = plain(name); val tight = plain.replace(" ", ""); val words = plain.split(' ') }
    private val known = ConcurrentHashMap<String, Known>()
    private val keys = ConcurrentHashMap<String, String>()
    private inline fun <V : Any> ConcurrentHashMap<String, V>.keep(k: String, make: (String) -> V): V = get(k) ?: make(k).also { if (size > 6000) clear(); put(k, it) }

    fun score(said: String, name: String): Float {
        val a = said.lowercase().trim(); val whole = known.keep(name) { Known(it) }; val b = whole.plain
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        val sa = a.replace(" ", ""); val sb = whole.tight
        if (sa == sb) return 0.98f
        var best = near(sa, sb)
        val words = whole.words
        if (words.size > 1) {
            // "maps" for "Google Maps", "sam" for "Sam Carter".
            if (words.first() == a) best = max(best, 0.93f) else if (words.last() == a) best = max(best, 0.91f) else if (a in words) best = max(best, 0.88f)
            if (b.startsWith("$a ")) best = max(best, 0.94f) else if (b.endsWith(" $a") || " $a " in " $b ") best = max(best, 0.90f)
            if (' ' !in a && a.length > 3) for (w in words) if (w.length > 3) best = max(best, near(a, w) * 0.90f)
            if (' ' in a) { val got = a.split(' ').count { x -> words.any { near(x, it) > 0.84f } }; best = max(best, 0.86f * got / max(words.size, a.split(' ').size)) }
        }
        if (a.length > 3 && sb.startsWith(sa)) best = max(best, 0.86f)
        return best
    }

    fun plain(s: String) = Hindi.roman(s).lowercase().replace('’', '\'').replace("'", "").replace(Regex("[^\\p{L}\\p{N}%°]+"), " ").trim()

    /** Best match and its score; [bonus] lets the caller favour some entries. */
    fun <T> best(said: String, all: Collection<T>, bonus: (T) -> Float = { 0f }, name: (T) -> String): Pair<T, Float>? =
        all.map { it to min(1f, score(said, name(it)) + bonus(it)) }.maxByOrNull { it.second }

    private fun near(a: String, b: String): Float {
        val ka = keys.keep(a, ::key); val same = ka.length > 1 && ka == keys.keep(b, ::key)
        // Hardly a letter in common: no need to look any closer. That is most of an address book.
        if (!same) { val most = most(a, b); if (most < 0.5f) return most }
        val far = ratio(a, b); val spelled = max(far, winkler(a, b) * 0.96f)
        return if (same) max(spelled, 0.84f + 0.1f * far) else spelled
    }

    /** More than this the two can never have in common, however their letters are arranged. */
    private fun most(a: String, b: String): Float {
        val n = a.length; val m = b.length; if (n == 0 || m == 0) return 0f
        var taken = 0L; var hit = 0
        if (m < 64) for (x in a) { for (j in 0 until m) if (taken ushr j and 1L == 0L && b[j] == x) { taken = taken or (1L shl j); hit++; break } } else hit = min(n, m)
        val j = (hit / n.toFloat() + hit / m.toFloat() + 1f) / 3f
        return if (hit == 0) 0f else max(hit / max(n, m).toFloat(), (if (a[0] == b[0]) j + 0.4f * (1 - j) else j) * 0.96f)
    }

    /** How much of the two is spelled the same way, whatever they sound like. */
    fun spelled(a: String, b: String) = ratio(a.replace(" ", ""), b.replace(" ", ""))
    private fun ratio(a: String, b: String): Float {
        val n = a.length; val m = b.length; if (n == 0 || m == 0) return 0f
        var p2 = IntArray(m + 1); var p = IntArray(m + 1) { it }; var c = IntArray(m + 1)
        for (i in 1..n) {
            c[0] = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                c[j] = min(min(c[j - 1] + 1, p[j] + 1), p[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) c[j] = min(c[j], p2[j - 2] + 1)
            }
            val t = p2; p2 = p; p = c; c = t
        }
        return 1f - p[m] / max(n, m).toFloat()
    }

    private fun winkler(a: String, b: String): Float {
        val reach = max(0, max(a.length, b.length) / 2 - 1); val ma = BooleanArray(a.length); val mb = BooleanArray(b.length); var hit = 0
        for (i in a.indices) for (j in max(0, i - reach)..min(b.length - 1, i + reach)) if (!mb[j] && a[i] == b[j]) { ma[i] = true; mb[j] = true; hit++; break }
        if (hit == 0) return 0f
        var k = 0; var swaps = 0
        for (i in a.indices) if (ma[i]) { while (!mb[k]) k++; if (a[i] != b[k]) swaps++; k++ }
        val j = (hit / a.length.toFloat() + hit / b.length.toFloat() + (hit - swaps / 2f) / hit) / 3f
        val head = (0 until min(4, min(a.length, b.length))).takeWhile { a[it] == b[it] }.size
        return j + head * 0.1f * (1 - j)
    }

    /** Rough sound of a word: first letter plus the consonants that carry it. */
    private fun key(s: String): String {
        val t = s.replace("ph", "f").replace("ck", "k").replace("sch", "sk").replace("gh", "g").replace("wh", "w").replace("th", "t").replace("sh", "s").replace("ch", "c").replace("x", "ks").replace("q", "k").replace("z", "s").replace("c", "k").replace("v", "w").replace("j", "g")
        val out = StringBuilder()
        for ((i, ch) in t.withIndex()) if (ch.isLetterOrDigit()) { if (i > 0 && ch in "aeiouyhw") continue; val c = if (i == 0 && ch in "aeiou") 'a' else ch; if (out.isEmpty() || out.last() != c) out.append(c) }
        return out.toString()
    }
}

/** Numbers as people say them. */
object Numbers {
    private val small = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen").withIndex().associate { it.value to it.index } + mapOf("oh" to 0, "o" to 0, "won" to 1, "couple" to 2, "dozen" to 12)
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").withIndex().associate { it.value to (it.index + 2) * 10 } + ("fourty" to 40)
    private val big = mapOf("hundred" to 100.0, "thousand" to 1e3, "lakh" to 1e5, "million" to 1e6, "crore" to 1e7, "billion" to 1e9)

    /** Reads a number starting at word [from]; returns it with the index after it. */
    fun read(w: List<String>, from: Int): Pair<Double, Int>? {
        var i = from; if (i >= w.size) return null
        var sign = 1.0
        if (w[i] == "minus" || w[i] == "negative") { sign = -1.0; i++; if (i >= w.size) return null }
        val lit = w[i].removeSuffix("%").replace(",", "").removePrefix("$").removePrefix("€").removePrefix("£").removePrefix("₹")
        val whole = lit.toDoubleOrNull()?.takeIf { lit.first().isDigit() || lit.first() == '.' || lit.first() == '-' }
        if (whole != null) {
            var v: Double = whole; i++
            while (i < w.size && w[i] in big) { v *= big.getValue(w[i]); i++ }
            half(w, i)?.let { v += 0.5; i = it }
            return sign * v to i
        }
        Regex("(\\d+)/(\\d+)").matchEntire(lit)?.let { val (a, b) = it.destructured; if (b.toDouble() != 0.0) return sign * a.toDouble() / b.toDouble() to i + 1 }
        if (w[i] == "half") return if (w.getOrNull(i + 1) == "a" && w.getOrNull(i + 2) in big) sign * 0.5 * big.getValue(w[i + 2]) to i + 3 else sign * 0.5 to i + 1
        if ((w[i] == "a" || w[i] == "an") && w.getOrNull(i + 1).let { it in big || it == "dozen" || it == "couple" }) { i++; if (w[i] == "dozen") return sign * 12 to i + 1; if (w[i] == "couple") return sign * 2 to (if (w.getOrNull(i + 1) == "of") i + 2 else i + 1); }
        var total = 0.0; var run = 0.0; var any = false
        while (i < w.size) {
            val x = w[i]
            when {
                x in small && x.length > 1 || x in small && any -> { if (any && run % 10 != 0.0 && run != 0.0) break; if (any && run % 100 in 1.0..19.0) break; run += small.getValue(x); any = true }
                x in tens -> { if (any && run % 100 != 0.0) break; run += tens.getValue(x); any = true }
                x == "hundred" -> { run = (if (run == 0.0) 1.0 else run) * 100; any = true }
                x in big -> { total += (if (run == 0.0) 1.0 else run) * big.getValue(x); run = 0.0; any = true }
                x == "and" && any && w.getOrNull(i + 1).let { it in small && it != "o" || it in tens } && (run >= 100 && run % 100 == 0.0 || run == 0.0 && total > 0) -> {}
                '-' in x && x.split('-').let { it.size == 2 && it[0] in tens && it[1] in small } -> { if (any && run % 100 != 0.0) break; val (a, b) = x.split('-'); run += tens.getValue(a) + small.getValue(b); any = true }
                else -> break
            }
            i++
        }
        if (!any) return null
        var v = total + run
        if (i + 1 < w.size && w[i] == "point") { var j = i + 1; val d = StringBuilder(); while (j < w.size) { val c = small[w[j]] ?: w[j].toIntOrNull() ?: break; d.append(c); j++ }; if (d.isNotEmpty()) { v += "0.$d".toDouble(); i = j } }
        half(w, i)?.let { v += 0.5; i = it }
        return sign * v to i
    }
    private fun half(w: List<String>, i: Int) = if (w.getOrNull(i) == "and" && w.getOrNull(i + 1) == "a" && w.getOrNull(i + 2) == "half") i + 3 else null

    /** The whole text as one number, or null. */
    fun all(s: String): Double? { val w = s.split(' ').filter { it.isNotEmpty() && it != "percent" }; val r = read(w, 0) ?: return null; return if (r.second == w.size) r.first else null }

    /** A phone number read out digit by digit or in groups. */
    fun phone(s: String): String? {
        val out = StringBuilder()
        var repeat = 1
        for (w in s.split(' ', '-')) {
            if (w == "plus") { if (out.isEmpty()) out.append('+'); continue }
            if (w == "double") { repeat = 2; continue }; if (w == "triple") { repeat = 3; continue }
            val t = w.replace(Regex("[()./]"), "")
            if (t.isNotEmpty() && t.all { it.isDigit() || it == '+' }) repeat(repeat) { out.append(t) } else out.append((small[w] ?: return null).toString().repeat(repeat))
            repeat = 1
        }
        return out.toString().takeIf { it.count(Char::isDigit) in 3..15 }
    }

    fun show(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "?"
        if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) return String.format(java.util.Locale.US, "%,d", v.toLong())
        val digits = if (kotlin.math.abs(v) >= 1000) 2 else if (kotlin.math.abs(v) >= 1) 4 else 6
        return String.format(java.util.Locale.US, "%,.${digits}f", v).trimEnd('0').trimEnd('.')
    }
}
