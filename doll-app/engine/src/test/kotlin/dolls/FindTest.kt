package dolls

import dolls.brain.Find
import dolls.brain.Find.Name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FindTest {
    private fun hit(said: String, vararg labels: String) = Find.best(labels.map { Name(it) }, said, 0.66f)?.let { labels[it] }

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
    @Test fun `finds all of a kind`() {
        val l = listOf("(833) 201-1142", "(213) 555-0147", "(833) 395-6264", "Delete", "Mom, missed call", "Dad, missed call").map { Name(it) }
        assertEquals(listOf(0, 2), Find.all(l, "833")); assertEquals(listOf(0, 2), Find.all(l, "833s")); assertEquals(listOf(4, 5), Find.all(l, "missed calls")); assertEquals(emptyList(), Find.all(l, "banana"))
    }
}
