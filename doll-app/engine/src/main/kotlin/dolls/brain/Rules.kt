package dolls.brain

/**
 * A tiny pattern language for commands.
 *
 *     set [an|the] alarm (for|at) {when}
 *
 * `(a|b)` picks one, `[a|b]` is optional, `{x}` takes one or more words.
 */
class Pattern(text: String) {
    private val names = ArrayList<String>()
    /** Built when it is needed for the first time: all of them at once would take a phone a second or two. */
    private val regex by lazy { Regex("^" + compile(text.trim()) + "$") }
    /** One word of each of these has to be there, or it cannot fit. Looking for them first spares nearly all the work. */
    private val needs = needs(text.trim())

    private fun needs(s: String): List<Set<String>> {
        val out = ArrayList<Set<String>>(); var i = 0
        while (i < s.length) when (s[i]) {
            ' ' -> i++
            '[' -> i = close(s, i, '[', ']') + 1
            '{' -> i = s.indexOf('}', i) + 1
            '(' -> { val end = close(s, i, '(', ')'); val each = options(s.substring(i + 1, end)).map { needs(it.trim()) }; if (each.none { it.isEmpty() }) out += each.flatMapTo(HashSet()) { n -> n.minByOrNull { it.size }!! }; i = end + 1 }
            else -> { var j = i; while (j < s.length && s[j] !in " ([{") j++; out += setOf(s.substring(i, j)); i = j }
        }
        return out.sortedBy { it.size }
    }

    private fun compile(s: String): String {
        val out = StringBuilder(); var i = 0
        while (i < s.length) {
            when (val c = s[i]) {
                ' ' -> i++
                '(', '[' -> {
                    val end = close(s, i, c, if (c == '(') ')' else ']')
                    out.append("(?:").append(options(s.substring(i + 1, end)).sortedByDescending { o -> o.count { it == ' ' } }.joinToString("|") { compile(it.trim()) }).append(")"); if (c == '[') out.append('?'); i = end + 1
                }
                '{' -> { val end = s.indexOf('}', i); val n = s.substring(i + 1, end); names += n; out.append("(?<").append(n).append(">(?: \\S+)+?)"); i = end + 1 }
                else -> { var j = i; while (j < s.length && s[j] !in " ([{") j++; out.append(' ').append(Regex.escape(s.substring(i, j))); i = j }
            }
        }
        return out.toString()
    }
    private fun close(s: String, from: Int, open: Char, shut: Char): Int { var d = 0; for (i in from until s.length) { if (s[i] == open) d++ else if (s[i] == shut && --d == 0) return i }; error("Unclosed $open in $s") }
    private fun options(s: String): List<String> { val out = ArrayList<String>(); var d = 0; var at = 0; for (i in s.indices) when (s[i]) { '(', '[' -> d++; ')', ']' -> d--; '|' -> if (d == 0) { out += s.substring(at, i); at = i + 1 } }; out += s.substring(at); return out }

    fun match(p: Phrase): Found? {
        for (n in needs) if (p.words.none { it in n }) return null
        val m = regex.matchEntire(" " + p.line) ?: return null
        return Found(p.line, names.associateWith { n -> m.groups[n]?.range?.let { r -> p.slice((r.first)..(r.last - 1)) } ?: p.part(0, 0) })
    }
}

/** The words that filled a pattern's slots. */
class Found(val whole: String, private val slots: Map<String, Phrase>) {
    operator fun get(n: String) = slots[n]?.line ?: ""
    fun phrase(n: String) = slots.getValue(n)
    /** As heard, with capitals and punctuation. */
    fun raw(n: String) = slots[n]?.text ?: ""
    fun has(n: String) = get(n).isNotEmpty()
}

/** Patterns that all lead to the same thing. The body may still decline by returning null. */
class Rule(patterns: List<String>, val sure: Float, val free: Boolean, val body: Context.(Found) -> Act?) { val patterns = patterns.map(::Pattern) }

/** [them]: who "him", "her" and "them" are at the moment, if anybody has been spoken of. */
class Context(val book: Book, val now: java.time.LocalDateTime, val them: Person? = null) { /** How well names matched; multiplies into the score. */ var fit = 1f }
