package dolls.brain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Times and stretches of time as people say them. */
object Times {
    private val units = HashMap<String, Int>().apply {
        for (u in listOf("second", "seconds", "sec", "secs", "s")) put(u, 1)
        for (u in listOf("minute", "minutes", "min", "mins", "m")) put(u, 60)
        for (u in listOf("hour", "hours", "hr", "hrs", "h")) put(u, 3600)
        for (u in listOf("day", "days")) put(u, 86400); for (u in listOf("week", "weeks")) put(u, 604800)
    }

    /** "an hour and a half", "90 seconds", "1 hour 20 minutes" → seconds. The whole text has to be a duration. */
    fun span(text: String): Int? {
        val w = text.replace(Regex("(\\d)([a-z])"), "$1 $2").split(' ').filter { it.isNotEmpty() }
        if (w.isEmpty()) return null
        var i = 0; var sum = 0.0; var last = 0
        while (i < w.size) {
            if (w[i] == "and" && i > 0) { i++; if (w.getOrNull(i) == "a" && w.getOrNull(i + 1) == "half" && last > 0) { sum += last / 2.0; i += 2; continue }; if (w.getOrNull(i) == "half" && last > 0) { sum += last / 2.0; i++; continue } }
            // "Ten minutes and …": there is more to come, and it is no time.
            if (i >= w.size) return null
            if (w[i] == "half" && w.getOrNull(i + 1) in setOf("a", "an")) { val u = units[w.getOrNull(i + 2)] ?: return null; sum += u / 2.0; last = u; i += 3; continue }
            if ((w[i] == "a" || w[i] == "an" || w[i] == "one") && units[w.getOrNull(i + 1)] != null) { last = units.getValue(w[i + 1]); sum += last; i += 2; continue }
            if ((w[i] == "a" || w[i] == "three") && w.getOrNull(i + 1).let { it == "quarter" || it == "quarters" }) { var j = i + 2; if (w.getOrNull(j) == "of") j++; if (w.getOrNull(j) in setOf("a", "an")) j++; val u = units[w.getOrNull(j)] ?: return null; sum += u * (if (w[i] == "a") 0.25 else 0.75); last = u; i = j + 1; continue }
            val (n, next) = Numbers.read(w, i) ?: return null
            val u = units[w.getOrNull(next)]
            if (u == null) { if (last == 3600 && next == w.size) { sum += n * 60; i = next; continue }; return null }
            sum += n * u; last = u; i = next + 1
        }
        return sum.toInt().takeIf { it in 1..31_536_000 }
    }

    fun show(seconds: Int): String {
        val parts = ArrayList<String>(); var s = seconds
        for ((n, u) in listOf("day" to 86400, "hour" to 3600, "minute" to 60, "second" to 1)) { val k = s / u; s %= u; if (k > 0) parts += "$k $n${if (k == 1) "" else "s"}" }
        return parts.take(2).joinToString(" ")
    }

    class Moment(val at: LocalDateTime, val days: Set<DayOfWeek> = emptySet(), val exact: Boolean = true)

    private val dayNames = DayOfWeek.entries.associateBy { it.name.lowercase() } + mapOf("mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY, "thu" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY, "fri" to DayOfWeek.FRIDAY, "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY)
    private val glue = setOf("at", "on", "around", "about", "by", "this", "for", "the", "in", "of", "oclock", "and", "sharp", "exactly", "next", "coming")

