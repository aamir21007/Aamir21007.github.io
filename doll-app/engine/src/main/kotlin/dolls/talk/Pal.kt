package dolls.talk

import dolls.brain.Act
import dolls.brain.Hindi
import dolls.brain.Key

/**
 * Small talk. With earphones in, a doll keeps somebody company: it answers what it is told, asks back, offers to do
 * something about it, and remembers a name and what they were on about. There is no other AI behind this, only what
 * stands here: kinds of sentences, and lines written for them.
 */
class Pal(private val pick: (List<String>) -> String) {
    /** What to say. [offer] is a command to carry out if the answer to it is yes; [last]: nothing more to say after this. */
    class Reply(val text: String, val offer: String? = null, val last: Boolean = false)

    /** What the person is called, once they have said so. */
    var you = ""
    /** What has just been asked, so that a short answer makes sense. */
    private var about = ""
    private var offer: String? = null
    private val likes = LinkedHashSet<String>()

    /** An answer to the offer that has just been made: the command to carry out, or null if it was something else. */
    fun taken(said: String): String? { val o = offer ?: return null; offer = null; return if (YES.matches(plain(said))) o else null }
    fun refused(said: String): Boolean = NO.matches(plain(said))
    /** A new start: whatever was asked before has been forgotten. */
    fun reset() { offer = null; about = "" }

    private fun plain(s: String) = Hindi.roman(s).lowercase().replace(Regex("[¦.,!?;:\"“”]"), " ").replace("’", "").replace("'", "").replace(Regex("^(?:(?:so|well|oh|hey|and|but|actually|you know|yaar|arre|are|um|uh|hmm) )+"), "").replace(Regex("\\s+"), " ").trim().let { l -> if (Hindi.devanagari(s)) l.split(' ').joinToString(" ") { SPELLING.word(it) } else l }

