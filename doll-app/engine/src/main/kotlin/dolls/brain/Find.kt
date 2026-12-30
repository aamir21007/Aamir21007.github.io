package dolls.brain

/** Which of all the things on a page somebody means when they say its name. */
object Find {
    /** [id]: what its makers call it, for buttons with nothing written on them. [press]: it does something when it is pressed. */
    class Name(val label: String, val id: String = "", val press: Boolean = true, val field: Boolean = false)

    /** Other names of the same button: "clear" is "AC" on a calculator. */
    fun twins(label: String): List<String> { val l = Like.plain(label); return Brain.TWINS.filter { l in it }.flatten().filter { it != l }.distinct() }

    /** The digits in "the 395-626 number", if a number is what was said. */
    fun digits(what: String): String? { val d = what.filter(Char::isDigit); return d.takeIf { it.length >= 3 && it.length * 2 >= what.count { c -> !c.isWhitespace() } - 6 } }

    /** Enough to press something without asking. "Search" and "Security" are not alike, even though they begin alike. */
    const val SURE = 0.78f

    /** The one that fits best, or null if none fits at least as well as [least]. */
    fun best(all: List<Name>, label: String, least: Float): Int? {
        val number = digits(label); val twins = twins(label); var best: Int? = null; var top = 0f
        for ((n, i) in all.withIndex()) {
            var s = fit(i, label); if (twins.isNotEmpty() && s < 0.95f) for (t in twins) s = maxOf(s, twin(i, t))
            if (number != null && i.label.length < 120) { val d = i.label.filter(Char::isDigit); if (d.isNotEmpty() && number in d) s = maxOf(s, if (d == number) 1f else if (d.endsWith(number) || d.startsWith(number)) 0.96f else 0.92f) }
            if (s <= 0f) continue
            if (!i.press) s -= 0.06f; if (i.field) s += 0.01f
            if (s > top) { top = s; best = n }
        }
        return best?.takeIf { top > least }
    }
    /** Another name for it has to be there word for word: a page called "Privacy" is not the "settings and privacy". */
    private fun twin(i: Name, t: String): Float { val l = flat(i.label.ifEmpty { i.id }).removeSuffix(" button").removeSuffix(" icon"); return if (l == t) 0.965f else if (l.startsWith("$t ") && l.length < t.length + 20) 0.9f else 0f }
    private fun flat(s: String) = Like.plain(s).replace(" and ", " ")
    private fun fit(i: Name, label: String): Float {
        val bare = i.label.isEmpty(); val a = flat(i.label.ifEmpty { i.id }); val b = flat(label); if (a.isEmpty() || b.isEmpty() || a.length > 90) return 0f
        // The inner name is all there is to go by for a picture without words: "btn send". Then the word has to be in it.
        if (bare) return if (a == b) 0.9f else if (" $b " in " $a ") 0.82f + 0.03f * b.length / a.length else 0f
        var s = Like.score(a, b)
        if (a != b && a.startsWith(if (b.length < 3) "$b " else b)) s = maxOf(s, 0.88f) else if ((if (b.length < 3) " $b " else " $b") in "$a ") s = maxOf(s, 0.80f)
        // Two words that merely share a few letters or a sound, like "send" and "sound": better to ask than to press the wrong thing.
        else if (" $a " !in " $b " && Like.spelled(a, b) < 0.74f) s = minOf(s * 0.8f, 0.7f)
        // Of two that fit, the one with less around it is more likely meant.
        return s + 0.03f * minOf(1f, b.length / a.length.toFloat())
    }

    /** Everything that says [what], for "select all the 833 numbers". */
    fun all(all: List<Name>, what: String): List<Int> {
        val number = digits(what); val plain = Like.plain(what); val one = plain.removeSuffix("s"); if (plain.isEmpty()) return emptyList()
        return all.indices.filter { n -> val i = all[n]; i.press && !i.field && i.label.length < 240 && if (number != null) number in i.label.filter(Char::isDigit) else Like.plain(i.label).let { l -> " $plain" in " $l" || one.length > 2 && " $one " in " $l " } }
    }
}
