package dolls.brain

import java.time.LocalDateTime

/** Turns spoken phrases into things to do. Works entirely on the phone, without a network. */
class Brain(var book: Book = Book()) {
    /** Waiting for the rest of a command, for example the text of a message. */
    var open: Act.Ask? = null
    /** What is on the screen, if a doll can see it. */
    @Volatile var scene: Scene? = null
    private val chat get() = scene?.chat == true
    /** Who was written to or called last, and when: "him", "her" and "them", for a quarter of an hour. */
    private var them: Pair<Person, LocalDateTime>? = null
    /** The last message, just as long: "send the same to Priya". */
    private var told: Pair<Act.Send, LocalDateTime>? = null
    /** Whether that message was the very last thing: only then "send it to Priya" can mean it. */
    private var just = false
    /** The last question about the weather, for "and tomorrow?". */
    private var sky: Pair<String, LocalDateTime>? = null
    private fun sky(steps: List<Act>) = (steps.lastOrNull() as? Act.Look)?.what?.takeIf { it.startsWith("weather") }

    /**
     * Speech recognisers offer several guesses; the one that makes the most sense wins.
     * Returns null when nothing fits. [loose]: a command may be hidden among other words.
     */
    fun understand(said: List<String>, now: LocalDateTime = LocalDateTime.now(), loose: Boolean = true): Plan? {
        val guesses = said.map(Heard::trimmed).filter { it.isNotBlank() }
        val waiting = open
        if (waiting != null) { open = null; for (g in guesses) answer(waiting, g, now)?.let { return finish(it, now) } }
        fun best(all: List<String>, less: Float) = all.mapIndexedNotNull { i, g -> read(g, now, 0)?.let { Plan(it.steps, it.score * (1f - i * 0.03f) * less, it.heard) } }.maxByOrNull { it.score }
        var plan = best(guesses.take(7), 1f)
        // Nothing sensible? Then words were lost, misheard or wrapped into many others.
        if (vain(plan)) (best(guesses.take(3).flatMap(Mend::ways).distinct().take(9), 0.97f) ?: best(guesses.take(2).map(Mend::clean).filter { it !in guesses }, 0.97f))?.takeIf { !vain(it) }?.let { plan = it }
        if (vain(plan)) best(guesses.take(4).mapNotNull { g -> LEAD.find(g)?.let { g.substring(it.value.length) } }, 0.96f)?.takeIf { !vain(it) }?.let { plan = it }
        if (loose && vain(plan)) guesses.take(3).firstNotNullOfOrNull { within(Mend.clean(it), now) }?.let { plan = it }
        return plan?.let { finish(it, now) }
    }
    /** What people say before they come to the point. */
    private val LEAD = Regex("^(?:(?:oh|ooh|ah|uh|um|huh|hmm|so|well|right|okay|ok|alright|hey|yeah|yes|yep|great|cool|nice|good|perfect|now|then|and|wow|whoa|thanks|thank you)\\b[ ,.!¦]*)+(?=\\S)", RegexOption.IGNORE_CASE)
    /** Better than nothing at the most. */
    private fun vain(p: Plan?) = p == null || p.steps.all { it is Act.Cannot && it.ask?.gap == Gap.SHOP || it is Act.Huh } || p.score < 0.8f && p.steps.size == 1
    /** Somewhere in all of this is a command: "so I was wondering if you could maybe open WhatsApp". */
    private fun within(raw: String, now: LocalDateTime): Plan? {
        val p = Phrase(raw); if (p.size !in 4..40) return null
        for (i in 1 until p.size - 1) {
            if (p.word(i) !in STARTS || p.word(i) == "what" || p.word(i) == "whats" || p.word(i) == "find" || p.word(i - 1) in UNLIKE || p.word(i - 1) == "to" && (i < 2 || p.word(i - 2) !in WISHES)) continue
            val r = read(p.part(i).text, now, 2)?.takeIf { it.score >= 0.92f && it.steps.none { a -> a is Act.Cannot || a is Act.Huh || a is Act.Look || a is Act.Say } } ?: continue
            return Plan(r.steps, r.score * 0.9f, raw)
        }
        return null
    }
    /**
     * Nobody has been called, somebody just speaks near the phone. Whether they really want [p] done: people also talk to
     * each other, and nothing may happen because of that. [near]: they have only just asked for something.
     */
    fun meant(p: Plan?, near: Boolean): Boolean {
        val a = p?.steps?.firstOrNull() ?: return false; val said = p.heard.lowercase()
        return when (a) {
            // Clearly an order, only not one that can be carried out like that: this deserves an answer.
            is Act.Huh -> false; is Act.Cannot -> near && (p.score >= 0.89f && a.ask?.gap == Gap.PERSON || COMMAND.containsMatchIn(said))
            is Act.Look -> near && p.score >= 0.7f && !(GOSSIP.containsMatchIn(said) && !ASKED.containsMatchIn(said)); is Act.Chat, is Act.Say -> near && p.score >= (if (a is Act.Say) 0.9f else 0.7f)
            is Act.Tell -> near || a.fact in FACTS; is Act.TapNumber -> near && p.score >= 0.7f; else -> p.score >= if (near) 0.8f else 0.86f
        }
    }

    private val COMMAND = Regex("^(?:please |now |then |and |ok(?:ay)?,? |(?:can|could|would) you (?:please )?)*(?:open|start|launch|play|call|send|message|text|search|find|look for|go to|turn|switch|set|close|show|tap|click|press|select|delete)\\b")
    /** "Did you see the match?", "Should we eat something?": that is what people ask each other, unless it goes on like "can you tell me ...". */
    private val GOSSIP = Regex("^(?:so |and |but |hey |oh |well |yeah |no |ok(?:ay)?,? )*(?:did|do|does|have|has|had|are|am|was|were|will|would|should|shall|can|could|may|might|don.t|didn.t|haven.t|aren.t|won.t|can.t)\\s+(?:you|we|i|they|he|she|your|my|our)\\b")
    private val ASKED = Regex("^\\W*(?:(?:can|could|would|will) you|do you know)\\b")

    /** The same for somebody who speaks without calling anybody. Null if that is nobody's business here; then nothing of it is remembered. */
    fun overhear(said: List<String>, near: Boolean, now: LocalDateTime = LocalDateTime.now()): Plan? {
        val ask = open; val a = them; val b = told; val c = just; val d = sky; val p = understand(said, now, loose = false); if (meant(p, near)) return p
        open = ask; them = a; told = b; just = c; sky = d; return null
    }

    /** Whether [plan] is too weak to be acted on: better to ask what was meant. */
    fun unsure(plan: Plan?) = plan == null || plan.score < WEAK

    /** How far somebody has got with what they are saying, so that nobody is cut off in the middle. Changes nothing. */
    fun sense(said: String, now: LocalDateTime = LocalDateTime.now()): Heard.Sense {
        val waiting = open; val p = (if (waiting != null) answer(waiting, said, now) else null) ?: read(said, now, 0) ?: return Heard.Sense.WORDS
        return when (val a = p.steps.last()) { is Act.Ask -> if (a.gap == Gap.WHICH || a.gap == Gap.SURE) Heard.Sense.WHOLE else Heard.Sense.OPEN; is Act.Huh -> Heard.Sense.WORDS
            is Act.Send, is Act.Note, is Act.Type, is Act.Remind, is Act.Mail, is Act.ListAdd, is Act.Look, is Act.Search, is Act.Event, is Act.Say, is Act.Play, is Act.Watch, is Act.At, is Act.Pick -> Heard.Sense.TEXT
            is Act.Here -> if (a.text.isEmpty()) Heard.Sense.WHOLE else Heard.Sense.TEXT
            is Act.Cannot -> Heard.Sense.WORDS; else -> if (p.score < 0.85f) Heard.Sense.WORDS else Heard.Sense.WHOLE }
    }

    private fun finish(p: Plan, now: LocalDateTime): Plan { open = p.steps.lastOrNull() as? Act.Ask; person(p.steps)?.let { them = it to now }; just = last(p.steps) != null; last(p.steps)?.let { told = it to now }; sky(p.steps)?.let { sky = it to now }; return p }
    private fun person(steps: List<Act>): Person? = steps.asReversed().firstNotNullOfOrNull { (it as? Act.Send)?.who ?: (it as? Act.Call)?.who }
    /** Reads on while "him" and "her" are the person of [steps]. */
    private fun <T> about(steps: List<Act>, now: LocalDateTime, read: () -> T): T { val was = them; val had = told; val js = just; val up = sky; sky(steps)?.let { sky = it to now }; person(steps)?.let { them = it to now }; if (steps.isNotEmpty()) just = last(steps) != null; last(steps)?.let { told = it to now }; try { return read() } finally { them = was; told = had; just = js; sky = up } }
    private fun last(steps: List<Act>) = steps.lastOrNull() as? Act.Send

