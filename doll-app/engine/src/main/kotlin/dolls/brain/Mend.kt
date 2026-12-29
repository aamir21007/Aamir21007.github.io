package dolls.brain

/**
 * Speech recognisers write down what they have heard, not what makes sense: "right a massage", "take a pizza", "coal
 * mom". When a sentence means nothing as it stands, these are the words that were probably said.
 *
 * To teach the dolls another one, add a line to [ANYWHERE], [FIRST] or [WHOLE].
 */
object Mend {
    private class Fix(pattern: String, val by: String) { val r = Regex(pattern) }
    private fun fixes(text: String) = text.trimIndent().lines().filter { "=" in it }.map { Fix(it.substringBefore(" = ").trim(), it.substringAfter(" = ").trim()) }

    /** Wherever they are in the sentence. */
    private val ANYWHERE = fixes("""
        \b(?:massages?|messes|messagers?|mess age|miss age|messiah|message's)\b = message
        \b(?:what'?s up|what sup|what'?s? ?app|watts ?app|what ?sapp?|whats ?sap|wats ?app|wat sapp?|what stop|what's that app|vats ?app)\b = whatsapp
        \b(?:you ?tubes?|u ?tube|your tube|you too|youtubes|you to(?= (?:and|for|search|play)))\b = youtube
        \b(?:insta ?gram|in stagram|instant gram|instagrams)\b = instagram
        \b(?:tele ?gram|telegrams)\b = telegram
        \b(?:flip ?card|flip ?cart|flip cards)\b = flipkart
        \b(?:phone ?pay|phone pe|fone ?pay)\b = phonepe
        \b(?:hot ?star|hot stars|hard star)\b = hotstar
        \b(?:sky ?(?:dive|dove|dived|drive|dives|diver|diving|life|live|light|fly|guy|day|divs?)|skylive|skylife|skydife|skydlife|skydlive|skydriving|scuba dive|guy dive|ski dive|skype dive|skydove|skydiving|skydives)(?= mode| mood| mod\b| mold| more\b|${'$'}) = skydive
        \bskydive (?:mood|mod|mold|more|moat|mowed|modes)\b = skydive mode
        \b(?:serge|church|sirch|searched|searching|surge|such) for\b = search for
        \b(?:tarn|torn|ton|turned|tern|turns|burn|done|dawn) (on|off)\b = turn $1
        \b(?:scrawl|scroll's|scrolled|stroll|score|scold|scrolls|crawl|squirrel|school) (down|up)\b = scroll $1
        \b(?:flash ?lights?|flesh light|flush light)\b = flashlight
        \b(?:play ?stores?|place store)\b = play store
        \b(?:screen ?shots?|screen shorts?|green shot)\b = screenshot
        \bkomment(s?)\b = comment$1
        \b(?:commence|comets|comments section)\b = comments
    """)
    /** Only where a command begins. */
    private val FIRST = fixes("""
        ^(?:right|rite|wright|ride|white|riot|rights|writing|writes|wrote)(?= (?:a|an|in|the|to|that|hello|hi|down|this|message|him|her|them|here|on)\b) = write
        ^(?:tax|test|tex|techs|taxed|texted|next|text's|texts|takes?)(?= (?!a\b|the\b|me\b|my\b|this\b|it\b|of\b|off\b)\w+) = text
        ^(?:cole|coal|col|cold|calls|called|kall|car|cool|corn|call's|carl|cause)(?= \w+) = call
        ^(?:sand|sent|cent|scent|sends|sending|spend|sen|set|and|end|since|sin|center|sender)(?= (?:a |an |the |this |that |another )?(?:message|text|sms|whatsapp|reply|hello|hi|it\b)) = send
        ^(?:oh pen|a pen|hopen|opened|opening|open's|opens|upon|up in|happen|or pen|over|of my|hope and|open up|open the app|oben|often)(?= \w+) = open
        ^(?:of|up|on)(?= (?:my )?(?:calculator|camera|whatsapp|youtube|messages|settings|gallery|browser|chrome|contacts|calendar|clock)\b) = open
        ^(?:clothes|cloth|clause|closed|closing|those|cloths|closes)(?= (?:the|this|it|app|all|that|everything)\b) = close
        ^(?:plays|played|playing|plate|lay|clay|pray|blade|please play)(?= \w+) = play
        ^(?:typed|types|tight|tap|time)(?= (?:hello|hi|message|in here|here)\b) = type
        ^(?:the lead|delayed|dilit|deleted|deletes|elite) = delete
        ^(?:edited|edit it|and it|added|addit|edits|at it|edd it)${'$'} = edit
        ^(?:searches|sir|surge|search's|church|serge|searched)(?= \w+) = search
        ^(?:cancer|canceled|cancelled|council|cancels|counsel)\b = cancel
        ^(?:stopped|stops|stuff|top|stock|step|start it|spot)${'$'} = stop
        ^(?:bag|bach|buck|black|pack|bat|bank)${'$'} = back
        ^(?:reply's|replied|replay|repli|rely|really|replies)(?= \w+) = reply
        ^(?:tail|tale|till|tells|told|dell|tall)(?= (?:mom|mum|mummy|dad|papa|him|her|them|\w+ that)\b) = tell
    """)
    /** Sentences that hardly ever arrive in one piece. */
    private val WHOLE = fixes("""
        ^(?:(?:let'?s |to |so |and |now |then )?(?:go|goal|gold|call|come|got|coat|gone|goo) (?:home?s?|hum|whom|ho|hume|holm|hope|foam|hole|hong|on)|kaha|gohome|g home|go to home|gomb|going home)${'$'} = go home
        ^(?:take|tech|tick|tic|taking|takes|big|tape|cake|click|make|shake) (?:a |the |my )?(?:pizza|pitcher|pictures|pick sure|pic sure|picture|pictured|pictor|vector)${'$'} = take a picture
        ^(?:bath|back|bak|but|bag|pack) (?:to|at|of|at the|in) (?:the )?(?:home|holmes|homes|whole|hope) (?:screen|scream|fame|skin|cream|green|stream)${'$'} = back to the home screen
        ^(?:closet|close ed|closed it|clothes it|close is|close eat|clothe it|cloze it)${'$'} = close it
        ^(?:(?:highest|high|guys|i|hi|hey|he) (?:go |sky |school |guy )?(?:dive|dave|dove))${'$'} = hi skydive
    """)

