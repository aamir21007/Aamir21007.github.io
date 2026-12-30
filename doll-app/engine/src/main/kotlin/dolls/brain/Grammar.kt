package dolls.brain

import dolls.mind.Trick
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** Every command the dolls understand, most specific first. */
internal object Grammar {
    val rules = ArrayList<Rule>()

    private fun rule(vararg patterns: String, sure: Float = 1f, free: Boolean = false, body: Context.(Found) -> Act?) { rules += Rule(patterns.toList(), sure, free, body) }
    private fun fixed(act: Act, vararg patterns: String, sure: Float = 1f) = rule(*patterns, sure = sure) { act }

    // ---- Finding things ------------------------------------------------------------------------------

    private val aliases = mapOf(
        "yt" to "youtube", "you tube" to "youtube", "insta" to "instagram", "ig" to "instagram", "fb" to "facebook", "whats app" to "whatsapp", "wa" to "whatsapp", "snap" to "snapchat", "tick tock" to "tiktok", "tik tok" to "tiktok",
        "app store" to "play store", "google play" to "play store", "playstore" to "play store", "mail" to "gmail", "my mail" to "gmail", "email" to "gmail", "emails" to "gmail", "the internet" to "chrome", "internet" to "chrome", "browser" to "chrome", "the browser" to "chrome",
        "pictures" to "photos", "my photos" to "photos", "gallery" to "photos", "photos" to "gallery", "dialer" to "phone", "the phone" to "phone", "texts" to "messages", "text messages" to "messages", "sms" to "messages", "messaging" to "messages", "file manager" to "files", "my files" to "files", "downloads" to "files", "my downloads" to "files", "files" to "file manager",
        "twitter" to "x", "calc" to "calculator", "the clock" to "clock", "alarms" to "clock", "maps" to "google maps", "map" to "google maps", "translate" to "google translate", "notes" to "keep notes", "keep" to "keep notes", "drive" to "google drive", "music" to "youtube music", "assistant" to "google", "chat gpt" to "chatgpt", "disney hotstar" to "jiohotstar", "disney plus hotstar" to "jiohotstar", "jio cinema" to "jiohotstar", "prime" to "prime video", "amazon prime" to "prime video",
    )

    /** Where to go in the browser when there is no app for it. */
    private val SITES = ("wikipedia=wikipedia.org facebook=facebook.com instagram=instagram.com twitter=x.com x=x.com reddit=reddit.com linkedin=linkedin.com pinterest=pinterest.com quora=quora.com discord=discord.com telegram=web.telegram.org twitch=twitch.tv snapchat=snapchat.com " +
        "youtube=youtube.com youtubemusic=music.youtube.com spotify=open.spotify.com netflix=netflix.com hotstar=hotstar.com jiohotstar=hotstar.com disneyplus=disneyplus.com primevideo=primevideo.com amazonprime=primevideo.com sonyliv=sonyliv.com zee5=zee5.com jiosaavn=jiosaavn.com saavn=jiosaavn.com gaana=gaana.com soundcloud=soundcloud.com imdb=imdb.com " +
        "google=google.com gmail=mail.google.com googlemaps=maps.google.com googledrive=drive.google.com googledocs=docs.google.com googlenews=news.google.com googletranslate=translate.google.com yahoo=yahoo.com bing=bing.com duckduckgo=duckduckgo.com chatgpt=chatgpt.com github=github.com stackoverflow=stackoverflow.com " +
        "flipkart=flipkart.com myntra=myntra.com meesho=meesho.com ajio=ajio.com nykaa=nykaa.com ebay=ebay.com olx=olx.in zomato=zomato.com swiggy=swiggy.com blinkit=blinkit.com bigbasket=bigbasket.com bookmyshow=in.bookmyshow.com makemytrip=makemytrip.com goibibo=goibibo.com irctc=irctc.co.in redbus=redbus.in uber=uber.com airbnb=airbnb.com paytm=paytm.com " +
        "khanacademy=khanacademy.org coursera=coursera.org udemy=udemy.com duolingo=duolingo.com medium=medium.com canva=canva.com cricbuzz=cricbuzz.com cricinfo=espncricinfo.com espncricinfo=espncricinfo.com ndtv=ndtv.com timesofindia=timesofindia.indiatimes.com bbc=bbc.com").split(' ').associate { it.substringBefore('=') to it.substringAfter('=') }
    fun web(said: String): String? {
        val s = said.lowercase().removePrefix("the ").removePrefix("my ").removeSuffix(" app").trim(); if (s == "amazon") return if (java.util.Locale.getDefault().country == "IN") "amazon.in" else "amazon.com"
        return SITES[s.replace(" ", "")] ?: aliases[s]?.let { SITES[it.replace(" ", "")] }
    }

    fun app(said: String, book: Book): Pair<App, Float>? {
        val s = said.removePrefix("the ").removePrefix("my ").removeSuffix(" app").removeSuffix(" application").trim()
        if (s.isEmpty()) return null
        return (book.seen[s] ?: arrayOf(closest(s, book)).also { if (book.seen.size > 800) book.seen.clear(); book.seen[s] = it })[0]
    }
    private fun closest(s: String, book: Book): Pair<App, Float>? {
        val a = Like.best(s, book.apps) { it.label }
        val b = aliases[s]?.let { x -> Like.best(x, book.apps) { it.label } }?.let { it.first to it.second * 0.97f }
        // "Hotstar" is JioHotstar: the better part of a name written in one piece.
        val x = s.replace(" ", ""); val part = if (x.length < 6) null else book.apps.filter { val l = Like.plain(it.label).replace(" ", ""); l != x && x in l && x.length * 2 > l.length }.minByOrNull { it.label.length }?.let { it to 0.94f }
        // "Google Messages" calls itself just "Messages".
        val made = s.substringAfter(' ', "").takeIf { it.isNotEmpty() && s.substringBefore(' ') in MAKERS }?.let { x -> Like.best(x, book.apps) { it.label } }?.let { it.first to it.second * 0.97f }
        // Shorter labels win ties: "maps" is Maps, not "Offline Maps Helper".
        val best = listOfNotNull(a, b, part, made).maxByOrNull { it.second } ?: return null
        val tied = book.apps.filter { Like.score(s, it.label) >= best.second - 0.001f }.minByOrNull { it.label.length }
        return if (tied != null && a != null && best === a) tied to best.second else best
    }

    private val family = listOf(
        setOf("mom", "mum", "mama", "mummy", "mommy", "mother", "ma", "maa", "ammi", "amma", "ammu", "mami"), setOf("dad", "daddy", "papa", "father", "abbu", "abba", "baba", "pa", "appa"),
        setOf("brother", "bro", "bhai", "bhaiya"), setOf("sister", "sis", "didi", "baji", "behen", "apa"), setOf("wife", "wifey", "biwi"), setOf("husband", "hubby"), setOf("grandma", "granny", "nani", "dadi", "grandmother"), setOf("grandpa", "grandad", "granddad", "nana", "dada", "grandfather"),
    )

    /** People that fit a spoken name, best first, with their scores. */
    fun people(said: String, book: Book): List<Pair<Person, Float>> {
        val s = said.removePrefix("my ").removePrefix("to ").trim(); if (s.isEmpty()) return emptyList()
        return book.met[s] ?: fitting(s, book).also { if (book.met.size > 800) book.met.clear(); book.met[s] = it }
    }
    private fun fitting(s: String, book: Book): List<Pair<Person, Float>> {
        val kin = family.firstOrNull { s in it }
        return book.people.map { p ->
            var best = Like.score(s, p.name)
            if (kin != null) for (k in kin) if (k != s) best = maxOf(best, Like.score(k, p.name).let { if (it > 0.87f) it * 0.97f else 0f })
            p to best
        }.filter { it.second > 0.72f }.sortedByDescending { it.second }
    }

    private val THEM = setOf("him", "her", "them", "him back", "her back", "them back", "the same person", "that person")
    /** One person, a question about which one, or a number. */
    /** Nobody of that name: maybe the person knows them by another one. */
    private fun lost(said: String, via: Via, body: String, call: Boolean, video: Boolean = false) = Act.Cannot("I can’t find “$said” in your contacts.", Act.Ask("I can’t find *$said* in your contacts.| Who do you mean?", Gap.PERSON, via = via, body = body, call = call, video = video))
    /** Nobody in the address book fits. The first word or two are the name, and the message starts where messages usually start. */
    private fun Context.stranger(p: Phrase, via: Via): Act {
        fit = 0.9f; val n = (1 until minOf(4, p.size)).firstOrNull { p.word(it) in Post.STARTERS } ?: return lost(p.word(0), via, "", false)
        return lost(p.part(0, n).line, via, tidy(p.part(n).text.replace(Regex("^(?:that|saying(?: that)?) (?=\\S)", RegexOption.IGNORE_CASE), "")), false)
    }
    private fun Context.resolve(said: String, via: Via, body: String, call: Boolean, video: Boolean = false): Any {
        Numbers.phone(said.replace(Regex("^(?:the |this |that )?(?:(?:phone|mobile|cell) )?number "), ""))?.let { return Person(it, it) }
        if (said in THEM) them?.let { return it }
        val found = people(said, book)
        if (found.isEmpty()) { fit = 0.9f; return lost(said, via, body, call, video) }
        val top = found[0]; fit = top.second
        // Only half a match: better to ask than to reach the wrong person.
        if (top.second < 0.85f) { fit = 0.95f; return Act.Ask("*${top.first.name}?*| Is that who you mean?", Gap.SURE, listOf("Yes", "No"), listOf(top.first), via, body, call, video) }
        val same = found.filter { it.second >= top.second - 0.02f }.map { it.first }.distinctBy { it.number.filter(Char::isDigit).takeLast(9) }
        if (same.size > 1) {
            val names = same.map { it.name }.distinct()
            return Act.Ask(if (names.size > 1) "Which one?" else "Which number for ${names[0]}?", Gap.WHICH, same.take(6).map { p -> if (names.size > 1) p.name else p.kind.ifEmpty { p.number } }, same.take(6), via, body, call, video)
        }
        return top.first
    }

    /** Things that words can only point at. They are somewhere on the phone and no message by themselves: "send it to Mom" must not send the word "it". */
    private val THINGS = Regex("(?:(?:a|an|the|this|that|these|those|my|our|some|last|latest|newest|new|current|live|exact|first|two|three|few|\\d+) )*(?:it|this|that|them|these|those|photos?|pictures?|pics?|images?|selfies?|videos?|clips?|screenshots?|files?|documents?|pdfs?|links?|location|address|contacts?|contact details|voice (?:notes?|messages?|memos?)|recordings?|gifs?|stickers?|songs?|where i am|money|cash|rupees?|rs|dollars?|euros?|pounds?|bucks|flowers?|gifts?|presents?|invit(?:e|es|ation|ations)|friend requests?|reports?|cvs?|resumes?|e ?mails?|mails?)(?: (?:please|now|right now|i (?:just )?took|of (?:me|us|it|this|that)))*")

    private val THING = Regex("(?:a|an|the|my|our|some|his|her|their|\\d+) (?:[^ ]+ ){0,3}[^ ]+")
    /** "My location", "a photo", "the file": nothing that could be written down and sent. */
    fun thing(line: String) = THINGS.matches(line) || THING.matches(line) && !VERB.containsMatchIn(line)
    private val VERB = Regex("\\b(?:is|are|was|were|will|can|could|would|should|has|have|had|do|does|did|i|im|ive|ill|we|you|he|she|they|please|lets|need|needs|got|get|gets|came|come|comes|went|go|goes|left|starts|started|ended|ends|arrived|works|worked|broke|died|won|lost|looks|looked|said|called|sent|wants|made|opened|closed|moved|changed|cancelled|canceled|finished|failed|hurts|smells|tastes)\\b")

    private fun Context.send(said: String, via: Via, body: String): Act = when (val r = resolve(said, via, body, false)) {
        is Person -> if (THINGS.matches(Phrase(body).line)) Act.Cannot("I can only send *words* by myself.| Photos, places and files need your hand.") else if (body.isBlank()) Act.Ask("What should I tell ${r.name}?", Gap.BODY, people = listOf(r), via = via) else Act.Send(r, tidy(Post.heard(body)), via)
        else -> r as Act
    }

    /** "The song …" is looked for by its name alone. */
    fun bare(what: String) = what.replace(Regex("^(?:the |a )?(?:song|track|video) (?:called |named )?(?=\\S)", RegexOption.IGNORE_CASE), "")
    /** A search inside [app], by its own front door where that is known. */
    fun inside(app: App, said: String): Act.Search {
        fun like(n: String) = Like.score(n, app.label) > 0.93f
        val what = if (plays(app)) bare(said) else said
        return when { like("youtube") -> Act.Search(what, Where.YOUTUBE); like("maps") || like("google maps") -> Act.Search(what, Where.MAPS); like("play store") || like("google play store") -> Act.Search(what, Where.STORE); like("spotify") -> Act.Search(what, Where.SPOTIFY); like("chrome") || like("google") || like("firefox") || like("browser") -> Act.Search(what, Where.WEB); else -> Act.Search(what, Where.APP, app) }
    }
    /** Makers' names belong to the app behind them: "Google Messages". */
    private val MAKERS = setOf("google", "samsung", "mi", "xiaomi", "oneplus", "phone", "mobile", "android")
    private val OWNERS = mapOf("reels" to "instagram", "stories" to "instagram", "dms" to "instagram", "direct messages" to "instagram", "shorts" to "youtube", "subscriptions" to "youtube", "watch history" to "youtube", "watch later" to "youtube", "liked videos" to "youtube", "liked songs" to "spotify", "status" to "whatsapp", "archived chats" to "whatsapp", "friend requests" to "facebook", "marketplace" to "facebook")
    /** "My cart on Amazon", "Instagram reels", "my orders": a part of an app, if [said] is one. */
    private fun Context.part(said: String): Act.Part? {
        val s = said.replace(Regex("^(?:(?:the|my|some|new|latest|more) )+(?=\\S)"), "").removeSuffix(" page").removeSuffix(" section").removeSuffix(" tab")
        Regex("^(.+) (?:on|in|of|from|inside|at) (?:(?:the|my) )?(.+?)(?: app)?$").find(s)?.let { r -> val (n, a) = r.destructured; if (Pick.known(n) && a !in MAKERS) app(a, book)?.takeIf { it.second > 0.86f }?.let { fit = it.second; return Act.Part(it.first, n) } }
        val w = s.split(' ')
        for (k in 1 until w.size) { val n = w.drop(k).joinToString(" "); val a = w.take(k).joinToString(" "); if (!Pick.known(n) || a in MAKERS) continue; if ((app(s, book)?.second ?: 0f) > 0.93f) return null; app(a, book)?.takeIf { it.second > 0.86f }?.let { fit = it.second; return Act.Part(it.first, n) } }
        return if (Pick.alone(s)) Act.Part(OWNERS[s]?.let { o -> app(o, book)?.takeIf { it.second > 0.86f }?.first }, s) else null
    }
    /** These are watched, not looked for. */
    private val CABS = listOf("uber", "careem", "lyft", "bolt", "ola", "indrive", "yango", "grab", "gojek", "rapido", "didi", "cabify", "freenow")
    private val FOODS = listOf("swiggy", "zomato", "uber eats", "doordash", "deliveroo", "foodpanda", "just eat", "grubhub", "talabat", "wolt", "glovo", "eatclub", "magicpin", "dominos", "domino's")
    private val FOOD = Regex("\\b(?:food|dinner|lunch|breakfast|snacks?|pizzas?|burgers?|biryani|biriyani|sushi|noodles|momos?|dosas?|idlis?|sandwich(?:es)?|pasta|rolls?|tacos?|kebabs?|kababs?|fries|samosas?|thalis?|paneer|chicken|naan|rotis?|paratha|curry|dal|ice cream|cake|coffee|chai|shakes?|ramen|salad|wraps?|shawarma|chaat|vada pav|pav bhaji|fried rice|manchurian)\\b")
    private val STREAMS = setOf("reels", "shorts", "status", "stories")
    /** The app at the end of "… on Hotstar", if there is one of that name. */
    private fun Context.on(said: String) = Regex(" (?:on|in|with|using) (.+)$").find(said)?.let { app(it.groupValues[1], book) }?.takeIf { it.second > 0.78f }