    /** Every plan passes through here: things that belong together are put together. */
    private fun read(raw: String, now: LocalDateTime, depth: Int): Plan? = (cut(raw, now, depth) ?: clause(raw.replace("¦", " "), now, depth))?.let { Plan(join(it.steps, raw.lowercase()), it.score, it.heard) }

    /** "Open YouTube, then search for cats" happens inside YouTube. */
    private fun join(steps: List<Act>, said: String): List<Act> {
        val out = ArrayList<Act>(); var chat = false
        for (step in steps) { val o = (out.lastOrNull() as? Act.Open)?.app
            // "… say hello to Mom and good night to Dad" stays in WhatsApp as well.
            val a = if (chat && step is Act.Send) step.copy(via = Via.WHATSAPP) else step; chat = chat && step is Act.Send || o != null && "whatsapp" in o.label.lowercase() && step is Act.Send
            // "Open WhatsApp and tell Mom …" is written there.
            if (o != null && "whatsapp" in o.label.lowercase()) { val w = when (a) { is Act.Send -> a.copy(via = Via.WHATSAPP); is Act.Call -> a.copy(via = Via.WHATSAPP); is Act.Ask -> if (a.gap == Gap.PERSON || a.gap == Gap.BODY || a.gap == Gap.WHICH || a.gap == Gap.SURE) a.copy(via = Via.WHATSAPP) else null; is Act.Cannot -> a.ask?.takeIf { it.gap == Gap.PERSON }?.let { a.copy(ask = it.copy(via = Via.WHATSAPP)) }; else -> null }; if (w != null) { out[out.size - 1] = w; continue } }
            if (a is Act.Open && o?.id == a.app.id) continue
            // "Open Telegram and send hi to Rahul" is written there, not as a text.
            if (o != null && a is Act.Send && Regex("^(?:$CHAT)\\b").containsMatchIn(o.label.lowercase())) { out.removeAt(out.size - 1); out += write(o, a.who.name, a.body); continue }
            // People there need not be in the phone's contacts. The words must be clear, though.
            if (o != null && (a is Act.Cannot || a is Act.Huh) && Regex("^(?:$CHAT)\\b").containsMatchIn(o.label.lowercase())) {
                val (who, body) = if (a is Act.Huh) TO.firstNotNullOfOrNull { (r, w, b) -> r.matchEntire(a.said.trim().trimEnd('.', '!'))?.let { it.groupValues[w] to it.groupValues[b] } } ?: ("" to "") else ((a as Act.Cannot).ask?.takeIf { it.gap == Gap.PERSON && !it.call }?.let { q -> (Regex("“(.+)”").find(a.why)?.groupValues?.get(1) ?: "") to q.body } ?: ("" to ""))
                if (who.isNotBlank() && body.isNotBlank() && who.lowercase() !in NOBODY) { out.removeAt(out.size - 1); out += write(o, who, Grammar.tidy(body)); continue }
            }
            // "Open the camera and take a selfie" is one picture.
            if (a is Act.Shoot && out.lastOrNull() == Act.Shoot("camera")) { out[out.size - 1] = a; continue }
            // The button for it takes a moment to appear.
            if (a == Act.Tap("speaker") && out.lastOrNull() is Act.Call) { out += Act.Wait(2); out += a; continue }
            // "Open Instagram and go to my messages" means the ones in there.
            if (a is Act.Part && o != null && a.app?.id == o.id || a is Act.Search && o != null && a.where == Where.APP && a.app?.id == o.id || a is Act.Pick && o != null && a.app?.id == o.id) { out[out.size - 1] = a; continue }
            if (o != null) { val n = when (a) { is Act.Part -> a.name; is Act.Open -> into(a.app.label, said); Act.Panel(Sheet.SETTINGS) -> into("settings", said); Act.Hand(Press.NOTIFICATIONS) -> "notifications"; else -> null }; if (n != null) { out[out.size - 1] = Act.Part(o, n); continue } }
            // "Open the settings and turn on …" goes straight to the right page.
            if (a is Act.Panel && (out.lastOrNull() == Act.Panel(Sheet.SETTINGS) || o != null && o.label.equals("settings", true))) { out[out.size - 1] = a; continue }
            if (a is Act.Search && a.where == Where.WEB && out.lastOrNull() == Act.Panel(Sheet.SETTINGS)) { val s = book.apps.firstOrNull { it.label.equals("settings", true) }; if (s != null) { out[out.size - 1] = Act.Search(a.what, Where.APP, s); continue } }
            if (out.lastOrNull() is Act.Site && a is Act.Search && a.where == Where.WEB) { out += a.copy(where = Where.APP); continue }
            if (o != null && a is Act.Search && a.where == Where.WEB) { out[out.size - 1] = Grammar.inside(o, a.what); continue }
            if (o != null && a is Act.Play && a.app == null && a.what.isNotBlank() && Grammar.plays(o)) { out[out.size - 1] = if (Grammar.films(o)) Act.Watch(a.what, o) else a.copy(app = o); continue }
            // "Search YouTube for cats and play it": it is what was searched for.
            val s = out.lastOrNull() as? Act.Search; if (s != null && s.where == Where.WEB && a == Act.Media(Key.PLAY) && !s.what.startsWith("site:")) { out[out.size - 1] = if (Regex("\\b(?:movies?|films?|videos?|trailers?|episodes?|series|show)\\b").containsMatchIn(s.what.lowercase())) Act.Watch(s.what) else Act.Play(s.what); continue }
            if (s != null && s.where != Where.WEB && s.where != Where.WIKI && (a == Act.Media(Key.PLAY) || a == Act.Pick("", 1) && "first" !in said && "top" !in said)) { out += Act.Pick(s.what, 1); if (a is Act.Media) out += Act.Start; continue }
            if (o != null && a is Act.Watch && a.app == null && Grammar.plays(o)) { out[out.size - 1] = a.copy(app = o); continue }
            out += a }
        return out
    }

    private fun into(label: String, said: String): String? = label.lowercase().takeIf { Pick.known(it) && Regex("\\b(?:go to|check|show|show me|see|switch to|read) (?:the |my )*${Regex.escape(it)}\\b").containsMatchIn(said) }

    /** A comma, a full stop or a breath ("¦") may be the border between two commands, if both halves stand on their own. */
    private fun cut(raw: String, now: LocalDateTime, depth: Int): Plan? {
        if (depth > 6) return null
        for (m in EDGE.findAll(raw)) {
            val a = raw.substring(0, m.range.first).trim(); val b = raw.substring(m.range.last + 1).trim(); if (a.isEmpty() || b.isEmpty() || Phrase(a).line in book.names) continue
            val left = clause(a.replace("¦", " "), now, 3)?.takeIf { it.score >= 0.85f } ?: continue; val last = left.steps.last(); if (last is Act.Ask || last is Act.Cannot || last is Act.Huh) continue
            val right = about(left.steps, now) { read(b, now, depth + 1) }?.takeIf { it.score >= 0.88f } ?: continue
            // Within somebody's message, a note or a question only a clear command starts something new.
            if ((last is Act.Send || last is Act.Note || last is Act.Type || last is Act.Remind || last is Act.ListAdd || last is Act.Mail || last is Act.Look || last is Act.Search || last is Act.Play || last is Act.Watch) && !plainly(right.steps[0])) continue
            return Plan(left.steps + right.steps, minOf(left.score, right.score), raw)
        }
        return null
    }
    /** Nobody would write this to somebody else. */
    private fun mine(a: Act, said: String) = when (a) { is Act.Call -> a.who.name != a.who.number; is Act.Send -> a.who.name != a.who.number && !said.startsWith("ask ") && !said.startsWith("tell "); is Act.Open, is Act.Alarm, is Act.Timer, is Act.Torch, is Act.Volume, is Act.Bright -> true; is Act.Hand -> a.press == Press.SHOT; is Act.Play -> said.startsWith("play some") || said.startsWith("put on") || said.startsWith("play the song") || a.app != null; is Act.Watch -> a.app != null; is Act.Media -> "music" in said || "song" in said; is Act.Search -> said.startsWith("search") || said.startsWith("google"); is Act.Go -> said.startsWith("navigate"); is Act.Quit -> true; else -> false }
    /** "Tell Mom I'm fine and tell Papa I'm late": said the same way twice, so both are for the doll. */
    private fun twice(p: Phrase, next: Phrase, a: Act, before: Act) = a is Act.Send && before is Act.Send && a.who != before.who && a.who.name != a.who.number && next.size > 2 && p.word(0) == next.word(0)
    /** Whether a message speaks about somebody else, who might be "her" as well. */
    private fun others(a: Act.Send): Boolean { val w = Phrase(a.body).line.split(' ').toSet(); return book.people.any { p -> p.number != a.who.number && Like.plain(p.name).substringBefore(' ').let { it.length > 2 && it in w } } }
    /** Things only a phone or a doll can be asked for. */
    private fun plainly(a: Act) = waits(a) && a !is Act.Do && a !is Act.Doll && a !is Act.Tell && a !is Act.Nap || a is Act.Alarm || a is Act.Timer || a is Act.Remind || a is Act.At || a is Act.Watch || a is Act.Search || a is Act.Tap || a is Act.Scroll || a is Act.Quit || a is Act.Skip || a is Act.Pick && a.place != 0