    /** Other things [said] may have been, the likeliest first. Empty if nothing in it looks misheard. */
    fun ways(said: String): List<String> {
        val s = said.trim().trimEnd('.', '!', '?', ',').lowercase().replace('’', '\''); if (s.isEmpty() || s.length > 240) return emptyList(); val out = LinkedHashSet<String>()
        for (f in WHOLE) if (f.r.containsMatchIn(s)) out += s.replace(f.r, f.by)
        fun all(t: String, list: List<Fix>) = list.fold(t) { x, f -> x.replace(f.r, f.by) }
        val mid = all(s, ANYWHERE); val head = FIRST.map { f -> mid.replace(f.r, f.by) }.filter { it != mid }
        out += head; if (mid != s) out += mid; for (f in FIRST) if (f.r.containsMatchIn(s)) out += s.replace(f.r, f.by)
        out -= s; return out.take(5)
    }

    /** Words that only fill a gap while somebody is thinking. */
    private val FILLERS = Regex("(?i)(?:^|(?<=\\s))(?:um+|uh+|er+|erm|hmm+|you know|i mean|basically|actually|kind of|sort of|na|yaar|bhai|matlab|like(?= (?:um|uh|you|just|open|go|the)\\b))[,.]?(?=\\s|$)")
    fun clean(said: String) = said.replace(FILLERS, " ").replace(Regex("\\s+"), " ").trim()
}
