package dolls.talk

import dolls.brain.Fact
import dolls.core.Dice
import dolls.mind.Topic

/** What taps bring up, as chosen in the settings. */
class Taste(var facts: Boolean = true, var jokes: Boolean = true, var thoughts: Boolean = true, var own: List<String> = emptyList())

/** Finds the next thing to say and makes sure nobody repeats themselves too soon. */
class Chatter(val taste: Taste = Taste(), seed: Long = System.nanoTime()) {
    private val dice = Dice(seed)
    private val said = LinkedHashSet<String>()
    private var taps = 0
    private var script: Iterator<String>? = null

    /** The line for [topic], or null if there is nothing sensible to say. */
    fun line(topic: Topic, doll: String, other: String? = null, hour: Int = 12, battery: Int = 80): String? = when (topic) {
        Topic.TAP, Topic.THOUGHT -> tap(doll, topic == Topic.THOUGHT, hour)
        Topic.MEET -> { val own = Lines.pairs[setOf(doll, other ?: "")]; val s = if (own != null && dice.chance(0.6f)) dice.pick(own) else fresh(Lines.chats) { it[0] }; script = s.iterator(); script!!.next() }
        Topic.REPLY -> script?.takeIf { it.hasNext() }?.next()
        else -> Lines.topics[topic]?.let { fresh(it) { l -> l } }?.replace("{battery}", "$battery")
    }

    fun tell(fact: Fact, doll: String, name: String): String? = when (fact) {
        Fact.JOKE -> fresh(Lines.jokes) { it }; Fact.FACT -> fresh(Lines.facts) { it }; Fact.THOUGHT -> fresh(Lines.thoughts + Lines.own[doll].orEmpty()) { it }
        Fact.HELLO -> fresh(Lines.topics.getValue(Topic.HELLO)) { it }; Fact.THANKS -> fresh(Lines.thanks) { it }; Fact.WHO -> (Lines.who[doll] ?: "I'm {name}!").replace("{name}", name); Fact.HOW -> fresh(Lines.how) { it }
        Fact.LOVE -> fresh(Lines.love) { it }; Fact.BYE -> fresh(Lines.bye) { it }; Fact.MORNING -> fresh(Lines.topics.getValue(Topic.MORNING)) { it }; Fact.NIGHT -> fresh(Lines.night) { it }; Fact.PRAISE -> fresh(Lines.praise) { it }; Fact.SORRY -> fresh(Lines.sorry) { it }
        else -> null
    }
    fun pick(from: List<String>) = fresh(from) { it }

    private fun tap(doll: String, aloud: Boolean, hour: Int): String {
        taps++
        if (!aloud && taps in intArrayOf(3, 9, 18, 32, 60) || !aloud && taps > 60 && dice.chance(0.02f)) return fresh(Lines.tips) { it }
        if (!aloud && hour in 0..4 && dice.chance(0.2f)) return fresh(Lines.topics.getValue(Topic.NIGHT)) { it }
        val pots = ArrayList<Pair<List<String>, Float>>()
        pots += Lines.own[doll].orEmpty() to 3.2f
        if (taste.facts) pots += Lines.facts to (if (aloud) 1.2f else 3f)
        if (taste.jokes) pots += Lines.jokes to 2.4f
        if (taste.thoughts) pots += Lines.thoughts to 3f
        if (taste.own.isNotEmpty()) pots += taste.own to 1.6f
        // A pot that is nearly used up gets picked less often.
        val w = pots.map { (l, k) -> k * (0.10f + 0.90f * l.count { it !in said } / l.size.coerceAtLeast(1)) }
        var r = dice.f() * w.sum(); var i = 0
        while (i < w.size - 1) { r -= w[i]; if (r <= 0f) break; i++ }
        val pot = pots[i]
        return fresh(pot.first.ifEmpty { Lines.thoughts }) { it }
    }

    private fun <T> fresh(all: List<T>, key: (T) -> String): T {
        val left = all.filter { key(it) !in said }
        if (left.isEmpty()) { all.forEach { said.remove(key(it)) }; return dice.pick(all).also { said += key(it) } }
        val x = dice.pick(left); said += key(x)
        while (said.size > 260) said.remove(said.first())
        return x
    }
}