    /** Something to say to [said], or null if it sounds like an order that ought to be understood. [me]: the doll's name. */
    fun reply(said: String, me: String): Reply? {
        val t = plain(said); if (t.isEmpty()) return null; val was = about; about = ""
        fun say(vararg l: String, offer: String? = null, about: String = "", last: Boolean = false): Reply { this.about = about; this.offer = offer; return Reply(pick(l.toList()), offer, last) }

        // Answers to what the doll has asked.
        if (was == "NAME" && t.count { it == ' ' } < 3) { val n = (NAME.matchEntire(t)?.name() ?: t).split(' ').take(2).joinToString(" "); if (!NO.matches(t)) return meet(n, me, ::say) }
        if (was == "DAY") { if (BAD.containsMatchIn(t)) return say("Ugh.| I'm *sorry.*| What went wrong?", "That sounds like a lot.| Do you want to *tell* me about it?", about = "STORY"); if (GOOD.containsMatchIn(t)) return say("*Love* that!| What was the best bit?", "Good!| You've *earned* one of those.| What made it good?", about = "STORY") }
        if (was == "WHERE") return say("Ooh,| *take me with you!*| What would we do first?", "I'd pack a hat.| A ~very~ small one.| Who else comes along?", about = "STORY")

        NAME.matchEntire(t)?.let { return meet(it.name(), me, ::say) }
        if (WHO_AM_I.matches(t)) return if (you.isNotEmpty()) say("*$you!*| I'd never forget that.", "You're *$you.*| My favourite $you, too.") else say("You haven't told me yet!| What should I *call* you?", about = "NAME")
        for (k in KINDS) if (k.like.matches(t)) { val (text, o) = k.lines.let { l -> val x = pick(l.map { it.first }); l.first { it.first == x } }; return say(text, offer = o, about = k.about) }

        LIKE.matchEntire(t)?.let { m -> val x = turned(m.groupValues.drop(1).first { it.isNotEmpty() }); if (x.length < 40) { likes += x; return say("Ooh, *$x!*| What's the best thing about it?", "*$x?*| You've got taste.| Since when?", "I'll remember that.| $x: *good.*| What else do you like?", about = "STORY") } }
        DISLIKE.matchEntire(t)?.let { m -> val x = turned(m.groupValues.drop(1).first { it.isNotEmpty() }); if (x.length < 40) return say("Noted:| no $x anywhere *near* you.| What happened?", "What did $x ever do to you?| *Tell me everything.*", about = "STORY") }
        THINK.matchEntire(t)?.let { m -> val x = turned(m.groupValues[1]); if (x.length < 40) return say("${x.replaceFirstChar { it.uppercase() }}?| Half of me says yes,| the other half says *snack.*| What do you think?", "I've thought about $x for a whole second.| Verdict: *interesting.*| And you?", about = "STORY") }
        DO_YOU.matchEntire(t)?.let { m -> val x = turned(m.groupValues[1]); if (x.length < 40) return say(if (x in likes) "You like it,| so I like it.| That's how *friends* work." else "$x?| I'm a *fan!*| At least I think so.| Do you?", "I'd have to try $x first.| Is it bigger than me?| *Most things* are.", about = "STORY") }
        SHOULD.matchEntire(t)?.let { m -> val x = turned(m.groupValues[1]); if (x.length < 50) return say("I'd sleep on it once,| and then $x.| What speaks *against* it?", "If you're asking me,| you already *want* to.| Right?", about = "STORY") }
        DID.matchEntire(t)?.let { m -> val x = "${m.groupValues[1]}${turned(m.groupValues[2])}"; return if (LOST.containsMatchIn(m.groupValues[1])) say("You $x?| Oh *no.*| Can it be saved?", "Oof.| How did *that* happen?", about = "STORY") else if (x.length < 46) say("You $x?| And,| how *was* it?", "You $x!| *Details,* please.", about = "STORY") else say("Wow.| And how *was* it?", "I want to hear *all* of it.| What came next?", about = "STORY") }
        SOMEBODY.matchEntire(t)?.let { m -> val who = m.groupValues[1]; return say("Your $who?| What happened *then?*", "Say hi to your $who from me.| So,| what are you going to *do?*", "Classic $who.| How do you *feel* about it?", about = "STORY") }
        if (BECAUSE.matches(t)) return say("Ah.| That explains a *lot.*| And now?", "Makes sense to me.| So what's the *plan?*", about = "STORY")

        if (was == "STORY" || TELLING.containsMatchIn(t) && t.count { it == ' ' } >= 2) {
            if (YES.matches(t)) return say("I *knew* it.| Go on!", "Ha!| Tell me *more.*", about = "STORY"); if (NO.matches(t)) return say("Fair enough.| We can talk about something *else.*| What's on your mind?", "No?| Okay.| I'm *here* if you change your mind.", about = "STORY")
            return say("Mhm.| *Go on,* I'm all ears.", "And how did that make you *feel?*", "Really?| Then *what?*", "I like how you tell it.| What happened *next?*", "Hm.| I'd have done the *same.*| Probably slower.", "Tell me more about that.| I've got *time.*", about = "STORY")
        }
        if (YES.matches(t)) return say("Yes!| Wait,| *what* are we saying yes to?", "Good.| I like a *decision.*"); if (NO.matches(t)) return say("Okay,| *no* it is.", "No problem.| I'm *around.*", last = true)
        return null
    }
    private fun meet(n: String, me: String, say: (Array<out String>, String?, String, Boolean) -> Reply): Reply { you = n.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }; return say(arrayOf("Nice to meet you, *$you!*| I'm $me.| How was your day so far?", "*$you!*| What a good name.| I'm $me.| How's your day going?"), null, "DAY", false) }

    /** "my dog" is "your dog" when somebody else says it. */
    private fun turned(s: String) = s.split(' ').joinToString(" ") { MIRROR[it] ?: it }.trim()

    // ---- Talking about work --------------------------------------------------------------------------

    /** What it says while it gets going. [title] is what the bubble says: "Opening Camera". */
    fun going(title: String, first: Boolean): String = pick(if (first) listOf("Okay!", "Sure!", "On it!", "Alright!") else listOf("Next:", "And now:", "Then:")) + " $title."
    /** What it says when something is done that has no news of its own. */
    fun done(a: Act): String? = when (a) {
        is Act.Open -> pick(listOf("*${a.app.label}* is open.", "There you go,| *${a.app.label}.*", "${a.app.label}, *at your service.*")); is Act.Play -> pick(listOf("Good choice!| *Enjoy.*", "Here it comes.| I'll try *not* to sing along."))
        is Act.Watch -> pick(listOf("*Lights out,*| film on!", "Enjoy!| I'll be *quiet.*| Mostly.")); is Act.Call -> pick(listOf("It's *ringing.*| Say hi from me!", "Ringing!")); is Act.Send -> pick(listOf("*Sent!*| ${a.who.name} has it now.", "It's on its way to *${a.who.name}.*"))
        is Act.Torch -> if (a.on == false) "Dark again.| *Cosy.*" else pick(listOf("Let there be *light!*", "Torch is on.| *Bright!*")); is Act.Media -> if (a.key == Key.PAUSE || a.key == Key.STOP) pick(listOf("*Paused.*", "Quiet now.")) else null
        is Act.Search -> pick(listOf("Here's what the web *says.*", "Found some pages for you.")); is Act.Go -> "The map knows the way.| *Safe travels!*"; is Act.Volume, is Act.Bright -> pick(listOf("*Better?*", "How's that?"))
        else -> null
    }

    private class Kind(val like: Regex, val about: String, val lines: List<Pair<String, String?>>)
    companion object {
        private const val VERY = "(?:(?:so|very|really|a bit|quite|pretty|bahut|thoda|kaafi|too) )*"
        private const val AM = "(?:(?:im|i am|i feel|im feeling|i am feeling|main|mein|mujhe) )?$VERY"
        private val YES = Regex("(?:yes|yeah|yep|yup|sure|okay|ok|please|of course|definitely|do it|go ahead|go for it|why not|sounds good|haan|han|haa|ha|ji|theek hai|thik hai|kar do|chalo|bilkul|zaroor)(?: (?:yes|yeah|sure|okay|ok|please|do it|do that|go ahead|ji|haan|kar do|theek hai|thik hai|karo|bhai|yaar|that|sounds good))*")
        private val NO = Regex("(?:no|nope|nah|not now|not really|never mind|dont|no need|nahi|nahin|nai|mat|rehne do|abhi nahi)(?: (?:no|thanks|thank you|please|now|its okay|its fine|yaar|bhai|karo|rehne do|abhi|shukriya|need))*")
        private val GOOD = Regex("(?:^| )(?:good|great|nice|fine|amazing|awesome|fun|lovely|okay|ok|wonderful|perfect|best|happy|accha|achha|acha|badhiya|mast|mazedaar|theek|thik)(?:$| )")
        private val BAD = Regex("(?:^| )(?:bad|terrible|awful|horrible|long|hard|rough|boring|tiring|stressful|sad|worst|exhausting|not (?:so |very |that )?(?:good|great)|bura|bekaar|bekar|kharab|bakwas|thaka)(?:$| )")
        private const val WHO = "([a-z]+(?: (?!hai$|he$|please$|bulao$|bolo$|kaho$)[a-z]+)?)"
        private val NAME = Regex("(?:my names?(?: is)?|call me|im called|you can call me|mera nam|mera naam) $WHO(?: (?:hai|he|please))?|mujhe $WHO (?:bulao|bolo|kaho)")
        private fun MatchResult.name() = groupValues.drop(1).first { it.isNotEmpty() }
        private val WHO_AM_I = Regex("(?:whats my name|what is my name|who am i|do you (?:know|remember) (?:my name|who i am)|mera (?:naam|nam) kya hai|main kaun (?:hoon|hu|hun))")
        private val LIKE = Regex("i (?:really )?(?:love|like|enjoy|adore) (?!you)(.+)|my favou?rite [a-z ]+ is (.+)|mujhe (.+?) (?:bahut )?(?:pasand|accha|achha|acha) (?:hai|lagta hai|lagti hai)")
        private val DISLIKE = Regex("i (?:really )?(?:hate|dont like|cant stand|do not like) (?!you)(.+)|mujhe (.+?) (?:pasand nahi|bilkul pasand nahi|accha nahi|acha nahi)(?: (?:hai|lagta))?")
        private val THINK = Regex("what (?:do|would) you think (?:about|of) (.+)|(?:how|what) about you and (.+)"); private val DO_YOU = Regex("do you (?:like|love|enjoy) (?!me)(.+)"); private val SHOULD = Regex("(?:should|shall|must) i (.+?)(?: or not)?")
        private val DID = Regex("i (?:just |finally |almost |already )*(went|saw|met|watched|ate|bought|made|finished|got|found|lost|broke|played|read|cooked|missed|forgot|started|tried|passed|failed|baked|cleaned|learned|booked|visited|won|dropped)( .+)")
        private val LOST = Regex("lost|broke|missed|forgot|failed|dropped")
        private val SOMEBODY = Regex("(?:my|our) (mom|mum|mother|dad|father|brother|sister|friend|best friend|boss|teacher|wife|husband|son|daughter|dog|cat|girlfriend|boyfriend|uncle|aunt|cousin|neighbou?r|grandma|grandpa|mummy|papa) .+")
        private val BECAUSE = Regex("(?:because|cause|cuz|since|kyunki|kyuki) .+")
        /** Somebody is telling something, instead of asking for it. */
        private val TELLING = Regex("^(?:i|im|ive|id|ill|my|we|were|its|it is|it was|hes|shes|he|she|they|theyre|this|thats|that|there|today|yesterday|tomorrow|everyone|everybody|nobody|somebody|people|youre|you are|main|mein|mera|meri|mere|mujhe|hum|humne|maine|aaj|kal|woh|wo|yeh|ye|tum) ")
        private val MIRROR = mapOf("i" to "you", "me" to "you", "my" to "your", "mine" to "yours", "im" to "you're", "ive" to "you've", "am" to "are", "we" to "you", "our" to "your", "us" to "you", "myself" to "yourself", "you" to "me", "your" to "my")

        private val SPELLING by lazy { Hindi.Spelling((KINDS.map { it.like } + listOf(YES, NO, GOOD, BAD, NAME, WHO_AM_I, LIKE, DISLIKE, THINK, DO_YOU, BECAUSE, TELLING)).map { it.pattern }) }

        private fun k(like: String, about: String, vararg lines: Pair<String, String?>) = Kind(Regex(like), about, lines.toList())
        private val KINDS = listOf(
            k("$AM(?:hungry|starving)(?: now)?|(?:mujhe )?(?:bahut )?(?:bhook|bhuk|bhookh) lagi(?: hai)?|$AM(?:bhooka|bhookha|bhookhi) (?:hoon|hu|hun)", "", "Me too,| and I don't even have a *stomach.*| Shall I look for food nearby?" to "find restaurants near me", "Hungry is the *worst* mood.| Want me to find you something close by?" to "find restaurants near me"),
            k("$AM(?:thirsty)(?: now)?|(?:mujhe )?(?:bahut )?pyaas lagi(?: hai)?", "", "Go get some *water.*| I'll hold the phone.| Well,| from the *inside.*" to null),
            k("$AM(?:bored|boring|bore)(?: (?:ho )?(?:raha|rahi)(?: (?:hoon|hu|hun))?)?|this is (?:so )?boring|theres nothing to do|(?:main )?(?:bahut )?bore ho (?:raha|rahi|gaya|gayi)(?: (?:hoon|hu|hun))?", "", "Bored?| With *me* around?| Shall I tell you a joke?" to "tell me a joke", "I know a cure.| It has a beat.| Shall I put some *music* on?" to "play some music", "Rock, paper, scissors?| I warn you,| I'm *good.*| Are you in?" to "let's play a game"),
            k("$AM(?:tired|sleepy|exhausted|worn out|dead)(?: (?:today|now|too))?|(?:main )?(?:bahut )?(?:thak|thaka|thaki) (?:gaya|gayi|chuka|chuki|hua|hui)?(?: ?(?:hoon|hu|hun))?|(?:mujhe )?(?:bahut )?(?:neend|nind) aa rahi(?: hai)?", "", "Long day?| Twenty minutes of nap do *wonders.*| Shall I wake you after that?" to "set a timer for 20 minutes", "Then lie down.| That's an *order.*| Want a twenty-minute timer?" to "set a timer for 20 minutes"),
            k("i have (?:so much|a lot of|too much|lots of|tons of) (?:work|homework|studying|to do|things to do)(?: .+)?|$AM(?:busy|swamped)(?: .+)?|(?:mujhe )?(?:bahut|itna) (?:sara |saara |zyada )?(?:kaam|padhai) (?:hai|karna hai|karni hai)", "", "Pick the *smallest* bit of it.| Ten minutes, just that.| Shall I run the clock?" to "set a timer for 10 minutes", "One thing at a time.| Shall I keep the phone *quiet* for you?" to "turn on do not disturb"),
            k("i have (?:an? |my )?(?:exam|test|interview|presentation|meeting)(?:s)?(?: .+)?|(?:mera|meri|kal mera|kal meri|aaj mera) (?:exam|paper|test|interview|pariksha) (?:hai|he)(?: .+)?|$AM(?:nervous|worried)(?: .+)?", "", "You know more than you *think.*| Shall I keep the phone quiet, so you can get ready?" to "turn on do not disturb", "Deep breath.| In.| Out.| You've *got* this.| Want half an hour on the clock to prepare?" to "set a timer for 30 minutes"),
            k("its $VERY(?:hot|cold|raining|freezing|windy|sunny|cloudy|snowing)(?: .+)?|$AM(?:cold|hot|freezing)|(?:bahut |kitni |itni )?(?:garmi|thand|sardi|baarish|barish) (?:hai|ho rahi hai|lag rahi hai)(?: .+)?", "", "I noticed!| I'm wearing my *indoor* fur.| Shall I check how the day goes on?" to "what's the weather today", "Dress like an *onion.*| Want to know what it does tomorrow?" to "what's the weather tomorrow"),
            k("how was your day(?: .+)?|what did you do (?:today|all day)|(?:tumhara|aapka|tera) din kaisa (?:tha|raha|gaya)", "DAY", "I walked to the edge of the screen,| and then I walked *back.*| How was yours?" to null, "I sat on your battery for an hour.| *Warm.*| How was your day?" to null),
            k("(?:lets|can we|can you) (?:talk|chat)(?: .+)?|(?:talk|chat|speak) (?:to|with) me(?: .+)?|say something|(?:mujhse|mere saath|mere sath)(?: thodi)? (?:baat|baatein|baaten) (?:karo|karoge)|(?:chalo )?(?:baat|baatein) (?:karte hain|karo)|keep me company|$AM(?:lonely|alone)|im all alone|$AM(?:akela|akeli)(?: (?:hoon|hu|hun|lag raha hai))?", "WHERE", "I'd *love* that.| If you could be anywhere right now,| where would it be?" to null, "Always.| Let's start easy:| where would you go *tomorrow,*| if nothing was in the way?" to null),
            k("(?:guess what|you know what|do you know what|i have to tell you something|i want to tell you something|suno(?: na)?|(?:tumhe|pata) (?:pata )?hai(?: kya)?(?: hua)?|ek baat (?:batao|bataun|batani hai))", "STORY", "*What?!*| Tell me, tell me!" to null, "I'm sitting down.| Okay.| *Go.*" to null),
            k("my day was .*(?:good|great|nice|fine|amazing|awesome|fun|lovely).*|(?:mera )?din (?:bahut )?(?:accha|achha|acha|badhiya) (?:tha|raha|gaya)", "STORY", "*Love* that!| What was the best bit?" to null), k("my day was .*|(?:mera )?din (?:bahut )?(?:bura|kharab|bekar|bekaar) (?:tha|raha|gaya)", "STORY", "Oh no.| Do you want to *tell* me about it?" to null),
            k("(?:really|seriously|for real|are you sure|sach|sach mein|sachi|sach me)", "STORY", "Cross my *pixels.*" to null, "Would this face *lie?*" to null), k("(?:why|why not|but why|kyun|kyu|kyon)", "", "Because the alternative is *socks.*| Next question!" to null, "I ask myself that *every* day." to null),
            k("(?:thats|that is|thats so|its|youre|you are|kitna|bahut)? ?$VERY(?:funny|hilarious|cool|nice|good|great|awesome|amazing|interesting|crazy|cute|mast|badhiya|accha|achha|acha|sahi|kamaal)(?: (?:hai|yaar|one|ho|tha))?|(?:haha|hahaha|lol)(?: .+)?|wow", "STORY", "*Right?!*| I have my moments." to null, "Glad you think so!| What else is *new?*" to null, "Thank you, thank you.| I'm here *all week.*" to null),
            k("what (?:should|shall|can|do) we do(?: now| today)?|what now|any ideas|(?:ab )?kya (?:kare|karen|karein)(?: ab| aaj)?|give me an idea", "", "I vote for *music.*| Shall I pick something?" to "play some music", "We could play rock, paper, scissors.| *Deal?*" to "let's play a game", "How about something you didn't know this morning?| Want a *fact?*" to "tell me a fact"),
            k("i (?:cant|cannot|couldnt) sleep(?: .+)?|(?:mujhe )?(?:neend|nind) nahi aa rahi(?: hai)?", "", "Then let's be *awake* together.| Quietly.| Some calm music?" to "play calm music", "Try counting dolls.| *One.*| That's me.| Shall I turn the screen down?" to "turn the brightness all the way down"),
            k("(?:im|i am) (?:home|back|at home)|main (?:ghar )?(?:aa gaya|aa gayi)(?: (?:hoon|hu|hun))?|ghar aa gaya", "DAY", "*Welcome back!*| I kept your spot warm.| How was it?" to null),
            k("(?:im|i am) (?:going|off|heading|leaving|about to go)(?: .+)?|i (?:have|need|gotta) to go(?: .+)?|main (?:.+ )?(?:ja raha|ja rahi|jaa raha|jaa rahi)(?: (?:hoon|hu|hun))?(?: .+)?|gotta go", "", "Have fun!| Shall I turn the *ringer* on, so you hear me out there?" to "turn on the ringer", "Off you go!| Keys, phone,| *me?*" to null),
        )
    }
}
