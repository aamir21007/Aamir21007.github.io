package dolls

import dolls.brain.Pick
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pages the way Android describes them. */
class PickTest {
    private fun row(label: String, top: Float, height: Float = 0.08f, left: Float = 0f, width: Float = 1f, field: Boolean = false) = Pick.Thing(label, left, top, width, height, field)
    private fun List<Pick.Thing>.best(what: String) = Pick.best(this, what)?.let { this[it].label }
    private fun List<Pick.Thing>.nth(n: Int) = Pick.nth(this, n)?.let { this[it].label }

    private val tube = listOf(
        row("Navigate up", 0.04f, 0.05f, 0f, 0.12f), row("river song", 0.04f, 0.05f, 0.14f, 0.55f), row("Clear", 0.04f, 0.05f, 0.7f, 0.1f), row("Voice search", 0.04f, 0.05f, 0.8f, 0.1f), row("Cast", 0.04f, 0.05f, 0.9f, 0.1f),
        row("All", 0.1f, 0.04f, 0.02f, 0.1f), row("Shorts", 0.1f, 0.04f, 0.15f, 0.2f), row("Unwatched", 0.1f, 0.04f, 0.37f, 0.25f), row("Watched", 0.1f, 0.04f, 0.65f, 0.22f),
        row("Sponsored · Buy new shoes today · Visit site", 0.15f, 0.12f),
        row("Hill Records, 2.1M subscribers, 420 videos", 0.28f, 0.1f),
        row("River Song - Official Trailer - 1 minute, 2 seconds - Go to channel - Hill Records - 2M views - 1 year ago - play video", 0.39f, 0.3f), row("Action menu", 0.6f, 0.05f, 0.9f, 0.1f),
        row("River Song | Full Video | Nova Lane - 4 minutes, 22 seconds - Go to channel - Hill Records - 54M views - 2 years ago - play video", 0.7f, 0.25f),
        row("Home", 0.94f, 0.06f, 0f, 0.2f), row("Shorts", 0.94f, 0.06f, 0.2f, 0.2f), row("Create", 0.94f, 0.06f, 0.4f, 0.2f), row("Subscriptions", 0.94f, 0.06f, 0.6f, 0.2f), row("You", 0.94f, 0.06f, 0.8f, 0.2f),
    )

    @Test fun `takes the video itself, not the advertisement, the channel or the trailer`() {
        assertEquals("River Song | Full Video", tube.best("river song")!!.substringBefore(" | Nova")); assertEquals("River Song - Official Trailer", tube.best("river song trailer")!!.substringBefore(" - 1 m"))
        assertEquals("River Song - Official Trailer", tube.nth(1)!!.substringBefore(" - 1 m")); assertEquals("River Song | Full Video", tube.nth(2)!!.substringBefore(" | Nova")); assertEquals("River Song | Full Video", tube.nth(-1)!!.substringBefore(" | Nova")); assertNull(tube.nth(3))
    }

    @Test fun `knows when it is deep inside an app`() {
        assertTrue(Pick.deep(tube)); assertTrue(Pick.deep(listOf(row("Back", 0.05f, 0.05f, 0.02f, 0.1f), row("Display & touch", 0.12f), row("Dark theme", 0.5f))))
        // On the first page nothing leads back, and a word further down is something else.
        assertEquals(false, Pick.deep(listOf(row("Search settings", 0.06f), row("Network & internet", 0.2f), row("Back up", 0.6f)))); assertEquals(false, Pick.deep(listOf(row("Backup", 0.05f), row("Back", 0.7f))))
    }

    @Test fun `titles may be written in another script`() {
        val p = listOf(row("नदी का गीत - 5 minutes, 2 seconds - 12M views - play video", 0.2f, 0.3f), row("Cooking rice - 9 minutes, 1 second - 300 views - play video", 0.52f, 0.3f))
        assertEquals(p[0].label, p.best("nadi ka geet")); assertEquals(p[0].label, p.best("something nobody can match"))
    }

    @Test fun `songs before artists and albums`() {
        val p = listOf(row("Search", 0.03f, 0.06f, 0.1f, 0.8f, true), row("Nova Lane, Artist", 0.12f), row("Paper Boats, Album • Nova Lane", 0.2f), row("Paper Boats, Song • Nova Lane", 0.28f), row("More options for song Paper Boats", 0.28f, 0.08f, 0.88f, 0.12f), row("Paper Boats Radio, Playlist", 0.36f))
        assertEquals("Paper Boats, Song • Nova Lane", p.best("paper boats")); assertEquals("Paper Boats, Song • Nova Lane", p.best("the song paper boats by nova lane"))
    }

