package dolls

import dolls.brain.Find
import dolls.brain.Find.Name
import dolls.brain.Pick
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FindTest {
    private fun hit(said: String, vararg labels: String) = Find.best(labels.map { Name(it) }, said, Find.SURE)?.let { labels[it] }

    @Test fun `finds a button by its name, by another name for it, and by a number`() {
        assertEquals("AC", hit("clear", "7", "8", "9", "AC", "=", "Calculator"))
        assertEquals("Edit", hit("edit", "Keypad", "Edit", "Voicemail", "Recents"))
        assertEquals("Voicemail, 3 new", hit("voicemail", "Keypad", "Voicemail, 3 new", "Recents"))
        assertEquals("Compose", hit("new message", "Search", "Compose", "Mom, Hi there, 9:41"))
        assertEquals("Settings", hit("settings", "Home", "Settings", "Profile"))
        assertEquals("(833) 395-6264, Toll Free, yesterday", hit("395-626", "(213) 555-0147, Los Angeles", "(833) 395-6264, Toll Free, yesterday", "Edit"))
        assertEquals("Search apps", hit("search", "Phone", "Search apps", "Chrome"))
        assertNull(hit("purple elephant", "Home", "Settings", "Profile"))
    }
    @Test fun `presses nothing that only looks a little alike`() {
        val page = arrayOf("Network & internet", "Connected devices", "Apps & notifications", "Battery", "Display", "Sound", "Storage", "Privacy", "Location", "Security", "Accounts", "Accessibility", "Google", "System")
        for (x in listOf("search", "the search", "settings", "camera", "back", "send", "play", "share", "wallpaper")) assertNull(hit(x, *page), x)
        assertEquals("Display", hit("display", *page)); assertEquals("Security", hit("security", *page)); assertEquals("Apps & notifications", hit("notifications", *page)); assertEquals("Sound", hit("sounds", *page)); assertEquals("Accessibility", hit("accessability", *page))
        assertEquals("Search settings", hit("search", "Search settings", *page)); assertEquals("Dark theme", hit("dark theme", "Display", "Dark theme")); assertEquals("Not now", hit("not now", "Allow", "Not now"))
    }
    @Test fun `another name for a button never throws anything away`() {
        assertNull(hit("cancel", "Discard", "Keep editing")); assertNull(hit("close", "Discard draft", "Send")); assertEquals("Not now", hit("close", "Discard", "Not now"))
    }
    @Test fun `reads the keys of a calculator`() {
        val keys = arrayOf("7", "8", "9", "divide", "multiply", "minus", "plus", "equals", "point", "AC")
        for ((a, b) in listOf("times" to "multiply", "divided by" to "divide", "subtract" to "minus", "plus" to "plus", "equal to" to "equals", "dot" to "point", "clear" to "AC")) assertEquals(b, hit(a, *keys), a)
    }
    @Test fun `finds buttons that only have an inner name`() {
        fun id(said: String, vararg ids: String) = Find.best(ids.map { Name("", it) }, said, Find.SURE)?.let { ids[it] }
        assertEquals("search button", id("search", "menu button", "search button", "profile image")); assertEquals("btn send", id("send", "btn send", "btn attach")); assertNull(id("camera", "btn send", "btn attach"))
    }
    @Test fun `knows an empty search when it sees one`() {
        for (t in listOf("No results for dark theme", "No results found", "Nothing found", "Your search did not match any documents.", "We couldn’t find any products", "Try different keywords", "0 results")) assertEquals(true, Pick.nothing(t), t)
        for (t in listOf("Results for dark theme", "About 1,200 results", "Notes", "Find anything", "No ads, no limits", "Dark theme")) assertEquals(false, Pick.nothing(t), t)
    }
    @Test fun `finds all of a kind`() {
        val l = listOf("(833) 201-1142", "(213) 555-0147", "(833) 395-6264", "Delete", "Mom, missed call", "Dad, missed call").map { Name(it) }
        assertEquals(listOf(0, 2), Find.all(l, "833")); assertEquals(listOf(0, 2), Find.all(l, "833s")); assertEquals(listOf(4, 5), Find.all(l, "missed calls")); assertEquals(emptyList(), Find.all(l, "banana"))
    }
}
