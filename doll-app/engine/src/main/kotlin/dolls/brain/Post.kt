package dolls.brain

/**
 * Messages, in all the ways people ask for one: "write a message to Ali that I'm late", "say hello to Mom", "type hi and
 * send it", "reply okay". What is meant is put into one plain form here, so that nobody ever gets the words "a message"
 * as a message.
 */
internal object Post {
    sealed interface Said
    /** The same wish in plain words, for [Grammar]: "text Ali saying I'm late". */
    class Reads(val text: String) : Said
    /** Words for the chat that is open. Empty: what stands there already is to be sent. */
    class Here(val text: String, val comment: Boolean = false) : Said
    /** Nobody has said yet who it is for, and maybe not what it says either. */
    class Asks(val body: String, val via: Via) : Said
    /** For a group: it stands in no address book, only in the messenger. */
    class Group(val name: String, val body: String) : Said
    /** "Write a message in this chat": only the words are missing. */
    object What : Said
    /** A photo, a place, a voice note: nothing that a doll can write. */
    object Things : Said

    private const val VERB = "(?!(?:make|put|do|give) (?:(?:all|the|my|this|that) )*text\\b)(?:send|write|type|compose|make|create|drop|shoot|draft|start|leave|do|give|put|text)"
    private const val SIZE = "(?:(?:a|an|the|one|another|this|my|some|new|short|quick|little|small|nice|simple|text|whatsapp|whats app|just) )*"
    private const val KIND = "(?:text message|whatsapp message|whats app message|message|messages|msg|text|sms|dm|whatsapp|whats app)"
    private const val APP = "(?: (?:on|via|over|through|in|using|by|from) (?:the |my )?(?:whatsapp|whats app|sms|messages?|text(?: message)?)(?: app)?)?"
    private const val SAY = "(?:saying that|saying to (?:him|her|them) that|saying to (?:him|her|them)|saying|that says that|that says|which says that|which says|and say that|and say|to say that|to say|and tell (?:him|her|them) that|and tell (?:him|her|them)|telling (?:him|her|them) that|telling (?:him|her|them)|with the (?:text|words)|with|like|that(?! (?:guy|girl|person|man|woman|number|contact|one|group|chat)\\b)|ki)"
    private const val PLACE = "(?:this|the|that|our|my|his|her|their|current|open) (?:open |current )?(?:chat|conversation|group|group chat|person|contact|thread|window)"
    private const val LINE = "(?:the |this )?(?:message|text|chat|input|typing|reply|writing) (?:box|field|bar|line|area|input)"
    private const val HERE = "(?:in|to|into|on|for|inside) (?:$PLACE|$LINE|chat)"
    /** "I'm here" is a message; "write hello here" is not. */
    private const val SPOT = "(?<!\\b(?:im|i'm|am|is|are|was|were|be|been|being|come|came|coming|get|got|getting|stay|wait|waiting|sit|live|work|from|its|it's|he's|hes|she's|shes|we're|were|you're|youre|they're|theyre|not|out|up|down|all|still|already|almost|now|back|see you|meet me|pick me up|arrived|reached)) (?:right |over |in )?here"
    private const val WALL = "(?:the |this |that |his |her |their )?(?:comments?(?: section| box| field| line)?|replies|reply section|post|video|photo|picture|reel|tweet|short)"