    @Test fun `posters without any words can still be counted, but are not guessed at`() {
        val p = (0..5).map { row("", 0.2f + 0.26f * (it / 3), 0.24f, 0.02f + 0.33f * (it % 3), 0.31f) }
        assertEquals(6, Pick.entries(p).size); assertEquals(0, Pick.nth(p, 1)); assertEquals(3, Pick.nth(p, 4)); assertEquals(5, Pick.nth(p, -1)); assertNull(Pick.best(p, "desert run"))
        val q = p.mapIndexed { i, t -> Pick.Thing(if (i == 4) "Desert Run" else "Film $i", t.left, t.top, t.width, t.height) }; assertEquals(4, Pick.best(q, "desert run movie"))
    }

    @Test fun `presses play, but nothing that costs money`() {
        val p = listOf(row("Watch Trailer", 0.3f, 0.06f), row("Rent ₹120", 0.38f, 0.06f), row("Subscribe to watch", 0.46f, 0.06f), row("My List", 0.7f, 0.06f, 0f, 0.3f)); assertNull(Pick.start(p))
        val q = p + row("Resume S1 E3", 0.54f, 0.06f); assertEquals("Resume S1 E3", q[Pick.start(q)!!].label); val r = p + row("Play", 0.54f, 0.06f); assertEquals("Play", r[Pick.start(r)!!].label)
        for (s in listOf("Watch now", "Play movie", "Watch First Episode", "Continue watching", "▶ Play", "Watch for free", "Play Episode 4")) assertEquals(0, Pick.start(listOf(row(s, 0.5f))), s)
        for (s in listOf("Play Store", "Watch later", "Watchlist", "Playlist", "Play with friends", "Buy or rent", "Watch with Premium")) assertNull(Pick.start(listOf(row(s, 0.5f))), s)
    }

    @Test fun `finds where to search`() {
        fun at(vararg t: Pick.Thing) = Pick.search(t.toList())?.let { t[it].label }
        assertEquals("Search", at(row("Home", 0.94f, 0.06f, 0f, 0.25f), row("Search", 0.94f, 0.06f, 0.25f, 0.25f), row("Your Library", 0.94f, 0.06f, 0.5f, 0.25f)))
        assertEquals("What do you want to listen to?", at(row("What do you want to listen to?", 0.1f, 0.06f, 0.04f, 0.92f), row("Search", 0.94f, 0.06f, 0.25f, 0.25f), row("Search by voice", 0.1f, 0.06f, 0.9f, 0.1f)))
        assertEquals("Movies, shows and more", at(row("Movies, shows and more", 0.05f, 0.06f, 0.04f, 0.92f, true), row("Search", 0.94f, 0.06f, 0.25f, 0.25f)))
        assertEquals("Search settings", at(row("Search settings", 0.2f, 0.07f, 0.04f, 0.92f), row("Network & internet, Mobile, Wi-Fi", 0.3f))); assertNull(at(row("Chats", 0.94f, 0.06f, 0f, 0.3f)))
        // The browser's own line is not the website's.
        val bar = row(Pick.ADDRESS, 0.04f, 0.05f, 0.15f, 0.6f, true); assertNull(at(bar, row("Main page", 0.2f))); assertEquals("Search Wikipedia", at(bar, row("Search Wikipedia", 0.12f, 0.05f, 0.1f, 0.8f, true))); assertEquals(true, Pick.web(listOf(bar)))
        assertEquals("Search for \"shoes\"", at(row("Search for \"shoes\"", 0.05f, 0.06f, 0.1f, 0.8f), row("Search with camera", 0.05f, 0.06f, 0.9f, 0.1f)))
    }

    @Test fun `closes what is in the way and skips what may be skipped`() {
        fun away(vararg s: String) = Pick.away(s.mapIndexed { i, l -> row(l, 0.5f + 0.1f * i) })?.let { s[it] }
        assertEquals("No thanks", away("Try Premium free", "No thanks")); assertEquals("Not now", away("Turn on", "Not now", "Close")); assertNull(away("Close account", "Allow", "Cancel order")); assertEquals("Close ad", away("Install", "Close ad"))
        fun skip(vararg s: String) = Pick.skip(s.map { row(it, 0.6f) })?.let { s[it] }
        assertEquals("Skip ad", skip("Visit advertiser", "Skip ad")); assertEquals("Skip Ads", skip("Skip Ads")); assertNull(skip("Skip ad in 5", "Skip to content")); assertEquals("Skip", skip("Skip"))
    }

    @Test fun `asks which of the family is watching`() {
        val p = listOf(row("Asha", 0.3f, 0.15f, 0.1f, 0.3f), row("Kids", 0.3f, 0.15f, 0.5f, 0.3f), row("Add Profile", 0.5f, 0.15f, 0.1f, 0.3f), row("Edit", 0.05f, 0.05f, 0.8f, 0.2f))
        assertEquals(listOf("Asha", "Kids"), Pick.family("Who’s Watching?\nAsha", p)); assertEquals(emptyList(), Pick.family("Trending now", p))
    }

