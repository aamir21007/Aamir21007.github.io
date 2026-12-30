package dolls.brain

/**
 * Finds its way on a page nobody has explained: the right film in a list of results, the third one from the top, the
 * button that starts it, the cross that closes an offer. It knows what a person sees: words, places and sizes.
 */
object Pick {
    /** One thing that can be pressed. Places and sizes are parts of the screen, from 0 to 1. */
    class Thing(val label: String, val left: Float, val top: Float, val width: Float, val height: Float, /** Text goes in here. */ val field: Boolean = false)

    /** The line in a browser that says where one is. It searches the whole web, not the page. */
    const val ADDRESS = "Address bar"
    /** This is a page in a browser. */
    fun web(all: List<Thing>) = all.any { it.label == ADDRESS }

    private fun any(vararg s: String) = Regex(s.joinToString("|"), RegexOption.IGNORE_CASE)
    private val AD = any("^(?:ads?|sponsored|promoted|advertisement|advert)\\b", "\\b(?:sponsored|promoted) *(?:[·•,|-]|$)", "[·•] *ad\\b", "\\bvisit (?:site|advertiser)\\b", "\\binstall now\\b", "^my ad cent")
    /** What stands around a list and is not part of it. */
    private val FURNITURE = any(
        "^(?:address bar|more options?|action menu|more actions|menu|clear(?: (?:text|query|search|all))?|voice search|search by voice|microphone|back|navigate up|go back|close|cast|filters?|sort(?: by)?|see all|show (?:all|more)|view all|more|home|shorts|subscriptions|library|your library|account|settings|share|like|dislike|save|download|subscribe|follow|edit|cancel|notifications?|you|create|explore|profile|all|cart|my list|downloads|new & hot|premium|sign in|log ?in|sign up|get the app|open app|tabs?|refresh|bookmark|copy link|listen|images?|videos|news|maps|shopping|tools|feedback|about this result|recent searches|trending|top searches|play all|shuffle(?: play)?)[.!]?$",
        "^(?:more options|action menu|options|menu|more actions) (?:for|on|about) ", "^(?:search|suche)\\b.{0,40}$", "^\\d+ of \\d+$", "\\btab,? \\d+ of \\d+")
    /** It has a length, or says itself that it plays. */
    private val PLAYS = any("\\bplay (?:video|short|episode|movie|song|track)\\b", "\\b\\d+ (?:minutes?|seconds?|hours?|min|mins|sec|hrs?)\\b", "(?:^|[^\\d:])\\d{1,2}:\\d{2}(?::\\d{2})?(?:[^\\d:]|$)", "\\b(?:song|single|video|movie|film|series|episode|track) *[·•|]", "[·•|,] *(?:song|video|movie|film|episode)\\b", "\\b\\d+(?:\\.\\d+)?[kmb]? views\\b", "\\b(?:million|billion|thousand|lakh|crore) views\\b")
    /** People, channels and collections: nothing that starts when it is pressed. */
    private val CROWD = any("\\bsubscribers\\b", "\\b(?:artist|channel|playlist|album|podcast|profile|station|radio)(?: *[·•|,]|$)", "^(?:artist|album|playlist|profile|subscribe to|follow) ", "\\bplay (?:playlist|mix)\\b", "\\b\\d+ (?:videos|songs|tracks|followers)\\b", "\\bfollowers\\b")
    private val SHORT = any("\\bplay short\\b", "\\bshorts?\\b.{0,20}$", "#shorts\\b")
    /** Not the thing itself, unless somebody asks for just that. */
    private val ABOUT = listOf("trailer", "teaser", "reaction", "cover", "karaoke", "status", "review", "explained", "lofi", "slowed", "remix", "ringtone", "instrumental", "lyrics", "live", "making", "behind", "jukebox", "mashup", "8d", "sped", "promo", "interview", "parody", "tutorial")
    private val COLLECTIONS = setOf("channel", "profile", "artist", "account", "page", "playlist", "album")
    private val SMALL = setOf("channel", "profile", "artist", "account", "page", "a", "an", "the", "of", "by", "from", "for", "me", "my", "and", "in", "on", "to", "with", "some", "song", "songs", "video", "videos", "movie", "movies", "film", "films", "full", "new", "latest", "official", "music", "episode", "show", "series", "ka", "ki", "ke", "gaana", "gaane", "wala", "wali", "one", "please", "called", "named")

