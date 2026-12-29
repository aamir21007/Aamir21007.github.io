package dolls.brain

import java.time.LocalDateTime

/**
 * Which app somebody may want next: the one they usually open at this time of day. It only knows what it has seen since
 * the day it was switched on, and all it keeps is the name of the app and the hour, on the phone.
 */
class Hunch(saved: String = "") {
    private class Use(val id: String, val hour: Int)
    private val uses = ArrayDeque<Use>()
    init { saved.split(';').forEach { u -> val h = u.substringAfterLast('@', "").toIntOrNull(); if (h != null && h in 0..23) uses += Use(u.substringBeforeLast('@'), h) } }

    fun saved() = uses.joinToString(";") { "${it.id}@${it.hour}" }
    fun opened(id: String, now: LocalDateTime) { if (id.isBlank() || ';' in id || uses.lastOrNull()?.id == id) return; uses += Use(id, now.hour); while (uses.size > KEEP) uses.removeFirst() }
    fun forget() = uses.clear()

    /** The best idea for [now], but none of [not]. Null if there is no app to speak of. */
    fun guess(apps: List<App>, now: LocalDateTime, not: Set<String> = emptySet()): App? {
        val here = apps.filter { it.id !in not }; if (here.isEmpty()) return null
        val points = HashMap<String, Float>()
        uses.forEachIndexed { i, u -> val away = kotlin.math.abs(u.hour - now.hour).let { minOf(it, 24 - it) }; points.merge(u.id, (if (away <= 1) 3f else if (away <= 3) 1.5f else 0.5f) * (0.4f + 0.6f * (i + 1) / uses.size), Float::plus) }
        here.filter { (points[it.id] ?: 0f) >= 2.5f }.maxByOrNull { points.getValue(it.id) }?.let { return it }
        // Nothing learned yet: what most people open at this hour.
        val usual = when (now.hour) { in 5..10 -> MORNING; in 11..16 -> NOON; in 17..21 -> EVENING; else -> NIGHT }
        return usual.firstNotNullOfOrNull { n -> here.firstOrNull { it.label.equals(n, true) } } ?: here.maxByOrNull { points[it.id] ?: 0f }?.takeIf { (points[it.id] ?: 0f) > 0f } ?: ANY.firstNotNullOfOrNull { n -> here.firstOrNull { it.label.equals(n, true) } }
    }

    companion object {
        private const val KEEP = 240
        private val MORNING = listOf("WhatsApp", "Gmail", "Google News", "Inshorts", "Calendar", "Chrome", "YouTube")
        private val NOON = listOf("WhatsApp", "YouTube", "Instagram", "Chrome", "Gmail")
        private val EVENING = listOf("YouTube", "Instagram", "WhatsApp", "JioHotstar", "Netflix", "Spotify")
        private val NIGHT = listOf("YouTube", "Spotify", "Instagram", "WhatsApp", "YouTube Music")
        private val ANY = listOf("Messages", "Phone", "Photos", "Camera", "Settings", "Clock", "Files", "Play Store")
        /** Short lines to ask with. {} is the app. */
        val LINES = listOf("Shall we fly to *{}?*", "Up for *{}?*| I’ll take us there!", "Rocket’s warm.| *{}* next?", "How about *{}?*", "I could zoom over to *{}.*| Yes?")
    }
}