    /** The same pages as in the pretend film app of the test phone (tools/standin/Films.java). */
    @Test fun `all the way through a film app`() {
        fun rows(vararg l: String, from: Float = 0.12f) = l.mapIndexed { i, s -> Pick.Thing(s, 0.05f, from + i * 0.07f, 0.9f, 0.06f, s.startsWith("Search for")) }
        fun tabs() = listOf("Home", "Search", "Downloads", "Profile").mapIndexed { i, s -> Pick.Thing(s, i * 0.25f, 0.88f, 0.25f, 0.07f, false) }
        val who = rows("Mia", "Ben", "Kids", "Add profile"); assertEquals(listOf("Mia", "Ben", "Kids"), Pick.family("Who's watching?", who))
        val offer = rows("Allow", "Not now"); assertNull(Pick.search(offer)); assertEquals(1, Pick.away(offer)); assertTrue(Pick.family("Hear about new films first?", offer).isEmpty())
        val home = rows("Red Harbour", "Night Train to Nowhere", "Paper Moons") + tabs(); assertEquals("Search", home[Pick.search(home)!!].label); assertNull(Pick.away(home))
        val line = rows("Search for movies and shows"); assertEquals(0, Pick.search(line)); assertNull(Pick.best(line, "the lantern keepers"))
        val found = listOf(row("the lantern keepers", 0.05f, field = true)) + rows("Sponsored · Shoes for every weather", "The lantern keepers · Trailer · 2 min", "The lantern keepers · Film · 2019 · 1 h 52 min", "The making of The lantern keepers · 24 min", "Cooking with lanterns · Show")
        assertEquals("The lantern keepers · Film · 2019 · 1 h 52 min", found[Pick.best(found, "the lantern keepers")!!].label); assertEquals("The lantern keepers · Trailer · 2 min", found[Pick.nth(found, 1)!!].label)
        val film = rows("Rent for ₹149", "Play", "Watchlist"); assertEquals("Play", film[Pick.start(film)!!].label); val ad = rows("Skip ad"); assertEquals(0, Pick.skip(ad))
    }

    @Test fun `tabs, the cart and everything that is one's own`() {
        fun List<Pick.Thing>.part(n: String) = Pick.part(this, n)?.let { this[it].label }
        fun List<Pick.Thing>.mine() = Pick.mine(this)?.let { this[it].label }
        fun tabs(vararg l: String) = l.mapIndexed { i, s -> row(s, 0.93f, 0.06f, i.toFloat() / l.size, 1f / l.size) }
        val insta = listOf(row("Reel by nova.lane, 3 days ago", 0.2f, 0.2f), row("Messages, 3 new", 0.04f, 0.05f, 0.88f, 0.1f)) + tabs("Home", "Search and explore", "Reels", "Profile")
        assertEquals("Reels", insta.part("reels")); assertEquals("Messages, 3 new", insta.part("dms")); assertEquals("Profile", insta.part("profile")); assertNull(insta.part("cart"))
        assertEquals("Shorts", tube.part("shorts")); assertEquals("You", tube.part("profile")); assertNull(tube.part("downloads")); assertEquals("You", tube.mine())
        val shop = listOf(row("Search for products", 0.05f)) + tabs("Home", "Categories", "Account", "Cart 2 items")
        assertEquals("Cart 2 items", shop.part("cart")); assertNull(shop.part("orders")); assertEquals("Account", shop.mine()); assertEquals("Your Orders", listOf(row("Your Orders", 0.2f), row("Buy Again", 0.3f)).part("orders"))
        assertEquals("Updates", tabs("Chats", "Updates", "Communities", "Calls").part("status")); assertEquals("More options", listOf(row("Camera", 0.05f, 0.05f, 0.7f, 0.1f), row("More options", 0.05f, 0.05f, 0.9f, 0.1f)).mine())
        assertEquals(1, Pick.clear(listOf(row("Files", 0.2f, 0.5f), row("Clear all", 0.85f, 0.05f)))); assertEquals(0, Pick.clear(listOf(row("Close all", 0.85f, 0.05f)))); assertNull(Pick.clear(listOf(row("Clear search history", 0.5f))))
    }
    @Test fun `a channel, if somebody asks for one`() {
        val p = listOf(row("Hill Records, 2.1M subscribers, 420 videos", 0.2f, 0.1f), row("Hill Records: our best year - 4 minutes, 22 seconds - 5M views - play video", 0.32f, 0.3f))
        assertEquals(p[0].label, p.best("Hill Records channel")); assertEquals(p[1].label, p.best("Hill Records"))
    }
}
