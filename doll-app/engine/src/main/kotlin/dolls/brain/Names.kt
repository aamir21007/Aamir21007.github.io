package dolls.brain

/** Finds out which doll is being spoken to: "Miso, dance!" or "Dance, Miso!". */
object Names {
    /** What speech recognisers make of the dolls' own names. */
    private val alike = mapOf(
        "pom" to "palm pam bomb bom pum pump pawn pong poem paul", "miso" to "me_so mi_so misso mizo meeso missile nieso", "lolo" to "low_low lo_lo lola rolo lulu hello_hello", "boba" to "bubba bobba bo_ba bobo baba boba's",
        "puddle" to "puddles poodle paddle pudel huddle", "ember" to "amber embers umber member emba", "dot" to "dots dott dort dorothy", "quip" to "quick equip whip quips crib grip", "coral" to "choral carol corral quarrel cora", "dune" to "june doon dunes doom tune",
        "rumpus" to "rumpas ruckus rumpuss rompus rump_us romper_us campus grumpus",
    ).mapValues { (_, v) -> v.split(' ').map { it.replace('_', ' ').replace("'", "") } }
    private val greeting = setOf("hey", "hi", "hello", "ok", "okay", "yo", "um", "uh", "so", "dear", "and")

    /** [text] has the name spelled the way the doll is called; [bare] means nothing else was said. */
    class Called(val id: String, val text: String, val bare: Boolean)

    /**
     * [dolls] maps an id to the names it answers to, the current one first. With [loose], words that merely sound
     * like a doll's own name count too, as long as they come first.
     */
    fun called(said: String, dolls: Map<String, List<String>>, loose: Boolean = false): Called? {
        val p = Phrase(said); val w = p.line.split(' ').filter { it.isNotEmpty() }; if (w.isEmpty()) return null
        var from = 0; while (from < w.size - 1 && from < 2 && w[from] in greeting) from++
        fun at(i: Int, n: String): Int { val q = n.split(' '); return if (i >= 0 && i + q.size <= w.size && q.indices.all { w[i + it] == q[it] }) q.size else 0 }
        fun found(id: String, name: String, i: Int, n: Int): Called { val before = p.part(from.coerceAtMost(i), i).text; val after = p.part(i + n).text; return Called(id, listOf(before, name, after).filter { it.isNotBlank() }.joinToString(" "), i == from && i + n == w.size) }
        for ((id, names) in dolls) for (n in names) { val k = at(from, Like.plain(n)); if (k > 0) return found(id, n, from, k) }
        for ((id, names) in dolls) for (n in names) { val q = Like.plain(n); val k = at(w.size - q.count { it == ' ' } - 1, q); if (k > 0 && w.size > k) return found(id, n, w.size - k, k) }
        for ((id, names) in dolls) for (n in names) if (n.length > 3 && ' ' !in Like.plain(n) && Like.score(w[from], n) >= (if (loose) 0.8f else 0.9f)) return found(id, n, from, 1)
        if (loose) for ((id, names) in dolls) if (names.any { it.equals(id, true) }) for (a in alike[id].orEmpty()) { val k = at(from, a); if (k > 0) return found(id, names.first(), from, k) }
        return null
    }
}