    /** What a list is made of, from top to bottom: no menus, no tabs, no advertisements. */
    fun entries(all: List<Thing>): List<Int> {
        fun tab(i: Int): Boolean { val t = all[i]; return t.height < 0.085f && t.width < 0.45f && all.count { it !== t && Math.abs(it.top - t.top) < 0.012f && it.height < 0.1f && it.width < 0.45f } >= 2 }
        val out = all.indices.filter { i ->
            val t = all[i]; val l = t.label.trim()
            !t.field && t.height < 0.75f && t.top < 0.97f && !AD.containsMatchIn(l) && !FURNITURE.containsMatchIn(l) && !tab(i) &&
                if (l.isEmpty()) t.height > 0.11f && t.width > 0.24f else t.width > 0.5f && t.height > 0.034f || t.height > 0.1f && t.width > 0.2f
        }
        // A button inside an entry belongs to it.
        return out.filter { i -> val t = all[i]; out.none { j -> j != i && all[j].let { o -> o.height * o.width > t.height * t.width * 1.02f && o.left <= t.left + 0.004f && o.top <= t.top + 0.004f && o.left + o.width >= t.left + t.width - 0.004f && o.top + o.height >= t.top + t.height - 0.004f && (o.label.isNotEmpty() || t.label.isEmpty()) } } }
            .sortedWith(compareBy({ (all[it].top / 0.02f).toInt() }, { all[it].left }))
    }

    private class Part(names: String, shown: String) { val names = names.split('|').toSet(); val shown = named(shown) }
    private fun named(what: String) = Regex("^(?:(?:my|your|view|open|go to|see|show|all) )*(?:$what)(?:$|[ ,.:;·•(].{0,40}$)", RegexOption.IGNORE_CASE)
    /** What people call the parts of an app, and what the button for it may say. */
    private val PARTS = listOf(
        Part("reels|reel", "reels?"), Part("shorts|short", "shorts?"), Part("status|statuses|updates", "updates|status(?:es)?"), Part("stories|story", "stories|story"),
        Part("messages|message|dms|dm|inbox|chats|chat|direct messages|conversations", "direct(?: messag\\w+)?|messages?|messenger|messaging|inbox|chats?|conversations"),
        Part("profile|account", "profile|account|you|me"), Part("cart|shopping cart|basket|shopping basket|bag|shopping bag|trolley", "(?:shopping )?(?:cart|basket|bag|trolley)"), Part("orders|order history|purchases", "orders|order history|purchases"),
        Part("downloads|offline videos", "downloads|offline"), Part("subscriptions|subs", "subscriptions"), Part("history|watch history|viewing history", "(?:watch |viewing )?history"), Part("notifications|alerts|activity", "notifications?|activity|alerts"), Part("settings", "settings"),
        Part("library|collection", "library|collection"), Part("playlists", "playlists"), Part("liked songs|liked music", "liked (?:songs|music)"), Part("liked videos", "liked videos"), Part("saved|saved posts|saved items|bookmarks", "saved|bookmarks"), Part("wishlist|wish list|favourites|favorites", "wish ?list|favou?rites|saved items"),
        Part("watchlist|watch list|watch later|my list", "watch ?list|watch later|my list"), Part("calls|call history|call log", "calls|recents"), Part("groups", "groups"), Part("communities", "communities"), Part("channels", "channels"), Part("explore", "search and explore|explore|discover"), Part("offers|deals", "offers|deals|today's deals"),
        Part("friends|friend requests", "friends|friend requests"), Part("marketplace", "marketplace"), Part("archive|archived|archived chats", "archived?"), Part("spam|spam folder|junk", "spam|junk"), Part("drafts", "drafts"), Part("trash|bin", "trash|bin"), Part("sent|sent mail", "sent"), Part("starred|starred messages", "starred(?: messages)?"),
    )
    /** Whether apps have a part of that name. */
    fun known(name: String) = PARTS.any { name in it.names }
    /** Nobody needs to say where these are. */
    private val ALONE = "reels|shorts|status|stories|dms|direct messages|cart|shopping cart|basket|shopping bag|orders|order history|subscriptions|watch history|liked videos|liked songs|playlists|wishlist|wish list|watchlist|watch list|watch later|my list|saved posts|profile|library|explore|friend requests|archived chats|marketplace".split('|').toSet()
    fun alone(name: String) = name in ALONE

    /** The button or tab for the part [name]. */
    fun part(all: List<Thing>, name: String): Int? {
        val like = PARTS.firstOrNull { name in it.names }?.shown ?: named(Regex.escape(name))
        return all.indices.filter { !all[it].field && all[it].height < 0.25f && like.containsMatchIn(all[it].label.trim()) }.maxByOrNull { val t = all[it]; val l = t.label.trim(); (if (l.equals(name, true)) 1f else 0f) + (if (l.length < name.length + 7) 0.6f else 0f) + (if (t.top > 0.85f) 0.5f else 0f) - l.length / 100f }
    }
    private val MINE = Regex("^(?:(?:my |your )?(?:account|profile|you|me)|menu|more|more options|(?:open |show )?navigation (?:drawer|menu)|profile picture)(?:$|[ ,.:·•].{0,24}$)", RegexOption.IGNORE_CASE)
    /** The way to everything that is one's own: orders, downloads, the settings. */
    fun mine(all: List<Thing>): Int? = all.indices.filter { !all[it].field && all[it].height < 0.2f && MINE.containsMatchIn(all[it].label.trim()) }.maxByOrNull { val l = all[it].label.lowercase(); (if ("account" in l || "profile" in l || l.startsWith("you") || l == "me") 1f else if ("option" in l) 0f else 0.5f) - l.length / 100f }

