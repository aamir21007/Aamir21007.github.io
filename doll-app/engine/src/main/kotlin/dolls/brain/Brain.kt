package dolls.brain

import java.time.LocalDateTime

/** Turns spoken phrases into things to do. Works entirely on the phone, without a network. */
class Brain(var book: Book = Book()) {
    /** Waiting for the rest of a command, for example the text of a message. */
    var open: Act.Ask? = null

    /**
     * Speech recognisers offer several guesses; the one that makes the most sense wins.
     * Returns null when nothing fits.
     */
    fun understand(guesses: List<String>, now: LocalDateTime = LocalDateTime.now()): Plan? {
        val waiting = open
        if (waiting != null) { open = null; for (g in guesses) answer(waiting, g, now)?.let { return finish(it) } }
        return guesses.take(5).mapIndexedNotNull { i, g -> read(g, now, 0)?.let { Plan(it.steps, it.score * (1f - i * 0.03f), it.heard) } }.maxByOrNull { it.score }?.let(::finish)
    }

    /**
     * Whether a cleverer mind should have a look, if there is one: nothing fits well, it is a question for the
     * outside world or for the calendar (which the doll itself can only open), or one sentence seems to hold more
     * wishes than were found in it.
     */
    fun puzzling(plan: Plan?, said: String): Boolean {
        if (plan == null || plan.score < SURE || plan.steps.any { it is Act.Look || it is Act.Cannot || it is Act.Agenda }) return true
        val a = plan.steps.last()
        val greedy = a is Act.Send || a is Act.Search || a is Act.Go || a is Act.Play || a is Act.Note || a is Act.Remind || a is Act.Event || a is Act.ListAdd || a is Act.Mail || a is Act.Type || a is Act.Say || a is Act.Ask
        return greedy && MORE.containsMatchIn(" " + Phrase(said).line + " ")
    }

    private fun finish(p: Plan): Plan { open = p.steps.lastOrNull() as? Act.Ask; return p }

    private fun read(raw: String, now: LocalDateTime, depth: Int): Plan? {
        val p = Phrase(raw); if (p.size == 0) return null
        recipe(p, now, depth)?.let { return it }
        // "Read my messages": to the app, and then what it says there. Whoever has the AI gets a better answer from that.
        READS.matchEntire(p.line)?.let { m -> one(Phrase(when (m.groupValues[1][0]) { 'w' -> "open whatsapp"; 'n' -> "show notifications"; 'e', 'i' -> "check my email"; else -> if (m.groupValues[1].startsWith("mail")) "check my email" else "open messages" }), now)?.let { return Plan(it.steps + Act.Wait(2) + Act.Hand(Press.READ), 0.70f, raw) } }
        // "Swap Pom for Quip" is one going home and another one coming out.
        SWAP.matchEntire(p.line)?.let { m -> read("send ${m.groupValues[1]} home and call ${m.groupValues[2]}", now, 3)?.takeIf { it.steps.size == 2 && it.steps.all { s -> s is Act.Doll } }?.let { return Plan(it.steps, it.score, raw) } }
        several(p, now)?.let { return it }
        val whole = one(p, now)
        // Several commands in one breath. Only split where both halves stand on their own.
        if (p.size > 3 && depth < 4) for (g in JOINS) {
            val n = g.split(' ').size
            for (i in 1 until p.size - n) if (p.part(i, i + n).line == g) {
                val left = one(p.part(0, i), now) ?: continue
                // "text mom I'm late and call dad": loose joins must not cut into a message.
                val clear = g != "and"; val a = left.steps.last()
                // "Tell Mom good night and set an alarm for seven": the second half can only be meant for the phone.
                val mine = a is Act.Send && MINE.containsMatchIn(p.part(i + n).line)
                if (!clear && !mine && (left.score < 0.9f || a is Act.Send || a is Act.Note || a is Act.Type || a is Act.Remind || a is Act.ListAdd || a is Act.Mail)) continue
                if ((a is Act.Look || a is Act.Search && a.where == Where.WEB) && left.score < 0.8f || a is Act.Ask) continue
                val right = read(p.part(i + n).text, now, depth + 1) ?: continue
                if (right.score < (if (clear) 0.74f else 0.88f)) continue
                val score = minOf(left.score, right.score)
                // "Open the camera and take a photo" is one thing.
                if (whole == null || mine || score >= whole.score - (if (clear) 0.20f else 0.02f)) return Plan(left.steps + (if (a is Act.Shoot && right.steps[0] == a) right.steps.drop(1) else right.steps), score, raw)
            }
        }
        return whole
    }

