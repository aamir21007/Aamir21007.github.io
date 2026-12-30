package io.github.aamir21007.dolls.core

import dolls.brain.Times
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Something found out. [say] is written for a bubble, with [dolls.talk.Marks]; [lines] are for a sheet of paper. */
class Found(val say: String, val source: String = "", val link: String = "", val title: String = "", val lines: List<String> = emptyList(), val links: List<String> = emptyList(), /** The town the weather is for, if it was only a guess. */ val guessed: String = "")

/**
 * Finds things out without an account anywhere: weather, money, news, words, and whatever an encyclopedia knows.
 * [get] fetches a page and gives back its text, or null if the other side did not answer properly.
 */
class Finder(private val get: suspend (String) -> String?, private val here: Here) {
    /** What the phone knows about where it is. */
    interface Here { /** Set by hand; empty if not. */ val town: String; /** Guessed from the clock, "Karachi". */ val guess: String; /** Two letters. */ val land: String; val now: LocalDateTime; val zone: ZoneId get() = ZoneId.systemDefault(); /** 17:30 or 5:30 PM. */ val h24: Boolean get() = true }

    private suspend fun json(url: String): JSONObject? = get(url)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** An answer, or null when this is something for a real search. */
    suspend fun find(question: String): Found? { val q = question.trim().trimEnd('?', '.', '!').replace('’', '\''); return live(q) ?: words(q) ?: far(q, false) ?: fact(q) ?: far(q, true) ?: wiki(q) }

    /** Only what changes by the hour, where an encyclopedia or an AI could not know. */
    suspend fun live(question: String): Found? { val q = " " + question.lowercase(Locale.ENGLISH).trim().trimEnd('?', '.', '!').replace('’', '\'') + " "; return money(q) ?: clock(q) ?: weather(q) ?: news(q) }

    // ---- Weather -------------------------------------------------------------------------------------