    private val NOTHING = Regex("(?:$VERB $SIZE$KIND|(?:a |the |new |another |text )*(?:message|msg|text|sms))$APP")
    private val IN_PLACE = Regex("$VERB $SIZE$KIND(?: $HERE| (?:right |over |in )?here)")
    private val SEND_HERE = Regex("(?:send|say|post|reply)(?: $SIZE$KIND)?(?: $SAY)? (.+?)$SPOT(?: and (?:send|post|submit)(?: (?:it|this|that|now))*)?")
    private val TYPE_HERE = Regex("(?:write|type|put|enter)(?: $SAY)? (.+?)$SPOT")
    private val TO = Regex("(?:$VERB )?$SIZE$KIND$APP (?:to|for) (.+)")
    private val SAYING = Regex("(?:$VERB )?$SIZE$KIND$APP $SAY (.+)")
    private val PLAIN = Regex("$VERB $SIZE$KIND$APP (.+)")
    private val WORDS_TO = Regex("(send|type|write|say|drop|text|message|whatsapp|whats app) (.+) to (.+?)( (?:on|via|over|through|in|using) (?:whatsapp|whats app))?")
    private val IN_HERE = Regex("(?:send|write|type|say|text|message|post|put|enter|reply|answer|tell)(?: $SIZE$KIND)?(?: $SAY)? (.+?) $HERE(?: and (?:send|post|submit)(?: (?:it|this|that|now))*)?")
    private val HERE_IN = Regex("(?:write|type|say|put|post|leave|add|enter|send|drop|reply|answer)(?: $SIZE$KIND)? (?:$HERE|here)(?: $SAY| this)? (.+)")
    private val AND_SEND = Regex("(?:write|type|put|say|enter|text|message|dictate)(?: $SIZE$KIND)?(?: $SAY)? (.+?) (?:and|then|and then|and just|then just|and also)(?: please)? (?:send|post|submit|sent|(?:press|hit|tap|click)(?: on)?(?: the)? send(?: button)?)(?: (?:it|this|that|the message|now|off|away))*")
    private val AND_TO = Regex("(?:write|type|put|say|enter|text|dictate)(?: $SIZE$KIND)?(?: $SAY)? (.+?) (?:and|then|and then) (?:send|forward|text|message|whatsapp) (?:it |this |that |the message )?to (.+)")
    private val UNDER = Regex("(?:write|type|say|put|post|leave|add|enter|drop)(?: $SIZE(?:comment|reply))? (?:in|on|under|below|to|into) $WALL(?: $SAY| the words)? (.+)")
    private val REACT = Regex("(?:reply|respond|comment|write|answer)(?: to| on| under| below)? (?:the |this |that |his |her |their )(?:(?:last|latest|first|top) )?(?:post|tweet|video|photo|picture|reel|comment|short)(?: (?:saying that|saying|with|that says|that))? (.+)")
    private const val WORDS = "(?:send|write|type|say|text|message|whatsapp|post|drop|tell|wish)"
    private val IN_GROUP = listOf(Regex("$WORDS(?: $SIZE$KIND)?(?: $SAY)? (.+?) (?:to|in|into|on) (?:the |my |our )?(.+?) group(?: chat)?(?: (?:on|in|via) (?:whatsapp|whats app))?"),
        Regex("$WORDS(?: $SIZE$KIND)?(?: to| in| into| on)? (?:the |my |our )?(.+?) group(?: chat)?(?: (?:on|in|via) (?:whatsapp|whats app))?(?: $SAY)? (.+)"))
    private val INTO = Regex("(?:write|type|say|put|post|leave|add|enter|drop) (.+) (?:in|under|below|into|to|as) (?:a |the |this |that |his |her |their )?(?:comments?(?: section| box| field| line)?|replies|reply section)(?: and (?:send|post|submit)(?: (?:it|this|that|now))*)?")
    private val SEND_IT = Regex("(?:please )?(?:send|post|submit|sent)(?: (?:it|this|that|now|off|away|please|the message|this message|that message|my message|the text|this text|the reply|the comment))*")
    private const val WHICH = "(?:(?:this|the|that|his|her|their|my)(?: last| latest| new)? (?:message|text|one|chat|person|msg|comment|mail|email)|him|her|them|it|this|that)"
    private val BACK = Regex("(?:(?:reply|respond|write|text|message)(?: back)?|answer)(?: to)? $WHICH(?: back)?(?: $SAY)? (.+)")
    private val ANSWER = Regex("(?:(?:reply|respond)(?: back)?|(?:write|text|message) back)(?: $SAY)? (?!to\\b|it\\b|on\\b)(.+)")
    private val WHOM = Regex("(?:(?:$PLACE|here)(?: $SAY)?)(?: (.+))?")
    private val PRONOUN = Regex("(?:him|her|them)(?: (?:back|too|now))?(?: $SAY)?(?: (.+))?")
    private val TELL = Regex("(tell|ask) (?:him|her|them) (?:that )?(.+)")
    /** "Send him hello", "write her that I'm late". */
    private val TO_THEM = Regex("(?:send|text|message|whatsapp|write|write to|write back to|drop) (?:him|her|them)(?: (?:back|too))?(?: $SIZE$KIND)?$APP(?: $SAY)? (.+)")
    /** "Send Ali a message saying hello". */
    private val WHO_A = Regex("(?:send|write|text|drop|give|shoot|leave) (.+?) (?:a|an|another|one|the) (?:(?:new|short|quick|little|text|whatsapp|whats app) )*$KIND$APP(?: $SAY)?(?: (.+))?")
    /** Could be somebody's name, even if it stands in no address book. */
    private val NAMELIKE = Regex("(?!(?:the|a|an|this|that|these|those|it|me|us|my|your|our|all|every|everyone|everybody|here|there|him|her|them|google|youtube|search|start|end|english|hindi|and|or|to|for|now|back|out|over|off|up)\\b)[^ \\d][^ ]*(?: (?!(?:and|then|or|in|on|at|by|with|from)\\b)[^ ]+){0,2}")
    private val LAST_TO = Regex("(.+) (?:to|for) (.+)")
    private val DIVIDED = Regex("\\b(?:saying|that says|and say)\\b")
    private val WHATS = Regex("\\bwhats ?app\\b")
    /** These answer the phone, not a person. */
    private val PHONE = Regex("(?:the |my |this )?(?:phone|call|phone call|door)")

