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
    fun understand(said: List<String>, now: LocalDateTime = LocalDateTime.now()): Plan? {
        val guesses = said.map(Heard::trimmed)
        val waiting = open
        if (waiting != null) { open = null; for (g in guesses) answer(waiting, g, now)?.let { return finish(it) } }
        return guesses.take(5).mapIndexedNotNull { i, g -> read(g, now, 0)?.let { Plan(it.steps, it.score * (1f - i * 0.03f), it.heard) } }.maxByOrNull { it.score }?.let(::finish)
    }

    /** Whether [plan] is too weak to be acted on: better to ask what was meant. */
    fun unsure(plan: Plan?) = plan == null || plan.score < WEAK

    /** How far somebody has got with what they are saying, so that nobody is cut off in the middle. Changes nothing. */
    fun sense(said: String, now: LocalDateTime = LocalDateTime.now()): Heard.Sense {
        val waiting = open; val p = (if (waiting != null) answer(waiting, said, now) else null) ?: read(said, now, 0) ?: return Heard.Sense.WORDS
        return when (val a = p.steps.last()) { is Act.Ask -> if (a.gap == Gap.WHICH || a.gap == Gap.SURE) Heard.Sense.WHOLE else Heard.Sense.OPEN; is Act.Huh -> Heard.Sense.WORDS
            is Act.Send, is Act.Note, is Act.Type, is Act.Remind, is Act.Mail, is Act.ListAdd, is Act.Look, is Act.Search, is Act.Event, is Act.Say, is Act.Play, is Act.Watch, is Act.At -> Heard.Sense.TEXT
            is Act.Cannot -> Heard.Sense.WORDS; else -> if (p.score < 0.85f) Heard.Sense.WORDS else Heard.Sense.WHOLE }
    }

    private fun finish(p: Plan): Plan { open = p.steps.lastOrNull() as? Act.Ask; return p }

    /** Every plan passes through here: things that belong together are put together. */
    private fun read(raw: String, now: LocalDateTime, depth: Int): Plan? = (cut(raw, now, depth) ?: clause(raw.replace("¦", " "), now, depth))?.let { Plan(join(it.steps), it.score, it.heard) }

    /** "Open YouTube, then search for cats" happens inside YouTube. */
    private fun join(steps: List<Act>): List<Act> {
        val out = ArrayList<Act>()
        for (a in steps) { val o = (out.lastOrNull() as? Act.Open)?.app
            if (o != null && a is Act.Search && a.where == Where.WEB) { out[out.size - 1] = Grammar.inside(o, a.what); continue }
            if (o != null && a is Act.Play && a.app == null && a.what.isNotBlank() && Grammar.plays(o)) { out[out.size - 1] = a.copy(app = o); continue }
            if (o != null && a is Act.Watch && a.app == null && Grammar.plays(o)) { out[out.size - 1] = a.copy(app = o); continue }
            out += a }
        return out
    }

    /** A comma, a full stop or a breath ("¦") may be the border between two commands, if both halves stand on their own. */
    private fun cut(raw: String, now: LocalDateTime, depth: Int): Plan? {
        if (depth > 6) return null
        for (m in EDGE.findAll(raw)) {
            val a = raw.substring(0, m.range.first).trim(); val b = raw.substring(m.range.last + 1).trim(); if (a.isEmpty() || b.isEmpty() || Phrase(a).line in book.names) continue
            val left = clause(a.replace("¦", " "), now, 3)?.takeIf { it.score >= 0.85f } ?: continue; val last = left.steps.last(); if (last is Act.Ask || last is Act.Cannot || last is Act.Huh) continue
            val right = read(b, now, depth + 1)?.takeIf { it.score >= 0.88f } ?: continue
            // Within somebody's message, a note or a question only a clear command starts something new.
            if ((last is Act.Send || last is Act.Note || last is Act.Type || last is Act.Remind || last is Act.ListAdd || last is Act.Mail || last is Act.Look || last is Act.Search || last is Act.Play || last is Act.Watch) && !plainly(right.steps[0])) continue
            return Plan(left.steps + right.steps, minOf(left.score, right.score), raw)
        }
        return null
    }
    /** Nobody would write this to somebody else. */
    private fun mine(a: Act, said: String) = when (a) { is Act.Call -> a.who.name != a.who.number; is Act.Send -> a.who.name != a.who.number && !said.startsWith("ask ") && !said.startsWith("tell "); is Act.Open, is Act.Alarm, is Act.Timer -> true; is Act.Play -> said.startsWith("play some") || said.startsWith("put on") || said.startsWith("play the song") || a.app != null; is Act.Watch -> a.app != null; is Act.Media -> "music" in said || "song" in said; is Act.Search -> said.startsWith("search") || said.startsWith("google"); is Act.Go -> said.startsWith("navigate"); is Act.Quit -> true; else -> false }
    /** Things only a phone or a doll can be asked for. */
    private fun plainly(a: Act) = waits(a) && a !is Act.Do && a !is Act.Doll && a !is Act.Tell && a !is Act.Nap || a is Act.Alarm || a is Act.Timer || a is Act.Remind || a is Act.At || a is Act.Watch || a is Act.Search || a is Act.Tap || a is Act.Scroll || a is Act.Quit

    private fun clause(raw: String, now: LocalDateTime, depth: Int): Plan? {
        val p = Phrase(raw); if (p.size == 0) return null
        recipe(p, now, depth)?.let { return it }
        // "Search karo" and "message bhejo" are Hindi, "text Mom main aa raha hoon" is an English command with Hindi in it.
        if (depth < 5 && Hindi.likely(raw)) {
            val mixed = ENGLISH.containsMatchIn(p.line)
            val direct = if (mixed) one(p, now)?.takeIf { it.score >= 0.9f && it.steps[0] !is Act.Cannot && (it.steps[0] is Act.Send || it.steps[0] is Act.Play || it.steps[0] is Act.Note) } else null
            if (direct == null) Hindi.english(raw)?.let { all -> val plans = all.map { read(it, now, 5) }; if (plans.any { it != null }) return Plan(plans.flatMapIndexed { i, x -> x?.steps ?: listOf(Act.Huh(all[i])) }, plans.filterNotNull().minOf { it.score }, raw) }
        }
        // "First …", "and finally …": only says where in the row it stands.
        START.matchEntire(p.line)?.let { m -> val n = p.size - m.groupValues[1].split(' ').size; val rest = p.part(n); val plan = if (rest.size > 1 && (one(p, now)?.score ?: 0f) < 0.95f) read(rest.text, now, depth + 1) else null; if (plan != null && plan.score > 0.8f) return Plan(plan.steps, plan.score, raw) }
        // "Read my messages": to the app, and then what it says there.
        READS.matchEntire(p.line)?.let { m -> one(Phrase(when (m.groupValues[1][0]) { 'w' -> "open whatsapp"; 'n' -> "show notifications"; 'e', 'i' -> "check my email"; else -> if (m.groupValues[1].startsWith("mail")) "check my email" else "open messages" }), now)?.let { return Plan(it.steps + Act.Wait(2) + Act.Hand(Press.READ), 0.70f, raw) } }
        // "Swap Pom for Quip" is one going home and another one coming out.
        SWAP.matchEntire(p.line)?.let { m -> read("send ${m.groupValues[1]} home and call ${m.groupValues[2]}", now, 3)?.takeIf { it.steps.size == 2 && it.steps.all { s -> s is Act.Doll } }?.let { return Plan(it.steps, it.score, raw) } }
        later(p, now, depth)?.let { return it }
        several(p, now)?.let { return it }
        val whole = one(p, now); var half: Plan? = null
        // Several commands in one breath. Only split where both halves stand on their own.
        if (p.size > 3 && depth < 7) for (i in 1 until p.size - 1) {
            val g = JOINS.firstOrNull { g -> val n = g.count { it == ' ' } + 1; i + n < p.size && p.part(i, i + n).line == g } ?: continue; val n = g.count { it == ' ' } + 1
            val left = later(p.part(0, i), now, 4) ?: one(p.part(0, i), now) ?: START.matchEntire(p.part(0, i).line)?.let { m -> p.part(i - m.groupValues[1].split(' ').size, i).takeIf { it.size > 0 }?.let { one(it, now) } } ?: continue
            // "text mom I'm late and call dad": loose joins must not cut into a message.
            val clear = g != "and" && g != "plus"; val a = left.steps.last()
            // "Tell Mom good night and set an alarm for seven": the second half can only be meant for the phone.
            val next = p.part(i + n); val mine = a is Act.Send && (MINE.containsMatchIn(next.line) || !clear && read(next.text, now, 6)?.let { it.score > 0.89f && mine(it.steps[0], next.line) } == true)
            if (!clear && !mine && (left.score < 0.9f || a is Act.Send || a is Act.Note || a is Act.Type || a is Act.Remind || a is Act.ListAdd || a is Act.Mail)) continue
            if ((a is Act.Look || a is Act.Search && a.where == Where.WEB) && left.score < 0.8f || a is Act.Ask) continue
            val right = read(p.part(i + n).text, now, depth + 1)
            // The first half is clear and the second is not: do the one, and ask about the other.
            if (right == null) { if (half == null && (clear && left.score >= 0.9f || left.score >= 0.97f && a is Act.Open) && plainly(a) && a !is Act.Send && a !is Act.Search && a !is Act.Play && a !is Act.Watch) half = Plan(left.steps + Act.Huh(p.part(i + n).text), 0.9f, raw); continue }
            if (right.score < (if (clear) 0.74f else 0.88f)) continue
            val score = minOf(left.score, right.score)
            // "Open the camera and take a photo" is one thing.
            if (whole == null || mine || score >= whole.score - (if (clear) 0.20f else 0.02f)) return Plan(left.steps + (if (a is Act.Shoot && right.steps[0] == a) right.steps.drop(1) else right.steps), score, raw)
        }
        if (half != null && (whole == null || whole.steps[0] is Act.Cannot || whole.score < 0.86f)) return half
        return whole ?: Grammar.times(p.trimmed(book.names).withoutTail(), now).firstNotNullOfOrNull { (rest) -> one(rest, now)?.takeIf { it.steps.single() is Act.Cannot && it.score > 0.85f } }
    }

    /** "Call Mom at five", "in ten minutes turn off the torch": done when the time has come. */
    private fun later(p: Phrase, now: LocalDateTime, depth: Int): Plan? {
        val full = p.trimmed(book.names).withoutTail(); if (full.size < 3) return null
        during(full, now)?.let { return it }
        // Things to wait for that are no time.
        VAGUE.find(full.line)?.let { v ->
            val rest = full.part(0, full.line.substring(0, v.range.first).split(' ').size); val plan = one(rest, now)
            if (plan != null && plan.score >= 0.88f && plan.steps.all { waits(it) && it !is Act.Send && it !is Act.Search && it !is Act.Play }) return Plan(listOf(Act.Cannot(if (v.groupValues[1].isEmpty()) "*When* exactly?| Give me a time, like “at five”." else "I can only wait for a *time,*| like “at five”.")), plan.score, p.text)
        }
        for ((rest, m, last) in Grammar.times(full, now)) {
            // A time in front holds for everything that follows.
            val plan = several(rest, now) ?: one(rest, now)?.takeIf { it.score >= 0.88f } ?: (if (last || depth > 2) null else read(rest.text, now, 3)) ?: continue; if (plan.score < 0.88f || !plan.steps.all(::waits)) continue
            // "Text Mom I'll be there at five": here the time is part of the message.
            if (last && plan.steps.any { it is Act.Send && !GREETS.containsMatchIn(it.body.lowercase()) }) continue
            val wait = java.time.Duration.between(now, m.at).seconds
            // A few seconds are waited for on the spot. Longer than that, and other commands would have to wait as well.
            return if (m.days.isEmpty() && wait in 1..20) Plan(listOf(Act.Wait(wait.toInt())) + plan.steps, plan.score, p.text) else Plan(listOf(Act.At(m.at, Grammar.tidy(rest.text), m.days)), plan.score, p.text)
        }
        return null
    }
    /** "The torch for five minutes", "silence the phone until eight": done now, and undone again. */
    private fun during(p: Phrase, now: LocalDateTime): Plan? {
        val i = (p.size - 2 downTo 1).firstOrNull { p.word(it) == "for" || p.word(it) == "until" || p.word(it) == "till" } ?: return null; val rest = p.part(i + 1).line
        val end = if (p.word(i) == "for") Times.span(rest)?.let { now.plusSeconds(it.toLong()) } else (Times.moment("at $rest", now) ?: Times.moment(rest, now))?.at; if (end == null) return null
        val plan = one(p.part(0, i), now)?.takeIf { it.score >= 0.88f } ?: return null; val a = plan.steps.single()
        // "Play some music, then set a timer for ten minutes": the ten minutes belong to the timer.
        if (a is Act.Play && LINKS.containsMatchIn(a.what)) return null
        val undo = when {
            a is Act.Torch && a.on != false -> "Turn off the torch"; a is Act.Quiet && a.on -> "Turn off do not disturb"; a is Act.Ringer && a.mode < 2 -> "Turn the ringer on"; a is Act.Silent && a.on -> "Turn off silent mode"
            a is Act.Volume && a.level == Level.MUTE -> "Unmute"; a is Act.Play || a is Act.Media && a.key == Key.PLAY -> "Pause the music"; a is Act.Nap && a.on -> "Wake up"; else -> return null
        }
        return Plan(listOf(a, Act.At(end, undo)), plan.score, p.text)
    }
    /** What can be done by itself later on. Alarms, reminders and questions have a time of their own. */
    private fun waits(a: Act) = when (a) {
        is Act.Send, is Act.Call, is Act.Open, is Act.Go, is Act.Play, is Act.Media, is Act.Torch, is Act.Volume, is Act.Bright, is Act.Ringer, is Act.Quiet, is Act.Panel, is Act.Turn, is Act.Shoot, is Act.Silent, is Act.Nap, is Act.Do, is Act.Doll, is Act.AllDolls, is Act.Theme, is Act.Physics, is Act.Wear -> true
        is Act.Watch, is Act.Quit -> true; is Act.Search -> a.where != Where.WEB; is Act.Hand -> a.press != Press.READ; is Act.Tell -> a.fact == Fact.JOKE || a.fact == Fact.FACT; else -> false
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
            Gap.SURE -> { val yes = Hindi.yes(raw) ?: YES.matches(p.line).takeIf { it }; val pick = ask.people.firstOrNull()
                if (yes == true && pick != null) plan(if (ask.call) Act.Call(pick, ask.via, ask.video) else if (ask.body.isBlank()) Act.Ask("What should I tell ${pick.name}?", Gap.BODY, people = listOf(pick), via = ask.via) else Act.Send(pick, Grammar.tidy(ask.body), ask.via))
                else if (yes == false) plan(Act.Ask(if (ask.call) "Who should I *call* then?" else "Who is it *for* then?", Gap.PERSON, via = ask.via, body = ask.body, call = ask.call, video = ask.video)) else answer(ask.copy(gap = Gap.PERSON), raw, now) }
            Gap.BODY -> Plan(ask.people.map { Act.Send(it, Grammar.tidy(raw), ask.via) }, 1f, raw)
            Gap.PERSON -> read(Hindi.roman(raw).replace(Regex(" (?:ko|se)[.!?]*$", RegexOption.IGNORE_CASE), "").let { who -> (if (ask.call) (if (ask.video) "video call $who" else "call $who") else if (ask.via == Via.WHATSAPP) "whatsapp $who" else "text $who") + if (!ask.call && ask.body.isNotBlank()) " saying ${ask.body}" else "" }, now, 5)?.takeIf { it.steps[0] !is Act.Cannot || (fresh?.score ?: 0f) < 0.9f }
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
        const val WEAK = 0.68f
        /** A border between two sentences, as speech recognisers and people who type leave it. */
        private val EDGE = Regex("\\s*¦\\s*|[,;!?।]\\s+|(?<=[a-z\\d]{2})\\.\\s+")
        /** Starts like an English command, whatever comes after. */
        private val ENGLISH = Regex("^(?:please )?(?:text|tell|send|whatsapp|message|write|play|note|remind|type|say) (?!(?:karo|kar|karna|kar do|bhejo|bhej|likho|likh)\\b)")
        private val START = Regex("^(?:and )?(?:first of all|first|firstly|to start with|to begin with|second|secondly|third|thirdly|next|finally|lastly|last|after that|afterwards|then|also|while youre at it|meanwhile|at the same time|in the meantime|(?:then )?(?:proceed|continue|go on) (?:with|to)|start (?:with|by)|now) (.+)$")
        private val LINKS = Regex("\\b(?:then|after that|afterwards|and (?:also |please )?(?:set|start|turn|switch|open|call|text|tell|send|remind|put|make|take|show|search|scroll))\\b")
        private val YES = Regex("(?:yes|yeah|yep|sure|right|correct|exactly|thats (?:right|him|her|it|the one)|do it)(?: please)?")
        /** The first group is there if it is something that happens, not just "some time". */
        private val VAGUE = Regex(" (?:(?:later(?: today| on)?|some ?time(?: later| soon)?|soon|eventually)$|(when(?:ever)?|as soon as|once|after|before|if|unless|while) (?!(?:you (?:can|want|like|have|are|get|could|would)|youre|possible|that$|more$|again$|i forget)\\b).+$)")
        /** Messages that nobody would put a time into. */
        private val GREETS = Regex("^(?:good (?:morning|night|evening|afternoon)|hello|hi|hey|happy .+|merry .+|i (?:love|miss) you|sweet dreams|sleep well|good luck)[!. ]*$")
        private val MINE = Regex("^(?:please )?(?:(?:set|start|cancel) (?:an?|the|my) (?:alarm|timer|stopwatch|reminder)|wake me up|play (?:some )?(?:music|a song)|take a screenshot|navigate (?:me )?(?:to|home))\\b")
        private val READS = Regex("(?:please )?(?:(?:read|tell) (?:me |out )?|what are |whats in |any |do i have (?:any )?)(?:my |the )?(?:new |latest |last |unread |recent )*(messages?|texts?|text messages?|sms|emails?|mails?|e mails?|inbox|whats ?apps?|whats ?app messages?|notifications?)(?: to me| out| out loud| aloud| say)?(?: please)?")
        private val SWAP = Regex("(?:please )?(?:swap|switch|exchange|replace|trade) (.+?) (?:for|with|by|against) (.+?)(?: please)?")
        private val JOINS = listOf("and while youre at it", "while youre at it", "and at the same time", "and in the meantime", "and once thats done", "and when thats done", "at the same time", "in the meantime", "once thats done", "when thats done", "when youre done", "and after that", "and then", "after that", "and afterwards", "afterwards", "and meanwhile", "meanwhile", "and finally", "finally", "and lastly", "lastly", "followed by", "then", "and also", "and next", "as well as", "plus", "and")
        /** Also what a recogniser makes of them. */
        private val HANDS = mapOf("Rock" to listOf("rock", "rocks", "stone", "rok", "fist"), "Paper" to listOf("paper", "papers", "pepper"), "Scissors" to listOf("scissors", "scissor", "caesars", "sizzers"))
        private val ORDER = listOf("first", "second", "third", "fourth", "fifth", "sixth")
    }
}