    /** A service everybody knows that is not on this phone. A song is played somewhere else, but a film is only where it is. */
    private fun gone(said: String, what: String): Act? {
        val n = said.removePrefix("the ").removeSuffix(" app").trim(); if (web(n) == null) return null; val x = App(n, "")
        return if (films(x)) { val name = n.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }; Act.Cannot("There is no $name on this phone.", Act.Ask("There is no *$name* on this phone.| Look in the Play Store, or on the web?", Gap.SHOP, options = listOf("Play Store", "The web"), body = name)) } else if (plays(x)) Act.Play(what) else null
    }
    /** Whether songs and films live in [app]. */
    fun plays(app: App) = PLAYERS.any { it in app.label.lowercase() }
    /** Whether what is played in [app] has pictures. */
    fun films(app: App) = app.label.lowercase().let { l -> FILMS.any { it in l } && "music" !in l }
    private val FILMS = listOf("youtube", "netflix", "hotstar", "prime video", "mx player", "tv", "zee5", "sonyliv", "sony liv", "voot", "hulu", "disney", "plex", "crunchyroll", "jiocinema", "cinema")
    private val PLAYERS = listOf("youtube", "music", "spotify", "netflix", "hotstar", "prime video", "gaana", "saavn", "wynk", "vlc", "mx player", "soundcloud", "deezer", "tidal", "video", "tv", "zee5", "sonyliv", "sony liv", "voot", "hulu", "disney", "plex", "crunchyroll", "podcast", "audible", "player")

    fun tidy(s: String) = s.trim().replaceFirstChar { it.uppercase() }

    private val glue = listOf("on whatsapp", "via whatsapp", "over whatsapp", "through whatsapp", "in whatsapp", "saying that", "that says", "and tell them that", "and tell them", "and say that", "and say", "to say that", "to say", "saying", "says", "that", "the message", "a message", "message", "by text", "by sms", "ki")

    /** "mom i'm running late": who comes first, then the words. Tries the longest name first. */
    private fun Context.split(rest: Phrase, via0: Via, strict: Float): Act? {
        var via = via0; var p = rest; if (EVERY.containsMatchIn(p.line)) { fit = 0.95f; return Act.Cannot("I write to *one* person at a time.| Who first?", Act.Ask("I write to *one* person at a time.| Who first?", Gap.PERSON, via = via, body = tidy(p.text.replace(Regex("(?i)^(?:them all|all of them|everyone|everybody|all my \\w+)\\s*(?:that |saying |ki )?"), "")))) }
        for (t in listOf("on whatsapp", "via whatsapp", "over whatsapp", "through whatsapp")) if (p.line.endsWith(" $t")) { via = Via.WHATSAPP; p = p.part(0, p.size - 2) }
        // A clear divider settles it.
        for (g in DIVIDE) {
            val n = g.split(' ').size
            for (i in 1..p.size - n) if (p.part(i, i + n).line == g && i <= 5) { var who = p.part(0, i); if (who.line.endsWith(" on whatsapp")) { via = Via.WHATSAPP; who = who.part(0, who.size - 2) }; return send(who.line, via, if (g in TELLS) tell(who.line, p.part(i + n).text) else p.part(i + n).text) }
        }
        var best: Triple<Int, Float, Int>? = null; var raw = 0f
        for (n in 1..minOf(4, p.size)) {
            val said = p.part(0, n).line
            val s = if (Numbers.phone(said) != null && said.count { it.isDigit() } >= 3 || said in THEM && them != null) 1f else people(said, book).firstOrNull()?.second ?: 0f
            // Longer names are better evidence, but only if they really fit. "Ollie I" for Ali does not: that is where the message begins.
            if (best != null && s < 0.93f && p.word(n - 1) in Post.STARTERS) continue
            if (s >= strict && (best == null || s + 0.02f * n > best.second && s > raw - 0.02f)) { best = Triple(n, s + 0.02f * n, n); raw = s }
        }
        if (best == null) return null
        var rest2 = p.part(best.first)
        loop@ while (rest2.size > 0) { for (g in glue) { if (rest2.line == g || rest2.line.startsWith("$g ")) { if ("whatsapp" in g) via = Via.WHATSAPP; rest2 = rest2.part(g.split(' ').size); continue@loop } }; break }
        val who = p.part(0, best.first).line
        // "… and ask him where he is", "… to call me": the message itself speaks to them.
        ASKS.find(rest2.line)?.let { m -> return Relay.question(rest2.part(m.value.trim().split(' ').size).text)?.let { send(who, via, it) } ?: Act.Cannot("I’m not sure how to *put that.*| Tell me the exact words?") }
        if (THING.matches(rest2.line) && rest2.size < 4 && !VERB.containsMatchIn(rest2.line)) return Act.Cannot("I can only send *words* by myself.| Tell me the exact ones?")
        return send(who, via, Relay.order(rest2.text) ?: rest2.text)
    }
    /** Here a name is over and the question begins. */
    private val ASKING = setOf("if", "whether", "what", "whats", "when", "where", "why", "how", "who")
    private val EVERY = Regex("^(?:them all|all of them|everyone|everybody|all my (?:friends|contacts|family))\\b")
    private val TELLS = listOf("him", "her", "them").flatMap { listOf("and tell $it that", "and let $it know that", "to let $it know that", "to tell $it that", "and tell $it", "and let $it know", "to let $it know", "to tell $it") }
    private val DIVIDE = listOf("saying that", "saying", "that says", "and say", "to say") + TELLS
    private val ASKS = Regex("^(?:(?:and |to )?ask (?:him|her|them)|and ask|asking(?: (?:him|her|them))?) ")
    /** "Tell Mom I love her" has to arrive as "I love you". With "him" it is about somebody else. */
    private fun tell(who: String, body: String): String { val s = " ${Phrase(body).line} "; return if (who in SHE && Regex(" (he|him|his|hes) ").containsMatchIn(s) || who in HE && Regex(" (she|her|shes) ").containsMatchIn(s)) body else Relay.toYou(body) }
    private val SHE = setOf("mom", "mum", "mommy", "mummy", "mama", "mother", "ammi", "my mom", "my mum", "my mother", "my sister", "my wife", "my girlfriend", "my aunt", "grandma", "my grandma", "my daughter")
    private val HE = setOf("dad", "daddy", "papa", "father", "abbu", "baba", "my dad", "my father", "my brother", "my husband", "my boyfriend", "my uncle", "grandpa", "my grandpa", "my son")

    /** "Tell Mom the truth", "tell Ali what time it is", "text Sam a joke": says what the message is about, but not what is in it. */
    private fun vague(body: String): Boolean {
        val p = Phrase(body); val s = p.line; if (p.size == 0) return false
        return THING.matches(s) && p.size < 4 && !VERB.containsMatchIn(s) || p.word(0) == "about" || p.word(0) in setOf("what", "where", "when", "why", "how", "who", "if", "whether") && p.size > 2 && p.word(1) !in setOf("is", "are", "do", "does", "did", "a", "about", "was", "were", "can", "will")
    }

    /** The person at the start of [p], if it is clearly one: how many words, or 0. */
    fun name(p: Phrase, from: Int, book: Book): Int = if (p.word(from) in setOf("to", "and", "that")) 0 else (minOf(3, p.size - from) downTo 1).firstOrNull { n -> (people(p.part(from, from + n).line, book).firstOrNull()?.second ?: 0f) > 0.915f } ?: 0

    private fun percent(s: String): Int? { val w = s.removeSuffix(" percent").removeSuffix("%").trim(); return when (w) { "half", "halfway" -> 50; "full", "max", "maximum", "the max", "highest" -> 100; "min", "minimum", "lowest" -> 1; "quarter", "a quarter" -> 25; else -> Numbers.all(w)?.toInt()?.takeIf { it in 0..100 } } }

    private val FEASTS = mapOf("christmas" to (12 to 25), "christmas day" to (12 to 25), "xmas" to (12 to 25), "christmas eve" to (12 to 24), "new year" to (1 to 1), "new years" to (1 to 1), "new years day" to (1 to 1), "the new year" to (1 to 1), "new years eve" to (12 to 31), "halloween" to (10 to 31), "valentines day" to (2 to 14), "valentines" to (2 to 14))
    private fun until(line: String, raw: String, now: LocalDateTime, weeks: Boolean): Act? {
        val today = now.toLocalDate(); val feast = FEASTS[line]?.let { (m, d) -> LocalDate.of(today.year, m, d).let { if (it.isBefore(today)) it.plusYears(1) else it } }
        val at = if (feast == null) Times.moment(line, now)?.at ?: return null else feast.atStartOfDay(); val name = clean(raw).let { if (feast != null) it.split(' ').joinToString(" ") { w -> tidy(w) } else it }
        // "How long until five o'clock" is about hours.
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, at.toLocalDate()).toInt(); if (days == 0 && feast == null) return Act.Say("*${Times.show(java.time.Duration.between(now, at).seconds.toInt().coerceAtLeast(60) / 60 * 60)}* until $name.", "THINK")
        return Act.Say(when { days == 0 -> "That's *today!*"; days == 1 -> "Just *one more day!*"; weeks && days >= 14 -> "*${days / 7} weeks*${if (days % 7 == 0) "" else " and ${days % 7} ${if (days % 7 == 1) "day" else "days"}"} until $name."; else -> "*$days days* until $name." }, if (days < 2) "JOY" else "THINK")
    }

    private fun clean(q: String) = q.trim().trimEnd('.', '?', '!', ',')

    init {
        // ---- Stop, yes, again ------------------------------------------------------------------------
        fixed(Act.Cancel, "(cancel|never mind|nevermind|stop|forget it|abort|dont|no stop) [it|that|this|listening|everything]", "(stop|cancel) (that|it|everything) [now]")
        fixed(Act.Again, "(again|repeat [that|it]|do (it|that) again|one more time|once more|same again)")
        fixed(Act.Help, "(help|help me|i need help|can you help me|how (do you|does this) work|how do i use (you|this)|what can you do|what can i say|commands|what do you do|show [me] [the|all] commands)")

        // ---- Silent mode and the dolls themselves ----------------------------------------------------
        fixed(Act.Silent(true), "[turn on|go into|switch to|enter|start|enable] (silent|quiet) mode [on]", "(be quiet|be silent|hush|shush|shut up|stop talking|no talking|quiet|silence)", "dont (talk|speak|say anything)")
        fixed(Act.Silent(false), "(turn off|leave|exit|stop|end|disable) (silent|quiet) mode", "(silent|quiet) mode off", "[you can] (speak|talk|make sounds) again", "(unmute yourself|start talking|you can (talk|speak) [now])")
        fixed(Act.Theme(true), "[turn on|switch to|go to|enable] night mode [on]"); fixed(Act.Theme(false), "[turn on|switch to|go to|enable] day mode [on]", "night mode off", "turn off night mode")
        fixed(Act.AllDolls(false), "(go away|hide yourselves|everyone go home|everybody go home|go home everyone|send (everyone|everybody|them [all]) home|hide (all|all the|the|every) (dolls|doll)|turn off [all|the|all the] dolls|dolls off|leave [me alone]|goodbye everyone|disappear)")
        fixed(Act.AllDolls(true), "(come back|bring (everyone|everybody|them [all]) (back|out|here)|show [all|the|all the] dolls|turn on [the] dolls|dolls on|(everyone|everybody|all dolls) (come|come out|come here|come back)|come out everyone|come out everybody|party time)")
        rule("(bring [out|back]|show|invite|wake up|get|switch to|change to|turn on|bring in) {who} [out|back|here|over|in|on]", "{who} (come here|come out|come back)", "(come here|come out|come on out|come back) {who}", "let {who} (out|come out|come back)", "[i want] {who} (to come [out|here]|please come)") { m -> doll(m["who"], 0.80f)?.let { Act.Doll(it, true) } }
        // People in the address book come first here, in case someone is called Coral.
        rule("(call|summon|page) {who} [over|here|back]", "{who}", sure = 0.95f) { m -> doll(m["who"], 0.88f)?.let { Act.Doll(it, true) } }
        rule("(hey|hi|hello|yo|hiya|good morning|good evening|good afternoon) {who}") { m -> doll(m["who"], 0.84f)?.let { Act.Tell(Fact.HELLO) } }
        rule("(send|put|turn off|hide|dismiss|remove) {who} [home|away|off|back]", "{who} (go home|go away|leave|get out)", "(goodbye|bye) {who}") { m -> doll(m["who"], 0.80f)?.let { Act.Doll(it, false) } }
        fixed(Act.Nap(true), "[everyone|everybody] (go to (sleep|bed)|take a nap|sleep|have a nap|nap time|time (to|for) (sleep|bed)|get some (sleep|rest)|sleep now|rest)")
        fixed(Act.Nap(false), "[everyone|everybody] (wake up|good morning wake up|wakey wakey|get up)", "wake up (everyone|everybody)")
        fixed(Act.Hide(), "(hide|peek|go hide|play hide and seek|hide and seek|move aside|get out of the way|move out of the way|move|step aside|out of the way)")
        rule("(hide|go away|leave|leave me alone|disappear|get lost|go hide) for {span}") { m -> Act.Hide(((Times.span(m["span"]) ?: 600) / 60).coerceIn(1, 600)) }
        val self = "(yourself|yourselves|the dolls|the doll|my doll|my dolls|them)"
        fixed(Act.Page("dress"), "(dress up|get dressed|get changed|makeover|give (yourself|them) a makeover)", "change (your|their|the dolls) (clothes|outfit|outfits|look|looks|style|costume|hat|hair|eyes|colour|color|colours|colors)", "change (yourself|how you look)", "(customise|customize|personalise|personalize|restyle|dress) $self", "[open|show me] [the|your] (wardrobe|closet)")
        fixed(Act.Page("name"), "(change|pick|choose|customise|customize|edit) [the|your|my|this] [app] (icon|logo)", "(change|pick|choose|edit) (the app|the apps|your app|this app|app) name", "change the name of (the|this) app", "rename [the|this|your] app", "give the app a new (name|icon)")
        fixed(Act.Page("settings"), "[open|show|show me|go to] (your|your own|the doll|the dolls|doll|dolls|my doll|my dolls) (settings|options|preferences)")
        fixed(Act.Page("home"), "(open|show|show me) (your|the|this|the doll|the dolls|my dolls) app", "open (yourself|up)")
        fixed(Act.Size(Level.UP), "make $self [a (bit|little)] (bigger|larger|taller)", "(get|be|become|grow) (bigger|larger|taller)", "(grow|grow up|bigger dolls)", "(youre|you are) (too|so) (small|tiny|little)")
        fixed(Act.Size(Level.DOWN), "make $self [a (bit|little)] (smaller|tinier|shorter)", "(get|be|become|grow) (smaller|tinier|shorter)", "(shrink|smaller dolls)", "(youre|you are) too (big|large|tall)")
        fixed(Act.Quit, "(turn|switch|shut|power) $self (off|down)", "(turn|switch|shut|power) (off|down) (yourself|yourselves)", "(close|exit|quit|shut|end|terminate|kill) (yourself|yourselves) [down|off|completely|fully|now|up]", "(shutdown|shut down|shut it down) [completely|fully|now]", "(close|exit|quit|stop|end) [the|this|your] (doll|dolls) app", "(quit|exit)", "you can (close|quit|shut down|turn off) [yourself] [now]", "(close|stop|quit) [yourself] completely")
        fixed(Act.Silent(true), "(be quiet|be silent|quiet|silence|hush|stop talking) for (now|a while|a bit|a moment|today|tonight)")
        fixed(Act.Ring, "(find|ring|locate) (my|the) (phone|mobile|cell|cellphone)", "(wheres|where is) my (phone|mobile|cell|cellphone)", "i (cant find|lost|cannot find) my (phone|mobile|cell|cellphone)", "(where are you|wheres the phone|make a noise)")
        fixed(Act.Ask("*Rock, paper or scissors?*", Gap.HAND, listOf("Rock", "Paper", "Scissors")), "(lets|can we|shall we|do you want to|wanna|want to|i want to) play [with (me|you)|together|again]", "play with me", "[lets|can we|shall we|do you want to|wanna|want to|i want to] play [a (game|round) of] (a game|some games|games|a round|rock paper scissors|rock paper scissor|scissors paper rock) [with (me|you)|together|again]", "(rock paper scissors|rock paper scissor|scissors paper rock|a game|games)", "[lets] (play|have) (a|another) (game|round|match) [with (me|you)]", sure = 1f)
        fixed(Act.Walk(0f), "(go|walk|run|move|step) [to|over to] [the] left [side]", "left side"); fixed(Act.Walk(1f), "(go|walk|run|move|step) [to|over to] [the] right [side]", "right side"); fixed(Act.Walk(0.5f), "(come|come here|come to me|come over|go to the (middle|center|centre)|walk to the (middle|center|centre)|over here|here boy|here girl)")

        fixed(Act.Stay(true), "[now|just] (stay|stay here|stay there|stay put|stay where you are|stay right (here|there)|dont move|do not move|dont walk [around|away]|stop moving [around]|stop walking [around]|stop wandering [around]|stand still|hold still|keep still|sit still|freeze|wait (here|there))")
        fixed(Act.Stay(false), "(follow me|come along|come with me|walk with me|lets go for a walk)", "(walk around|walk about|wander [around|about|off]|roam [around|about|free|freely]|explore|go (explore|exploring|wandering|for a walk|for a wander)|take a walk|move around|run around|run about|come down|get down|jump down|climb down|go down there|you can (move|walk|go|wander|leave) [again|now|around|about]|move freely|be free|youre free [to go|now])")
        val dive = "(skydive|sky dive|skydiving|sky diving|skydiver|rocket)"
        fixed(Act.Skydive(true), "(turn on|switch on|enable|start|activate|use|go into|enter|begin|launch|put on|open) [the|your|a] $dive [mode] [on|now]", "$dive mode [on]", "$dive on", "(turn|switch|put) [the] $dive [mode] on", "(lets|go|lets go|we go|time to|you can) (skydive|sky dive|skydiving|sky diving|fly|flying)", "(skydive|sky dive|skydiving|sky diving)", "(strap on|get) (the|your|a) rocket")
        fixed(Act.Skydive(false), "(turn off|switch off|disable|stop|deactivate|exit|leave|end|finish|quit|no more|close) [the|your] $dive [mode]", "$dive [mode] off", "(turn|switch|put) [the] $dive [mode] off", "(take off|remove|drop) (the|your) rocket", "stop (flying|skydiving|sky diving)", "(land|come down|land now)")
        // "Show me the search button": where it is, not what it does.
        rule("(show|show me|point at|point to|point out|highlight|mark|circle|find) [me] [where] [the|my|a] {what} [is|are] (on the screen|on my screen|on this screen|in the screen|on screen|on the page|on this page|here)", "(highlight|circle|point at|point to|point out) [me] [the|my|a] {what}", "(show me|show|find) [me] [where] [the|my] {what} (button|icon|option|tab|logo|switch)", "(wheres|where is|where are|where) [the|my] {what} (button|icon|option|tab|logo|switch) [on the screen|here]", "(wheres|where is|where are) [the|my] {what} (on the screen|on my screen|on this screen|on this page|on screen)", sure = 0.96f) { m -> m["what"].takeIf { it !in setOf("numbers", "me", "it", "up", "down", "you", "yourself", "the numbers") }?.let { Act.Show(m.phrase("what").text.trim().trimEnd('?', '.', '!').replace(Regex("(?i) (?:button|icon|logo|tab|option|link)$"), "")) } }
        fixed(Act.Each(""), "(select|tick|check|mark|choose) (them|these|those|all|everything|all of (them|these|those|it)|(them|these|those) all|every one|every one of them|each one|the whole list)")
        fixed(Act.Tap("clear"), "(clear|reset|empty|erase) (it|this|that|all|everything|the (screen|calculator|calculation|display|field|box|input|line|search|search bar|result))", "(clear|clear all|all clear)")
        rule("(select|tick|check|mark|choose|tap|press) (all|every|each|all of|every one of) [the|of the] [ones|numbers|messages|items|entries|calls|photos|chats|emails|mails|files|rows|one|message|item] [that (have|has|say|says|start with|starts with|are from|is from|are|is|contain)|with|from|by|called|named|of|saying] {what}", sure = 0.97f, free = true) { m -> m["what"].replace(Regex(" (?:ones|numbers?|messages?|calls?|chats?|e?mails?|files?|photos?|entries|items?|rows?)$"), "").takeIf { it !in setOf("of them", "them", "messages", "photos", "numbers", "calls", "chats", "emails", "all") }?.let { Act.Each(it) } ?: Act.Each("") }
        fixed(Act.Physics(true), "(turn on|switch on|enable|start|activate|use) [the] [doll|dolls] (physics|gravity) [mode]", "[doll|dolls] (physics|gravity) [mode] on", "turn [the] [doll|dolls] (physics|gravity) [mode] on", "(fall|start falling) when i (drop you|let you go|let go)")
        fixed(Act.Physics(false), "(turn off|switch off|disable|stop|deactivate|no) [the] [doll|dolls] (physics|gravity) [mode]", "[doll|dolls] (physics|gravity) [mode] off", "turn [the] [doll|dolls] (physics|gravity) [mode] off", "(dont fall|stop falling) [down] [when i (drop you|let you go|let go)]")

        val tricks = mapOf(
            Trick.DANCE to "dance|do a dance|do a little dance|bust a move|show me your moves|boogie|party", Trick.ROBOT to "do the robot|robot dance|dance like a robot|do a robot dance", Trick.TWIRL to "twirl|do a twirl|pirouette", Trick.SPIN to "spin|spin around|turn around|do a spin",
            Trick.FLIP to "flip|do a flip|backflip|do a backflip|somersault|do a somersault|front flip|do a cartwheel", Trick.JUMP to "jump|jump up|hop|jump for joy|cheer", Trick.WAVE to "wave|wave at me|wave hello|say hi|say hello|wave goodbye", Trick.BOW to "bow|take a bow|curtsy", Trick.SALUTE to "salute|give me a salute|attention",
            Trick.CLAP to "clap|clap your hands|applause|applaud|give me a round of applause", Trick.SIT to "sit|sit down|have a seat|take a seat", Trick.JUGGLE to "juggle|juggle for me", Trick.MAGIC to "magic|do magic|do a magic trick|show me [some] magic|show me a magic trick|do a trick|do something cool|show me a trick",
            Trick.SING to "sing|sing a song|sing for me|sing something|hum|hum a tune|sing me a song", Trick.PLAY to "play guitar|play the guitar|play the ukulele|play ukulele|play an instrument|make [some] music", Trick.READ to "read a book|read|read something|do some reading", Trick.SNACK to "eat|have a snack|have a cookie|eat a cookie|are you hungry|want a cookie|heres a cookie",
            Trick.DRINK to "drink|have a drink|drink something|drink some water|are you thirsty", Trick.LIFT to "work out|lift weights|lift|exercise with weights|pump iron|get strong", Trick.JACKS to "exercise|do jumping jacks|jumping jacks|do some exercise", Trick.MEDITATE to "meditate|relax|calm down|do yoga|breathe", Trick.GUM to "blow a bubble|chew gum|chew some gum|blow bubble gum",
            Trick.SELFIE to "pose|strike a pose|pose for me", Trick.LOVE to "give me love|send love|blow me a kiss|give me a kiss|give me a hug|hug me|show love", Trick.FANFARE to "celebrate|make some noise|play a fanfare|tada|ta da", Trick.SPECIAL to "do your thing|show off|your special move|do your special move|special move|signature move|do your signature move|surprise me",
        )
        for ((t, w) in tricks) fixed(Act.Do(t), "($w)", "(can you|do you know how to) ($w)", sure = 0.99f)

        rule("(put on|wear|try [on]) {what}", "dress up (as|with|in) {what}") { m -> wear(m["what"].removePrefix("the ").removePrefix("a ").removePrefix("an ").removePrefix("your ").removePrefix("some ")) }
        rule("take off [your|the] {what}", "take [your|the] {what} off", "remove (your|the) {what}") { m -> slot(m["what"])?.let { Act.Wear(it, "NONE") } ?: wear(m["what"])?.let { Act.Wear((it as Act.Wear).slot, "NONE") } }

        // ---- Small talk ------------------------------------------------------------------------------
        fixed(Act.Tell(Fact.JOKE), "(tell|give|say|crack) [me|us] [a|another|one more] [funny|good|new] joke", "(another|one more) joke", "(joke|make me laugh|say something funny|be funny|tell me something funny)")
        fixed(Act.Tell(Fact.FACT), "(tell|give) [me|us] [a|an|another|some] [fun|random|interesting|cool] fact [about anything]", "(fun fact|random fact|another fact|fact|teach me something|tell me something [interesting|new|cool]|did you know)")
        fixed(Act.Tell(Fact.THOUGHT), "(what are you thinking [about]|whats on your mind|a penny for your thoughts|penny for your thoughts|say something|talk to me|im bored|entertain me|tell me a story|tell me a secret)")
        fixed(Act.Tell(Fact.HELLO), "(hello|hi|hey|hey there|hi there|hello there|yo|howdy|greetings|whats up|sup|salam|assalamualaikum|assalam o alaikum|namaste|hola)", sure = 0.96f)
        fixed(Act.Tell(Fact.MORNING), "good (morning|afternoon) [everyone|dolls|buddy]"); fixed(Act.Tell(Fact.NIGHT), "good (night|evening) [everyone|dolls|buddy]", "(sweet dreams|sleep well)")
        fixed(Act.Tell(Fact.THANKS), "(thanks|thank you|thank you (so|very) much|thanks a lot|cheers|many thanks|shukriya|dhanyavad)", sure = 0.97f)
        fixed(Act.Tell(Fact.PRAISE), "(good (job|work|boy|girl|doll)|well done|great job|nice|nice (one|job|work)|youre (cute|awesome|amazing|the best|so cute|adorable|great|funny|good|smart|cool)|you are (cute|awesome|amazing|the best|so cute|adorable|great|funny|good|smart|cool)|so cute|cute|awesome|amazing|perfect|bravo)", sure = 0.97f)
        fixed(Act.Tell(Fact.LOVE), "(i love you|love you|i like you|youre my (favorite|favourite|best friend)|you are my (favorite|favourite|best friend)|do you (love|like) me|will you be my friend)")
        fixed(Act.Tell(Fact.SORRY), "(sorry|im sorry|i am sorry|my bad|apologies)"); fixed(Act.Tell(Fact.BYE), "(bye|goodbye|bye bye|see you|see you later|see ya|later|catch you later|allah hafiz|khuda hafiz)")
        fixed(Act.Tell(Fact.WHO), "(who are you|what are you|whats your name|what is your name|introduce yourself|tell me about yourself|which doll are you)"); fixed(Act.Tell(Fact.HOW), "(how are you|how are you doing|hows it going|how are things|are you ok|are you okay|how do you feel|how was your day)")

        val asked = mapOf(
            "AGE" to "how old are you|whats your age|when (is|was) your birthday|when were you born", "HOME" to "where do you live|where are you from|where do you come from|wheres your (home|house)|where do you sleep",
            "REAL" to "are you (real|alive)|do you have feelings", "HUMAN" to "are you (a [real] (robot|bot|human|person|man|woman|boy|girl|doll)|an ai|ai|human)", "SLEEP" to "do you (sleep|dream)|what do you dream about|are you (tired|sleepy)|did you sleep well",
            "COLOUR" to "whats your (favorite|favourite) (color|colour)", "FOOD" to "whats your (favorite|favourite) (food|snack|meal|drink)|what do you (eat|like to eat)", "SONG" to "whats your (favorite|favourite) (song|music|band)|what music do you like", "THING" to "whats your (favorite|favourite) (thing|game|movie|film|animal|book|place|day|season|number|word|hobby)|what do you like [to do]|what are your hobbies",
            "FRIENDS" to "(do you have|have you got) [any|a] (friends|friend|family)|whos your best friend|who are your friends", "MAKER" to "who (made|created|built|drew|designed) you|where were you made", "RUDE" to "(youre|you are) [so|very|really] (stupid|dumb|ugly|annoying|useless|bad|boring|silly|weird|lazy)|i (hate|dont like) you|bad (doll|boy|girl)",
            "SAD" to "(im|i am|i feel|im feeling|i am feeling) [so|very|really|a bit] (sad|lonely|stressed|tired|down|upset|angry|anxious|nervous|scared|unhappy|sick|exhausted|awful|terrible)|i had a (bad|terrible|rough|hard|long) day|i miss (him|her|them|someone|my friend)|cheer me up",
            "HEAVY" to "i (want|wanna) to die|i want to (kill|hurt|harm) myself|im (suicidal|going to kill myself)|i (dont|do not) want to (live|be here) [anymore|any more]|kill myself",
            "GLAD" to "(im|i am|i feel) [so|very|really] (happy|excited|great|proud)|i (passed|won|did it|made it|got the job|got it)|great news|good news|i have (good|great) news|today was a good day", "DOING" to "what are you (doing|up to)|what do you do all day", "HEAR" to "can you hear me|are you (there|listening|awake)|anybody (there|home)|do you hear me",
            "MARRY" to "will you marry me|marry me|do you have a (boyfriend|girlfriend)", "WISH" to "(happy|merry) (birthday|christmas|xmas|new year|easter|halloween|holidays|diwali|holi|anniversary) [to (me|you)]|(eid mubarak|happy eid|ramadan mubarak|happy ramadan)|its my birthday [today]", "NICE" to "have a (nice|good|great|lovely) (day|night|evening|weekend|one)|enjoy your day|take care",
            "SMART" to "are you (smart|clever|intelligent)|how smart are you|whats your iq", "BEST" to "are you better than {them}|do you know {them} assistant", "SIZE" to "how (tall|big|small) are you|how much do you weigh", "RICH" to "(can you )?(lend|give) me [some] money|are you rich",
        )
        for ((k, w) in asked) for (one in top(w)) fixed(Act.Chat(k), one.replace("(can you )?", "[can you] "), sure = 0.985f)
        fixed(Act.Do(Trick.SELFIE), "(say cheese|cheese)"); fixed(Act.Do(Trick.DANCE), "i (like|love) this (song|track|tune|beat)", "this (song|track) is (great|good|awesome|amazing|a banger)")
        rule("i (love|like|adore) {it}", sure = 0.8f, free = true) { m -> Act.Say("*${tidy(clean(m.raw("it")))}?*| Me too!", "LOVE") }
        rule("(say|repeat after me|repeat after me and say|can you say) {text}", sure = 0.8f, free = true) { m -> Act.Say(tidy(m.raw("text").filter { it !in "*_^~|" }.take(120)), "GIGGLE") }

        // ---- Clock -----------------------------------------------------------------------------------
        fixed(Act.Tell(Fact.TIME), "(what time is it|whats the time|what is the time|tell me the time|time|the time|current time|time please|tell me what time it is|whats the current time|do you know what time it is|do you have the time)")
        fixed(Act.Tell(Fact.DATE), "(what day is it|whats the date|what is the date|whats the day|what is the day|tell me the date|what month is it|what year is it|whats todays date|what is todays date|what day is today|whats today|date|todays date|what is today|which day is it|what date is it) [today]")
        fixed(Act.Tell(Fact.BATTERY), "(battery|battery (level|percentage|status)|hows [the|my] battery|how (full|empty|charged) is [the|my] (battery|phone)|how much battery [do i have|is left|have i got|do we have] [left]|whats [the|my] battery [level|percentage|at]|what is [the|my] battery [level|percentage]|how much charge [is left|do i have|do i have left]|check [the|my] battery)")
        fixed(Act.Tell(Fact.STORAGE), "(storage left|how much (storage|space) [do i have|is left|have i got] [left|free]|free space|check [the|my] storage|how much free space [do i have|is left])")

        rule("[set|start|begin|create|make|put on|give me] [a|an|the] {span} timer [for {what}]", "[set|start|begin|create|make|put on] [a|an|the|new] timer [for|of|to|at] {span}", "[set|start|begin|create|make] [a|an|the] {span} countdown", "time me for {span}", "[set|start] [a] countdown (for|of|from) {span}") { m ->
            val s = m["span"]; val direct = Times.span(s)
            if (direct != null) Act.Timer(direct, clean(m.raw("what")).let(::tidy)) else {
                // "10 minutes for pasta", "10 minutes called tea"
                val p = m.phrase("span"); (1 until p.size).firstNotNullOfOrNull { i -> if (p.word(i) in setOf("for", "called", "named", "to")) Times.span(p.part(0, i).line)?.let { Act.Timer(it, tidy(clean(p.part(i + 1).text))) } else null }
            }
        }
        val off = "(cancel|stop|delete|remove|turn off|clear|dismiss|end|kill|call off|forget|switch off)"; val mine = "[the|my|that|this|a] [last|latest|newest|next]"
        for ((d, w) in listOf(Due.TIMER to "(timer|countdown)", Due.REMINDER to "reminder", Due.ALARM to "alarm")) {
            fixed(Act.Unset(d), "$off $mine $w", "$w off", "turn $mine $w off", sure = 1f)
            if (d == Due.ALARM) rule("$off $mine alarm (for|at|on) {when}", sure = 0.98f) { Act.Unset(Due.ALARM) }
            fixed(Act.Unset(d, true), "$off [all|every] [of] [the|my] (${d.label}s|every ${d.label})", "$off (all|every) [the|my] ${d.label}")
            fixed(Act.Left(d), "(show|whats on|what are|open|list|check|see|read) [me] [the|my|all|all my] (${d.label}|${d.label}s)", "(what|which|any|how many) ${d.label}s [do i have|have i got|are (there|set|running|on)] [set|today|left|coming up]", "my ${d.label}s", "is there (a|an|any) ${d.label} (set|running|on)")
        }
        fixed(Act.Left(Due.TIMER), "how (much time|long|much longer) [is|do i have|have i got|until] [left|remaining|to go] [on|in|for] [the|my] [timer|countdown]", "[how much] time (left|remaining) [on (the|my) timer]", "whats left on (the|my) timer")
        rule("how (much time|long) is left (on|in|for) (the|my) {name} timer", "how (much time|long) (until|till) {name} [is (ready|done)]", sure = 0.98f) { if (it["name"].split(' ').size <= 3) Act.Left(Due.TIMER) else null }
        fixed(Act.Left(Due.REMINDER), "(what did i ask you to remind me [about|of]|whats coming up|what do i have (planned|coming up))")
        rule("snooze [it|this|that|the alarm|my alarm|the reminder] [for] [{span}]", "[give me] {span} more minutes", "wake me again in {span}") { m -> if (!m.has("span")) Act.Snooze(10) else (Numbers.all(m["span"])?.toInt() ?: Times.span(m["span"])?.let { it / 60 })?.takeIf { it in 1..60 }?.let { Act.Snooze(it) } }
        // "How many days until Christmas"
        rule("how many (days|weeks|sleeps|nights) [are there|is it|are left|left] (until|till|to|before) {when}", "how long [is it] (until|till|to) {when}", "days until {when}", sure = 0.985f) { m -> until(m["when"], m.raw("when"), now, m.whole.contains("week")) }
        rule("(how do you|how do i|how to|can you|how would you|how is) (spell|write) {what}", "spell {what}", "(whats|what is) the spelling of {what}", sure = 0.96f) { m -> m["what"].takeIf { w -> w.length in 2..24 && w.count { it == ' ' } <= 1 && " in " !in w }?.let { w -> Act.Say("*${w.uppercase().filter { it != ' ' }.toList().joinToString(" ")}*", "THINK") } }
        rule("(define|definition of|meaning of) {what}", "(whats|what is) the (definition|meaning) of {what}", sure = 0.90f, free = true) { m -> Act.Look("define ${clean(m.raw("what"))}") }
        rule("[tell me|give me|show me|read me|get me|read|whats|any|what is] [the|some] [latest|newest|recent] (news|headlines) (about|on|from|in|of) {what}", sure = 0.95f, free = true) { m -> Act.Look("news about ${clean(m.raw("what"))}") }
        fixed(Act.Stopwatch(true), "[start|open|begin|run|launch|turn on] [a|the|my] (stopwatch|stop watch)", "(time me|start timing [me])"); fixed(Act.Stopwatch(false), "(stop|end|finish|pause|reset) [the|my] (stopwatch|stop watch)", "stop timing [me]")
        rule("[set|start|make|create] [a|an|the] timer") { Act.Ask("For how long?", Gap.TIMER, listOf("1 minute", "5 minutes", "10 minutes", "30 minutes")) }
        rule("(remind|notify|tell) me (every|each) {span} [to|about|that] {what}", "remind me [to|about|that] {what} (every|each) {span}", sure = 0.99f, free = true) { m -> val every = m["span"].let { if (it in setOf("hour", "minute", "day", "week")) "1 $it" else it }; Times.span(every)?.takeIf { it >= 60 }?.let { Act.Remind(now.plusSeconds(it.toLong()), tidy(clean(m.raw("what"))), emptySet(), it) } }
        rule("(remind|notify) me {rest}", "[set|add|create|make] [a|an] reminder [to|for|about|that] {rest}", "dont let me forget [to|about|that] {rest}", "ping me {rest}", free = true) { m -> remind(m.phrase("rest"), now).also { if (it is Act.Ask) fit = 0.97f } }
        rule("[set|add|create|make] [a|an] reminder", "remind me [of|about] something", "remind me") { Act.Ask("What should I remind you about?", Gap.REMIND_WHAT) }
        rule("(set|create|make|put|start) [an|the|a|my] alarm (in|for|after) {span}", "alarm in {span}") { m -> Times.span(m["span"])?.let { if (it < 300) Act.Timer(it, "") else alarm("in ${m["span"]}", now, true) } }
        rule("{span}", sure = 0.76f) { m -> Times.span(m["span"])?.let { Act.Timer(it, "") } }
        rule("(wake me up|wake me|get me up) [at|for|by|in|on] {when}", "wake me up {when}") { m -> alarm(m["when"], now, true) }
        rule("(set|create|add|make|put|start|turn on) [an|the|a|my|new] alarm [for|at|on|in|to] {when}", "[an|the] alarm [for|at|on|in] {when}", "(set|create|add) [an|a|the] {when} alarm") { m -> alarm(m["when"], now, true) }
        rule("(set|create|add|make|put) [an|the|a|new] alarm", "wake me up") { Act.Ask("For what time?", Gap.ALARM, listOf("6:30 AM", "7 AM", "8 AM")) }
        val diary = "(calendar|schedule|agenda|diary|appointments|plans)"
        rule("(whats|what is|what do i have|what have i got) (on|in) (my|the) $diary", "(whats|what are|what is) my $diary", "what do i have (planned|coming up)", "(whens|when is|whats|what is) my next (appointment|meeting|event|lesson|class)", sure = 0.92f) { Act.Agenda(now.toLocalDate()) }
        rule("(whats|what is|what do i have|what have i got) (on|in) (my|the) $diary [for|on] {when}", "(whats|what are|what is) my $diary (for|on) {when}", "(show|open|check|read) [me] (my|the) $diary (for|on) {when}", "what (do i have|have i got) [planned|coming up|going on|to do] [on|for] {when}", "(do i have|have i got) (anything|something|any plans|any appointments|any meetings|plans) [planned|on|going on] [on|for] {when}", "am i (free|busy) [on] {when}", sure = 0.92f) { m -> Times.moment(m["when"], now)?.let { Act.Agenda(it.at.toLocalDate()) } }
        rule("(add|put) {rest} (to|in|on|into) [my|the] calendar [for|on|at] {when}") { m -> Times.moment(m["when"], now)?.let { Act.Event(tidy(clean(m.raw("rest"))).ifEmpty { "Event" }, it.at) } }
        rule("(add|create|schedule|make|put) [a|an] [new] (event|meeting|appointment|calendar event) [called|named|for|to|about] {rest}", "(add|put) {rest} (to|in|on) [my|the] calendar", "schedule {rest}", free = true) { m ->
            val p = m.phrase("rest"); val (what, at) = pull(p, now) ?: (p to null); Act.Event(tidy(clean(what.text)).ifEmpty { "Event" }, at?.at)
        }

        // ---- Phone controls --------------------------------------------------------------------------
        val torch = "(torch|flashlight|flash light|flash|light|lamp|the lights|lights)"
        fixed(Act.Torch(true), "(turn|switch|put) on [the|my] $torch", "(turn|switch|put) [the|my] $torch on", "$torch on", "i need [some|a] light", "[start|enable|activate] [the|my] (torch|flashlight)", "its [too] dark")
        fixed(Act.Torch(false), "(turn|switch|put) (off|out) [the|my] $torch", "(turn|switch) [the|my] $torch (off|out)", "$torch (off|out)", "(stop|disable|kill) [the|my] (torch|flashlight)")

        val vol = "[the|my] [media|music|phone] (volume|sound)"
        rule("(set|change|put|turn|increase|raise|boost|decrease|lower|reduce|bring) $vol [up|down] (to|at) {n}", "turn (up|down) $vol to {n}", "$vol [to|at] {n}", "(turn|make) [the] (music|sound) [up|down] to {n}") { m -> percent(m["n"])?.let { Act.Volume(Level.SET, it) } }
        fixed(Act.Volume(Level.MAX), "(full|max|maximum) volume", "$vol [to] (max|full|maximum)", "(turn|set) $vol (all the way up|to max|to full|to maximum)", "as loud as possible"); fixed(Act.Volume(Level.MUTE), "(mute|mute (it|this|the phone|[the|my|this] (volume|sound|music|media|video|song|movie|film|clip|ad))|turn off [the] (sound|volume)|turn [the] (sound|volume) off|volume off|sound off|no sound)"); fixed(Act.Volume(Level.UNMUTE), "(unmute|unmute (it|this|the phone|[the|my|this] (volume|sound|music|media|video|song|movie|film|clip))|turn on [the] (sound|volume)|turn [the] (sound|volume) on|sound on|volume on)")
        fixed(Act.Volume(Level.UP), "(turn|crank|pump) (it|up $vol|$vol up|it up|up the music|the music up)", "(increase|raise|boost) $vol", "$vol (up|higher)", "(louder|speak up|make it louder|make (my|the) phone louder|i cant hear [it|anything]|too quiet)", "turn up [the] (volume|music|sound|it)", "turn it up")
        fixed(Act.Volume(Level.DOWN), "(decrease|lower|reduce) $vol", "$vol (down|lower)", "(quieter|softer|make it quieter|too loud|its too loud|not so loud)", "turn down [the] (volume|music|sound)", "turn (it|the music|$vol) down")
        fixed(Act.Ringer(0), "(silence|mute) (my|the) (phone|ringer|ringtone|calls)", "[put|set|switch] [my|the] [phone] [on|to|in] silent", "(phone|ringer) (silent|off)", "put [my|the] phone (on|in) silent mode"); fixed(Act.Ringer(1), "[set|put|turn on|switch to] [my|the] [phone] [to|on|in] (vibrate|vibration) [mode|only]"); fixed(Act.Ringer(2), "(turn|switch) [the|my] (ringer|ringtone|ring) on", "(turn|switch) on [the|my] (ringer|ringtone)", "(ringer on|normal mode|ring mode|unsilence my phone|take [my|the] phone off silent)")
        fixed(Act.Quiet(true), "[turn on|enable|start|activate|switch on] (do not disturb|dnd|focus mode) [on]", "turn (do not disturb|dnd) on", "(dont disturb me|i need to focus|no interruptions)"); fixed(Act.Quiet(false), "(turn off|disable|stop|end|switch off) (do not disturb|dnd|focus mode)", "(do not disturb|dnd) off", "turn (do not disturb|dnd) off")
        val br = "[the|my] [screen|display] brightness"
        rule("(set|change|put|turn|increase|raise|boost|decrease|lower|reduce|bring) $br [up|down] (to|at) {n}", "turn (up|down) $br to {n}", "$br [to|at] {n}") { m -> percent(m["n"])?.let { Act.Bright(Level.SET, it) } }
        fixed(Act.Bright(Level.MAX), "(full|max|maximum) brightness", "$br (max|full|maximum)", "[turn|put|set|bring] $br all the way up", "(turn|put|set|bring) $br (to|at) [the|its] (max|maximum|highest|full)"); fixed(Act.Bright(Level.MIN), "(minimum|lowest|min) brightness", "[turn|put|set|bring] $br all the way down", "(turn|put|set|bring) $br (to|at) [the|its] (min|minimum|lowest)"); fixed(Act.Bright(Level.UP), "(increase|raise|boost|turn up) $br", "$br up", "(brighter|make [it|the screen] brighter|[its|the screen is] too dim)", "turn $br up"); fixed(Act.Bright(Level.DOWN), "(decrease|lower|reduce|turn down) $br", "$br down", "(dimmer|dim [the] screen|dim it|make [it|the screen] (dimmer|darker)|[its|the screen is] too bright)", "turn $br down")

        val sheets = listOf(
            Sheet.WIFI to "(wifi|wi-fi|wi fi|wireless|internet connection)", Sheet.BLUETOOTH to "(bluetooth|blue tooth)", Sheet.DATA to "(mobile data|cellular data|data|cellular|my data)", Sheet.PLANE to "(airplane mode|aeroplane mode|flight mode|plane mode)", Sheet.HOTSPOT to "(hotspot|hot spot|mobile hotspot|tethering)", Sheet.LOCATION to "(location|gps|location services)", Sheet.NFC to "nfc",
            Sheet.BATTERY to "(battery saver|power saver|power saving|power saving mode)",
        )
        for ((s, w) in sheets) {
            rule("(turn|switch) on [the|my] $w", "(turn|switch) [the|my] $w on", "$w on", "(enable|activate|connect) [to] [the|my] $w") { Act.Panel(s, true) }
            rule("(turn|switch) off [the|my] $w", "(turn|switch) [the|my] $w off", "$w off", "(disable|deactivate|disconnect) [the|my] $w") { Act.Panel(s, false) }
            rule("(open|show|go to) [the|my] $w [settings|panel]", "$w settings", w, sure = 0.97f) { Act.Panel(s) }
        }
        // The dolls have a day and a night of their own. This is the whole phone.
        val dark = "(dark|black) (mode|theme)"; val whole = "[(on|in|for|of) [my|the|this] [whole] (phone|mobile|settings|device|screen|system)]"
        fixed(Act.Panel(Sheet.DARK, true), "[turn on|switch to|switch on|go to|enable|activate|use|set|put on|turn] [the|my] $dark [on] $whole", "[open] [the] settings and (turn on|switch on|enable|activate) [the] (dark|night) (mode|theme)", "(turn on|switch on|enable|activate) [the] night (mode|theme) (on|in|for) [my|the] (phone|mobile|settings|device|system)", "(make|turn|put|switch|set) [my|the|this] [whole] (phone|mobile|system) (dark|(to|in|into|on) (dark|night) (mode|theme))")
        fixed(Act.Panel(Sheet.DARK, false), "(turn off|switch off|disable|stop|exit|leave) [the|my] $dark $whole", "[turn|switch] [the] $dark off $whole", "[turn on|switch to|enable|use|go to|activate] [the] (light|white) (mode|theme) [on] $whole", "[open] [the] settings and (turn off|switch off|disable) [the] (dark|night) (mode|theme)", "(make|turn|put|switch|set) [my|the|this] [whole] (phone|mobile|system) (light|bright again|(to|in|into|on) (light|day) (mode|theme))")
        for ((s, w) in listOf(Sheet.BATTERY to "battery", Sheet.DISPLAY to "(display|screen|brightness)", Sheet.SOUND to "(sound|volume|audio|ringtone)", Sheet.APPS to "(app|apps|application)", Sheet.STORAGE to "storage", Sheet.LANGUAGE to "(language|keyboard)", Sheet.ACCESSIBILITY to "accessibility", Sheet.PRIVACY to "(privacy|security|permission|permissions)", Sheet.DATE to "(date|time|date and time)", Sheet.UPDATE to "(system update|software update|update|system updates)", Sheet.WALLPAPER to "(wallpaper|wall paper|background)")) rule("[open|show|go to] [the|my] $w settings", "(change|set) [the|my] $w", sure = 0.96f) { Act.Panel(s) }
        fixed(Act.Shoot("voice"), "(record|make|take|start|do) [a|an|another|my] (voice note|voice memo|voice recording|audio recording|audio note|audio|recording)", "record (something|sound|this|my voice)", "(open|start) [the|a|my] (voice recorder|sound recorder|audio recorder|recorder)")
        fixed(Act.Shoot("camera"), "open [up] [the|my] camera [app]", "camera"); fixed(Act.Shoot("camera"), "(start|launch|show|go to) [up] [the|my] camera [app]", sure = 0.9f); fixed(Act.Shoot("photo"), "(take|snap|capture|click) [a|an|another|the|my] (photo|picture|pic|photograph)"); fixed(Act.Shoot("selfie"), "(take|snap|capture|click) [a|another|my] selfie", "open [the] (front|selfie) camera", "selfie"); fixed(Act.Shoot("video"), "(record|take|shoot|film|make) [a|another] (video|clip|movie)", "start recording [a video]")

        // ---- Hands on the screen ---------------------------------------------------------------------
        fixed(Act.Hand(Press.BACK), "(go|move|take me|head) back [a page|one page]", "back", "previous (page|screen)"); fixed(Act.Hand(Press.HOME), "(go|back|return) [to] [the] home [screen|page]", "take me to the home (screen|page)", "home [screen]", "(go to|show) [the|my] home screen", "show me the (desktop|home screen)")
        fixed(Act.Hand(Press.CLEAR), "(close|clear|quit|exit|kill|shut) [down] (all|every|all my|all the|all of the|all of my) [open|running|recent|background|other] (apps|app|applications|windows)", "(close|clear|quit|exit|kill|shut) (the|my) [open|running|recent|background] (apps|applications)", "(close|clear|shut) [down] everything", "clear [the|my] (recents|recent apps|background)")
        fixed(Act.Hand(Press.RECENTS), "[open|show] [the|my] (recent apps|recents|recent|open apps|app switcher|running apps)", "switch apps", "(what|which) apps are open"); fixed(Act.Hand(Press.NOTIFICATIONS), "[open|show|check|pull down|read] [me] [the|my] (notifications|notification shade|notification bar)", "[do i have|any] [new] notifications"); fixed(Act.Hand(Press.QUICK), "[open|show|pull down] [the|my] (quick settings|control center|control centre|control panel)")
        fixed(Act.Hand(Press.SHOT), "[take|capture|grab|make] [a|another] (screenshot|screen shot|screen capture|screen grab)", "(capture|screenshot) (the|my|this) [screen|page]"); fixed(Act.Hand(Press.LOCK), "lock (the|my) (phone|screen|device)", "(turn|switch) off (the|my) (screen|display)", "(turn|switch) (the|my) (screen|display) off", "(lock (it|screen|phone)|lock|screen off)"); fixed(Act.Hand(Press.POWER), "[open|show] [the] power menu", "(restart|reboot|power off|shut down|turn off|switch off) (my|the) (phone|device|mobile)", "(turn|switch|shut) (my|the) (phone|device|mobile) (off|down)", "(restart|reboot|power off|shut down)"); fixed(Act.Hand(Press.SPLIT), "[go to|open|turn on|use] split screen [mode]")
        fixed(Act.Hand(Press.ENTER), "(press|hit|tap|push) (enter|return|search|go|done)", "(submit|enter|submit it|send it)"); fixed(Act.Hand(Press.CLOSE), "(close|exit|quit|leave|kill) [the|this|that] [app|application|window|page]", "close (it|this)"); fixed(Act.Hand(Press.BACK), "(close|hide|dismiss|put away) [the|my] (notifications|notification shade|notification bar|quick settings|keyboard)"); fixed(Act.Hand(Press.HOME), "(minimise|minimize) [the|this|that|it] [app|application|window]")
        fixed(Act.Hand(Press.NUMBERS), "[show|display|turn on|put] [me] [the|some] (numbers|labels) [on|on (the|my) screen]", "number everything"); fixed(Act.Hand(Press.NUMBERS_OFF), "(hide|remove|turn off|clear) [the] (numbers|labels)"); fixed(Act.Hand(Press.READ), "(read|whats on) [me] [the|my|this] (screen|page|message|text)", "what does (it|this|that|the (screen|page|message)|this (page|message)) say", "read (this|it|that|this page|the screen|this message) [to me|for me|out|out loud|aloud]")
        rule("(uninstall|delete the app|remove the app|get rid of|force stop|app info [of|for]) {app} [app]", "(delete|remove) {app}", sure = 0.985f) { m -> app(m["app"], book)?.takeIf { it.second > 0.85f }?.let { fit = it.second; Act.About(it.first) } }
        fixed(Act.Turn(true), "(turn on|enable|allow|switch on) [screen|auto|automatic] (rotation|rotate|autorotate)", "(rotate|turn) (the|my) screen [sideways]", "[auto|screen] (rotate|rotation) on", "unlock [the|screen] rotation"); fixed(Act.Turn(false), "(turn off|disable|stop|lock|switch off) [the|screen|auto|automatic] (rotation|rotate|autorotate)", "[auto|screen] (rotate|rotation) off", "(dont|stop) (rotate|rotating|turn|turning) (the|my) screen", "keep the screen upright")
        val abc = "(font|text|letter|letters|writing|words) [size]"
        fixed(Act.Letters(Level.UP), "(increase|raise|enlarge|make) [the|my] $abc [bigger|larger|size]", "make [the|my|all] $abc (bigger|larger)", "(bigger|larger) $abc", "(i cant read this|the text is too small|its too small)"); fixed(Act.Letters(Level.DOWN), "(decrease|reduce|lower|shrink) [the|my] $abc", "make [the|my|all] $abc smaller", "smaller $abc", "(the text is too (big|large)|the letters are too (big|large))"); fixed(Act.Letters(Level.SET), "(normal|default|reset) [the] $abc", "make [the|my] $abc normal")
        rule("(close|exit|quit) {app}", sure = 0.9f) { m -> app(m["app"], book)?.takeIf { it.second > 0.75f }?.let { fit = it.second; Act.Hand(Press.CLOSE) } }
        rule("(tap|press|click|hit|select|choose|push|touch|pick) [on] [number] {n}") { m -> Numbers.all(m["n"].removePrefix("the ").removePrefix("number "))?.toInt()?.takeIf { it in 1..199 }?.let { Act.TapNumber(it) } }
        rule("number {n}", "{n}", sure = 0.72f) { m -> Numbers.all(m["n"])?.toInt()?.takeIf { it in 1..199 }?.let { Act.TapNumber(it) } }
        // Out of a list: "open the second one", "play the last video", "take the one about cats".
        val take = "(open|play|get|tap|tap on|choose|pick|pick out|select|click|click on|press|watch|start|take|show me|put on|listen to|go to|go for|use|read|give me|i want)"; val kind = "(one|result|video|song|link|item|entry|option|movie|film|episode|hit|match|suggestion|post|photo|picture|article|website|site|page|track|chat|email|mail|product|clip|answer|recipe)"
        rule("$take [the|that] {n} $kind (on|in|from) {app}", sure = 0.99f) { m -> nth(m["n"], m.whole)?.let { n -> app(m["app"], book)?.takeIf { it.second > 0.86f }?.let { fit = it.second; Act.Pick("", n, it.first) } } }
        rule("$take [the|that] {n} $kind", "$take [the|that] {n}", sure = 0.985f) { m -> nth(m["n"], m.whole)?.let { Act.Pick("", it) } }
        rule("[the] {n} $kind", sure = 0.86f) { m -> nth(m["n"], m.whole)?.let { Act.Pick("", it) } }
        fixed(Act.Pick("", 1), "(open|choose|pick|take|select) (it|that one|the best (one|match|result|hit)|the right one|any of them|any)", "(play|watch|open) (the best one|the best (match|result|hit)|the right one|any one|any of them)")
        rule("(open|tap|tap on|choose|pick|pick out|select|click|click on|press|take|go to|go for|use) [the|that] $kind (called|named|about|with|by|from|that says|saying) {what}", "$take [the|that] (one|result|entry|option) (called|named|about|with|by|from|that says|saying) {what}", sure = 0.97f, free = true) { m -> if (" chat " in m.whole && (people(m["what"], book).firstOrNull()?.second ?: 0f) > 0.88f) null else Act.Pick(clean(m.raw("what"))) }
        fixed(Act.Skip, "(skip|close|remove|stop|get rid of|hide) [the|this|that|these|those|all|all the] (ad|ads|advert|adverts|advertisement|advertisements|commercial|commercials|popup|popups|pop up|pop ups|banner|offer|dialog)", "skip (intro|the intro)")
        rule("(long press|long tap|press and hold|hold|long click) [on] [the] {what}", sure = 0.97f) { m -> Act.Tap(button(m["what"]), true) }
        rule("(tap|press|click|hit|select|choose|push|touch) [on] [the] {what}", sure = 0.95f) { m -> Act.Tap(button(m["what"])) }
        fixed(Act.Tap("add to cart"), "(add|put) (it|this|that|this one|that one) (to|in|into) [the|my] (cart|basket|bag|trolley)", "add to [the|my] (cart|basket|bag)"); fixed(Act.Tap("filter"), "filter [the|these] [results|it|them]")
        fixed(Act.Tap("full screen"), "[go|make (it|this|that|the video)|put (it|this|that|the video)|play (it|this|that|the video)|watch (it|this|that|the video)|switch|open (it|this|that|the video)|show (it|this|that|the video)] [to|on|in|into] [the] (full screen|fullscreen) [mode]"); fixed(Act.Hand(Press.BACK), "(exit|leave|close|end|stop|get out of) [the] (full screen|fullscreen) [mode]")
        fixed(Act.Tap("captions"), "(turn on|switch on|show|enable|turn off|switch off|hide|disable|activate) [me] [the] (subtitles|subtitle|captions|caption|closed captions|cc)", "(subtitles|captions) (on|off)", "turn [the] (subtitles|captions) (on|off)")
        fixed(Act.Tap("comments"), "(open|show|show me|read|see|go to|check|view) [the|all|all the] (comments|comment section|comments section)"); fixed(Act.Media(Key.FORWARD), "(forward|fast forward|skip ahead|skip forward|jump ahead|go forward) [the|this|that] [video|song|film|movie|music|it] [a (bit|little|little bit)]"); fixed(Act.Media(Key.REWIND), "(rewind|skip back|jump back) [the|this|that] [video|song|film|movie|music|it] [a (bit|little|little bit)]")
        rule("(whats|what is|tell me|show me) my [phone|mobile|own] number") { Act.Cannot("Only your *SIM card* knows that.| It’s in the settings, under “About phone”.") }
        fixed(Act.Tap("like"), "(like|love|heart) [this|that|it|the] [first|top|latest|last|next] (video|post|photo|picture|pic|reel|song|story|short|comment|tweet|one)", "(like|love|heart) (this|that|it)"); fixed(Act.Tap("subscribe"), "subscribe [to] [this|the|that] [channel]"); fixed(Act.Tap("follow"), "follow (him|her|them|this|that) [account|page|person]"); fixed(Act.Tap("share"), "share (this|that|it|the) [video|post|photo|picture|reel|song|page|one]"); fixed(Act.Tap("reply"), "reply [to (this|that|it)]"); fixed(Act.Tap("next"), "(press|tap|click) next")
        fixed(Act.Swipe(Dir.DOWN), "(refresh|reload) [the|this] [page|screen|feed]")
        fixed(Act.Scroll(Dir.UP, true), "(scroll|go|jump|back) [all the way] [up] to [the] top [of the page]", "scroll all the way up", "top of [the] page"); fixed(Act.Scroll(Dir.DOWN, true), "(scroll|go|jump) [all the way] [down] to [the] (bottom|end) [of the page]", "scroll all the way down")
        fixed(Act.Scroll(Dir.DOWN), "(scroll|move|page|go) down [a bit|a little|more|again|further]", "(scroll|next page|keep scrolling|scroll more|down)"); fixed(Act.Scroll(Dir.UP), "(scroll|move|page|go) up [a bit|a little|more|again|further]", "scroll back up", "up"); fixed(Act.Swipe(Dir.LEFT), "(swipe|scroll|flick) [to] [the] left"); fixed(Act.Swipe(Dir.RIGHT), "(swipe|scroll|flick) [to] [the] right"); fixed(Act.Swipe(Dir.UP), "(swipe|flick) up", "[go to|scroll to|show me] [the] next (video|reel|short|post|clip)", "skip this (video|reel|short)"); fixed(Act.Swipe(Dir.DOWN), "(swipe|flick) down", "[go to|scroll to|go back to] [the] previous (video|reel|short|post)", "last (video|reel|short|post)")
        rule("(type|write|enter|input|dictate) [in|out] [the (text|words|word)] {text}", sure = 0.96f, free = true) { m -> if (m.whole.startsWith("write down ") || m.whole.startsWith("write this down ")) null else Act.Type(m.raw("text")) }

        // ---- Music -----------------------------------------------------------------------------------
        fixed(Act.Media(Key.PAUSE), "(pause|pause (it|this|that|[the|my] (music|song|video|playback|podcast)))", "stop [playing] [the|my] (music|song|video|playback|podcast)", "stop playing"); fixed(Act.Media(Key.PLAY), "(resume|unpause|continue|play) [it|that|this|[the|my|some] (music|song|video|playback|podcast)]", "(continue playing|keep playing|press play)", "(play|put on|start|sing) [me|us] (something|anything|whatever|any song|any music|a random song|something (good|nice|fun|new)|whatever you (like|want))")
        fixed(Act.Media(Key.NEXT), "(next|skip) [the|this|that] [song|track|one|tune]", "(play|go to|put on|start) [the] next [song|track|one|episode|part|video|clip|film|movie|music]", "next episode", "(skip it|change the song|change song|i dont like this song)"); fixed(Act.Media(Key.PREVIOUS), "[play|go to|go back to] [the] (previous|last) [song|track|one|video|episode|clip]", "(replay|play (it|that) again|start the song (again|over))")
        rule("play {what} (on|in|with|using|from) {app}", "(open|launch|go to|start) {app} and play [me|some] {what}", free = true) { m -> if (m["what"].removePrefix("the ") in STREAMS) part("${m["what"]} on ${m["app"]}") else app(m["app"], book)?.takeIf { it.second > 0.78f }?.let { fit = it.second; if (films(it.first)) Act.Watch(clean(m.raw("what")), it.first) else Act.Play(clean(m.raw("what")), it.first) } ?: gone(m["app"], clean(m.raw("what")))?.also { fit = 0.95f } }
        rule("[i want to|i wanna|i would like to|let me|lets|can we|can i] (watch|stream|see the movie|see the film|play the movie|play the film|put on the movie|put on the film|play the video|start the movie) [the (movie|film|video|show|series)] {what} (on|in|with|using) {app}", sure = 0.985f, free = true) { m -> if (m["what"].removePrefix("the ") in STREAMS) part("${m["what"]} on ${m["app"]}") else app(m["app"], book)?.takeIf { it.second > 0.78f }?.let { fit = it.second; Act.Watch(clean(m.raw("what")), it.first) } ?: gone(m["app"], clean(m.raw("what")))?.also { fit = 0.985f } }
        rule("[i want to|i wanna|i would like to|let me|lets|can we|can i] (watch|stream|see the movie|see the film|play the movie|play the film|put on the movie|put on the film|play the video|start the movie) [the (movie|film|video|show|series)] {what}", sure = 0.96f, free = true) { m -> if (m["what"].removePrefix("the ") in STREAMS) part(m["what"]) else if (on(m["what"]) != null) null else Act.Watch(clean(m.raw("what")).replace(Regex("^(?:called|named|by|of|about|from) (?=\\S)", RegexOption.IGNORE_CASE), "")) }
        // "This song" is whatever the music app has on.
        fixed(Act.Media(Key.PLAY), "(play|put on|start) (this|that|the) (song|track|tune|music|one) [for me|again|now]")
        rule("(listen to|put on|i want to hear) [me|some|the song|a song called] {what} (on|in|with|using|from) {app}", sure = 0.95f, free = true) { m -> if (app(m["app"], book)?.let { it.second > 0.78f } == true) null else gone(m["app"], clean(m.raw("what"))) }
        rule("(play|put on|listen to|i want to hear) [me|some|the song|this song|that song|the video|a song called|the song called] {what}", sure = 0.90f, free = true) { m -> clean(m.raw("what")).takeIf { it.lowercase().substringBefore(' ') !in setOf("then", "and", "while", "also", "after") }?.let { Act.Play(it) } }

        // ---- People ----------------------------------------------------------------------------------
        // While the phone rings, the doll's hands press the button.
        fixed(Act.Tap("speaker"), "(put|turn|switch) (it|this|him|her|them|the call|this call|the phone) (on|to|on to) [the|my] (speaker|speakers|speakerphone|speaker phone|loudspeaker)", "(turn|switch|put) on [the|my] (speaker|speakerphone|loudspeaker)", "(turn|switch|put) [the|my] (speaker|speakerphone|loudspeaker) (on|off)", "(turn|switch) off [the|my] (speaker|speakerphone|loudspeaker)", "(speaker|speakerphone|loudspeaker) (on|off)")
        fixed(Act.Tap("answer"), "(answer|accept|take|pick up) [the|this|my] (phone|call|phone call)", "pick up", "answer it"); fixed(Act.Tap("decline"), "(decline|reject|refuse|ignore) [the|this|my] (call|phone call)", "dont (answer|pick up) [it|the phone|the call]"); fixed(Act.Tap("end call"), "hang up [the (phone|call)]", "(end|cut|disconnect|drop|finish|stop|cancel) [the|this|my] [phone] (call|line)", "(cut|disconnect) [the] phone"); fixed(Act.Tap("answer"), "(receive|attend|get|pick) [the|this|my] (phone|call|phone call) [up]"); fixed(Act.Hand(Press.READ), "(who is|whos|who) (calling|ringing) [me]", "whose call is (it|this|that)", "who is on the (phone|line)")
        fixed(Act.Call(Person("Emergency", "112")), "(call|phone|ring|dial|get|i need|we need) [me] [the|an|a] (police|ambulance|fire brigade|fire department|fire service|firefighters|paramedics|emergency|emergency services|emergency number)", "(call|phone|ring|dial) (112|911|999)")
        rule("(call|phone|ring|dial|call up|make a call to|make a phone call to|give a call to) {who} [on speaker|on (his|her|their) (mobile|cell|phone)]", "give {who} a (call|ring)", "(get|put) {who} on the phone", sure = 0.96f) { m -> if (Phrase(m["who"]).word(0) in setOf("me", "us", "it", "that", "this", "back")) null else when (val r = resolve(m["who"], Via.SMS, "", true)) { is Person -> Act.Call(r); else -> r as Act } }
        rule("(whatsapp|whats app) (call|phone|ring) {who}", "(call|phone|ring|dial) {who} (on|over|via|with|through|using) (whatsapp|whats app)", "(make|start) a (whatsapp|whats app) call (to|with) {who}", sure = 0.99f) { m -> when (val r = resolve(m["who"], Via.WHATSAPP, "", true)) { is Person -> Act.Call(r, Via.WHATSAPP); else -> r as Act } }
        rule("(video call|videocall|video chat with|video call with|face time|facetime) {who} [(on|over|via|with|through|using) (whatsapp|whats app)]", "(make|start) a [whatsapp] video call (to|with) {who}", "(call|ring) {who} (on|with|via|by) video", "whatsapp video call {who}", sure = 0.99f) { m -> when (val r = resolve(m["who"], Via.WHATSAPP, "", true, true)) { is Person -> Act.Call(r, Via.WHATSAPP, true); else -> r as Act } }
        rule("(video call|videocall|make a video call|start a video call|video call someone)", sure = 0.95f) { Act.Ask("Who should I call?", Gap.PERSON, call = true, video = true) }
        rule("(call|phone|dial|make a [phone] call|call someone)", sure = 0.95f) { Act.Ask("Who should I call?", Gap.PERSON, call = true) }
        rule("(whatsapp|send a whatsapp [message|text] to|send whatsapp [message] to|message on whatsapp|text on whatsapp) {rest}", sure = 0.99f, free = true) { m -> split(m.phrase("rest").let { p -> if (p.word(0) in setOf("call", "phone", "ring", "video")) return@rule null; if (p.line.startsWith("a message to ")) p.part(3) else if (p.line.startsWith("message to ") || p.line.startsWith("a message ")) p.part(2) else p }, Via.WHATSAPP, 0.74f) ?: m.phrase("rest").let { p -> val q = if (p.line.startsWith("a message to ")) p.part(3) else if (p.line.startsWith("message to ") || p.line.startsWith("a message ")) p.part(2) else p; if (q.size == 0 || q.word(0) in setOf("me", "us", "it", "that", "this", "the", "from", "back", "a", "an", "all", "and", "web", "status")) null else stranger(q, Via.WHATSAPP) } }
        rule("(send|write) {rest} on whatsapp", sure = 0.988f, free = true) { m -> split(m.phrase("rest").let { p -> if (p.line.startsWith("a message to ")) p.part(3) else if (p.line.startsWith("message to ") || p.line.startsWith("a message ")) p.part(2) else p }, Via.WHATSAPP, 0.86f) }
        rule("(send|write|drop|shoot) {who} [a|an] [text|quick|short] (message|text|note) (on|over|via|through) (whatsapp|whats app) [saying that|saying|that says|to say|that] {text}", sure = 0.995f, free = true) { m -> people(m["who"], book).firstOrNull()?.takeIf { it.second > 0.8f }?.let { fit = it.second.coerceAtLeast(0.97f); send(m["who"], Via.WHATSAPP, m.raw("text")) } }
        rule("(text|message|sms|reply to|respond to|answer|write back to|send [a] [text] (message|text|sms) to|send [a] [text] (message|text) for|drop [a] (message|text) to|write [a] (message|text) to|write to|shoot a (message|text) to|send [a] text) {rest}", sure = 0.99f, free = true) { m -> split(m.phrase("rest"), Via.SMS, 0.74f) ?: m.phrase("rest").let { p -> if (p.word(0) in setOf("me", "us", "it", "that", "this", "the", "from", "back", "a", "an", "all", "and") || p.word(0) in Post.STARTERS) null else stranger(p, Via.SMS) } }
        // Who called or wrote stands in the phone's own apps.
        rule("(did|has) {who} (call|called|ring|rung|phone|phoned|try to call) [me] [back|yet|today|again]", "who (called|rang|phoned) [me] [today|last]", "[show me|do i have|are there|any|show|check] [any|my|the] (missed calls|missed call|call log|call history|recent calls|last calls)", "(redial|call back|call them back|call the last number [again])", sure = 0.90f) { Act.Calls }
        rule("(did|has) {who} (text|texted|message|messaged|write|written|reply|replied|answer|answered|respond|responded) [to] [me] [back|yet|today|again]", "who (texted|messaged|wrote) [to] [me] [today|last]", "(read|show|open) [me] [the] [last|latest|new] (message|messages|text|texts) from {who}", "what did {who} (say|write|text) [to me]", sure = 0.71f) { app("messages", book)?.takeIf { it.second > 0.9f }?.let { Act.Open(it.first) } }
        // "Wish Mom a happy birthday" → "Happy birthday!"
        rule("wish {rest}", sure = 0.95f, free = true) { m -> var p = m.phrase("rest"); val app = p.line.endsWith(" on whatsapp"); if (app) p = p.part(0, p.size - 2); val n = if (them != null && p.word(0) in THEM) 1 else name(p, 0, book); if (n == 0 || n >= p.size) null else { var q = p.part(n); if (q.word(0) in setOf("a", "an", "the") && q.size > 1) q = q.part(1); send(p.part(0, n).line, if (app) Via.WHATSAPP else Via.SMS, tidy(q.text).trimEnd('.', '!') + "!") } }
        rule("(send|write) {text} to {who} on whatsapp", "(send|write) {text} to {who}", "say {text} to {who} on whatsapp", sure = 0.985f, free = true) { m -> val w = m["who"].removeSuffix(" on whatsapp"); val s = Phrase(m.raw("text")).line
            if (Numbers.phone(w) == null && (people(w, book).firstOrNull()?.second ?: 0f) <= 0.84f || Regex("(?:an? )?(?:new )?e ?mail").matches(s)) null else if (THING.matches(s) && !VERB.containsMatchIn(s)) Act.Cannot("I can only send *words* by myself.| Photos, places and files need your hand.") else send(w, if (m.whole.endsWith("on whatsapp")) Via.WHATSAPP else Via.SMS, m.raw("text")) }
        // "Send Mom happy birthday".
        rule("send {rest}", sure = 0.92f, free = true) { m -> val p = m.phrase("rest"); val n = name(p, 0, book); val s = if (n in 1 until p.size) p.part(n).line else ""; if (s.isEmpty() || s.startsWith("a ") || s.startsWith("to ")) null else split(p, Via.SMS, 0.915f)?.let { a -> if (a is Act.Send && THING.matches(s) && !VERB.containsMatchIn(s)) Act.Cannot("I can only send *words* by myself.| Photos, places and files need your hand.") else a } }
        // "Ask Ali if he is coming" → "Are you coming?"
        rule("ask {rest}", sure = 0.97f, free = true) { m -> var p = m.phrase("rest"); var via = Via.SMS; if (p.line.endsWith(" on whatsapp")) { via = Via.WHATSAPP; p = p.part(0, p.size - 2) }; val n = if (them != null && p.word(0) in THEM) 1 else name(p, 0, book).let { k -> if (k > 0) k else (1 until minOf(4, p.size)).firstOrNull { p.word(it) in ASKING }?.takeIf { (people(p.part(0, it).line, book).firstOrNull()?.second ?: 0f) > 0.84f } ?: 0 }; if (n == 0 || n >= p.size) null else { var q = p.part(n); if (q.line.startsWith("on whatsapp ")) { via = Via.WHATSAPP; q = q.part(2) }; Relay.question(q.text)?.let { send(p.part(0, n).line, via, it) } } }
        rule("(call|phone|ring) {who} (and|to) (tell|say|ask|let) {rest}", sure = 0.70f, free = true) { m -> people(m["who"], book).firstOrNull()?.takeIf { it.second > 0.9f }?.let { Act.Call(it.first) } }
        rule("(send|write|drop|shoot) {who} [a|an] (whatsapp|whats app) [message|text] [saying that|saying|that says|to say|that] {text}", sure = 0.992f, free = true) { m -> people(m["who"], book).firstOrNull()?.takeIf { it.second > 0.8f }?.let { fit = it.second.coerceAtLeast(0.97f); send(m["who"], Via.WHATSAPP, m.raw("text")) } }
        rule("(send|write|drop|shoot) {who} [a|an] [text|quick|short] (message|text|sms|note) [saying that|saying|that says|to say|that] {text}", sure = 0.991f, free = true) { m -> people(m["who"], book).firstOrNull()?.takeIf { it.second > 0.8f }?.let { fit = it.second.coerceAtLeast(0.97f); send(m["who"], Via.SMS, m.raw("text")) } }
        rule("(send|write|drop|shoot) {who} [a|an] [text|quick|short] (message|text|sms|note)", sure = 0.99f) { m -> people(m["who"], book).firstOrNull()?.takeIf { it.second > 0.8f }?.let { fit = it.second; send(m["who"], Via.SMS, "") } }
        rule("(send|write|drop|shoot) {who} [a|an] (whatsapp|whats app) [message|text]", sure = 0.991f) { m -> people(m["who"], book).firstOrNull()?.takeIf { it.second > 0.8f }?.let { fit = it.second; send(m["who"], Via.WHATSAPP, "") } }
        rule("(send|write) [a|an] [text|new] (message|text|sms)", "(text|message) (someone|somebody)", "(text|message)") { Act.Ask("Who is it for?", Gap.PERSON) }
        rule("(send|write) [a|an] (whatsapp|whatsapp message)") { Act.Ask("Who is it for?", Gap.PERSON, via = Via.WHATSAPP) }
        rule("(tell|let) {rest}", sure = 0.97f, free = true) { m -> val p = m.phrase("rest"); if (p.word(0) in setOf("me", "us", "a") || m.whole.startsWith("let ") && (1 until minOf(5, p.size)).none { p.word(it) == "know" }) null else split(p.let { q -> val i = (1 until q.size).firstOrNull { q.word(it) == "know" }; if (i != null && i <= 3) Phrase((q.part(0, i).text + " " + q.part(i + 1).text)) else q }, Via.SMS, 0.86f)?.let { a -> if (a is Act.Send) (if (vague(a.body)) Act.Cannot("I’m not sure how to *put that.*| Tell me the exact words?") else a.copy(body = tell(Phrase(a.who.name).line, a.body))) else a }?.takeIf { it !is Act.Ask || it.gap == Gap.WHICH } }
        rule("(send|write|compose) [an|a] (email|mail|e-mail) to {who} [about {topic}] [saying {body}]", "(email|mail|e-mail) {who} [about {topic}] [saying {body}]", sure = 0.98f, free = true) { m -> val hit = people(m["who"], book).firstOrNull(); Act.Mail(hit?.first, tidy(clean(m.raw("topic"))), m.raw("body").trim().let(::tidy)) }
        rule("(send|write|compose) [an|a] [new] (email|mail|e-mail)") { Act.Mail(null, "", "") }

        // ---- Notes and lists -------------------------------------------------------------------------
        fixed(Act.ListShow, "(whats (on|in)|what is (on|in)|show [me]|open|read [me]|check) [the|my] (list|shopping list|to do list|todo list|to-do list)", "(show [me]|read [me]|whats in) my notes", "my (list|notes)", "[the] (shopping|to do|todo|to-do) list"); fixed(Act.ListClear, "(clear|empty|delete|erase|wipe) [the|my|all] (list|shopping list|to do list|todo list|notes|my notes)")
        rule("(add|put) {what} (to|on|onto|in) [the|my] [shopping|to do|todo|to-do|grocery] (list|notes)", "i need to buy {what}", "(remember to buy|we need|we need to buy|buy|get some|(i|we) ran out of|were out of|im out of) {what}", sure = 0.98f, free = true) { m -> Act.ListAdd(items(m.phrase("what"))) }
        rule("(remove|delete|take|cross|tick|scratch|strike|check) {what} (from|off|out of) [the|my] [shopping|to do|todo|to-do|grocery] (list|notes)", "(cross off|tick off|check off|cross out|scratch off) {what}", "(i (got|bought|have) the|we (got|have) the) {what}", sure = 0.985f, free = true) { m -> Act.ListCut(items(Phrase(m.raw("what").replace(Regex("^(the|off|out) ", RegexOption.IGNORE_CASE), "").replace(Regex(" off$", RegexOption.IGNORE_CASE), "")))) }
        rule("(take|make|write|add|start|create) [a|an] [new|quick] note", "(new note|write something down|note something)", sure = 1f) { Act.Ask("What should I write down?", Gap.NOTE) }
        rule("(make|start|create|write) [a|my|the] [new] [shopping|to do|todo|to-do|grocery] list", "new list", "add something to (my|the) list", sure = 1f) { Act.Ask("What goes on it?", Gap.LIST) }
        rule("(open|go to|launch) [my|the] (notes|note|notepad|notebook) and (write|write down|add|note|note down|type|save) [that] {what}", sure = 0.985f, free = true) { m -> Act.Note(tidy(m.raw("what"))) }
        rule("(show me|teach me|help me learn|let me see) how (to|do i|do you|can i|does one) {what}", sure = 0.93f, free = true) { m -> Act.Search("how to " + clean(m.raw("what")), Where.YOUTUBE) }
        rule("(write|type|add|create|start|leave|save) [a|an|another|the|this] [new|quick] note [that says|saying that|saying|that|to|of|about] {what}", sure = 0.975f, free = true) { m -> Act.Note(tidy(m.raw("what"))) }
        rule("(take a note|make a note|note|note down|note to self|write down|write this down|jot down|remember) [that|to|saying|of] {what}", sure = 0.95f, free = true) { m -> Act.Note(tidy(m.raw("what"))) }

        // ---- Numbers and chance ----------------------------------------------------------------------
        rule("(flip|toss) [a] coin", "(heads or tails|coin flip|coin toss)") { Act.Say(if (Math.random() < 0.5) "*Heads!*" else "*Tails!*", "JOY") }
        rule("(roll|throw) [a|the|some] (dice|die)", "roll {n} (dice|die)") { m -> val n = Numbers.all(m["n"])?.toInt()?.coerceIn(1, 6) ?: 1; val r = List(n) { (1..6).random() }; Act.Say(if (n == 1) "*${r[0]}!*" else r.joinToString(" + ") + " = *${r.sum()}*", "JUGGLE") }
        rule("(pick|choose|give me|say|tell me) [a|any] [random] number (between|from) {a} (and|to) {b}", "random number (between|from) {a} (and|to) {b}") { m -> val a = Numbers.all(m["a"])?.toLong(); val b = Numbers.all(m["b"])?.toLong(); if (a == null || b == null) null else Act.Say("*${(minOf(a, b)..maxOf(a, b)).random()}*", "MAGIC") }
        rule("(pick|choose|give me|tell me) [a|any] [random] number", "random number") { Act.Say("*${(1..100).random()}*", "MAGIC") }
        rule("(pick|choose|decide) (between|from) {what}", free = true) { m -> choose(clean(m.raw("what")), Regex(",\\s*(?:and |or )?| or | and ", RegexOption.IGNORE_CASE)) }
        rule("(pick|choose|select|decide|should i) {what}", sure = 0.98f, free = true) { m -> choose(clean(m.raw("what")), Regex(",\\s*(?:or )?| or (?:should i )?", RegexOption.IGNORE_CASE)).takeIf { " or " in m["what"] } }
        rule("count [down] from {n} [down] [to (one|zero|0|1)]", "count to {n}", "[do a] countdown from {n}") { m -> Numbers.all(m["n"])?.toInt()?.takeIf { it in 2..20 }?.let { Act.Count(it) } }
        rule("(whats|what is|how much is|calculate|compute|solve|work out|how many is|tell me|equals) {sum}", "{sum}", sure = 0.985f) { m -> val s = m["sum"]; (Sums.convert(s) ?: Sums.solve(s)?.let { "*${Numbers.show(it)}*" })?.let { Act.Say(it, "THINK") } }
        rule("(convert|how many) {sum}") { m -> (Sums.convert("how many ${m["sum"]}") ?: Sums.convert(m["sum"]))?.let { Act.Say(it, "THINK") } }

        // ---- Finding and going -----------------------------------------------------------------------
        rule("(call|get|order|book|find) [me|us] [a|an] (taxi|cab|uber|ride|rickshaw|lyft|careem|bolt|ola|indrive)", "i need [a|an] (taxi|cab|ride|uber|rickshaw)", sure = 0.99f) { m ->
            val named = CABS; val said = named.firstOrNull { it in m.whole.split(' ') }
            (listOfNotNull(said) + named).firstNotNullOfOrNull { n -> book.apps.firstOrNull { it.label.lowercase().startsWith(n) } }?.let { Act.Open(it) } ?: Act.Go("taxi", true)
        }
        rule("(call|get|order|book|find) [me|us] [a|an] (taxi|cab|uber|ride|rickshaw|auto|lyft|careem|bolt|ola|indrive|rapido) (to|for) {place}", "i need [a|an] (taxi|cab|ride|uber|rickshaw|auto) to {place}", sure = 0.991f, free = true) { m -> val said = CABS.firstOrNull { it in m.whole.split(' ') }; (listOfNotNull(said) + CABS).firstNotNullOfOrNull { n -> book.apps.firstOrNull { it.label.lowercase().startsWith(n) } }?.let { Act.Search(clean(m.raw("place")), Where.APP, it) } ?: Act.Go(clean(m.raw("place"))) }
        fixed(Act.Go(""), "(where am i|wheres here|what is this place|whats my location|what is my location|show [me] (my|our) location [on (the|a) map]|where are we|which street is this)")
        rule("translate {text} (to|into|in) {lang}", "(how do you|how do i|how would you|how to) say {text} in {lang}", "(whats|what is) {text} in {lang}", "(whats|what is) the {lang} [word|words] for {text}", sure = 0.99f, free = true) { m -> LANGUAGES.firstOrNull { it == m["lang"].removeSuffix(" language") }?.let { Act.Look("translate ${clean(m.raw("text"))} to ${it.replaceFirstChar(Char::uppercase)}") } }
        rule("(navigate|directions|take me|drive|drive me|get directions|get me directions|give me directions|show me directions|i need directions|route|bring me|show me the way|how do i get|find a route) [to|for] {place}", sure = 0.98f, free = true) { m -> Act.Go(clean(m.raw("place"))) }
        // The way there also shows how long it takes and how far it is.
        rule("how long (does it take|will it take|would it take|does it take me|will it take me) (to get|to go|to drive|to walk) [to] {place}", "how long is the (drive|walk|way|trip|ride) (to|from here to) {place}", "how far is it to {place}", "how far away is it to {place}", sure = 0.95f, free = true) { m -> clean(m.raw("place")).takeIf { p -> !Regex("\\b(moon|mars|sun|space|jupiter|saturn|venus|mercury|neptune|uranus|pluto|stars?|from)\\b").containsMatchIn(p.lowercase()) }?.let { Act.Go(it) } }
        rule("(find|show me|search for|look for|where is|wheres|where are) [the|a|an|some|me] [nearest|closest] {place} (near me|nearby|around here|close by|near here)", "(wheres|where is|find|show me) [the|a] (nearest|closest) {place}", sure = 0.99f, free = true) { m -> Act.Go(clean(m.raw("place")), true) }
        rule("(wheres|where is|show me|find) {place} on [the|a] [google] map[s]", "(wheres|where is|find|show me) {place} on [the|google] (map|maps)", sure = 0.98f, free = true) { m -> Act.Search(clean(m.raw("place")), Where.MAPS) }
        rule("(search|look) [for] {what} (on|in|at) {app}", "(search|look in) {app} for {what}", "(open|launch|go to) {app} and (search|look) for {what}", "find [me] {what} (on|in) {app}", "(open|launch) {app} and (search|find) {what}", sure = 0.99f, free = true) { m ->
            val s = m["app"].removePrefix("the "); val q = clean(m.raw("what"))
            when (s) { "youtube", "you tube", "yt" -> Act.Search(q, Where.YOUTUBE); "google", "the web", "the internet", "web", "internet", "chrome", "browser" -> Act.Search(q, Where.WEB); "maps", "google maps", "map" -> Act.Search(q, Where.MAPS); "play store", "app store", "google play" -> Act.Search(q, Where.STORE); "spotify" -> Act.Search(q, Where.SPOTIFY); "wikipedia", "wiki" -> Act.Search(q, Where.WIKI); "images", "google images" -> Act.Search(q, Where.IMAGES)
                else -> app(s, book)?.takeIf { it.second > 0.8f }?.let { fit = it.second; Act.Search(q, Where.APP, it.first) } ?: web(s)?.let { Act.Search("site:$it $q", Where.WEB) } }
        }
        rule("(search|look) [for] {what} (here|on this page|in here|on this site|in this app|on this website)", "(search|search in) (this page|this site|this app|this website|here) for {what}", "find {what} (here|on this page|in this app|on this site)", sure = 0.992f, free = true) { m -> Act.Search(clean(m.raw("what")), Where.APP) }
        rule("(order|buy|get|get me|shop for|find me|book) [me] [a|an|some|the] {what} (from|on|at|via|using|through) {app}", sure = 0.99f, free = true) { m -> if (m.whole.startsWith("book")) web(m["app"])?.takeIf { app(m["app"], book)?.let { a -> a.second > 0.85f } != true }?.let { return@rule Act.Site(it) }; app(m["app"].removePrefix("the "), book)?.takeIf { it.second > 0.85f && !plays(it.first) }?.let { fit = it.second; Act.Search(clean(m.raw("what")), Where.APP, it.first) } ?: web(m["app"])?.let { Act.Search("site:$it ${clean(m.raw("what"))}", Where.WEB) } }
        rule("(show|show me|let me see|see|find me|i want to see|i wanna see|look at) [some|the|a|an] {what} (on|in|from) {app}", sure = 0.90f, free = true) { m -> app(m["app"].removePrefix("the "), book)?.takeIf { it.second > 0.86f }?.let { fit = it.second; inside(it.first, clean(m.raw("what"))) } ?: web(m["app"])?.let { Act.Search("site:$it ${clean(m.raw("what"))}", Where.WEB) } }
        rule("(show|show me|find me|put on|give me) [some|a|an|any] {what} (video|videos|clip|clips|trailer|movie|movies|film|films|song|songs|cartoon|cartoons)", sure = 0.93f, free = true) { m -> if (Regex("^(?:my|the|these|those|this|that|last|latest|next|our|more)\\b").containsMatchIn(m["what"])) null else Act.Watch(clean(m.raw("what")) + " " + m.whole.substringAfterLast(' ')) }
        // The name of an app beats its website.
        rule("(open|launch|go to|visit|browse|browse to|show me|take me to|load|pull up) [the] [website|site|page|link] {site}", "{site}", sure = 0.90f) { m -> site(m.raw("site"))?.let { Act.Site(it) } }
        rule("(open|go to|visit|show me|take me to|browse) [the] {app} (website|web site|site|webpage|web page|homepage|in the browser|in chrome|online|on the web)", sure = 1f) { m -> web(m["app"])?.let { Act.Site(it) } }
        rule("(open|launch|go to|visit|open up|show me|take me to|switch to|check|browse) [the] {app}", sure = 0.90f) { m -> if ((app(m["app"], book)?.second ?: 0f) > 0.72f) null else web(m["app"])?.let { Act.Site(it) } }
        rule("(youtube|you tube) {what}", sure = 0.93f, free = true) { m -> Act.Search(clean(m.raw("what")), Where.YOUTUBE) }
        rule("(download|install|get) [the] {app} [app]", sure = 0.9f) { m -> Act.Search(m["app"], Where.STORE) }
        rule("(show me|find|search for|look up) (pictures|images|photos|pics) of {what}", sure = 0.99f, free = true) { m -> Act.Search(clean(m.raw("what")), Where.IMAGES) }

        // "Find the film … and play it" is one wish.
        val seek = "(find|search|search for|look for|look up|get)"; val go = "and (play|watch|start|put on|stream|run) (it|that|one of them|the best one)"
        rule("$seek [me] [the|a|an] (movie|film|show|series|episode|video) [called|named|of] {what} $go", sure = 0.994f, free = true) { m -> if (m.whole.contains(" video ") || m.whole.contains(" and watch ")) Act.Watch(clean(m.raw("what"))) else Act.Watch(clean(m.raw("what")) + if (m["what"].endsWith(" movie") || m["what"].endsWith(" film")) "" else " movie") }
        rule("$seek [me] [the|a|an] [some] [song|songs|track|music] {what} (on|in) {app} $go", sure = 0.996f, free = true) { m -> app(m["app"], book)?.takeIf { it.second > 0.78f }?.let { fit = it.second; if (films(it.first)) Act.Watch(clean(m.raw("what")), it.first) else if (plays(it.first)) Act.Play(clean(m.raw("what")), it.first) else null } }
        rule("$seek [me] [the|a|an] [some] [song|songs|track|music] [called|named|by|from] {what} $go", sure = 0.993f, free = true) { m -> val w = clean(m.raw("what")); if (Regex("\\b(?:movies?|films?|videos?|trailers?|episodes?|series|show|serial)\\b").containsMatchIn(m["what"]) || " watch " in m.whole) Act.Watch(w) else Act.Play(w) }

        // ---- Apps ------------------------------------------------------------------------------------
        fixed(Act.Panel(Sheet.SETTINGS), "(open|show|go to|launch) [the|my|phone] settings", "settings", sure = 1f)
        rule("(open|launch|start|run|open up|go to|show me|show|take me to|bring up|pull up|fire up|i want to (see|open|use)|i wanna (see|open|use)|let me (see|use)|switch to|check) {app}", sure = 1f) { m -> app(m["app"], book)?.takeIf { it.second > 0.72f }?.let { fit = it.second; Act.Open(it.first) } }
        val see = "(open|show|show me|see|check|check out|view|watch|play|start|launch|visit|go to|take me to|bring up|switch to|read|open up|i want to (see|open|watch|check)|i wanna (see|open|watch|check)|let me (see|check))"
        rule("$see [me] {x}", sure = 0.985f) { m -> part(m["x"]) }
        rule("{x}", sure = 0.87f) { m -> part(m["x"])?.takeIf { it.app != null } }
        // Somebody's chat, without writing anything.
        rule("$see [me] [the|my] {who} (chat|conversation|messages|message|thread|dms) [(on|in) whatsapp]", "$see [me] [the|my] (chat|conversation|messages|message|thread|dms) (with|of) {who} [(on|in) whatsapp]", "(open|show|go to) [the|my] [chat] [with] {who} (on|in) whatsapp", sure = 0.988f) { m -> val w = m["who"].removePrefix("my "); (people(w, book) + people(w.removeSuffix("s"), book)).maxByOrNull { it.second }?.takeIf { it.second > 0.88f }?.let { fit = it.second; Act.Talk(it.first, if ((app("whatsapp", book)?.second ?: 0f) > 0.93f) Via.WHATSAPP else Via.SMS) } }
        // Anything else in an app is looked for there: a person, a channel, a thing.
        rule("(open|go to|open up|take me to|visit) [the|my] {what} (on|in|inside) {app}", sure = 0.89f, free = true) { m -> if (m["app"].substringAfterLast(' ') in MAKERS) null else app(m["app"], book)?.takeIf { it.second > 0.86f }?.let { fit = it.second; Act.Part(it.first, clean(m.raw("what")).replace(Regex("['’]s\\b"), "")) } ?: if (Pick.known(m["what"])) web(m["app"])?.let { Act.Site(it) } else null }
        rule("(show|open|see) [me] [my|the] (last|latest|newest|most recent|recent) (photo|photos|picture|pictures|pic|pics|screenshot|screenshots|video|videos|selfie) [i took]") { app("photos", book)?.takeIf { it.second > 0.72f }?.let { Act.Open(it.first) } }
        rule("{app}", sure = 0.90f) { m -> app(m["app"], book)?.takeIf { it.second > 0.9f }?.let { fit = it.second; Act.Open(it.first) } }
        rule("(open|launch) {app}", sure = 0.76f) { m -> val w = m["app"].removePrefix("the ").removePrefix("my ").split(' '); if (w.size > 1 && Pick.known(w.last())) web(w.dropLast(1).joinToString(" "))?.let { return@rule Act.Site(it) }; val n = tidy(m.raw("app").removePrefix("the ").removeSuffix(" app")); Act.Cannot("I can’t find an app called “$n”.", Act.Ask("There is no *$n* on this phone.| Look in the Play Store, or on the web?", Gap.SHOP, options = listOf("Play Store", "The web"), body = n)) }

        rule("uninstall {app}", sure = 0.80f) { m -> Act.Cannot("There is no *${tidy(m.raw("app").removePrefix("the ").removeSuffix(" app"))}* on this phone.| Nothing to uninstall!") }

        // Food comes from the app for it, if there is one.
        rule("[i want to|i would like to|can you|lets] (order|get|buy) [me|us] [a|an|some|the] {what}", "(im|i am) (hungry for|craving) [a|an|some] {what}", sure = 0.92f, free = true) { m -> val w = clean(m.raw("what")); if (!FOOD.containsMatchIn(w.lowercase())) null else FOODS.firstNotNullOfOrNull { n -> book.apps.firstOrNull { it.label.lowercase().startsWith(n) } }?.let { Act.Search(w, Where.APP, it) } ?: if (m.whole.contains("order") || m.whole.contains("buy")) null else Act.Go(w, true) }
        // Shopping needs a shop and a few decisions: this is a place to start.
        rule("(order|reserve) [me|us] {rest}", "book [me|us] [a|an] {rest}", sure = 0.70f, free = true) { m -> Act.Search(clean(m.whole), Where.WEB) }
        rule("(search|google|look up|search for|search the web for|search google for|find|look for|google for) [me] {what}", sure = 0.90f, free = true) { m -> Act.Search(clean(m.raw("what")), Where.WEB) }
        rule("(what|whats|who|whos|when|where|wheres|why|how|is|are|does|do|did|can|which|will|should|whose|was|were) {rest}", sure = 0.70f, free = true) { m -> Act.Look("") }
        rule("(tell me|find out|look up|do you know) (what|who|when|where|why|how|if|whether|which|about) {rest}", sure = 0.91f, free = true) { m -> Act.Look("") }
        val day = "[today|tonight|tomorrow|now|outside|this (week|weekend|evening|morning|afternoon)|on (monday|tuesday|wednesday|thursday|friday|saturday|sunday)]"
        fun Context.weather(place: String, said: String): Act {
            val when2 = Regex("today|tonight|tomorrow|this (?:week|weekend|evening|morning|afternoon)|on \\w+day").find(said)?.value.orEmpty()
            return Act.Look(listOf("weather", if (place.isEmpty()) "" else "in ${tidy(place)}", when2).filter { it.isNotEmpty() }.joinToString(" "))
        }
        val sky = "(weather|weather forecast|forecast|temperature)"
        rule("[(whats|what is|hows|how is|show [me]|check|tell me|get [me]|give me) [the]] $sky [like|going to be|going to be like] $day", "(whats|what is|hows|how is) [the] $sky (like|going to be [like]) $day", "(will it|is it going to|does it look like) (rain|snow|be (hot|cold|sunny|warm|windy)) $day", "is it (raining|snowing|hot|cold|sunny|warm|windy|cloudy) $day", "how (hot|cold|warm) is it $day", "do i need (an umbrella|a coat|a jacket|a hat) $day") { m -> weather("", m.whole) }
        rule("[(whats|what is|hows|how is|show [me]|check|tell me|get [me]|give me) [the]] $sky [like|going to be|going to be like] $day (in|at|for|of) {place}", "(will it|is it going to) (rain|snow|be (hot|cold|sunny|warm|windy)) $day in {place}", "(is it (raining|snowing|hot|cold|sunny|warm|windy|cloudy)|how (hot|cold|warm) is it) $day in {place}", sure = 0.995f) { m -> weather(m["place"].replace(Regex(" (today|tomorrow|tonight|now|right now)$"), ""), m.whole) }
        fixed(Act.Look("latest news"), "[show [me]|whats|what is|read [me]|tell me|check|get [me]|any|open] [the|todays] (news|latest news|headlines) [today|please]", "(whats new|whats happening) [today|in the world|around the world]", sure = 0.96f)
        rule("[whats|what is|show me|check|tell me|hows] [the] {rest} (score|scores|price|prices|rate|rates|result|results|news|meaning|schedule|forecast|definition) [today|now|tomorrow|yesterday]", sure = 0.86f, free = true) { m -> Act.Look(clean(m.whole.removePrefix("whats the ").removePrefix("what is the ").removePrefix("show me the ").removePrefix("tell me the ").removePrefix("check the "))) }
        rule("[whats|what is|show me|find|tell me|get] [me] [the|a] {rest} (recipe|lyrics) [please]", sure = 0.86f, free = true) { m -> Act.Search(clean(m.whole.removePrefix("whats the ").removePrefix("what is the ").removePrefix("show me the ").removePrefix("tell me the ").removePrefix("find me ").removePrefix("find ")), Where.WEB) }
        // Loose ends of a conversation.
        fixed(Act.Say("Alright!", "NOD"), "(yes|yeah|yep|yup|ok|okay|sure|alright|cool|fine|got it)", sure = 0.8f); fixed(Act.Say("Okay, okay.", "NOD"), "(no|nope|nah|no thanks|no thank you|not now)", sure = 0.8f)
    }

    private val LANGUAGES = setOf("english", "spanish", "french", "german", "italian", "portuguese", "dutch", "russian", "ukrainian", "polish", "turkish", "arabic", "persian", "farsi", "hindi", "urdu", "punjabi", "bengali", "bangla", "tamil", "telugu", "marathi", "gujarati", "malayalam", "kannada", "pashto", "sindhi", "nepali", "sinhala", "japanese", "korean", "chinese", "mandarin", "cantonese", "thai", "vietnamese", "indonesian", "malay", "filipino", "tagalog", "greek", "hebrew", "swedish", "norwegian", "danish", "finnish", "czech", "slovak", "hungarian", "romanian", "bulgarian", "serbian", "croatian", "swahili", "somali", "amharic", "hausa", "yoruba", "igbo", "zulu", "afrikaans", "latin", "irish", "welsh", "icelandic", "albanian", "armenian", "georgian", "kazakh", "uzbek", "azerbaijani", "mongolian", "burmese", "khmer", "lao")

    // ---- Helpers for the rules -----------------------------------------------------------------------

    private fun Context.doll(said: String, floor: Float): String? = book.dolls.entries.map { (id, names) -> id to names.maxOf { Like.score(said, it) } }.maxByOrNull { it.second }?.takeIf { it.second >= floor }?.let { fit = it.second; it.first }

    private val slots = mapOf("hat" to "hat", "cap" to "hat", "headphones" to "hat", "crown" to "hat", "helmet" to "hat", "glasses" to "glasses", "sunglasses" to "glasses", "shades" to "glasses", "goggles" to "glasses", "scarf" to "neck", "tie" to "neck", "bow tie" to "neck", "necklace" to "neck", "bandana" to "neck", "cape" to "back", "wings" to "back", "backpack" to "back", "bag" to "back")
    private fun slot(s: String) = slots[s.removePrefix("your ").removePrefix("the ").removePrefix("that ")]

    private fun wear(said: String): Act? {
        val all = dolls.art.Hat.entries.map { Triple("hat", it.name, it.label) } + dolls.art.Glasses.entries.map { Triple("glasses", it.name, it.label) } + dolls.art.Neckwear.entries.map { Triple("neck", it.name, it.label) } + dolls.art.Backwear.entries.map { Triple("back", it.name, it.label) }
        val hit = Like.best(said, all.filter { it.second != "OWN" && it.second != "NONE" }) { it.third }?.takeIf { it.second > 0.78f }
        if (hit != null) return Act.Wear(hit.first.first, hit.first.second)
        // "a hat" without saying which: pick one.
        val s = slot(said) ?: return null
        return Act.Wear(s, all.filter { it.first == s && it.second != "OWN" && it.second != "NONE" }.random().second)
    }

    /** Splits "a|b (c|d)|e" at the outer bars only. */
    private fun top(s: String): List<String> { val out = ArrayList<String>(); var d = 0; var at = 0; for (i in s.indices) when (s[i]) { '(', '[' -> d++; ')', ']' -> d--; '|' -> if (d == 0) { out += s.substring(at, i); at = i + 1 } }; out += s.substring(at); return out }

    private fun choose(what: String, cut: Regex): Act? { val o = what.split(cut).map { it.trim() }.filter { it.isNotEmpty() }; return if (o.size < 2) null else Act.Say("*${tidy(o.random())}!*", "MAGIC") }

    /** "Wikipedia dot org" is wikipedia.org; anything else is no website. */
    private fun site(s: String): String? = s.trim().lowercase().replace(" dot ", ".").replace(" slash ", "/").trimEnd('.', '!', '?', ',').removePrefix("https://").removePrefix("http://").takeIf { SITE.matches(it) }
    private val SITE = Regex("(?:[a-z0-9-]+\\.)+(?:com|org|net|in|co|io|gov|edu|info|tv|me|app|dev|pk|bd|np|lk|uk|us|ca|au|de|fr|es|it|nl|eu|xyz|online|site|store|shop|news|live|club|blog|wiki)(?:/[^\\s]*)?")
    /** "second" is 2, "last" is -1. The last song is the one before, that is something else. */
    private fun nth(s: String, whole: String): Int? = ORDER.indexOfFirst { s in it }.takeIf { it >= 0 }?.plus(1) ?: if (s == "last" && whole.substringAfterLast(' ') !in setOf("song", "track", "one", "last", "photo", "picture") || s == "bottom") -1 else null
    private val ORDER = listOf(setOf("first", "1st", "top", "very first", "topmost"), setOf("second", "2nd"), setOf("third", "3rd"), setOf("fourth", "4th"), setOf("fifth", "5th"), setOf("sixth", "6th"), setOf("seventh", "7th"), setOf("eighth", "8th"), setOf("ninth", "9th"), setOf("tenth", "10th"))
    private fun button(s: String) = s.removeSuffix(" button").removeSuffix(" icon").removeSuffix(" tab").removeSuffix(" link").trim()

    private fun items(p: Phrase): List<String> = clean(p.text).split(Regex(",\\s*(?:and\\s+)?|\\s+and\\s+", RegexOption.IGNORE_CASE)).map { tidy(it.trim()) }.filter { it.isNotEmpty() }

    fun alarm(said: String, now: java.time.LocalDateTime, morning: Boolean): Act? {
        var label = ""; var m = Times.moment(said, now, morning)
        if (m == null) { val i = said.indexOf(" for ").takeIf { it > 0 } ?: said.indexOf(" to ").takeIf { it > 0 } ?: return null; val a = said.substring(0, i); val b = said.substring(i).trim().substringAfter(' '); m = Times.moment(a, now, morning)?.also { label = tidy(b) } ?: Times.moment(b, now, morning)?.also { label = tidy(a) } }
        if (m == null || !m.exact) return if (m == null) null else Act.Ask("At what time?", Gap.ALARM, listOf("6:30 AM", "7 AM", "8 AM"))
        // Clock apps only know times of day, so anything later than tomorrow needs a named day.
        val far = java.time.Duration.between(now, m.at).toHours() >= 24
        return Act.Alarm(m.at.hour, m.at.minute, if (m.days.isEmpty() && far) setOf(m.at.dayOfWeek) else m.days, label)
    }

    /** Takes the time out of a sentence, wherever it stands: at the front, at the end, or in the middle. */
    fun pull(p: Phrase, now: java.time.LocalDateTime): Pair<Phrase, Times.Moment>? {
        var best: Triple<Int, Int, Times.Moment>? = null
        for (len in p.size downTo 1) for (from in 0..p.size - len) {
            if (from != 0 && from + len != p.size) continue
            val first = p.word(from)
            // A bare number at the edge ("buy 7") is not a time unless something says so.
            if (len == 1 && first !in setOf("tomorrow", "tonight", "noon", "midnight") && !first.contains(':') && !first.endsWith("am") && !first.endsWith("pm")) continue
            if (from > 0 && first !in STARTS && !first.first().isDigit()) continue
            if (p.word(from + len - 1) in setOf("at", "on", "in", "for", "to", "of", "and", "about", "the")) continue
            val m = Times.moment(p.part(from, from + len).line, now) ?: continue
            if (best == null) best = Triple(from, len, m)
        }
        val (from, len, m) = best ?: return null
        val rest = if (from == 0) p.part(len) else p.part(0, from)
        return rest to m
    }
    /**
     * Where a time stands in a command, and the command without it: "at five call Mom", "call Mom at five", "text Mom at
     * five saying hello". The Boolean tells whether it came last.
     */
    fun times(p: Phrase, now: LocalDateTime): List<Triple<Phrase, Times.Moment, Boolean>> {
        val out = ArrayList<Triple<Phrase, Times.Moment, Boolean>>(); val n = p.size
        fun moment(a: Int, b: Int) = if (p.word(a) !in OPENS || p.word(b - 1) in LINKS) null else Times.moment(p.part(a, b).line, now)
        for (b in n - 1 downTo 2) { val m = moment(0, b) ?: continue; out += Triple(p.part(b), m, false); break }
        if (n > 1 && p.word(0) in setOf("tomorrow", "tonight")) moment(0, 1)?.let { out += Triple(p.part(1), it, false) }
        for (a in 1 until n) { if (p.word(a - 1) in LINKS) continue; val m = moment(a, n) ?: continue; out += Triple(p.part(0, a), m, true); break }
        for (d in 3 until n - 1) if (p.word(d) in setOf("saying", "that", "to")) for (a in 1 until d) { val m = moment(a, d); if (m != null) { out += Triple(Phrase(p.part(0, a).text + " " + p.part(d).text), m, false); break } }
        return out
    }
    /** "The calendar for tomorrow", "the news from today": the time belongs to the word before it. */
    private val LINKS = setOf("at", "on", "in", "for", "to", "of", "and", "about", "the", "from", "until", "till", "since", "before", "after", "by", "a", "my")
    private val OPENS = setOf("at", "on", "in", "tomorrow", "tonight", "every", "this", "next", "by", "daily", "everyday", "today")
    private val STARTS = setOf("at", "on", "in", "tomorrow", "today", "tonight", "every", "this", "next", "by", "around", "daily", "everyday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "weekdays", "noon", "midnight", "half", "quarter", "day")

    private fun remind(p: Phrase, now: java.time.LocalDateTime): Act {
        val hit = pull(p, now)
        fun what(q: Phrase): String { var r = q; while (r.size > 0 && r.word(0) in setOf("to", "about", "that", "of", "for")) r = r.part(1); return tidy(clean(r.text)) }
        if (hit == null) return Act.Ask("When should I remind you?", Gap.REMIND_WHEN, listOf("In 10 minutes", "In 1 hour", "Tonight", "Tomorrow"), body = what(p))
        val w = what(hit.first)
        if (w.isEmpty()) return Act.Ask("What should I remind you about?", Gap.REMIND_WHAT, body = p.line)
        return Act.Remind(hit.second.at, w, hit.second.days)
    }
}