    private fun clause(raw: String, now: LocalDateTime, depth: Int): Plan? {
        val p = Phrase(raw); if (p.size == 0) return null
        recipe(p, now, depth)?.let { return it }
        // "Search karo" and "message bhejo" are Hindi, "text Mom main aa raha hoon" is an English command with Hindi in it.
        if (depth < 5 && Hindi.likely(raw)) {
            val mixed = ENGLISH.containsMatchIn(p.line)
            val direct = if (mixed) one(p, now)?.takeIf { it.score >= 0.9f && it.steps[0] !is Act.Cannot && (it.steps[0] is Act.Send || it.steps[0] is Act.Play || it.steps[0] is Act.Note) } else null
            if (direct == null) Hindi.english(raw)?.let { all -> val plans = ArrayList<Plan?>(); for (s in all) plans += about(plans.flatMap { it?.steps.orEmpty() }, now) { read(s, now, 5) }; if (plans.any { it != null }) return Plan(plans.flatMapIndexed { i, x -> x?.steps ?: listOf(Act.Huh(all[i])) }, plans.filterNotNull().minOf { it.score }, raw) }
        }
        // "Help me call Mom" is the wish to call her; "help me plan a party" is something to look up.
        HELP.matchEntire(p.line)?.let { m -> val rest = p.part(p.size - m.groupValues[1].split(' ').size); read(rest.text, now, depth + 1)?.takeIf { it.score >= 0.86f }?.let { return Plan(it.steps, it.score, raw) }; if (rest.size > 1 && rest.word(0) in FINDS) return Plan(listOf(Act.Search(rest.text.trim().trimEnd('.', '!', '?'), Where.WEB)), 0.80f, raw) }
        // "And what about tomorrow?"
        FOLLOW.matchEntire(p.line)?.let { m -> sky?.takeIf { java.time.Duration.between(it.second, now).abs().toMinutes() < 15 }?.first?.let { w -> val x = p.part(p.size - m.groupValues[1].split(' ').size).text.trim().trimEnd('?', '.', '!'); val day = DAY.matches(x.lowercase()); if (day || x.count { it == ' ' } < 3 && (one(Phrase(x), now)?.score ?: 0f) < 0.8f) return Plan(listOf(Act.Look(if (day) "weather" + (Regex("^weather( in .+?)(?: ${DAY.pattern})?$").find(w)?.groupValues?.get(1) ?: "") + " " + x.lowercase() else "weather in " + x)), 0.92f, raw) } }
        // Money is a matter for the person whose money it is. The app for it opens.
        PAY.firstNotNullOfOrNull { it.matchEntire(p.line) }?.let { val a = PAYS.firstNotNullOfOrNull { n -> book.apps.firstOrNull { it.label.lowercase().startsWith(n) } }; return if (a != null) Plan(listOf(Act.Open(a), Act.Say("The *paying* part is yours!", "NOD")), 0.95f, raw) else Plan(listOf(Act.Cannot("*Money* stays in your hands.| And I can’t see a payment app here.")), 0.95f, raw) }
        // "And send the same to Priya."
        (SAME.firstNotNullOfOrNull { it.matchEntire(p.line) } ?: IT.takeIf { just }?.matchEntire(p.line))?.let { m -> told?.takeIf { java.time.Duration.between(it.second, now).abs().toMinutes() < 15 }?.first?.let { s -> read("text ${m.groupValues[1]} saying ${s.body}", now, 5)?.takeIf { r -> r.score > 0.8f && r.steps.all { it is Act.Send || it is Act.Ask } }?.let { r -> return Plan(r.steps.map { a -> if (a is Act.Send) a.copy(via = s.via) else if (a is Act.Ask) a.copy(via = s.via) else a }, r.score, raw) } } }
        // "New message", and there is a button with that name.
        if (scene != null && VERBLESS.matches(p.line)) seen(p.trimmed(book.names).withoutTail(), null)?.let { return Plan(it.steps, it.score, raw) }
        // "Write a message to Ali that …", "say hello to Mom": one plain form for all of them.
        if (depth < 6) Post.wish(p.trimmed(book.names), book, chat)?.let { w -> post(w, 0.97f, now, raw)?.let { return it } }
        // What comes after "and then" is the next command, not part of the message before it.
        if (depth < 7) for (i in 1 until p.size - 1) {
            val g = JOINS.firstOrNull { g -> val n = g.count { it == ' ' } + 1; i + n < p.size && p.part(i, i + n).line == g } ?: continue
            val left = chains(p.part(0, i), now, depth) ?: continue; val next = p.part(i + g.count { it == ' ' } + 1); val clear = g != "and" && g != "plus"; val words = left.any { it is Act.Type || it is Act.Send }
            val right = about(left, now) { read(next.text, now, depth + 1) }?.takeIf { it.score >= (if (clear) 0.74f else 0.88f) && it.steps[0].let { a -> a !is Act.Cannot && a !is Act.Huh && (clear || !words || mine(a, next.line) || twice(p, next, a, left.last())) } } ?: continue
            return Plan(left + right.steps, minOf(0.95f, right.score), raw)
        }
        chains(p, now, depth)?.let { return Plan(it, 0.95f, raw) }
        extra(p, now)?.let { return it }
        // "First …", "and finally …": only says where in the row it stands.
        START.matchEntire(p.line)?.let { m -> val n = p.size - m.groupValues[1].split(' ').size; val rest = p.part(n).let { r -> DOING[r.word(0)]?.let { Phrase("$it ${r.part(1).text}") } ?: r }; val plan = if (rest.size > 1 && (one(p, now)?.score ?: 0f) < 0.95f) read(rest.text, now, depth + 1) else null; if (plan != null && plan.score > 0.8f) return Plan(plan.steps, plan.score, raw) }
        // "Read my messages": to the app, and then what it says there.
        READS.matchEntire(p.line)?.let { m -> one(Phrase(when (m.groupValues[1][0]) { 'w' -> "open whatsapp"; 'n' -> "show notifications"; 'e', 'i' -> "check my email"; else -> if (m.groupValues[1].startsWith("mail")) "check my email" else "open messages" }), now)?.let { return Plan(it.steps + Act.Wait(2) + Act.Hand(Press.READ), 0.70f, raw) } }
        // "Sort by price": first the button, then what it offers.
        SORT.matchEntire(p.line)?.let { m -> return Plan(listOf(Act.Tap("sort"), Act.Wait(1), Act.Tap(m.groupValues[1])), 0.95f, raw) }
        // "Swap Pom for Quip" is one going home and another one coming out.
        SWAP.matchEntire(p.line)?.let { m -> read("send ${m.groupValues[1]} home and call ${m.groupValues[2]}", now, 3)?.takeIf { it.steps.size == 2 && it.steps.all { s -> s is Act.Doll } }?.let { return Plan(it.steps, it.score, raw) } }
        later(p, now, depth)?.let { return it }
        several(p, now)?.let { return it }
        val whole = one(p, now); var half: Plan? = null
        unmarked(p, whole, now, depth)?.let { return it }
        // Several commands in one breath. Only split where both halves stand on their own.
        if (p.size > 2 && depth < 7) for (i in 1 until p.size - 1) {
            val g = JOINS.firstOrNull { g -> val n = g.count { it == ' ' } + 1; i + n < p.size && p.part(i, i + n).line == g } ?: continue; val n = g.count { it == ' ' } + 1
            val left = later(p.part(0, i), now, 4) ?: extra(p.part(0, i), now) ?: one(p.part(0, i), now).let { o -> unmarked(p.part(0, i), o, now, depth + 1) ?: o } ?: START.matchEntire(p.part(0, i).line)?.let { m -> p.part(i - m.groupValues[1].split(' ').size, i).takeIf { it.size > 0 }?.let { one(it, now) } } ?: continue
            // "text mom I'm late and call dad": loose joins must not cut into a message.
            val clear = g != "and" && g != "plus"; val a = left.steps.last()
            // "Tell Mom good night and set an alarm for seven": the second half can only be meant for the phone.
            val next = p.part(i + n); val mine = a is Act.Send && (MINE.containsMatchIn(next.line) || !clear && !(HIM.containsMatchIn(next.line) && others(a)) && about(left.steps, now) { read(next.text, now, 6) }?.let { it.score > 0.89f && (mine(it.steps[0], next.line) || twice(p, next, it.steps[0], a)) } == true)
            // "Type hello and press enter", "what is … and who is …".
            if (!clear && a is Act.Type && PRESSES.containsMatchIn(next.line)) read(next.text, now, 6)?.let { return Plan(left.steps + it.steps, minOf(left.score, it.score), raw) }
            if (a is Act.Look && next.size > 2 && next.word(0) in WONDER && p.word(0) in WONDER) about(left.steps, now) { read(next.text, now, depth + 1) }?.takeIf { it.score >= 0.7f }?.let { return Plan(left.steps + it.steps, minOf(left.score, it.score), raw) }
            if (!clear && !mine && (left.score < 0.9f || a is Act.Send || a is Act.Note || a is Act.Type || a is Act.Remind || a is Act.ListAdd || a is Act.Mail)) continue
            if ((a is Act.Look || a is Act.Search && a.where == Where.WEB) && left.score < 0.8f || a is Act.Ask) continue
            val right = about(left.steps, now) { read(p.part(i + n).text, now, depth + 1) }
            // The first half is clear and the second is not: do the one, and ask about the other.
            if (right == null) { if (half == null && (clear && left.score >= 0.9f || left.score >= 0.97f && a is Act.Open) && plainly(a) && a !is Act.Send && a !is Act.Search && a !is Act.Play && a !is Act.Watch) half = Plan(left.steps + Act.Huh(p.part(i + n).text), 0.9f, raw); continue }
            if (right.score < (if (clear) 0.74f else 0.88f)) continue
            val score = minOf(left.score, right.score)
            // "Open the camera and take a photo" is one thing.
            if (whole == null || mine || score >= whole.score - (if (clear) 0.20f else if (a is Act.Look && next.word(0) in STARTS && plainly(right.steps[0])) 0.12f else 0.02f)) return Plan(left.steps + (if (a is Act.Shoot && right.steps[0] == a) right.steps.drop(1) else right.steps), score, raw)
        }
        // The other way round: the first half makes no sense, but what comes after it does.
        if (whole == null && half == null && p.size > 4 && depth < 3) for (i in 2 until p.size - 1) {
            val g = JOINS.firstOrNull { g -> g != "and" && g != "plus" && i + g.count { it == ' ' } + 1 < p.size && p.part(i, i + g.count { it == ' ' } + 1).line == g } ?: continue
            val right = read(p.part(i + g.count { it == ' ' } + 1).text, now, depth + 1)?.takeIf { it.score >= 0.89f && it.steps[0] !is Act.Cannot } ?: continue
            return Plan(listOf(Act.Huh((START.matchEntire(p.part(0, i).line)?.let { m -> p.part(i - m.groupValues[1].split(' ').size, i).text } ?: p.part(0, i).text).trimEnd(',', ';', '.'))) + right.steps, 0.9f, raw)
        }
        if (half != null && (whole == null || whole.steps[0] is Act.Cannot || whole.score < 0.86f || (whole.steps[0] as? Act.Play)?.what?.let { LINKS.containsMatchIn(it.lowercase()) } == true)) return half
        // "Send hello", and no name far and wide.
        if (depth < 6 && (whole == null || whole.score < 0.8f)) Post.loose(p.trimmed(book.names), book, chat)?.let { w -> post(w, 0.9f, now, raw)?.let { return it } }
        return whole ?: Grammar.times(p.trimmed(book.names).withoutTail(), now).firstNotNullOfOrNull { (rest) -> one(rest, now)?.takeIf { it.steps.single() is Act.Cannot && it.score > 0.85f } }
    }