    /** "Text Mom and Dad that I'm late" is a message to each of them. */
    private fun several(p: Phrase, now: LocalDateTime): Plan? {
        for (i in 2 until p.size - 1) {
            if (p.word(i) != "and") continue
            val right = Grammar.name(p, i + 1, book); if (right == 0) continue
            // Everybody who stands before the "and".
            val names = ArrayList<Phrase>(); var from = i
            while (from > 1) { val n = (minOf(3, from - 1) downTo 1).firstOrNull { n -> Grammar.name(p.part(from - n, from), 0, book) == n } ?: break; names.add(0, p.part(from - n, from)); from -= n }
            if (names.isEmpty()) continue
            names += p.part(i + 1, i + 1 + right)
            val plans = names.map { n -> one(Phrase("${p.part(0, from).text} ${n.text} ${p.part(i + 1 + right).text}"), now) ?: return null }; val steps = plans.map { it.steps.single() }; val score = plans.minOf { it.score }
            if (steps.all { it is Act.Send } && steps.distinctBy { (it as Act.Send).body }.size == 1 && steps.distinctBy { (it as Act.Send).who }.size == names.size) return Plan(steps, score, p.text)
            if (steps.all { it is Act.Ask && it.gap == Gap.BODY }) return Plan(listOf((steps[0] as Act.Ask).copy(question = "What should I tell them?", people = steps.flatMap { (it as Act.Ask).people })), score, p.text)
        }
        return null
    }

    private fun one(phrase: Phrase, now: LocalDateTime): Plan? {
        val full = phrase.trimmed(book.names); val short = full.withoutTail()
        var best: Plan? = null
        // The phrase as said comes first: "wake up" is a command, "now" can be part of a message.
        for (p in listOf(phrase, full, short).distinctBy { it.line }) for (r in Grammar.rules) {
            if (r.free && p === short && short !== full) continue
            if (best != null && r.sure <= best.score) continue
            for (pattern in r.patterns) {
                val m = pattern.match(p) ?: continue
                val c = Context(book, now); var act = r.body(c, m) ?: continue
                if (act is Act.Search && act.what.isEmpty()) act = act.copy(what = full.text) else if (act is Act.Look && act.what.isEmpty()) act = act.copy(what = full.text)
                val score = r.sure * c.fit
                if (best == null || score > best.score) best = Plan(listOf(act), score, phrase.text)
                break
            }
        }
        return best
    }

    /** The person's own commands beat everything else. */
    private fun recipe(p: Phrase, now: LocalDateTime, depth: Int): Plan? {
        if (depth > 2) return null
        val lines = listOf(p.line, p.trimmed(book.names).withoutTail().line)
        val hit = book.recipes.filter { it.on && it.steps.isNotEmpty() }.map { r -> r to r.says.maxOf { s -> lines.maxOf { Like.score(it, s).let { v -> if (v >= 0.98f) 1f else if (s.length > 5 && v > 0.9f && it.split(' ').size == s.trim().split(' ').size) v else 0f } } } }.maxByOrNull { it.second } ?: return null
        if (hit.second < 0.9f) return null
        val steps = hit.first.steps.flatMap { s -> read(s, now, depth + 1)?.steps ?: listOf(Act.Cannot("I don’t know how to “$s”.")) }
        return Plan(steps, hit.second, p.text)
    }