    private fun MatchResult.raw(p: Phrase, g: Int): String = groups[g]?.range?.let { p.slice(it).text }.orEmpty().trim()
    private fun strip(s: String) = heard(s.replace(Regex("^(?:$SAY) (?=\\S)", RegexOption.IGNORE_CASE), "").trim())
    /** "In running late" is what "I'm running late" sounds like when it is said quickly. Nobody writes that to anybody. */
    fun heard(body: String) = body.replace(IM, "I'm ")
    private val IM = Regex("^in (?=(?:(?:just|still|almost|already|now|not|really|so) )?(?:running|going|coming|leaving|getting|working|driving|waiting|sleeping|eating|trying|looking|doing|sitting|standing|walking|having|feeling|thinking|calling|studying|cooking|late|sorry|fine|busy|ready|tired|sick|hungry|outside)\\b)", RegexOption.IGNORE_CASE)
    private fun person(who: String, book: Book) = Grammar.people(who, book).firstOrNull()?.second ?: 0f
    private fun known(p: Phrase, book: Book) = p.size > 0 && Grammar.name(p, 0, book) > 0

    /** Where the person is named, or still missing. [chat]: one is open, so "him" and "her" are right there. */
    fun wish(p: Phrase, book: Book, chat: Boolean): Said? {
        val s = p.line
        fun via(head: String) = if (WHATS.containsMatchIn(head)) Via.WHATSAPP else Via.SMS
        fun reads(who: String, body: String, via: Via) = Reads((if (via == Via.WHATSAPP) "whatsapp " else "text ") + who + (if (body.isBlank()) "" else " saying $body"))
        if (chat && SEND_IT.matches(s)) return Here("")
        NOTHING.matchEntire(p.withoutTail().line)?.let { return if (WHATS.matches(s)) null else Asks("", via(s)) }
        if (IN_PLACE.matches(p.withoutTail().line)) return What
        if (chat) TO_THEM.matchEntire(s)?.let { m -> val b = strip(m.raw(p, 1)); if (!Grammar.thing(Phrase(b).line)) return Here(b) }
        WHO_A.matchEntire(s)?.let { m -> val who = m.groupValues[1]; val body = strip(m.raw(p, 2)); if (chat && PRONOUN.matches(who)) return if (body.isEmpty()) Asks("", via(s)) else Here(body); if (NAMELIKE.matches(who) && person(who, book) < 0.8f) return reads(m.raw(p, 1), body, via(s)) }
        AND_TO.matchEntire(s)?.let { m -> if (person(m.groupValues[2].let { w -> Phrase(w).withoutTail().line }, book) > 0.72f) return reads(m.raw(p, 2), m.raw(p, 1), Via.SMS) }
        IN_GROUP.firstNotNullOfOrNull { r -> r.matchEntire(s)?.let { r to it } }?.let { (r, m) -> val (n, b) = if (r === IN_GROUP[0]) 2 to 1 else 1 to 2; val name = m.groupValues[n]
            if (name !in setOf("this", "the", "that", "our", "my", "whole", "entire")) return Group(m.raw(p, n), strip(m.raw(p, b))) }
        TO.matchEntire(s)?.let { m ->
            val rest = p.slice(m.groups[1]!!.range); val head = s.substring(0, m.groups[1]!!.range.first)
            WHOM.matchEntire(rest.line)?.let { w -> val body = strip(w.raw(rest, 1)); return if (body.isEmpty()) Asks("", via(head)) else Here(body) }
            if (chat) PRONOUN.matchEntire(rest.line)?.let { w -> val body = strip(w.raw(rest, 1)); return if (body.isEmpty()) Asks("", via(head)) else Here(body) }
            return Reads((if (via(head) == Via.WHATSAPP) "whatsapp " else "text ") + rest.text)
        }
        SAYING.matchEntire(s)?.let { m -> return words(p.slice(m.groups[1]!!.range), book, chat, via(s.substring(0, m.groups[1]!!.range.first))) }
        PLAIN.matchEntire(s)?.let { m ->
            val rest = p.slice(m.groups[1]!!.range); val via = via(s.substring(0, m.groups[1]!!.range.first))
            if (known(rest, book)) return Reads((if (via == Via.WHATSAPP) "whatsapp " else "text ") + rest.text)
            if (!s.startsWith("text ")) return words(rest, book, chat, via)
        }
        // "Say hello to Ali", "type hi to Mom".
        WORDS_TO.matchEntire(s)?.let { m ->
            val verb = m.groupValues[1]; val body = p.slice(m.groups[2]!!.range); val who = m.groupValues[3]; val fits = person(who, book)
            if (known(body, book) || DIVIDED.containsMatchIn(body.line)) return@let
            if (Grammar.thing(body.line)) return if (verb == "send" && fits <= 0.72f && NAMELIKE.matches(who)) Things else null
            val via = if (m.groupValues[4].isNotEmpty() || verb.startsWith("whats")) Via.WHATSAPP else Via.SMS
            // "Say hello to my little friend" is for the doll; "send hello to Ali" is for Ali, whoever that is.
            if (fits > (if (verb == "say") 0.9f else 0.84f) || verb !in setOf("say", "write", "type", "drop") && fits <= 0.72f && NAMELIKE.matches(who) && !WHOM.matches(who)) return reads(m.raw(p, 3), body.text, via)
        }
        return null
    }
    /** Somebody's words, with the person at the end of them if there is one: "… saying hello to Ali". */
    private fun words(rest: Phrase, book: Book, chat: Boolean, via: Via): Said {
        LAST_TO.matchEntire(rest.line)?.let { m -> val who = m.groupValues[2]; if (person(who, book) > 0.9f && who.count { it == ' ' } < 3) return Reads((if (via == Via.WHATSAPP) "whatsapp " else "text ") + m.raw(rest, 2) + " saying " + m.raw(rest, 1)) }
        return if (chat) Here(rest.text.trim()) else Asks(rest.text.trim(), via)
    }