    /** Wishes that take several steps, wherever they are said: a message in another messenger, a comment, a reply, something passed on. */
    private fun chains(p: Phrase, now: LocalDateTime, depth: Int): List<Act>? {
        /** What was said in that place, spelled as it was said. */
        fun raw(m: MatchResult, g: Int): String { val r = m.groups[g]!!; val a = p.line.substring(0, r.range.first).count { it == ' ' }; return p.part(a, a + r.value.count { it == ' ' } + 1).text.trim().trimEnd('.', ',', '!', '?').ifEmpty { r.value } }
        for ((r, who, app, body) in DMS) r.matchEntire(p.line)?.let { m -> if (m.groupValues[who] in NOBODY || m.groupValues[who].startsWith("me ")) return@let; return when (val o = one(Phrase("open " + m.groupValues[app].replace(Regex("^insta$"), "instagram").replace(Regex("^snap$"), "snapchat")), now)?.steps?.single()) { is Act.Open -> write(o.app, raw(m, who), raw(m, body)); null -> null; else -> listOf(o) } }
        COMMENT.matchEntire(p.line)?.let { m -> return listOf(Act.Here(Grammar.tidy(raw(m, 1)), true)) }
        Post.typed(p.trimmed(book.names))?.let { return listOf(Act.Type(it)) }
        (Post.here(p.trimmed(book.names), book, chat) as? Post.Here)?.let { w -> return listOf(Act.Here(Grammar.tidy(Post.heard(w.text)), w.comment)) }
        // "Type John in the name field": first the field, then the words.
        IN_SEARCH.matchEntire(p.line)?.let { m -> return listOf(Act.Search(raw(m, 1), Where.APP)) }
        FIELD.matchEntire(p.line)?.let { m -> val f = m.groupValues[2]; return if (f in setOf("search", "google search")) listOf(Act.Search(raw(m, 1), Where.APP)) else listOf(Act.Tap(f), Act.Type(raw(m, 1))) }
        REPLY.matchEntire(p.line)?.let { m -> val t = them?.takeIf { java.time.Duration.between(it.second, now).abs().toMinutes() < 15 }?.first; return if (t != null) listOf(Act.Send(t, Grammar.tidy(raw(m, 1)), told?.first?.takeIf { it.who == t }?.via ?: Via.SMS)) else listOf(Act.Here(Grammar.tidy(raw(m, 1)))) }
        LATEST.firstNotNullOfOrNull { it.matchEntire(p.line) }?.let { m -> val t = one(Phrase("open the chat with " + m.groupValues[1] + m.groupValues.getOrElse(2) { "" }), now)?.steps?.single(); return when (t) { is Act.Talk -> listOf(t, Act.Wait(2), Act.Hand(Press.READ)); is Act.Ask, is Act.Cannot -> listOf(t); else -> null } }
        SEEK.matchEntire(p.line)?.let { m -> val s = Times.span(m.groupValues[2]) ?: return@let; return List((s / 10).coerceIn(1, 30)) { Act.Media(if (Regex("^(?:rewind|go back|skip back|jump back|move back)|back(?:ward)?s?$").containsMatchIn(p.line)) Key.REWIND else Key.FORWARD) } }
        SHARE.matchEntire(p.line)?.let { m -> val to = m.groupValues[1]; val a = one(Phrase("open $to"), now)?.takeIf { it.score > 0.9f }?.steps?.single() as? Act.Open; val chat = book.apps.firstOrNull { it.label.equals("whatsapp", true) }
            return listOf(Act.Tap("share"), Act.Wait(2)) + if (a != null) listOf(Act.Tap(a.app.label.lowercase())) else if (chat != null) listOf(Act.Tap("whatsapp"), Act.Wait(2), Act.Pick(raw(m, 1)), Act.Tap("send"), Act.Wait(1), Act.Tap("send")) else listOf(Act.Pick(raw(m, 1))) }
        return null
    }
    private fun post(w: Post.Said, sure: Float, now: LocalDateTime, raw: String): Plan? = when (w) {
        is Post.Reads -> read(w.text, now, 6)?.let { Plan(it.steps, it.score, raw) }; is Post.Asks -> Plan(listOf(ask(w)), sure, raw)
        is Post.Here -> Plan(listOf(Act.Here(Grammar.tidy(Post.heard(w.text)), w.comment)), sure, raw); is Post.What -> Plan(listOf(Act.Ask("What should I *write?*", Gap.HERE)), sure, raw); is Post.Things -> Plan(listOf(Act.Cannot("I can only send *words* by myself.| Photos, places and files need your hand.")), sure, raw)
        is Post.Group -> book.apps.firstOrNull { it.label.equals("whatsapp", true) }?.let { Plan(listOf(Act.Search(w.name, Where.APP, it), Act.Pick(w.name), Act.Here(Grammar.tidy(w.body))), 0.93f, raw) }
    }
    /** With a chat open, words are all that is missing. */
    private fun ask(w: Post.Asks): Act = if (chat && w.via == Via.SMS && w.body.isEmpty()) Act.Ask("What should I *write?*", Gap.HERE) else if (chat && w.via == Via.SMS) Act.Here(Grammar.tidy(Post.heard(w.body))) else Act.Ask("Who is it for?", Gap.PERSON, via = w.via, body = Grammar.tidy(w.body))