    private val CLEARS = Regex("^(?:(?:clear|close|end|remove|clean)(?: up)? (?:all|everything)(?: (?:apps|recent apps|tasks|open apps|windows))?|clear|clean(?: up)?)$", RegexOption.IGNORE_CASE)
    /** Puts away all apps that are still open. */
    fun clear(all: List<Thing>): Int? = all.indices.firstOrNull { !all[it].field && CLEARS.matches(all[it].label.trim()) }

    private fun words(s: String) = Like.plain(s).split(' ').filter { it.isNotEmpty() }
    private fun same(a: String, b: String) = a == b || a.length > 3 && b.length > 3 && Like.score(a, b) > 0.83f

    /** The one among a list of results that somebody means by [what]. They are sorted already, so the upper ones have a head start. */
    fun best(all: List<Thing>, what: String): Int? {
        val asked = words(what); val want = asked.filter { it !in SMALL }.ifEmpty { asked }; val list = entries(all); var best: Int? = null; var top = -9f; var fits = 0f
        for ((rank, i) in list.withIndex()) {
            val l = all[i].label; val has = words(l); val hit = if (want.isEmpty()) 0f else want.count { w -> has.any { same(w, it) } } / want.size.toFloat(); val plays = PLAYS.containsMatchIn(l)
            var s = hit - 0.045f * minOf(rank, 8)
            if (plays) s += 0.3f; if (CROWD.containsMatchIn(l)) s += if (asked.any { it in COLLECTIONS }) 0.35f else -0.4f
            if (SHORT.containsMatchIn(l) && "short" !in asked && "shorts" !in asked) s -= 0.25f
            if (ABOUT.any { it in has && it !in asked }) s -= 0.12f
            if (l.isBlank()) s -= 0.2f
            if (s > top) { top = s; best = i; fits = if (plays) maxOf(hit, 0.5f) else hit }
        }
        // Nothing here has anything to do with it: better to ask than to press something.
        return best?.takeIf { fits >= 0.34f }
    }

    /** The [n]th entry of a list, or counted from the end if [n] is negative. */
    fun nth(all: List<Thing>, n: Int): Int? { val list = entries(all).let { l -> l.filter { PLAYS.containsMatchIn(all[it].label) && !SHORT.containsMatchIn(all[it].label) }.takeIf { it.size > 1 } ?: l }; return if (n > 0) list.getOrNull(n - 1) else list.getOrNull(list.size + n) }

    private val PRICE = Regex("[₹$€£]|\\brs\\.? ?\\d|\\b(?:rent|buy|subscribe|premium|upgrade|trial|plan|plans)\\b", RegexOption.IGNORE_CASE)
    private val STARTS = Regex("^(?:▶ *)?(?:play|watch|resume|continue watching|start watching|stream)(?: (?:it|now|movie|film|video|episode|show|again|free|for free|now for free|the movie|first episode|latest episode|from (?:the )?(?:beginning|start)|(?:season|s) ?\\d+.*|episode \\d+.*|ep\\.? ?\\d+.*))*$", RegexOption.IGNORE_CASE)
    /** The button that gets a film going, on the page that tells about it. */
    fun start(all: List<Thing>): Int? = all.indices.filter { val l = all[it].label.trim().trimEnd('.', '!'); !all[it].field && l.length < 60 && STARTS.matches(l) && !PRICE.containsMatchIn(l) }.maxByOrNull { val t = all[it]; t.width + (if (t.label.startsWith("watch", true) || t.label.startsWith("resume", true) || t.label.startsWith("continue", true)) 0.3f else 0f) - t.top * 0.2f }