    /**
     * "tomorrow at 7:30", "half past six", "friday evening", "weekdays at 7". Everything in [text] has to make sense
     * as a time. [morning] settles "7" as 7 a.m., otherwise the next 7 o'clock wins.
     */
    fun moment(text: String, now: LocalDateTime, morning: Boolean = false): Moment? {
        text.removePrefix("in ").takeIf { it != text || text.startsWith("an ") || text.startsWith("a ") }?.let { t -> span(t.removeSuffix(" from now"))?.let { return Moment(now.plusSeconds(it.toLong())) } }
        if (text.endsWith(" from now")) span(text.removeSuffix(" from now"))?.let { return Moment(now.plusSeconds(it.toLong())) }
        val w = text.replace("p m", "pm").replace("a m", "am").replace(Regex("\\bo clock\\b"), "oclock").replace(Regex("(\\d)(am|pm)\\b"), "$1 $2").split(' ').filter { it.isNotEmpty() }
        if (w.isEmpty()) return null
        var i = 0; var date: LocalDate? = null; var time: LocalTime? = null; var half: String? = null; val days = LinkedHashSet<DayOfWeek>(); var everyday = false
        while (i < w.size) {
            val x = w[i]
            when {
                x == "today" -> date = now.toLocalDate()
                x == "tonight" -> { date = now.toLocalDate(); half = half ?: "pm" }
                x == "tomorrow" -> date = now.toLocalDate().plusDays(1)
                x == "day" && w.getOrNull(i + 1) == "after" && w.getOrNull(i + 2) == "tomorrow" -> { date = now.toLocalDate().plusDays(2); i += 2 }
                x == "every" && w.getOrNull(i + 1).let { it == "day" || it == "morning" || it == "evening" || it == "night" } -> { everyday = true; when (w[i + 1]) { "morning" -> half = "am"; "evening", "night" -> half = "pm" }; i++ }
                x == "daily" || x == "everyday" -> everyday = true
                x == "every" -> { if (w.getOrNull(i + 1)?.removeSuffix("s") !in dayNames && w.getOrNull(i + 1) !in setOf("weekday", "weekend")) return null; val d = dayNames[w[i + 1].removeSuffix("s")]; if (d != null) days += d else days += if (w[i + 1] == "weekday") WORK else REST; i++ }
                x == "weekdays" || x == "weekday" -> days += WORK
                x == "weekends" || x == "weekend" -> days += REST
                x.length > 4 && x.endsWith("s") && dayNames[x.dropLast(1)] != null && x !in dayNames -> days += dayNames.getValue(x.dropLast(1))
                x in dayNames -> if (days.isNotEmpty()) days += dayNames.getValue(x) else { var d = now.toLocalDate(); do d = d.plusDays(1) while (d.dayOfWeek != dayNames[x]); date = d }
                x == "noon" || x == "midday" -> { time = LocalTime.NOON; half = "" }
                x == "midnight" -> { time = LocalTime.MIDNIGHT; half = "" }
                x == "am" || x == "pm" -> half = x
                x == "morning" -> half = "am"
                x == "afternoon" || x == "evening" || x == "night" -> half = "pm"
                x == "half" && (w.getOrNull(i + 1) == "past" || time == null && w.getOrNull(i + 1).let { h -> h != null && hour(w, i + 1) != null }) -> { val at = if (w[i + 1] == "past") i + 2 else i + 1; val (h, n) = hour(w, at) ?: return null; time = LocalTime.of(h % 24, 30); i = n - 1 }
                x == "quarter" || x == "a" && w.getOrNull(i + 1) == "quarter" -> { val j = if (x == "a") i + 1 else i; val to = w.getOrNull(j + 1); val (h, n) = hour(w, j + 2) ?: return null; time = if (to == "to" || to == "till" || to == "before") LocalTime.of((h + 23) % 24, 45) else if (to == "past" || to == "after") LocalTime.of(h % 24, 15) else return null; i = n - 1 }
                time == null && x.contains(':') -> { val m = Regex("(\\d{1,2}):(\\d{2})").matchEntire(x) ?: return null; val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt(); if (h > 23 || mm > 59) return null; time = LocalTime.of(h, mm); if (h > 12 || h == 0) half = "" }
                time == null && hour(w, i) != null -> {
                    val (h, n) = hour(w, i)!!
                    val past = w.getOrNull(n).let { it == "past" || it == "minutes" && w.getOrNull(n + 1) == "past" }; val to = w.getOrNull(n) == "to" || w.getOrNull(n) == "minutes" && w.getOrNull(n + 1) == "to"
                    if (past || to) { val at = if (w[n] == "minutes") n + 2 else n + 1; val (hh, nn) = hour(w, at) ?: return null; time = if (past) LocalTime.of(hh % 24, h % 60) else LocalTime.of((hh + 23) % 24, (60 - h) % 60); i = nn - 1 }
                    else {
                        if (h >= 100) { val hh = h / 100; val mm = h % 100; if (hh > 23 || mm > 59) return null; time = LocalTime.of(hh, mm); if (hh > 12) half = ""; i = n - 1 }
                        else {
                            if (h > 23) return null
                            var mm = 0; var end = n
                            // "seven thirty", "six oh five"
                            var j = n; val oh = w.getOrNull(j) == "oh" || w.getOrNull(j) == "o"; if (oh) j++
                            Numbers.read(w, j)?.let { (v, nn) -> if (v == Math.rint(v) && v in 0.0..59.0 && (oh || v >= 10) && units[w.getOrNull(nn)] == null) { mm = v.toInt(); end = nn } }
                            time = LocalTime.of(h, mm); if (h > 12 || h == 0) half = ""; i = end - 1
                        }
                    }
                }
                x in glue -> {}
                else -> return null
            }
            i++
        }
        if (everyday) days += DayOfWeek.entries
        val exact = time != null
        var t = time ?: when (half) { "am" -> LocalTime.of(9, 0); "pm" -> if (w.any { it == "afternoon" }) LocalTime.of(15, 0) else LocalTime.of(19, 0); else -> if (date != null || days.isNotEmpty()) LocalTime.of(9, 0) else return null }
        if (time != null) when {
            half == "pm" && t.hour < 12 -> t = t.plusHours(12)
            half == "am" && t.hour == 12 -> t = t.minusHours(12)
            half == null && t.hour in 1..12 -> {
                val early = LocalTime.of(t.hour % 12, t.minute); val late = early.plusHours(12)
                t = if (morning && early.hour in 3..11) early
                else if (date != null && date != now.toLocalDate() || days.isNotEmpty()) (if (early.hour in 6..11) early else if (early.hour == 0) late else late)
                else { val a = next(now, early); val b = next(now, late); if (a.isBefore(b)) early else late }
            }
        }
        var at = (date ?: now.toLocalDate()).atTime(t)
        if (days.isNotEmpty()) { var d = now.toLocalDate(); while (d.dayOfWeek !in days || !d.atTime(t).isAfter(now)) d = d.plusDays(1); at = d.atTime(t) }
        else if (!at.isAfter(now)) at = if (date == null) at.plusDays(1) else if (half == null && at.plusHours(12).isAfter(now) && at.hour < 12) at.plusHours(12) else if (date == now.toLocalDate()) at.plusDays(1) else at
        return Moment(at, days, exact)
    }