    /** Other messengers have no door for this: find the person, write, press send. In some of them the chats have a place of their own. */
    private fun write(app: App, who: String, body: String): List<Act> = (if (INBOX.containsMatchIn(app.label.lowercase())) listOf(Act.Part(app, "messages"), Act.Search(who, Where.APP)) else listOf(Act.Search(who, Where.APP, app))) + listOf(Act.Pick(who), Act.Type(body), Act.Tap("send"))

    /** One command with something added that no rule needs to know: "… three times", "… on speaker". */
    private fun extra(p: Phrase, now: LocalDateTime): Plan? {
        TIMES.matchEntire(p.line)?.let { m -> val n = when (val w = m.groupValues[2]) { "twice" -> 2; "thrice" -> 3; else -> Numbers.all(w.substringBefore(' '))?.toInt() ?: 0 }; if (n in 2..20) one(p.part(0, m.groupValues[1].split(' ').size), now)?.takeIf { it.score >= 0.88f && it.steps.all(::again) }?.let { r -> return Plan(List(n) { r.steps }.flatten(), r.score, p.text) } }
        LOUD.matchEntire(p.line)?.let { m -> one(p.part(0, m.groupValues[1].split(' ').size), now)?.takeIf { it.score >= 0.85f && it.steps[0] is Act.Call }?.let { return Plan(it.steps + Act.Wait(2) + Act.Tap("speaker"), it.score, p.text) } }
        return null
    }
    /** Speech has no commas: "turn off the wifi turn on bluetooth". A verb may be the border, if both sides can stand on their own. */
    private fun unmarked(p: Phrase, whole: Plan?, now: LocalDateTime, depth: Int): Plan? {
        if (p.size < 4 || depth > 6) return null
        val w = whole?.steps?.last(); val free = w is Act.Search || w is Act.Play || w is Act.Watch || w is Act.Part && whole.score < 0.9f
        val sure = whole != null && whole.score >= 0.86f && !free && w !is Act.Cannot && w !is Act.Huh && !(w is Act.Ask && (w.gap == Gap.SURE || w.gap == Gap.PERSON || w.gap == Gap.REMIND_WHEN)) && !(w is Act.Alarm && w.label.lowercase().split(' ').any { it in STARTS }); if (sure) return null
        for (i in (if (free) 2 else 1) until p.size) {
            val soft = p.word(i - 1) in SOFT; if (p.word(i) !in STARTS || p.word(i - 1) in HANGING && !soft || i == p.size - 1 && p.word(i) !in ALONE || p.part(0, i).line.let { l -> JOINS.any { l.endsWith(" $it") } }) continue
            val left = (extra(p.part(0, i), now) ?: one(p.part(0, i), now))?.takeIf { it.score >= 0.88f } ?: continue; val a = left.steps.last()
            if (a == Act.Tell(Fact.HELLO) || a is Act.Ask || a is Act.Cannot || a is Act.Huh || a is Act.Send || a is Act.Note || a is Act.Type || a is Act.Remind && !(w is Act.Ask && w.gap == Gap.REMIND_WHEN) || a is Act.ListAdd || a is Act.Mail || a is Act.Say || a is Act.Event || a == Act.Cancel) continue
            val right = about(left.steps, now) { read(p.part(i).text, now, depth + 1) }?.takeIf { it.score >= 0.86f } ?: continue; val b = right.steps[0]
            // "Open WhatsApp send hello to Ali", and only Ali is missing.
            if (a is Act.Open && (b is Act.Ask || b is Act.Cannot) && ((b as? Act.Ask) ?: (b as Act.Cannot).ask).let { it?.gap == Gap.PERSON && it.body.isNotBlank() }) return Plan(left.steps + right.steps, minOf(left.score, right.score), p.text)
            if (b is Act.Cannot || b is Act.Huh || free && !plainly(b) || b is Act.Ask && b.gap != Gap.WHICH || soft && (right.score < 0.95f || b is Act.AllDolls || !plainly(b) && b !is Act.Do)) continue
            return Plan(left.steps + right.steps, minOf(left.score, right.score), p.text)
        }
        return null
    }
    /** What makes sense several times in a row. */
    private fun again(a: Act) = a is Act.Scroll || a is Act.Swipe || a is Act.Tap || a is Act.Volume || a is Act.Bright || a is Act.Media && (a.key == Key.NEXT || a.key == Key.PREVIOUS) || a is Act.Hand && a.press == Press.BACK || a is Act.Do