    private val LOOKS = Regex("^(?:tap to )?(?:search|find|suche)\\b.{0,60}$|\\bsearch (?:bar|box|field|button|icon)\\b|^what do you want to (?:listen to|watch|hear|play|find)|^(?:movies|shows|songs|artists|videos|films)[, ].{0,40}\\b(?:and|or|&) .{0,20}$|^type (?:to|here)|\\bsearch$|^where to\\b|^where (?:are you|do you want to) go|^(?:enter |set |your |choose )*(?:destination|drop(?:[- ]?off)?)(?: location| point| address)?\\b.{0,12}$", RegexOption.IGNORE_CASE)
    /** The way into searching: a line to write in, or else the button that leads there. */
    fun search(all: List<Thing>): Int? {
        val f = all.indices.filter { all[it].field && all[it].label != ADDRESS }; f.firstOrNull { LOOKS.containsMatchIn(all[it].label.trim()) }?.let { return it }
        val b = all.indices.filter { val t = all[it]; val l = t.label.trim(); !t.field && t.height < 0.2f && l.isNotEmpty() && l != ADDRESS && LOOKS.containsMatchIn(l) && !Regex("\\bvoice\\b|\\bimage\\b|\\bcamera\\b|\\blens\\b|\\bhistory\\b|\\bclear\\b", RegexOption.IGNORE_CASE).containsMatchIn(l) }
        // A wide one is the line itself; a small one is the magnifying glass.
        return b.maxByOrNull { val t = all[it]; (if (t.width > 0.5f && t.height < 0.12f) 1f else 0f) + (if (t.label.trim().equals("search", true)) 0.6f else 0f) - t.label.length / 200f } ?: f.singleOrNull()?.takeIf { all[it].top < 0.3f }
    }

    private val NOTHING = Regex("\\bno (?:search )?results?\\b|\\b(?:0|zero) results\\b|\\bno (?:matches|matching \\w+|items|apps|videos|songs|chats|messages|contacts|products) (?:found|match)|\\bnothing (?:found|here|matches|matched)\\b|\\b(?:did ?n[o']t|does ?n[o']t|do ?n[o']t|did not|does not) match any|\\b(?:could ?n[o']t|could not|can ?n[o']t|cannot|can't) find (?:any|anything|what you|that|a match)|\\bwe found nothing\\b|\\btry (?:a different|another|other|different) (?:search|keywords?|words?|terms?)\\b", RegexOption.IGNORE_CASE)
    /** The search has come up empty, and the page says so. */
    fun nothing(text: String): Boolean = NOTHING.containsMatchIn(text.replace('’', '\''))

    private val UP = Regex("^(?:navigate up|(?:go )?back|(?:go )?up|return|previous(?: page| screen)?|back (?:button|arrow)|arrow back)$", RegexOption.IGNORE_CASE)
    /** The page lies somewhere inside an app: at the top there is an arrow that leads back. */
    fun deep(all: List<Thing>): Boolean = all.any { !it.field && it.top < 0.16f && it.left < 0.2f && UP.matches(it.label.trim()) }

    private val AWAY = Regex("^(?:no,? thanks?|not now|not interested|maybe later|later|skip|skip for now|skip this|dismiss|got it|close|close (?:ad|ads|sheet|dialog|popup|pop-up|banner|offer)|remind me later|ask me later|no thank you|i'll do (?:it|this) later|don't show (?:this )?again|×|✕|✖|x)$", RegexOption.IGNORE_CASE)
    /** Gets rid of an offer, a question or a notice that is in the way. */
    fun away(all: List<Thing>): Int? = all.indices.filter { !all[it].field && AWAY.matches(all[it].label.trim().replace('’', '\'').trimEnd('.', '!')) }.minByOrNull { val l = all[it].label.lowercase(); (if (l.startsWith("no") || "later" in l) 0f else if (l.startsWith("skip") || l.startsWith("dismiss")) 1f else 2f) + all[it].top }

    private val SKIPS = Regex("^skip(?: ads?| advertisement| intro| recap| trailer)?(?: in \\d+)?$|^skip ads?\\b.{0,12}$", RegexOption.IGNORE_CASE)
    /** The advertisement in front of a video can be skipped now. */
    fun skip(all: List<Thing>): Int? = all.indices.firstOrNull { !all[it].field && SKIPS.matches(all[it].label.trim()) && !Regex("\\bin \\d").containsMatchIn(all[it].label) }

    private val WHO = Regex("\\bwho(?:'s| is|s) (?:watching|listening)\\b|\\b(?:choose|select|pick) (?:a |your )?profile\\b", RegexOption.IGNORE_CASE)
    /** Which of the family is watching? The names to choose from, or nothing if nobody asks. */
    fun family(text: String, all: List<Thing>): List<String> = if (!WHO.containsMatchIn(text.replace('’', '\''))) emptyList() else all.filter { val l = it.label.trim(); l.length in 1..24 && !it.field && !WHO.containsMatchIn(l) && !Regex("^(?:edit|add|manage|new|more|menu|back|close|skip|sign|log|kids? lock|help)\\b", RegexOption.IGNORE_CASE).containsMatchIn(l) }.map { it.label.trim().substringBefore(',') }.distinct().take(5)
}