    /** Fills the gap a question left open. Returns null if the reply is really a new command. */
    private fun answer(ask: Act.Ask, raw: String, now: LocalDateTime): Plan? {
        val p = Phrase(raw); if (p.size == 0) return null
        val fresh = one(p, now)
        if (fresh != null && fresh.steps[0] is Act.Cancel) return fresh
        fun plan(a: Act) = Plan(listOf(a), 1f, raw)
        return when (ask.gap) {
            Gap.BODY -> Plan(ask.people.map { Act.Send(it, Grammar.tidy(raw), ask.via) }, 1f, raw)
            Gap.PERSON -> read(if (ask.call) (if (ask.video) "video call $raw" else "call $raw") else if (ask.via == Via.WHATSAPP) "whatsapp $raw" else "text $raw", now, 3)?.takeIf { it.steps[0] !is Act.Cannot || (fresh?.score ?: 0f) < 0.9f }
            Gap.WHICH -> {
                val n = Numbers.all(p.line.removePrefix("the ").removePrefix("number "))?.toInt() ?: ORDER.indexOfFirst { it == p.line.removePrefix("the ").removeSuffix(" one") }.let { it + 1 }
                val pick = ask.people.getOrNull(n - 1) ?: Like.best(p.line, ask.people) { "${it.name} ${it.kind}" }?.takeIf { it.second > 0.6f }?.first ?: ask.options.indexOfFirst { Like.score(p.line, it) > 0.7f }.let { ask.people.getOrNull(it) } ?: return null
                plan(if (ask.call) Act.Call(pick, ask.via, ask.video) else if (ask.body.isBlank()) Act.Ask("What should I tell ${pick.name}?", Gap.BODY, people = listOf(pick), via = ask.via) else Act.Send(pick, Grammar.tidy(ask.body), ask.via))
            }
            Gap.TIMER -> Times.span(p.trimmed().withoutTail().line.removePrefix("for "))?.let { plan(Act.Timer(it, "")) }
            Gap.ALARM -> Grammar.alarm(p.trimmed().withoutTail().line, now, true)?.let { plan(it) }
            Gap.REMIND_WHAT -> if (fresh != null && fresh.score > 0.97f) null else if (ask.body.isBlank()) read("remind me to $raw", now, 3) else Times.moment(ask.body, now)?.let { plan(Act.Remind(it.at, Grammar.tidy(raw), it.days)) }
            Gap.NOTE -> plan(Act.Note(Grammar.tidy(raw)))
            Gap.LIST -> read("add $raw to my list", now, 3)
            Gap.HAND -> HANDS.entries.firstOrNull { (_, w) -> w.any { it in p.line.split(' ') } }?.let { plan(Act.Duel(it.key)) }
            Gap.REMIND_WHEN -> Times.moment(p.trimmed().withoutTail().line, now)?.let { plan(Act.Remind(it.at, ask.body, it.days)) }
        }
    }

    companion object {
        /** Below this it is only a guess. */
        const val SURE = 0.72f
        private val MINE = Regex("^(?:please )?(?:(?:set|start|cancel) (?:an?|the|my) (?:alarm|timer|stopwatch|reminder)|wake me up|play (?:some )?(?:music|a song)|take a screenshot|navigate (?:me )?(?:to|home))\\b")
        private val READS = Regex("(?:please )?(?:(?:read|tell) (?:me |out )?|what are |whats in |any |do i have (?:any )?)(?:my |the )?(?:new |latest |last |unread |recent )*(messages?|texts?|text messages?|sms|emails?|mails?|e mails?|inbox|whats ?apps?|whats ?app messages?|notifications?)(?: to me| out| out loud| aloud| say)?(?: please)?")
        private val SWAP = Regex("(?:please )?(?:swap|switch|exchange|replace|trade) (.+?) (?:for|with|by|against) (.+?)(?: please)?")
        /** "… and put on …": a second wish hiding in the text of the first. */
        private val MORE = Regex(" (?:and|then|also|after that|but) (?:then |also |please |after that )?(?:put|play|turn|switch|set|open|remind|add|call|text|send|start|find|look|order|book|take|show|tell|check|make|write|close|stop|search|message|schedule|save|delete|read|let|give|pick|buy|email|ring) ")
        private val JOINS = listOf("and then", "after that", "then", "and also", "and")
        /** Also what a recogniser makes of them. */
        private val HANDS = mapOf("Rock" to listOf("rock", "rocks", "stone", "rok", "fist"), "Paper" to listOf("paper", "papers", "pepper"), "Scissors" to listOf("scissors", "scissor", "caesars", "sizzers"))
        private val ORDER = listOf("first", "second", "third", "fourth", "fifth", "sixth")
    }
}