    /** "Call Mom at five", "in ten minutes turn off the torch": done when the time has come. */
    private fun later(p: Phrase, now: LocalDateTime, depth: Int): Plan? {
        val full = p.trimmed(book.names).withoutTail(); if (full.size < 3) return null
        during(full, now)?.let { return it }
        // "Play some jazz and remind me in ten minutes to …": the ten minutes belong to the second half alone.
        for (i in 2 until full.size - 2) if ((full.word(i) == "and" || full.word(i) == "then") && TIMED.containsMatchIn(full.part(i + 1).line) && Grammar.times(full.part(0, i), now).none()) return null
        // Things to wait for that are no time.
        VAGUE.find(full.line)?.takeIf { it.range.first > 0 && full.line.substring(0, it.range.first) !in TITLED }?.let { v ->
            var rest = full.part(0, full.line.substring(0, v.range.first).split(' ').size)
            // "Call Rahul, and if he doesn't pick up …": the first half is for now, the second for a moment nobody can tell.
            if (rest.size > 2 && rest.word(rest.size - 1) in setOf("and", "but", "then")) { rest = rest.part(0, rest.size - 1); read(rest.text, now, depth + 1)?.takeIf { it.score >= 0.88f && it.steps.all(::waits) }?.let { return Plan(it.steps + Act.Cannot("I can’t tell *by myself* when that happens.| Just say it when it’s time!"), it.score, p.text) } }
            val plan = one(rest, now)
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
        is Act.Watch, is Act.Quit, is Act.Site, is Act.Part, is Act.Talk -> true; is Act.Search -> a.where != Where.WEB; is Act.Hand -> a.press != Press.READ; is Act.Tell -> a.fact == Fact.JOKE || a.fact == Fact.FACT; else -> false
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
                val c = Context(book, now, them?.takeIf { java.time.Duration.between(it.second, now).abs().toMinutes() < 15 }?.first); var act = r.body(c, m) ?: continue
                if (act is Act.Search && act.what.isEmpty()) act = act.copy(what = full.text) else if (act is Act.Look && act.what.isEmpty()) act = act.copy(what = full.text)
                // "Something" is no title.
                val app = (act as? Act.Watch)?.app ?: (act as? Act.Play)?.app; if (app != null && ANYTHING.matches(((act as? Act.Watch)?.what ?: (act as Act.Play).what).lowercase())) act = Act.Play("", app)
                if (act is Act.Play) act = act.copy(what = Grammar.bare(act.what)) else if (act is Act.Search && (act.where == Where.YOUTUBE || act.where == Where.SPOTIFY)) act = act.copy(what = Grammar.bare(act.what))
                val score = r.sure * c.fit
                if (best == null || score > best.score) best = Plan(listOf(act), score, phrase.text)
                break
            }
        }
        return seen(short, best) ?: best
    }

    /** Something on the screen, called by its name: "edit", "open my voicemail", "the settings icon". Real commands come first. */
    private fun seen(p: Phrase, plan: Plan?): Plan? {
        val s = scene ?: return null; if (s.labels.isEmpty() || p.size == 0 || p.size > 9) return null
        val m = TOUCH.matchEntire(p.line) ?: return null; val name = m.groupValues[2]; val told = m.groupValues[1].isNotEmpty() || m.groupValues[3].isNotEmpty(); if (name.length < 2 || !told && name in SPOKEN) return null
        val twins = TWINS.filter { name in it }.flatten(); var hit: String? = null; var fits = 0f; var exact = false
        for (l in s.labels) {
            val plain = Like.plain(l).removeSuffix(" button").removeSuffix(" tab"); if (plain.isEmpty() || plain.count { it == ' ' } > 8) continue
            // "Voicemail, 3 new" is the voicemail as well; a long line that only begins alike is something else.
            val v = when { plain == name -> 1f; plain.replace(" ", "") == name.replace(" ", "") -> 0.99f; plain in twins -> 0.97f; plain.startsWith("$name ") && plain.length < name.length + 26 -> if (told) 0.95f else 0.92f; told && twins.any { plain.startsWith("$it ") && plain.length < it.length + 20 } -> 0.93f; told -> Like.score(name, l).takeIf { it >= 0.93f && plain.length < name.length + 26 } ?: 0f; else -> 0f }
            if (v > fits) { fits = v; hit = l; exact = v >= 0.97f }
        }
        val l = hit ?: return null; val a = plan?.steps?.first()
        val worse = plan == null || a is Act.Tap && !a.long || plan.score < 0.9f || a is Act.Cannot || a is Act.Look || a is Act.Huh || exact && (a is Act.Ask && plan.steps.size == 1 && (a.gap == Gap.PERSON || a.gap == Gap.SHOP) || a is Act.Part && a.app == null || a is Act.Search && a.where == Where.WEB || a is Act.Open && !s.home && plan.score < 0.95f || !told && !s.home && a == Act.Hand(Press.NOTIFICATIONS))
        return if (worse && fits >= 0.9f) Plan(listOf(Act.Tap(l)), maxOf(0.9f, 0.97f * fits), p.text) else null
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
            // "The Play Store", "on the web", or the name again, said better.
            Gap.SHOP -> if (SHOP.containsMatchIn(p.line) || YES.matches(p.line) || Hindi.yes(raw) == true) plan(Act.Search(ask.body, Where.STORE)) else if (WEB.containsMatchIn(p.line)) plan(Grammar.web(ask.body)?.let { Act.Site(it) } ?: Act.Search(ask.body, Where.WEB)) else one(Phrase("open " + raw.replace(AGAIN, "")), now)?.takeIf { it.steps[0] is Act.Open || it.steps[0] is Act.Site } ?: fresh?.takeIf { it.score > 0.85f && it.steps[0] !is Act.Cannot }
            // Only the words were missing. "Never mind" and clear commands are none.
            Gap.HERE -> if (fresh != null && fresh.score > 0.95f && fresh.steps[0].let { it is Act.Hand || it is Act.Open || it is Act.Quit || it is Act.Skydive }) null else plan(Act.Here(Grammar.tidy(raw.replace(Regex("^(?:(?:write|type|say|send)(?: that| this)?|just|that) (?=\\S)", RegexOption.IGNORE_CASE), ""))))
            // "Shall I open YouTube?" Yes, no, or another one.
            Gap.APP -> { val app = book.apps.firstOrNull { it.id == ask.body }; val yes = Hindi.yes(raw) ?: if (AGREES.matches(p.line)) true else if (REFUSES.matches(p.line)) false else if ((fresh?.score ?: 0f) >= 0.8f) null else if (NEARLY.matches(p.line)) true else if (HARDLY.matches(p.line)) false else null
                if (yes == true && app != null) plan(Act.Open(app)) else if (yes == false) plan(Act.Say("Okay! Just say where to.", "NOD")) else Grammar.app(p.trimmed().withoutTail().line, book)?.takeIf { it.second > 0.9f && p.size < 5 }?.let { plan(Act.Open(it.first)) } }
            Gap.NOTE -> plan(Act.Note(Grammar.tidy(raw)))
            Gap.LIST -> read("add $raw to my list", now, 3)
            Gap.HAND -> HANDS.entries.firstOrNull { (_, w) -> w.any { it in p.line.split(' ') } }?.let { plan(Act.Duel(it.key)) }
            Gap.REMIND_WHEN -> Times.moment(p.trimmed().withoutTail().line, now)?.let { plan(Act.Remind(it.at, ask.body, it.days)) }
        }
    }

    companion object {
        /** A search inside [app], by its own front door where that is known. */
        fun inside(app: App, said: String): Act.Search = Grammar.inside(app, said)
        /** Below this it is only a guess. */
        const val WEAK = 0.68f
        /** A verb behind one of these is no command: "I open it every day", "the call was long". */
        private val UNLIKE = "the a an my your his her their our this that no not dont didnt doesnt never cant couldnt wont wouldnt i we he she they who people always".split(' ').toSet()
        /** "I need you to open WhatsApp" is a wish, "I was going to call Mom" is none. */
        private val WISHES = "you want like need love wish have".split(' ').toSet()
        private val FACTS = setOf(Fact.TIME, Fact.DATE, Fact.BATTERY, Fact.STORAGE, Fact.JOKE, Fact.FACT)
        private val AGREES = Regex("(?:oh |so |well |um |uh )*(?:yes|yeah|yep|yup|ya|yah|sure|okay|ok|alright|right|go|go ahead|go for it|do it|open it|please|please do|yes please|of course|definitely|absolutely|lets go|lets do it|why not|perfect|great|fine|correct|exactly|good idea|sounds good|fly|take off|you can|lets fly)(?: (?:please|do it|go ahead|open it|sure|go|fly|that one|thats it|do that|lets go))*")
        /** A quick "yeah" is written down as "yeah quick" or "yes like", a "sure" as "surely". */
        private val NEARLY = Regex("(?:oh |so |well |um |uh )*(?:yes|yeah|yep|yup|sure|surely)(?: (?!(?:but|no|not|nope|wait|later|dont|stop|never|cancel|and|or|if|when)$)\\w+)?")
        /** A quick "nope" is written down as "no point", "no one" or "nobody". */
        private val HARDLY = Regex("(?:oh |so |well |um |uh |ah )*(?:nobody|(?:no|nope|nah) \\w+)")
        /** Whether [text] is a yes or a no and nothing else. */
        fun replies(text: String) = Phrase(text).line.let { AGREES.matches(it) || REFUSES.matches(it) }
        private val REFUSES = Regex("(?:oh |so |well |um |uh )*(?:no|nope|nah|not now|no thanks|no thank you|dont|do not|later|maybe later|not that|not that one|something else|another one|a different one|none|nothing|leave it|never mind|nevermind|cancel|stop)(?: (?:thanks|thank you|now|please|dont|not now|later))*")
        private val VERBLESS = Regex("(?:(?:a|the) )?(?:new|another|next)? ?(?:message|chat|text|comment|post|reply|email|mail|note)")
        private val TOUCH = Regex("((?:(?:open|tap|press|click|hit|select|choose|push|touch|go to|show|show me|pick|switch to|enter|use|start|check|see|view|take me to|go into|jump to|find|turn to|move to)(?: up)?(?: on| to| in| into)? )?)(?:(?:the|my|this|that|your|a|an) )*(.+?)( (?:button|icon|tab|option|section|link|field|logo))?")
        /** Said to other people all day long. Only with "tap" or "open" in front do they mean a button. */
        private val SPOKEN = "you me it that this home back more all yes no ok okay up down one two three and the so well hi hello hey what now here there not on off go stop see how who why when i".split(' ').toSet()
        /** Different names for the same button. */
        internal val TWINS = listOf("new message|new chat|start chat|compose|new conversation|start new chat|start new conversation|write a message|new text|send message|create", "search|find|search bar|magnifying glass|search icon", "menu|more|more options|options|three dots|the three dots|open navigation drawer|navigation menu|open menu|hamburger menu|overflow menu",
            "profile|account|me|you|my profile", "settings|gear|preferences|gear icon|settings and privacy", "attach|attachment|paper clip|paperclip|add attachment|add files", "voice message|voice note|microphone|mic|record|record voice message|hold to record", "like|heart|love|thumbs up|like this|like it", "comment|comments|reply", "share|forward|send to|share this", "save|bookmark|add to watch later",
            "full screen|fullscreen|enter full screen|enter fullscreen", "call|voice call|audio call|phone call|start voice call", "video call|video chat|start video call|video calling", "done|finish|finished|confirm|ok|okay|apply|save", "next|continue|proceed|forward|go on", "cancel|dismiss|not now|close|no thanks|exit", "delete|remove|trash|bin|delete it|delete them|delete this|move to trash|move to bin",
            "edit|modify|change|edit it", "select all|all|mark all|select everything", "send|send message|send it|post", "allow|accept|agree|i agree|grant", "deny|decline|reject|don't allow|dont allow", "log in|login|sign in", "download|install|get", "refresh|reload", "history|recents", "clear|ac|all clear|clear all|c|clear text|clear search|clear query", "filter|filters", "sort|sort by", "notifications|alerts|bell", "times|multiply|multiplied by", "divide|divided by", "minus|subtract", "plus|addition", "equals|equal|equal to|is equal to", "point|decimal point|dot|decimal").map { it.split('|').toSet() }
        /** A border between two sentences, as speech recognisers and people who type leave it. */
        private val EDGE = Regex("\\s*¦\\s*|[,;!?।]\\s+|(?<=[a-z\\d]{2})\\.\\s+")
        /** Starts like an English command, whatever comes after. */
        private val ENGLISH = Regex("^(?:please )?(?:text|tell|send|whatsapp|message|write|play|note|remind|type|say) (?!(?:karo|kar|karna|kar do|bhejo|bhej|likho|likh)\\b)")
        private val START = Regex("^(?:(?:and|hey|hi|ok|okay|so|well|please|just|can you|could you|would you|will you|i want you to|i need you to|i would like you to) )*(?:first of all|first|firstly|to start with|to begin with|second|secondly|third|thirdly|next|finally|lastly|last|after that|afterwards|then|also|while youre at it|meanwhile|at the same time|in the meantime|(?:then )?(?:proceed|continue|go on) (?:with|to)|start (?:with|by)|now) (.+)$")
        private val TIMED = Regex("^(?:also |then |please )*(?:remind me|wake me|(?:set|start) (?:an?|the|my|another) (?:\\w+ )?(?:alarm|timer|reminder))\\b")
        /** "Then go on with setting an alarm" is the wish to set one. */
        private val DOING = "set open play call text send message turn search look start take write remind make tell put switch add go scroll tap press type navigate show read check close raise lower mute dance watch find google email wake create download install lock pause stop skip increase decrease order book buy mail whatsapp ring translate note record".split(' ').associateBy { v -> when { v in setOf("set", "put", "stop", "skip", "tap", "scroll") && v != "scroll" -> v + v.last() + "ing"; v.endsWith("e") -> v.dropLast(1) + "ing"; else -> v + "ing" } }
        private val LINKS = Regex("\\b(?:then|while you|after that|afterwards|and (?:also |please )?(?:set|start|turn|switch|open|call|text|tell|send|remind|put|make|take|show|search|scroll))\\b")
        /** Commands start with these, … */
        private val STARTS = "open search play turn set send call text message whatsapp remind take go put close show start stop pause resume mute unmute make add tell scroll skip click tap press type navigate increase decrease raise lower switch launch find look pick read write record swipe select choose watch enable disable whats what whos cancel exit unlock lock shuffle repeat".split(' ').toSet()
        /** … but not behind these: there the sentence is still going on. */
        private val HANGING = "to the a an my your his her their our how for of and or with can could will would should shall must i you we they he she it do does did is are was were not dont never cant wont lets let me on in at by from that this these those which who please than as like called named about into via saying says if when while until no then also next after before first finally plus meanwhile".split(' ').toSet()
        /** Something can very well end with these: "turn the torch on", "play Shape of You". What follows must be beyond doubt then. */
        private val SOFT = setOf("you", "me", "it", "us", "him", "her", "them", "this", "that", "on", "in")
        /** What comes after these is a title, not a time to wait for: "play When You Say Nothing at All". */
        private val TITLED = setOf("play", "sing", "watch", "search", "search for", "google", "find", "play the song", "play some", "put on", "stream", "please play", "look up")
        private val ALONE = setOf("stop", "pause", "resume", "mute", "unmute", "skip", "shuffle")
        private val SAME = listOf(Regex("(?:(?:also|then|please|now|and) )*(?:send|text|whatsapp|forward|tell|message|write|say) (?:the )?same(?: (?:thing|message|text))?(?: too| also| as well)? to (.+?)(?: too| also| as well)?"), Regex("(?:(?:also|then|please|now|and) )*(?:text|tell|message|whatsapp|send) (.+?) (?:the )?same(?: (?:thing|message|text))?(?: too| also| as well)?"), Regex("(?:and )?(?:the )?same (?:thing |message )?(?:to|for) (.+?)(?: too| also| as well)?"))
        
        private const val CHAT = "telegram|instagram|insta|facebook messenger|messenger|facebook|signal|snapchat|snap|discord|teams|slack|skype|viber|linkedin|twitter|sharechat|google chat|imo"
        private val INBOX = Regex("instagram|snapchat|facebook|twitter|linkedin"); private val NOBODY = setOf("me", "us", "it", "this", "that", "a", "something", "message")
        private class Dm(val r: Regex, val who: Int, val app: Int, val body: Int) { operator fun component1() = r; operator fun component2() = who; operator fun component3() = app; operator fun component4() = body }
        private val DMS = listOf(
            Dm(Regex("(?:please )?send (?:a |an )?(?:message|text|msg|dm) to (.+?) (?:on|via|in|through|using) ($CHAT) (?:saying |that |and say |to say )?(.+)"), 1, 2, 3),
            Dm(Regex("(?:please )?send (?:a |an )?($CHAT) (?:message|text|msg|dm) to (.+?) (?:saying |that |and say )(.+)"), 2, 1, 3),
            Dm(Regex("(?:please )?(?:message|text|dm|write to|ping|tell|msg) (.+?) (?:on|via|in|through|using) ($CHAT) (?:and say |saying |that |to say )?(.+)"), 1, 2, 3),
            Dm(Regex("(?:please )?(?:message|text|dm|send (?:a )?(?:message|text) to) (.+?) (?:saying|that) (.+) (?:on|via|in|through|using) ($CHAT)"), 1, 3, 2),
            Dm(Regex("(?:please )?(?:send|text|write|say|message) (.+) to (.+?) (?:on|via|in|through|using) ($CHAT)"), 2, 3, 1))
        private val TO = listOf(Triple(Regex("(?i)(?:send|say|write) (.+) to (\\S+(?: \\S+)?)"), 2, 1), Triple(Regex("(?i)(?:send (?:a )?message to|message|text|tell|dm|write to) (\\S+(?: \\S+)?) (?:that|saying) (.+)"), 1, 2))
        private val COMMENT = Regex("(?:please )?(?:comment|(?:leave|write|post|add|make) a comment)(?: saying| that| on (?:this|the) (?:video|post|photo|reel|picture))* (?!on\\b|section\\b)(.+)")
        private val IN_SEARCH = Regex("(?:please )?(?:search|search for|look for|look up|find) (.+) (?:in|on|with|using|into) (?:the|this) search (?:bar|box|field|line)")
        private val FIELD = Regex("(?:please )?(?:type|write|enter|put|fill|fill in|insert) (.+) (?:in|into|on|inside|for) the (.+?) (?:field|box|bar|line|area|column)")
        private val REPLY = Regex("(?:please )?(?:reply|respond)(?: back)?(?: with| saying| that)? (?!to\\b|it\\b|on\\b)(.+)")
        private val LATEST = listOf(Regex("(?:please )?(?:read|show|tell)(?: me| out)? (?:the |my )?(?:last|latest|new|newest|recent|unread) (?:messages?|texts?|chats?|whatsapp messages?) (?:from|by|of|with) (.+?)( on whatsapp)?"), Regex("what did (.+?) (?:say|write|send|text|message)(?: to)?(?: me)?( on whatsapp)?"))
        private val SEEK = Regex("(?:please )?(?:forward|fast forward|skip ahead|skip forward|jump ahead|skip|jump|rewind|go back|skip back|jump back|go forward|move ahead|move forward|move back)(?: (?:the|this|that) (?:video|song|film|movie|music|episode)| it)?( ahead| forward| back| backwards?)?(?: by| for)? ((?:an? |half a |\\w+ |\\w+ \\w+ )(?:seconds?|minutes?|secs?|mins?))(?: ahead| forward| back| backwards?)?")
        private val SHARE = Regex("(?:please )?(?:share|send|forward) (?:this|it|that|the|this post|(?:this|the|that) (?:video|post|photo|picture|reel|link|song|page|article|short|product|story)) (?:to|with|on|via|through|in) (?!me$|us$)(.+)")
        private val DAY = Regex("(?:today|tonight|tomorrow(?: (?:morning|evening|night|afternoon))?|the day after tomorrow|(?:on |this |next )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|weekend|week)|now|later)")
        private val FOLLOW = Regex("(?:and |so |ok |okay |then )*(?:what about|how about|and what about|and how about|and) (?:in |for |on |the weather )?(.+?)(?: then| too| as well)?")
        private const val COINS = "(?:rupees|rupee|rs|inr|dollars|dollar|usd|euros|euro|pounds|pound|bucks|taka|dirhams?|riyals?)"
        private const val NOWORD = "(?!.*\\b(?:message|messages|text|sms|saying|that|mail|email|note)\\b)"
        private val PAY = listOf(Regex("$NOWORD(?:please )?(?:pay|send|transfer|give|gpay|paytm|phonepe) (?:rs )?(?:\\w+ ){1,4}?$COINS to .+"), Regex("$NOWORD(?:please )?(?:pay|transfer|gpay|paytm|phonepe) (?:to )?\\w+(?: \\w+)? (?:rs )?\\d+(?: $COINS)?(?: (?:on|with|via|using|through) .+)?"), Regex("$NOWORD(?:please )?(?:send|give) \\w+(?: \\w+)? (?:rs \\d+|\\d+ $COINS)(?: (?:on|with|via|using|through) .+)?"), Regex("(?:please )?(?:make|do|send) (?:a |the )?payment(?: of .+| to .+| for .+)?"), Regex("(?:please )?recharge(?: (?:my|the|this))?(?: (?:phone|mobile|sim|number|fastag|dth|tv|jio|airtel|vi|account|data pack))*(?: (?:with|for|of|by) .+)?"), Regex("(?:please )?(?:pay|transfer) (?:the |my |a )?(?:money|bill|electricity bill|phone bill|rent|cash)(?: to .+| of .+)?"))
        private val PAYS = listOf("google pay", "gpay", "phonepe", "paytm", "bhim", "amazon pay", "cred", "paypal", "cash app", "venmo", "revolut", "easypaisa", "jazzcash", "bkash")
        private val HELP = Regex("^(?:please |can you |could you |will you |hey |i need you to |you have to )*help me (?:to |with |in )?(.+)$")
        private val FINDS = "plan planning choose choosing find finding learn learning cook cooking make making build building fix fixing prepare preparing decide deciding pick picking understand understanding organise organize study studying write writing solve solving get lose gain improve improving start repair repairing clean cleaning bake baking draw drawing knit knitting pack packing design designing grow growing".split(' ').toSet()
        private val IT = Regex("(?:(?:also|then|please|now|and) )*(?:send|text|whatsapp|forward|message) (?:that|it|this|this message|that message)(?: too| also| as well)? to (.+?)(?: too| also| as well)?")
        private val TIMES = Regex("(.+?) (twice|thrice|(?:\\d+|two|three|four|five|six|seven|eight|nine|ten|twelve|fifteen|twenty) times)(?: please)?")
        private val LOUD = Regex("(.+?) (?:on|with|over|in) (?:the |my )?(?:speaker|speakers|speakerphone|speaker phone|loudspeaker|loud speaker)(?: on| mode)?(?: please)?")
        private val PRESSES = Regex("^(?:then )?(?:press|hit|tap|push|click) (?:on )?(?:the )?(?:enter|return|search|send|go|done|ok|okay|submit|post|save|next)\\b|^(?:then )?(?:submit|send it|post it|search|enter)$"); private val WONDER = setOf("what", "whats", "who", "whos", "when", "where", "wheres", "how", "hows", "why", "which")
        private val SORT = Regex("(?:please )?sort (?:it |them |this |these |the results |the list |everything )?by (?:the )?(.+?)(?: please)?")
        private val ANYTHING = Regex("(?:something|anything|whatever|(?:some |any |a |random )?(?:music|songs?|videos?|gaana|gaane)|something (?:good|nice|fun|new|funny)|whatever you (?:like|want)|a random (?:song|video)|kuch(?: bhi)?)")
        private val HIM = Regex("^(?:then |also |please )*(?:call|phone|ring|dial|video call|text|message|whatsapp|tell) (?:him|her|them)\\b")
        private val AGAIN = Regex("^(?:no[,.]? )?(?:i (?:mean|meant|said) )?(?:open |launch )?", RegexOption.IGNORE_CASE)
        private val SHOP = Regex("\\b(?:play ?store|app store|store|shop|install|download)\\b"); private val WEB = Regex("\\b(?:web|internet|google|browser|online|website|site|search|chrome|look it up)\\b")
        private val YES = Regex("(?:yes|yeah|yep|sure|right|correct|exactly|thats (?:right|him|her|it|the one)|do it)(?: please)?")
        /** The first group is there if it is something that happens, not just "some time". */
        private val VAGUE = Regex(" (?:(?:later(?: today| on)?|some ?time(?: later| soon)?|soon|eventually)$|(when(?:ever)?|as soon as|once|after|before|if|unless|while) (?!(?:you (?:can|want|like|have|are|get|could|would)|youre|possible|that|more$|again$|i forget|the call|waiting|i wait|im waiting|(?<=while )you)\\b).+$)")
        /** Messages that nobody would put a time into. */
        private val GREETS = Regex("^(?:good (?:morning|night|evening|afternoon)|hello|hi|hey|happy .+|merry .+|i (?:love|miss) you|sweet dreams|sleep well|good luck)[!. ]*$")
        private val MINE = Regex("^(?:please )?(?:(?:set|start|cancel) (?:an?|the|my) (?:alarm|timer|stopwatch|reminder)|wake me up|play (?:some )?(?:music|a song)|take a screenshot|navigate (?:me )?(?:to|home))\\b")
        private val READS = Regex("(?:please )?(?:(?:read|tell) (?:me |out )?|what are |whats in |any |do i have (?:any )?)(?:my |the )?(?:new |latest |last |unread |recent )*(messages?|texts?|text messages?|sms|emails?|mails?|e mails?|inbox|whats ?apps?|whats ?app messages?|notifications?)(?: to me| out| out loud| aloud| say)?(?: please)?")
        private val SWAP = Regex("(?:please )?(?:swap|switch|exchange|replace|trade) (.+?) (?:for|with|by|against) (.+?)(?: please)?")
        private val JOINS = listOf("and while youre at it", "while youre at it", "and at the same time", "and in the meantime", "and once thats done", "and when thats done", "at the same time", "in the meantime", "once thats done", "when thats done", "when youre done", "and after the call is over", "after the call is over", "and when the call is over", "when the call is over", "and after the call", "after the call", "and after that", "and then", "while you", "after that", "and afterwards", "afterwards", "and meanwhile", "meanwhile", "and finally", "finally", "and lastly", "lastly", "followed by", "then", "and also", "and next", "as well as", "plus", "and")
        /** Also what a recogniser makes of them. */
        private val HANDS = mapOf("Rock" to listOf("rock", "rocks", "stone", "rok", "fist"), "Paper" to listOf("paper", "papers", "pepper"), "Scissors" to listOf("scissors", "scissor", "caesars", "sizzers"))
        private val ORDER = listOf("first", "second", "third", "fourth", "fifth", "sixth")
    }
}