    private suspend fun weather(q: String): Found? {
        val sun = SUN.containsMatchIn(q); if (!sun && !WEATHER.containsMatchIn(q)) return null
        val asked = PLACE.find(q)?.groupValues?.get(1)?.replace(WHEN, " ")?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val name = asked.ifEmpty { here.town.ifEmpty { here.guess } }; if (name.isEmpty()) return null
        val p = place(name) ?: return if (asked.isEmpty()) null else Found("I can't find *${neat(asked)}*| on the map.")
        val f = here.land in setOf("US", "LR", "BS", "BZ", "KY", "PW", "FM", "MH"); val unit = if (f) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else ""
        val o = json("https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset&timezone=auto&forecast_days=8$unit") ?: return null
        val c = o.optJSONObject("current") ?: return null; val d = o.optJSONObject("daily") ?: return null; val days = d.optJSONArray("time") ?: return null; if (days.length() == 0) return null
        val first = LocalDate.parse(days.getString(0)); val want = day(q, first); val i = java.time.temporal.ChronoUnit.DAYS.between(first, want).toInt()
        val link = "https://open-meteo.com/"; val src = "Open-Meteo.com"; val guessed = if (asked.isEmpty() && here.town.isEmpty()) p.name else ""
        if (i !in 0 until days.length()) return Found("I can only see *a week* ahead.| Ask me again closer to it!", src, link)
        fun deg(k: String, at: Int = i) = "${d.getJSONArray(k).optDouble(at).roundToInt()}°"
        val sky = sky(d.getJSONArray("weather_code").optInt(i)); val wet = d.optJSONArray("precipitation_probability_max")?.optInt(i, 0) ?: 0
        val whenever = when (i) { 0 -> if (" tonight " in q) "Tonight" else "Today"; 1 -> "Tomorrow"; else -> want.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() } }
        if (sun) { val up = Regex("rise|dawn|sun ?up").containsMatchIn(q); val at = d.optJSONArray(if (up) "sunrise" else "sunset")?.optString(i).orEmpty().substringAfter('T').let { s -> runCatching { Times.clock(LocalTime.parse(s), here.h24) }.getOrDefault(s) }; return if (at.isEmpty()) null else Found("The sun ${if (up) "comes up" else "goes down"} at *$at*| ${if (i == 0) "today" else if (i == 1) "tomorrow" else "on $whenever"} in ${p.name}.", src, link, guessed = guessed) }
        val rainy = wet >= 45 || sky.wet; val umbrella = Regex("rain|umbrella|wet|dry|raincoat").containsMatchIn(q)
        val odds = if (wet >= 20 && !sky.white) "| $wet% chance of rain." else ""
        return Found(when {
            umbrella -> (if (rainy) "*Yes,*| take an umbrella! " else "*No umbrella* needed.| ") + "$whenever in ${p.name}: ${sky.words}, up to ${deg("temperature_2m_max")}.$odds"
            i == 0 && " tonight " !in q -> { val now = sky(c.optInt("weather_code")); val t = c.optDouble("temperature_2m").roundToInt(); val feels = c.optDouble("apparent_temperature", t.toDouble()).roundToInt(); "*$t°* and ${now.words} in ${p.name}${if (abs(feels - t) >= 3) ", feels like $feels°" else ""}.| Today ${deg("temperature_2m_min")} to ${deg("temperature_2m_max")}.$odds" }
            i == 0 -> "Tonight in ${p.name}: down to *${deg("temperature_2m_min")}*.$odds"
            else -> "$whenever in ${p.name}: *${sky.words}*,| ${deg("temperature_2m_min")} to ${deg("temperature_2m_max")}.$odds"
        }, src, link, guessed = guessed)
    }

    private class Spot(val name: String, val lat: Double, val lon: Double, val zone: String)
    /** [exact]: only if the whole name is known, and not a part of it. */
    private suspend fun place(name: String, exact: Boolean = false): Spot? {
        val a = json("https://geocoding-api.open-meteo.com/v1/search?name=${Net.enc(name)}&count=6&language=en&format=json")?.optJSONArray("results") ?: return if (exact || ',' in name || ' ' !in name) null else place(name.substringBeforeLast(' '))
        val all = (0 until a.length()).map { a.getJSONObject(it) }
        // Of several towns with one name, the big one, unless a smaller one is close to home.
        val o = all.maxByOrNull { it.optDouble("population", 0.0) * (if (it.optString("country_code") == here.land) 8 else 1) + (if (it === all[0]) 1 else 0) } ?: return null
        return Spot(o.optString("name", neat(name)), o.optDouble("latitude"), o.optDouble("longitude"), o.optString("timezone"))
    }

    /** What the clocks say somewhere else. */
    private suspend fun clock(q: String): Found? {
        val asked = CLOCK.matchEntire(q)?.groupValues?.get(1)?.trim()?.removePrefix("the ") ?: return null; val p = place(asked, true) ?: return null
        val zone = runCatching { ZoneId.of(p.zone) }.getOrNull() ?: return null; val at = here.now.atZone(here.zone); val there = at.withZoneSameInstant(zone); val ahead = (there.offset.totalSeconds - at.offset.totalSeconds) / 60
        val gap = abs(ahead).let { m -> listOfNotNull((m / 60).takeIf { it > 0 }?.let { if (it == 1) "1 hour" else "$it hours" }, (m % 60).takeIf { it > 0 }?.let { "$it minutes" }).joinToString(" and ") }
        val day = if (there.toLocalDate() > at.toLocalDate()) " tomorrow" else if (there.toLocalDate() < at.toLocalDate()) " yesterday" else ""
        return Found("In ${p.name} it is *${Times.clock(there.toLocalTime(), here.h24)}*$day,| ${if (ahead == 0) "the same as here" else "$gap ${if (ahead > 0) "ahead of" else "behind"} you"}.")
    }

    /** From one place to another in a straight line. [home]: only one place was named, so it is measured from here. */
    private suspend fun far(question: String, home: Boolean): Found? {
        val q = question.lowercase(Locale.ENGLISH).replace("what's ", "what is ").trim(); val m = (if (home) FAR else BETWEEN).firstNotNullOfOrNull { it.matchEntire(q) } ?: return null; if (m.groupValues.drop(1).any { SKY.matches(it.trim()) }) return null
        val a = place(m.groupValues[1].trim().removePrefix("the "), true) ?: return null; val near = m.groupValues.getOrNull(2)?.trim()?.removePrefix("the ").orEmpty()
        val b = place(if (near.isEmpty() || near in setOf("here", "me", "us", "my place", "my home", "home")) here.town.ifEmpty { here.guess }.ifEmpty { return null } else near, true) ?: return null
        val dy = Math.toRadians(b.lat - a.lat); val dx = Math.toRadians(b.lon - a.lon); val h = sin(dy / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dx / 2).pow(2); val km = 12742 * asin(sqrt(h)); if (km < 1) return null
        val step = if (km < 100) 1 else 10; fun round(v: Double) = figure(Math.rint(v / step) * step)
        return Found("${a.name} is about *${round(km)} kilometres* (${round(km / 1.609344)} miles) from ${b.name}| in a straight line. The way there is longer.")
    }

    private fun day(q: String, today: LocalDate): LocalDate {
        if ("day after tomorrow" in q) return today.plusDays(2); if (" tomorrow" in q) return today.plusDays(1)
        if ("weekend" in q) return if (today.dayOfWeek == DayOfWeek.SUNDAY) today else today.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
        for (d in DayOfWeek.values()) if (d.name.lowercase() in q) return today.with(java.time.temporal.TemporalAdjusters.nextOrSame(d))
        return today
    }

    private class Sky(val words: String, val wet: Boolean = false, val white: Boolean = false)
    private fun sky(code: Int) = when (code) {
        0 -> Sky("clear"); 1 -> Sky("mostly clear"); 2 -> Sky("partly cloudy"); 3 -> Sky("cloudy"); 45, 48 -> Sky("foggy"); in 51..57 -> Sky("drizzly", true); 61, 80 -> Sky("light rain", true); 63, 81 -> Sky("rainy", true); 65, 82 -> Sky("heavy rain", true); 66, 67 -> Sky("freezing rain", true)
        71, 85 -> Sky("a little snow", white = true); in 73..77, 86 -> Sky("snow", white = true); in 95..99 -> Sky("thunderstorms", true); else -> Sky("changeable")
    }

    // ---- Money ---------------------------------------------------------------------------------------

    private suspend fun money(q: String): Found? {
        val seen = ArrayList<Pair<IntRange, String>>()
        for (m in COINS.findAll(q)) coin(m.groupValues[1])?.let { seen += m.range to it }
        if (seen.isEmpty()) return null
        val n = NUMBER.findAll(q).firstOrNull(); val rate = Regex("rate|exchange|convert|worth|how much|how many| in | to | into |what's|what is").containsMatchIn(q)
        val local = MONEY[here.land] ?: "USD"; val codes = seen.map { it.second }.distinct()
        if (codes.size == 1 && (n == null && !Regex("rate|exchange").containsMatchIn(q) || codes[0] == local && local == "USD") || !rate) return null
        val much = n?.let { sum(it) } ?: 1.0
        // The amount belongs to the currency right next to it; the other one is what it should become.
        val from = if (n == null) codes[0] else seen.minByOrNull { (r, _) -> if (r.first >= n.range.last) r.first - n.range.last else n.range.first - r.last + 1 }!!.second
        val to = codes.firstOrNull { it != from } ?: if (from != local) local else "USD"
        val o = json("https://open.er-api.com/v6/latest/USD")?.optJSONObject("rates") ?: return null; val a = o.optDouble(from, 0.0); val b = o.optDouble(to, 0.0); if (a <= 0 || b <= 0) return null
        return Found("${figure(much)} ${title(from, much)} ${if (much == 1.0) "is" else "are"} about| *${figure(much / a * b)} ${title(to, 2.0)}*.", "ExchangeRate-API", "https://www.exchangerate-api.com")
    }
    private fun sum(m: MatchResult): Double { val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: 1.0; return v * when (m.groupValues[2]) { "k", "thousand" -> 1e3; "lakh", "lac", "lakhs" -> 1e5; "million", "m" -> 1e6; "crore", "crores" -> 1e7; "billion" -> 1e9; else -> 1.0 } }
    private fun figure(v: Double): String = if (v >= 100 || v == Math.rint(v)) String.format(Locale.ENGLISH, "%,.0f", v) else if (v >= 1) String.format(Locale.ENGLISH, "%.2f", v) else String.format(Locale.ENGLISH, "%.4f", v).trimEnd('0')
    private fun coin(word: String): String? { val w = word.trim(); return if (w in RUPEES) (if (here.land in setOf("PK", "LK", "NP", "MU")) MONEY.getValue(here.land) else "INR") else if (w == "riyal" || w == "riyals" || w == "rial") (if (here.land == "QA") "QAR" else if (here.land == "OM") "OMR" else "SAR") else NAMES[w] ?: w.uppercase().takeIf { it in TITLES } }
    private fun title(code: String, n: Double) = (TITLES[code] ?: code).let { if (n == 1.0) it.removeSuffix("s").let { s -> if (s.endsWith("ee") || s == code) s else s } else it }

    // ---- News ----------------------------------------------------------------------------------------

    private suspend fun news(q: String): Found? {
        if (!NEWS.containsMatchIn(q)) return null
        val about = Regex(" (?:news|headlines|latest|happening) (?:about|on|from|in|with|of) (.+)").find(q)?.groupValues?.get(1)?.replace(WHEN, " ")?.replace(Regex("\\b(the|today|right now|world)\\b"), " ")?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val land = here.land.ifEmpty { "US" }; val end = "hl=en-$land&gl=$land&ceid=$land:en"
        val x = get(if (about.isEmpty()) "https://news.google.com/rss?$end" else "https://news.google.com/rss/search?q=${Net.enc(about)}&$end") ?: get("https://feeds.bbci.co.uk/news/world/rss.xml") ?: return null
        fun part(of: String, n: String) = Regex("<$n[^>]*>(.*?)</$n>", RegexOption.DOT_MATCHES_ALL).find(of)?.groupValues?.get(1)?.let(::clean).orEmpty()
        val items = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(x).take(5).map { m -> part(m.groupValues[1], "title") to part(m.groupValues[1], "link") }.filter { it.first.isNotEmpty() }.toList()
        if (items.isEmpty()) return null
        return Found("Here's what's going on.", if ("news.google" in items[0].second) "Google News" else "BBC News", items[0].second, if (about.isEmpty()) "In the news" else "News: ${neat(about)}", items.map { it.first }, items.map { it.second })
    }

    // ---- Words ---------------------------------------------------------------------------------------

    private suspend fun words(question: String): Found? {
        val q = question.lowercase(Locale.ENGLISH)
        TRANSLATE.firstNotNullOfOrNull { it.find(question) }?.let { m ->
            val what = m.groupValues[1].trim().trim('"', '“', '”', '\''); val into = m.groupValues[2].trim().lowercase(); val code = TONGUES[into] ?: return null; if (what.isEmpty()) return null
            val r = json("https://api.mymemory.translated.net/get?q=${Net.enc(what.take(400))}&langpair=en%7C$code") ?: return null; val t = r.optJSONObject("responseData")?.optString("translatedText").orEmpty(); if (t.isBlank() || t == "null" || r.optString("responseStatus", "200") != "200") return null
            return Found("In ${neat(into)}: *${plain(clean(t))}*", "MyMemory", "https://mymemory.translated.net/")
        }
        val w = MEANS.firstNotNullOfOrNull { it.matchEntire(q) }?.groupValues?.get(1)?.trim()?.removePrefix("the word ")?.trim('"', '“', '”') ?: return null; if (w.isEmpty() || w.count { it == ' ' } > 2) return null
        val a = json("https://en.wiktionary.org/api/rest_v1/page/definition/${Net.enc(w.replace(' ', '_'))}?redirect=true")?.optJSONArray("en") ?: return null
        for (i in 0 until a.length()) { val e = a.getJSONObject(i); val d = e.optJSONArray("definitions") ?: continue; for (k in 0 until d.length()) { val t = plain(clean(d.getJSONObject(k).optString("definition"))); if (t.length > 3) return Found("*${neat(w)}* (${e.optString("partOfSpeech").lowercase()}):| ${short(t, 170)}", "Wiktionary", "https://en.wiktionary.org/wiki/${Net.enc(w.replace(' ', '_'))}") } }
        return null
    }

    // ---- Facts with one short answer -----------------------------------------------------------------

    /** What a statement says: another entry, a number with its unit, a date, or plain letters. */
    private class Bit(val item: String, val number: Double, val unit: String, val year: Long, val day: LocalDate?, val sharp: Int, val letters: String, val asOf: String)

    /** Capitals, inventors, heights, birthdays: Wikidata keeps those as single values, so nothing has to be guessed from a text. */
    private suspend fun fact(question: String): Found? {
        val q = question.lowercase(Locale.ENGLISH).replace(Regex("[?!.,\"“”]"), " ").replace("what's ", "what is ").replace("who's ", "who is ").replace("when's ", "when is ").replace(Regex("\\s+"), " ").trim().replace(Regex("^(?:(?:please|hey|so|and|can you|could you|do you know|tell me|i want to know|find out|look up) )+"), "")
        for (a in ASKS) {
            val asked = a.how.matchEntire(q)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.trim() ?: continue; val word = asked.substringBefore(' ')
            if (word in OURS || asked.length > 60) return null
            val name = if (word in ARTICLES) asked.substringAfter(' ', "") else asked; if (name.isEmpty()) return null
            val found = json("$DATA?action=wbsearchentities&search=${Net.enc(name)}&language=en&uselang=en&type=item&limit=4&format=json")?.optJSONArray("search") ?: return null
            for (i in 0 until minOf(found.length(), 3)) {
                val e = found.optJSONObject(i) ?: continue; val id = e.optString("id"); if (id.isEmpty()) continue
                for (p in a.props) {
                    val bits = bits(id, p); if (bits.isEmpty()) continue
                    val label = e.optString("label").ifEmpty { neat(name) }; val x = if (word == "a" || word == "an") "$word $label" else if (word == "the" || THE.containsMatchIn(label)) "the ${label.removePrefix("The ")}" else label
                    val say = a.tell(this, x, p, bits, id) ?: continue
                    return Found(say.replaceFirstChar { it.uppercase() }, "Wikidata", "https://www.wikidata.org/wiki/Special:GoToLinkedPage/enwiki/$id")
                }
            }
            return null
        }
        return null
    }

    /** What [id] has to say about [prop]: only what holds today, the preferred ones if there are any, the newest first. */
    private suspend fun bits(id: String, prop: String): List<Bit> {
        val all = json("$DATA?action=wbgetclaims&entity=$id&property=$prop&format=json")?.optJSONObject("claims")?.optJSONArray(prop) ?: return emptyList()
        val good = (0 until all.length()).mapNotNull { all.optJSONObject(it) }.filter { it.optString("rank") != "deprecated" && it.optJSONObject("mainsnak")?.optString("snaktype") == "value" }
        val now = good.filter { it.optJSONObject("qualifiers")?.has("P582") != true }.ifEmpty { good }; val best = now.filter { it.optString("rank") == "preferred" }.ifEmpty { now }
        return best.mapNotNull { s ->
            val d = s.optJSONObject("mainsnak")?.optJSONObject("datavalue") ?: return@mapNotNull null; val v = d.optJSONObject("value"); val time = v?.optString("time").orEmpty()
            val asOf = s.optJSONObject("qualifiers")?.optJSONArray("P585")?.optJSONObject(0)?.optJSONObject("datavalue")?.optJSONObject("value")?.optString("time").orEmpty().trimStart('+').substringBefore('-')
            val m = Regex("([+-])(\\d+)-(\\d\\d)-(\\d\\d)").find(time); val year = (m?.groupValues?.get(2)?.toLongOrNull() ?: 0L) * (if (m?.groupValues?.get(1) == "-") -1 else 1); val sharp = v?.optInt("precision") ?: 0
            val day = if (m != null && year in 1..9999 && sharp >= 11) runCatching { LocalDate.of(year.toInt(), m.groupValues[3].toInt(), m.groupValues[4].toInt()) }.getOrNull() else null
            Bit(v?.optString("id").orEmpty(), v?.optString("amount")?.toDoubleOrNull() ?: Double.NaN, v?.optString("unit").orEmpty().substringAfterLast('/'), year, day, sharp, if (v == null) d.optString("value") else "", asOf)
        }.sortedByDescending { it.asOf.toIntOrNull() ?: 0 }
    }
    private suspend fun names(bits: List<Bit>): String? {
        val ids = bits.map { it.item }.filter { it.isNotEmpty() }.distinct().take(3); if (ids.isEmpty()) return null
        val o = json("$DATA?action=wbgetentities&ids=${ids.joinToString("%7C")}&props=labels&languages=en&languagefallback=1&format=json")?.optJSONObject("entities") ?: return null
        val n = ids.mapNotNull { id -> o.optJSONObject(id)?.optJSONObject("labels")?.optJSONObject("en")?.optString("value")?.takeIf { it.isNotBlank() }?.let { "*${plain(it)}*" } }
        return if (n.isEmpty()) null else if (n.size == 1) n[0] else n.dropLast(1).joinToString(", ") + " and " + n.last()
    }
    /** A number the way people say it. Lengths come in both measures. */
    private fun amount(b: Bit): String? {
        if (b.number.isNaN()) return null; val v = b.number
        return when (b.unit) {
            "Q11573", "Q174728", "Q3710", "Q218593" -> { val m = when (b.unit) { "Q174728" -> v / 100; "Q3710" -> v * 0.3048; "Q218593" -> v * 0.0254; else -> v }; val inches = m / 0.0254; if (m < 0.3) "*${figure(m * 100)} centimetres*" else if (m < 3) "*${figure(m)} metres* (${(inches.roundToInt() / 12)} ft ${inches.roundToInt() % 12})" else "*${figure(if (m >= 30) Math.rint(m) else m)} metres* (${figure(Math.rint(m / 0.3048))} ft)" }
            "Q828224" -> "*${figure(v)} kilometres* (${figure(Math.rint(v / 1.609344))} miles)"; "Q253276" -> "*${figure(v)} miles* (${figure(Math.rint(v * 1.609344))} km)"
            "Q712226" -> "*${figure(v)} square kilometres*"; "Q232291" -> "*${figure(v)} square miles*"; "Q35852" -> "*${figure(v)} hectares*"; "Q25343" -> "*${figure(v)} square metres*"; "Q81292" -> "*${figure(v)} acres*"
            "Q11570" -> "*${figure(v)} kilograms*"; "Q41803" -> "*${figure(v)} grams*"; "Q191118" -> "*${figure(v)} tonnes*"; "Q100995" -> "*${figure(v)} pounds*"
            "Q180154" -> "*${figure(v)} kilometres an hour*"; "Q211256" -> "*${figure(v)} miles an hour*"; "Q182429" -> "*${figure(v)} metres a second*"; "Q531" -> "*${figure(v)} light-years*"; "Q1811" -> "*${figure(v * 149.597870700)} million kilometres*"
            "Q25267" -> "*${figure(v)} °C* (${figure(Math.rint(v * 1.8 + 32))} °F)"; "Q42289" -> "*${figure(v)} °F* (${figure(Math.rint((v - 32) / 1.8))} °C)"; "Q11579" -> "*${figure(Math.rint(v - 273.15))} °C* (${figure(v)} kelvin)"; else -> null
        }
    }
    private fun crowd(v: Double) = if (v >= 1e9) figure(Math.rint(v / 1e7) / 100) + " billion" else if (v >= 1e6) String.format(Locale.ENGLISH, "%.1f", v / 1e6).removeSuffix(".0") + " million" else String.format(Locale.ENGLISH, "%,.0f", v)
    /** "on 5 February 1985", "in 1889", "in the 7th century BC". */
    private fun date(b: Bit): String? {
        val y = abs(b.year); val bc = if (b.year < 0) " BC" else ""; if (y == 0L) return null
        return b.day?.let { "on *${it.dayOfMonth} ${it.month.name.lowercase().replaceFirstChar { c -> c.uppercase() }} ${it.year}*" } ?: when { b.sharp >= 9 -> "in *$y$bc*"; b.sharp == 8 -> "in the *${y / 10 * 10}s$bc*"; b.sharp == 7 -> { val c = (y + 99) / 100; "in the *$c${if (c % 100 in 11..13) "th" else when (c % 10) { 1L -> "st"; 2L -> "nd"; 3L -> "rd"; else -> "th" }} century$bc*" }; y >= 1_000_000 -> "*${ages(y)} years ago*"; else -> null }
    }
    private fun ages(y: Long) = if (y >= 1_000_000_000) String.format(Locale.ENGLISH, "%.1f billion", y / 1e9) else String.format(Locale.ENGLISH, "%,.0f million", y / 1e6)
    private suspend fun age(x: String, prop: String, b: Bit, id: String): String? {
        if (b.year <= -1_000_000) return "$x is about *${ages(-b.year)} years* old."
        val at = date(b) ?: return null; val today = here.now.toLocalDate(); val born = b.day; val years = if (born != null) java.time.Period.between(born, today).years.toLong() else today.year - b.year
        if (prop != "P569") return if (b.sharp >= 9) "$x dates from *${abs(b.year)}${if (b.year < 0) " BC" else ""}*:| about $years years ago." else "$x began $at."
        val end = bits(id, "P570").firstOrNull(); if (end != null) return "$x was born $at| and died ${date(end) ?: "long ago"}."
        return if (years > 120) "$x was born $at." else "$x is ${if (born == null) "about " else ""}*$years*,| born ${at.replace("*", "")}."
    }

    /** A kind of question, where the answer is kept, and how to say it. */
    private class Ask(how: String, vararg val props: String, val tell: suspend Finder.(x: String, prop: String, bits: List<Bit>, id: String) -> String?) { val how = Regex(how) }

    // ---- Everything else -----------------------------------------------------------------------------

    private suspend fun wiki(question: String): Found? {
        val q = " " + question.lowercase(Locale.ENGLISH).replace(Regex("[?!.,\"“”]"), " ").replace("'s ", " ").replace(Regex("\\s+"), " ").trim() + " "
        if (FRESH.containsMatchIn(q)) return null
        val key = q.trim().split(' ').filter { it !in SMALL && it.length > 1 }; if (key.isEmpty()) return null
        val hint = HINTS.firstOrNull { it.asks.containsMatchIn(q) }; val about = key.filter { hint == null || it !in hint.drop }.ifEmpty { key }
        val o = json("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&generator=search&gsrsearch=${Net.enc(about.joinToString(" "))}&gsrlimit=5&prop=extracts%7Cinfo&exintro=1&explaintext=1&exlimit=max&inprop=url") ?: return null
        val a = o.optJSONObject("query")?.optJSONArray("pages") ?: return null; val pages = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("extract").length > 40 && "may refer to" !in it.optString("extract") }.sortedBy { it.optInt("index", 99) }; if (pages.isEmpty()) return null
        var best = ""; var from = pages[0]; var top = Float.NEGATIVE_INFINITY; val stems = about.map(::stem); val named = pages.firstOrNull { p -> val t = p.optString("title").lowercase(); about.joinToString(" ").let { it == t || t.startsWith("$it (") } }
        for ((rank, p) in pages.withIndex()) {
            val name = p.optString("title").lowercase(); val hits = stems.count { it in name } / stems.size.toFloat(); val s = sentences(p.optString("extract"))
            for ((n, x) in s.withIndex().take(14)) {
                val l = x.lowercase(); var v = stems.count { it in l } / stems.size.toFloat() + hits * 1.1f - rank * 0.13f - n * (if (hint == null) 0.16f else 0.035f) + (if (p === named) 0.8f else 0f)
                if (hint != null) v += (if (hint.wants.containsMatchIn(l)) 0.9f else 0f)
                if (x.length > 330) v -= 0.3f; if (v > top) { top = v; best = x; from = p }
            }
        }
        // Too little in common: better a proper search than a confident wrong answer.
        val whole = (best + " " + from.optString("title")).lowercase(); val sure = stems.count { it in whole } / stems.size.toFloat(); if (sure < (if (stems.size <= 2) 0.99f else 0.6f)) return null
        if (hint != null && !hint.wants.containsMatchIn(best.lowercase())) return null
        val text = plain(best.replace(Regex("\\s*\\([^()]*(?:\\([^()]*\\)[^()]*)*\\)"), "").replace(Regex("\\s+"), " ").replace(" ,", ",").trim())
        return Found(short(text, 230), "Wikipedia", from.optString("canonicalurl").ifEmpty { from.optString("fullurl") })
    }

    /** The kind of thing a question asks for, and how a sentence looks that has it. */
    private class Hint(asks: String, wants: String, vararg val drop: String) { val asks = Regex(asks); val wants = Regex(wants) }

    companion object {
        private val WEATHER = Regex("\\b(weather|forecast|temperature|umbrella|raincoat|rain|raining|rainy|snow|snowing|sunny|windy|foggy|storm|degrees outside)\\b|\\bhow (hot|cold|warm)\\b(?! is (the|a) (sun|moon|core|surface|lava|star))")
        private val SUN = Regex("\\b(sunset|sunrise|sun (go(es)?|come?s?|set|rise|up|down)|does it get (dark|light))\\b")
        private const val DAYS = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
        private val WHEN = Regex("\\b(today|tonight|tomorrow|day after|right now|now|currently|at the moment|this (morning|afternoon|evening|week|weekend)|next week|on the weekend|weekend|(on |this |next )?($DAYS)|morning|evening|later|please|like|be|will it|is it|going to)\\b")
        private val PLACE = Regex(" (?:in|for|at|near|over|around) (?!the (?:morning|evening|afternoon|weekend|week)|a (?:while|bit|few))(?:the )?([\\p{L}][\\p{L} ,.'-]*?)\\s*$")
        private val NEWS = Regex("\\b(news|headlines|happening in the world|going on in the world)\\b|\\bwhat's happening (in|with)\\b|\\blatest (on|about|from)\\b")
        /** Nothing an encyclopedia could know in time. */
        private val FRESH = Regex(" (price of|cost of|stock|score|who won|won the|match|fixture|result|open now|opening hours|near me|nearby|showtimes|today|tonight|yesterday|this week|latest|cheapest|best|recipe|lyrics|how do i|how to|should i|buy) ")
        private val NUMBER = Regex("(?<![\\w.])(\\d[\\d,]*(?:\\.\\d+)?)\\s*(k|thousand|lakhs?|lac|million|m|crores?|billion)?(?![\\d])")

        private val MONEY = mapOf("US" to "USD", "GB" to "GBP", "IN" to "INR", "PK" to "PKR", "BD" to "BDT", "LK" to "LKR", "NP" to "NPR", "AE" to "AED", "SA" to "SAR", "QA" to "QAR", "OM" to "OMR", "KW" to "KWD", "BH" to "BHD", "CA" to "CAD", "AU" to "AUD", "NZ" to "NZD", "SG" to "SGD", "MY" to "MYR", "ID" to "IDR", "PH" to "PHP", "TH" to "THB", "VN" to "VND", "JP" to "JPY", "CN" to "CNY", "HK" to "HKD", "KR" to "KRW", "TR" to "TRY", "EG" to "EGP", "NG" to "NGN", "KE" to "KES", "GH" to "GHS", "ZA" to "ZAR", "BR" to "BRL", "MX" to "MXN", "CH" to "CHF", "SE" to "SEK", "NO" to "NOK", "DK" to "DKK", "PL" to "PLN", "RU" to "RUB", "MU" to "MUR") + listOf("DE", "FR", "IT", "ES", "NL", "BE", "AT", "IE", "PT", "FI", "GR", "LU", "SK", "SI", "EE", "LV", "LT", "HR", "CY", "MT").associateWith { "EUR" }
        private val TITLES = mapOf("USD" to "US dollars", "EUR" to "euros", "GBP" to "British pounds", "INR" to "Indian rupees", "PKR" to "Pakistani rupees", "LKR" to "Sri Lankan rupees", "NPR" to "Nepalese rupees", "MUR" to "Mauritian rupees", "BDT" to "Bangladeshi taka", "AED" to "UAE dirhams", "SAR" to "Saudi riyals", "QAR" to "Qatari riyals", "OMR" to "Omani rials", "KWD" to "Kuwaiti dinars", "BHD" to "Bahraini dinars", "CAD" to "Canadian dollars", "AUD" to "Australian dollars", "NZD" to "New Zealand dollars", "SGD" to "Singapore dollars", "HKD" to "Hong Kong dollars", "MYR" to "Malaysian ringgit", "IDR" to "Indonesian rupiah", "PHP" to "Philippine pesos", "THB" to "Thai baht", "VND" to "Vietnamese dong", "JPY" to "Japanese yen", "CNY" to "Chinese yuan", "KRW" to "Korean won", "TRY" to "Turkish lira", "EGP" to "Egyptian pounds", "NGN" to "Nigerian naira", "KES" to "Kenyan shillings", "GHS" to "Ghanaian cedis", "ZAR" to "South African rand", "BRL" to "Brazilian reais", "MXN" to "Mexican pesos", "CHF" to "Swiss francs", "SEK" to "Swedish kronor", "NOK" to "Norwegian kroner", "DKK" to "Danish kroner", "PLN" to "Polish zloty", "RUB" to "Russian roubles")
        private val RUPEES = setOf("rupee", "rupees", "rs", "rs.")
        private val NAMES = HashMap<String, String>().apply {
            fun n(code: String, vararg w: String) { for (x in w) put(x, code) }
            n("USD", "dollar", "dollars", "us dollar", "us dollars", "american dollars", "bucks", "\$"); n("EUR", "euro", "euros", "€"); n("GBP", "british pound", "british pounds", "pounds sterling", "pound sterling", "sterling", "£"); n("INR", "indian rupee", "indian rupees", "₹"); n("PKR", "pakistani rupee", "pakistani rupees"); n("LKR", "sri lankan rupee", "sri lankan rupees"); n("NPR", "nepalese rupee", "nepalese rupees", "nepali rupees")
            n("BDT", "taka", "bangladeshi taka"); n("AED", "dirham", "dirhams", "uae dirham", "uae dirhams"); n("SAR", "saudi riyal", "saudi riyals"); n("QAR", "qatari riyal", "qatari riyals"); n("OMR", "omani rial", "omani rials"); n("KWD", "kuwaiti dinar", "kuwaiti dinars", "dinar", "dinars"); n("CAD", "canadian dollar", "canadian dollars"); n("AUD", "australian dollar", "australian dollars"); n("NZD", "new zealand dollar", "new zealand dollars"); n("SGD", "singapore dollar", "singapore dollars"); n("HKD", "hong kong dollar", "hong kong dollars")
            n("MYR", "ringgit"); n("IDR", "rupiah"); n("PHP", "philippine peso", "philippine pesos"); n("THB", "baht"); n("VND", "dong"); n("JPY", "yen", "¥"); n("CNY", "yuan", "renminbi", "rmb"); n("KRW", "korean won"); n("TRY", "lira", "liras", "turkish lira"); n("EGP", "egyptian pound", "egyptian pounds"); n("NGN", "naira"); n("KES", "kenyan shilling", "kenyan shillings"); n("GHS", "cedi", "cedis"); n("ZAR", "rand"); n("BRL", "real", "reais", "brazilian real"); n("MXN", "mexican peso", "mexican pesos"); n("CHF", "swiss franc", "swiss francs"); n("SEK", "swedish krona", "swedish kronor"); n("NOK", "norwegian krone", "norwegian kroner"); n("DKK", "danish krone", "danish kroner"); n("PLN", "zloty"); n("RUB", "rouble", "roubles", "ruble", "rubles")
        }
        private val COINS = Regex("(?<![\\p{L}])(" + (NAMES.keys + RUPEES + setOf("riyal", "riyals", "rial") + TITLES.keys.map { it.lowercase() }.filter { it !in setOf("try", "php", "all", "mur") }).sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}])")

        private val TRANSLATE = listOf(Regex("(?i)^translate (.+?) (?:in ?to|to|in) (\\p{L}+)$"), Regex("(?i)^(?:how (?:do|can|would) (?:you|i|we) say|what's|what is|how to say) (.+?) in (\\p{L}+)$"))
        private val TONGUES = mapOf("spanish" to "es", "french" to "fr", "german" to "de", "italian" to "it", "portuguese" to "pt", "dutch" to "nl", "urdu" to "ur", "hindi" to "hi", "arabic" to "ar", "bengali" to "bn", "bangla" to "bn", "punjabi" to "pa", "pashto" to "ps", "persian" to "fa", "farsi" to "fa", "turkish" to "tr", "russian" to "ru", "ukrainian" to "uk", "polish" to "pl", "czech" to "cs", "greek" to "el", "swedish" to "sv", "norwegian" to "no", "danish" to "da", "finnish" to "fi", "hungarian" to "hu", "romanian" to "ro", "chinese" to "zh-CN", "mandarin" to "zh-CN", "japanese" to "ja", "korean" to "ko", "vietnamese" to "vi", "thai" to "th", "indonesian" to "id", "malay" to "ms", "swahili" to "sw", "hebrew" to "he", "tamil" to "ta", "telugu" to "te", "marathi" to "mr", "gujarati" to "gu", "nepali" to "ne", "sinhala" to "si", "filipino" to "tl", "tagalog" to "tl", "latin" to "la", "irish" to "ga", "welsh" to "cy")
        private val MEANS = listOf(Regex("(?:please )?define (.+)"), Regex("what does (.+?) mean"), Regex("(?:what's|what is) (?:the )?(?:meaning|definition) of (.+)"), Regex("(?:meaning|definition) of (.+)"))

        private val CLOCK = Regex(" (?:(?:so |and |hey )?what time is it|(?:what is |what's |whats |tell me )?(?:the )?(?:current |local )?time)(?: right now| now| currently)? in (.+?)(?: right now| now| at the moment)? ")
        private val BETWEEN = listOf(Regex("how far(?: away)? is (?!it )(.+?)(?: away)? from (.+)"), Regex("(?:what is )?(?:the )?distance (?:between|from) (.+?) (?:and|to) (.+)"), Regex("how far is it from (.+?) to (.+)")); /** There are towns called Moon, Mars and Earth. */ private val SKY = Regex("(?:the )?(?:planet )?(?:earth|moon|sun|mercury|venus|mars|jupiter|saturn|uranus|neptune|pluto|stars?|sky|space|universe|milky way|andromeda|proxima centauri)(?: galaxy)?")
        private val FAR = listOf(Regex("how far(?: away)? is (?!it )(.+?)(?: away)?"), Regex("(?:what is )?(?:the )?distance to (.+)"))
        private const val DATA = "https://www.wikidata.org/w/api.php"
        private val ARTICLES = setOf("the", "a", "an"); private val OURS = setOf("you", "your", "he", "she", "it", "they", "we", "my", "his", "her", "our", "their", "this", "that", "these", "those", "here", "there", "i", "me")
        private val THE = Regex("^(?:United |Republic |Kingdom |Democratic |Czech Republic|Dominican Republic|Central African|Solar System)|(?: Islands| Emirates|Netherlands|Philippines|Maldives|Bahamas|Gambia| Union| Empire)$|^(?:Moon|Sun|Earth)$")
        private fun by(verb: String): suspend Finder.(String, String, List<Bit>, String) -> String? = { x, _, b, _ -> names(b)?.let { "$x was $verb by| $it." } }
        private fun size(verb: String, end: String): suspend Finder.(String, String, List<Bit>, String) -> String? = { x, _, b, _ -> b.firstNotNullOfOrNull { amount(it) }?.let { "$x $verb $it$end." } }
        private const val OF = "(?:what is |what are |which is )?(?:the )?(?:current )?"
        private val ASKS = listOf(
            Ask("(?:what|which) city is the capital of (.+)|${OF}capital(?: city)? of (.+)|${OF}(.+?)(?:'s)? capital(?: city)?", "P36") { x, _, b, _ -> names(b)?.let { "The capital of $x is| $it." } },
            Ask("${OF}(?:total )?population of (.+)|how many (?:people|inhabitants) (?:live|are|are there|are living) in (.+)|how many (?:people|inhabitants) does (.+) have|${OF}(.+?)(?:'s)? population", "P1082") { x, _, b, _ -> b[0].takeIf { it.number > 0 }?.let { "About *${crowd(it.number)}* people| live in $x${if (it.asOf.isEmpty()) "" else " (${it.asOf})"}." } },
            Ask("${OF}(?:official )?currency (?:of|in|used in) (.+)|(?:what|which) (?:currency|money) (?:do they|do people|do you) (?:use|have) in (.+)|(?:what|which) (?:currency|money) is used in (.+)|(?:what|which) (?:currency|money) does (.+?) (?:use|have)", "P38") { x, _, b, _ -> names(b)?.let { "In $x| you pay with the $it." } },
            Ask("(?:what|which) languages? (?:do they|do people|is|are) (?:speak|spoken|used) in (.+)|${OF}(?:official |national |main )?languages? (?:of|in|spoken in) (.+)|(?:what|which) languages? does (.+?) (?:speak|have)", "P37") { x, _, b, _ -> names(b)?.let { "${if (" and " in it) "The official languages of $x are" else "The official language of $x is"}| $it." } },
            Ask("who is ${OF}(?:president|king|queen|emperor|sultan|emir|monarch|ruler|head of state) of (.+)|who is ${OF}(.+?)(?:'s)? (?:president|king|queen|emperor|sultan|emir|monarch|head of state)|who (?:rules|leads) (.+)", "P35") { x, _, b, _ -> names(b)?.let { "The head of state of $x is| $it." } },
            Ask("who is ${OF}(?:prime minister|pm|chancellor|premier|head of government) of (.+)|who is ${OF}(.+?)(?:'s)? (?:prime minister|pm|chancellor|premier)", "P6") { x, _, b, _ -> names(b)?.let { "The head of government of $x is| $it." } },
            Ask("who (?:wrote|authored) (.+)|who is ${OF}(?:author|writer) of (.+)", "P50", "P58", "P170", tell = by("written")), Ask("who painted (.+)|who is ${OF}painter of (.+)", "P170", tell = by("painted")), Ask("who (?:founded|started|set up|established) (.+)|who is ${OF}founder of (.+)", "P112", tell = by("founded")),
            Ask("who directed (.+)|who is ${OF}director of (.+)", "P57", tell = by("directed")), Ask("who composed (.+)|who is ${OF}composer of (.+)", "P86", tell = by("composed")), Ask("who (?:sings|sang|sung) (.+)|who is ${OF}singer of (.+)", "P175", tell = by("sung")),
            Ask("who (?:invented|discovered|came up with) (.+)|who is ${OF}(?:inventor|discoverer) of (.+)", "P61") { x, _, b, _ -> names(b)?.let { "$x goes back to| $it." } }, Ask("who (?:created|made|designed|developed|makes) (.+)|who is ${OF}(?:creator|designer|maker) of (.+)", "P170", "P287", "P178", "P176", "P61", tell = by("made")),
            Ask("how (?:tall|high) is (.+)|${OF}(?:height|elevation) of (.+)|${OF}(.+?)(?:'s)? height", "P2048", "P2044") { x, p, b, _ -> b.firstNotNullOfOrNull { amount(it) }?.let { if (p == "P2048") "$x is $it tall." else "$x rises to $it| above the sea." } },
            Ask("how long is (.+)|${OF}length of (.+)", "P2043", tell = size("is", " long")), Ask("how (?:big|large) is (.+)|${OF}(?:area|size) of (.+)", "P2046", tell = size("covers", "")), Ask("how heavy is (.+)|how much does (.+?) weigh|${OF}weight of (.+)", "P2067", tell = size("weighs about", "")),
            Ask("how fast (?:is|can|does) (.+?)(?: run| fly| go| swim| drive| move| travel)?|${OF}(?:top )?speed of (.+)", "P2052") { x, _, b, _ -> b.maxByOrNull { if (it.number.isNaN()) 0.0 else it.number }?.let { amount(it) }?.let { "$x reaches about $it." } },
            Ask("how far(?: away)? is (.+?)(?: away)?(?: from (?:the )?(?:earth|here|us))?|${OF}distance (?:to|from (?:the )?earth to) (.+)", "P2583", tell = size("is about", "| away from the Earth")),
            Ask("how old is (.+)|${OF}age of (.+)", "P569", "P571", "P580", "P1619") { x, p, b, id -> age(x, p, b[0], id) },
            Ask("when (?:was|is) (.+?) born|when is (.+?)(?:'s)? birthday|${OF}(?:birthday|birth date|date of birth) of (.+)|${OF}(.+?)(?:'s)? (?:birthday|birth date|date of birth)", "P569") { x, _, b, _ -> date(b[0])?.let { "$x was born| $it." } },
            Ask("where (?:was|is) (.+?) born|${OF}birthplace of (.+)", "P19") { x, _, b, _ -> names(b)?.let { "$x was born in| $it." } }, Ask("when did (.+?) die|when was (.+?) killed", "P570") { x, _, b, _ -> date(b[0])?.let { "$x died| $it." } },
            Ask("when (?:was|did) (.+?) (?:released|published|come out|came out)|${OF}release date of (.+)", "P577", "P571") { x, _, b, _ -> b.sortedBy { it.year }.firstNotNullOfOrNull { date(it) }?.let { "$x came out| $it." } },
            Ask("when (?:was|were|did) (.+?) (?:founded|built|made|created|established|invented|discovered|started|start|begin|opened|open|completed|finished|constructed|formed|constituted)|(?:what|which) year was (.+?) (?:founded|built|made|created|established|invented|started|opened|formed)|since when does (.+?) exist", "P571", "P580", "P1619", "P575", "P577") { x, _, b, _ -> date(b[0])?.let { if (it.startsWith("*")) "$x began $it." else "$x began| $it." } },
            Ask("when did (.+?) (?:end|finish|stop|fall|collapse)|when was (.+?) over", "P582", "P576") { x, _, b, _ -> date(b[0])?.let { "$x ended| $it." } },
            Ask("who won (.+)|who is ${OF}(?:winner|champion|champions) of (.+)", "P1346") { x, _, b, _ -> b.filter { it.asOf == b[0].asOf }.let { w -> names(w)?.let { "$x was won by| $it${if (w[0].asOf.isEmpty()) "" else " (${w[0].asOf})"}." } } },
            Ask("who is ${OF}(?:ceo|chief executive|chief executive officer|boss|head) of (.+)|who is ${OF}(.+?)(?:'s)? (?:ceo|chief executive|boss)|who runs (.+)", "P169") { x, _, b, _ -> names(b)?.let { "The chief executive of $x is| $it." } },
            Ask("${OF}(?:chemical |molecular )?formula (?:of|for) (.+)", "P274") { x, _, b, _ -> b[0].letters.takeIf { it.isNotBlank() }?.let { "The formula of $x is *$it*." } }, Ask("${OF}atomic number of (.+)", "P1086") { x, _, b, _ -> b[0].number.takeIf { it > 0 }?.let { "The atomic number of $x is *${figure(it)}*." } },
            Ask("${OF}boiling point of (.+)|at what temperature does (.+?) boil", "P2102", tell = size("boils at", "")), Ask("${OF}(?:melting|freezing) point of (.+)|at what temperature does (.+?) (?:melt|freeze)", "P2101", tell = size("melts at", "")), Ask("how deep is (.+)|${OF}depth of (.+)", "P4511", tell = size("is", " deep")),
            Ask("(?:what|which) continent is (.+?)(?: in| on)?|on (?:what|which) continent is (.+)", "P30") { x, _, b, _ -> names(b)?.let { "$x is in| $it." } }, Ask("(?:what|which) country is (.+?) in|in (?:what|which) country is (.+)", "P17") { x, _, b, _ -> names(b)?.let { "$x is in| $it." } },
            Ask("${OF}(?:country|dialling|dialing|calling|phone|international) code (?:of|for) (.+)", "P474") { x, _, b, _ -> b[0].letters.takeIf { it.isNotBlank() }?.let { "The calling code of $x is *$it*." } }, Ask("${OF}(?:chemical )?symbol (?:of|for) (.+)", "P246") { x, _, b, _ -> b[0].letters.takeIf { it.isNotBlank() }?.let { "The symbol for $x is *$it*." } },
        )

        private val SMALL = "who what when where which how why is are was were be been do does did the a an of in on at to for from by with about and or it its that this there tell me you know find out look up can could would please much many exactly really i my s".split(' ').toSet()
        private const val SIZE = "\\d[\\d,.]*\\s*(?:m|km|cm|mm|ft|feet|metres?|meters?|kilomet(?:re|er)s?|miles?|mi|inches|light-years?|storeys|stories)\\b"
        private val HINTS = listOf(
            Hint(" how (tall|high)| height ", SIZE, "tall", "high", "height"), Hint(" how far| distance ", "\\d[\\d,.]*\\s*(?:million |billion )?(?:km|kilomet|miles?|mi|light)", "far", "away", "distance"), Hint(" how (long|wide|deep)| length ", SIZE, "long", "wide", "deep", "length"), Hint(" how (big|large)| size | area ", "\\d[\\d,.]*\\s*(?:square|sq|km|m\\b|mi|million|hectares|acres|light)", "big", "large", "size", "area"),
            Hint(" how old| when was .* (born|founded|built|made|invented|discovered|released)| when did | what year| birthday", "\\b(1\\d{3}|20\\d\\d|\\d+(?:\\.\\d+)? (?:million|billion) years)\\b", "old", "born", "year", "birthday"), Hint(" population| how many people", "\\d[\\d,.]*\\s*(?:million|billion|thousand|people|inhabitants)?", "people", "many"), Hint(" capital ", "capital", "capital"), Hint(" how fast| speed ", "\\d.*(?:km/h|mph|m/s|kilomet|miles per)", "fast"),
            Hint(" how (heavy|much does .* weigh)| weight ", "\\d.*(?:kg|kilogram|tonnes|tons|pounds|lb|grams)", "heavy", "weigh", "weight"), Hint(" who (invented|discovered|wrote|painted|founded|created|directed|built|composed|designed) ", "\\b(by|invent|discover|wr[io]te|author|paint|found|creat|direct|buil|compos|design|patent)", "invented", "discovered"), Hint(" language", "language|speak", "language", "languages", "spoken", "speak"), Hint(" currency", "currency", "currency"),
        )

        private fun stem(w: String) = if (w.length > 5) w.removeSuffix("ing").removeSuffix("ed").removeSuffix("es").removeSuffix("s") else if (w.length > 3) w.removeSuffix("s") else w
        /** Cuts a text into sentences without tripping over "St. Helens", initials or "c. 1500". */
        internal fun sentences(t: String): List<String> = t.replace('\n', ' ').split(Regex("(?<=[.!?][\"”’)]?)(?<!\\b(?:St|Mt|Mr|Ms|Dr|Jr|Sr|vs|No|ca?|approx|est|lit|[A-Z])\\.)\\s+(?=[\"“(]?[\\p{Lu}\\d])")).map { it.trim() }.filter { it.length > 15 }
        internal fun short(t: String, most: Int): String { if (t.length <= most) return t; val cut = t.take(most); val stop = cut.lastIndexOfAny(charArrayOf('.', ';')); return if (stop > most * 0.55f) cut.take(stop).trimEnd('.', ';') + "." else cut.substringBeforeLast(' ').trimEnd(',', ';') + "…" }
        /** Takes out tags and turns the usual codes back into letters. */
        internal fun clean(t: String): String = t.replace("<![CDATA[", "").replace("]]>", "").replace(Regex("<(style|script)[^>]*>.*?</\\1>", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("<[^>]+>"), "").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ").replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.takeIf { c -> c in 32..0xFFFF }?.toChar()?.toString().orEmpty() }.replace("&amp;", "&").replace(Regex("\\s+"), " ").trim()
        /** Signs that would make letters dance do not belong in somebody else's text. */
        internal fun plain(t: String) = t.replace(Regex("[*_~^|]"), "")
        internal fun neat(w: String) = w.trim().split(' ').joinToString(" ") { if (it in setOf("of", "the", "and", "de", "in")) it else it.replaceFirstChar { c -> c.uppercase() } }
    }
}