    /** Meant for the chat or the post that is open. */
    fun here(p: Phrase, book: Book, chat: Boolean): Said? {
        val s = p.line
        if (chat) SEND_IT.matchEntire(s)?.let { return Here("") }
        UNDER.matchEntire(s)?.let { m -> return Here(strip(m.raw(p, 1)), true) }; REACT.matchEntire(s)?.let { m -> return Here(strip(m.raw(p, 1)), true) }; INTO.matchEntire(s)?.let { m -> return Here(strip(m.raw(p, 1)), true) }
        (IN_HERE.matchEntire(s) ?: SEND_HERE.matchEntire(s))?.let { m -> val b = p.slice(m.groups[1]!!.range); if (!known(b, book)) return Here(strip(b.text)) }; HERE_IN.matchEntire(s)?.let { m -> return Here(strip(m.raw(p, 1))) }
        AND_SEND.matchEntire(s)?.let { m -> val b = p.slice(m.groups[1]!!.range); if (!known(b, book)) return Here(strip(b.text)) }
        BACK.matchEntire(s)?.let { m -> val b = strip(m.raw(p, 1)); if ((chat || !Regex("^(?:reply|respond|write|text|message|answer)(?: back)?(?: to)? (?:him|her|them)\\b").containsMatchIn(s)) && !PHONE.matches(Phrase(b).line)) return Here(b) }
        if (chat) {
            ANSWER.matchEntire(s)?.let { m -> val b = p.slice(m.groups[1]!!.range); if (!known(b, book)) return Here(strip(b.text)) }
            TELL.matchEntire(s)?.let { m -> val b = m.raw(p, 2); return Here(if (m.groupValues[1] == "ask") Relay.question(b) ?: return null else Relay.toYou(b)) }
        }
        return null
    }

    /** Only written down where the finger points, not sent: "type hello here". */
    fun typed(p: Phrase): String? = TYPE_HERE.matchEntire(p.line)?.let { m -> strip(m.raw(p, 1)) }

    private val BARE = Regex("(?:send|text|message)(?: $SAY)? (.+)")
    /** The last resort for "send hello" and "message I'm on my way": no name in it, so the words are the message. */
    fun loose(p: Phrase, book: Book, chat: Boolean): Said? {
        val m = BARE.matchEntire(p.line) ?: return null; val b = p.slice(m.groups[1]!!.range); if (known(b, book) || b.word(0) == "to" || b.word(0) == "for") return null
        if (Grammar.thing(b.line) || b.size > 1 && b.word(0) in setOf("him", "her", "them") && Grammar.thing(b.part(1).line)) return if (p.word(0) == "send") Things else null
        // "Send Ali hello": the message starts where messages usually start.
        (1 until minOf(4, b.size)).firstOrNull { b.word(it) in STARTERS }?.let { n -> if (b.word(0) !in STARTERS && NAMELIKE.matches(b.part(0, n).line)) return Reads("text ${b.part(0, n).text} saying ${b.part(n).text}") }
        if (!chat && !p.line.startsWith("send ") && b.word(0) !in STARTERS) return null
        return if (chat) Here(b.text) else Asks(b.text, Via.SMS)
    }
    /** People begin a message with these, and nobody is called like that. */
    val STARTERS = "i im ive ill id we were well you youre your it its this that the there theres what whats where wheres when how hows why who are is do does did can could will would should please hello hi hey good happy thanks thank thankyou ok okay yes yeah no nope sorry call come came dont lets let not just now see miss love congrats congratulations welcome sure".split(' ').toSet()
}