    private fun next(now: LocalDateTime, t: LocalTime): LocalDateTime { val d = now.toLocalDate().atTime(t); return if (d.isAfter(now)) d else d.plusDays(1) }
    private fun hour(w: List<String>, i: Int): Pair<Int, Int>? {
        // Only one or two digits belong to the hour itself, so "seven thirty" is not thirty-seven.
        val x = w.getOrNull(i) ?: return null
        if (x == "a" || x == "an" || x == "half" || x == "couple" || x == "dozen" || x == "o" || x == "oh") return null
        x.toIntOrNull()?.let { return if (it in 0..2359) it to i + 1 else null }
        val r = Numbers.read(listOf(x), 0) ?: return null
        val tens = r.first.toInt()
        if (tens >= 20 && tens % 10 == 0) Numbers.read(w.subList(0, minOf(w.size, i + 2)), i)?.let { if (it.first in 21.0..59.0) return it.first.toInt() to it.second }
        return tens to i + 1
    }

    private val WORK = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    private val REST = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private operator fun LinkedHashSet<DayOfWeek>.plusAssign(l: List<DayOfWeek>) { addAll(l) }

    private fun two(n: Int) = n.toString().padStart(2, '0')
    fun clock(t: LocalTime, h24: Boolean = false): String = if (h24) two(t.hour) + ":" + two(t.minute) else "${(t.hour + 11) % 12 + 1}:${two(t.minute)} ${if (t.hour < 12) "AM" else "PM"}"
    /** "every day", "on weekdays", "every Monday and Friday". */
    fun days(d: Set<DayOfWeek>): String = when { d.size == 7 -> "every day"; d == WORK.toSet() -> "on weekdays"; d == REST.toSet() -> "at the weekend"; else -> d.sorted().map { x -> x.name.lowercase().replaceFirstChar { it.uppercase() } }.let { n -> "every " + if (n.size == 1) n[0] else n.dropLast(1).joinToString(", ") + " and " + n.last() } }
    fun day(d: LocalDate, now: LocalDate): String = when (Duration.between(now.atStartOfDay(), d.atStartOfDay()).toDays()) { 0L -> "today"; 1L -> "tomorrow"; in 2L..6L -> d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }; else -> "${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar { it.uppercase() }}" }
}
