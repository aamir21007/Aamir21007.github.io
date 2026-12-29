package dolls.brain

/** Which of all the things on a page somebody means when they say its name. */
object Find {
    /** [id]: what its makers call it, for buttons with nothing written on them. [press]: it does something when it is pressed. */
    class Name(val label: String, val id: String = "", val press: Boolean = true, val field: Boolean = false)

    /** Other names of the same button: "clear" is "AC" on a calculator. */
    fun twins(label: String): List<String> { val l = Like.plain(label); return Brain.TWINS.filter { l in it }.flatten().filter { it != l }.distinct() }

    /** The digits in "the 395-626 number", if a number is what was said. */
    fun digits(what: String): String? { val d = what.filter(Char::isDigit); return d.takeIf { it.length >= 3 && it.length * 2 >= what.count { c -> !c.isWhitespace() } - 6 } }

    /** The one that fits best, or null if none fits at least as well as [least]. */
    fun best(all: List<Name>, label: String, least: Float): Int? {
        val number = digits(label); val twins = twins(label); var best: Int? = null; var top = 0f
        for ((n, i) in all.withIndex()) {
            var s = fit(i, label); if (twins.isNotEmpty() && s < 0.95f) for (t in twins) { val v = fit(i, t); if (v >= 0.9f) s = maxOf(s, v * 0.965f) }
            if (number != null && i.label.length < 120) { val d = i.label.filter(Char::isDigit); if (d.isNotEmpty() && number in d) s = maxOf(s, if (d == number) 1f else if (d.endsWith(number) || d.startsWith(number)) 0.96f else 0.92f) }
            if (s <= 0f) continue
            if (!i.press) s -= 0.06f; if (i.field) s += 0.01f
            if (s > top) { top = s; best = n }
        }
        return best?.takeIf { top > least }
    }
    private fun fit(i: Name, label: String): Float {
        if (i.label.isEmpty()) return if (i.id.isEmpty()) 0f else Like.score(i.id, label) * 0.72f
        if (i.label.length > 90) return 0f
        var s = Like.score(i.label, label); val a = i.label.lowercase(); val b = label.lowercase()
        if (a != b && a.startsWith(b)) s = maxOf(s, 0.88f) else if (a.contains(" $b")) s = maxOf(s, 0.80f)
        // Two words that merely share a few letters: better to ask than to press the wrong thing.
        else if (s < 0.86f && minOf(a.length, b.length) < 0.62f * maxOf(a.length, b.length)) s *= 0.8f
        // Of two that fit, the one with less around it is more likely meant.
        return s + 0.03f * minOf(1f, b.length / a.length.toFloat())
    }

    /** Everything that says [what], for "select all the 833 numbers". */
    fun all(all: List<Name>, what: String): List<Int> {
        val number = digits(what); val plain = Like.plain(what); val one = plain.removeSuffix("s"); if (plain.isEmpty()) return emptyList()
        return all.indices.filter { n -> val i = all[n]; i.press && !i.field && i.label.length < 240 && if (number != null) number in i.label.filter(Char::isDigit) else Like.plain(i.label).let { l -> " $plain" in " $l" || one.length > 2 && " $one " in " $l " } }
    }
}
