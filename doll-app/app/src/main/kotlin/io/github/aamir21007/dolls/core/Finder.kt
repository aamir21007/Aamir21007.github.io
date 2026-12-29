package io.github.aamir21007.dolls.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Something found out. [say] is written for a bubble, with [dolls.talk.Marks]; [lines] are for a sheet of paper. */
class Found(val say: String, val source: String = "", val link: String = "", val title: String = "", val lines: List<String> = emptyList(), val links: List<String> = emptyList(), /** The town the weather is for, if it was only a guess. */ val guessed: String = "")

/**
 * Finds things out without an account anywhere: weather, money, news, words, and whatever an encyclopedia knows.
 * [get] fetches a page and gives back its text, or null if the other side did not answer properly.
 */
class Finder(private val get: suspend (String) -> String?, private val here: Here) {
    /** What the phone knows about where it is. */
    interface Here { /** Set by hand; empty if not. */ val town: String; /** Guessed from the clock, "Karachi". */ val guess: String; /** Two letters. */ val land: String; val now: LocalDateTime }

    private suspend fun json(url: String): JSONObject? = get(url)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** An answer, or null when this is something for a real search. */
    suspend fun find(question: String): Found? { val q = question.trim().trimEnd('?', '.', '!').replace('’', '\''); return live(q) ?: words(q) ?: wiki(q) }

    /** Only what changes by the hour, where an encyclopedia or an AI could not know. */
    suspend fun live(question: String): Found? { val q = " " + question.lowercase(Locale.ENGLISH).trim().trimEnd('?', '.', '!').replace('’', '\'') + " "; return money(q) ?: weather(q) ?: news(q) }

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
        if (sun) { val up = Regex("rise|dawn|sun ?up").containsMatchIn(q); val at = d.optJSONArray(if (up) "sunrise" else "sunset")?.optString(i).orEmpty().substringAfter('T'); return if (at.isEmpty()) null else Found("The sun ${if (up) "comes up" else "goes down"} at *$at*| ${if (i == 0) "today" else if (i == 1) "tomorrow" else "on $whenever"} in ${p.name}.", src, link, guessed = guessed) }
        val rainy = wet >= 45 || sky.wet; val umbrella = Regex("rain|umbrella|wet|dry|raincoat").containsMatchIn(q)
        val odds = if (wet >= 20 && !sky.white) "| $wet% chance of rain." else ""
        return Found(when {
            umbrella -> (if (rainy) "*Yes,*| take an umbrella! " else "*No umbrella* needed.| ") + "$whenever in ${p.name}: ${sky.words}, up to ${deg("temperature_2m_max")}.$odds"
            i == 0 && " tonight " !in q -> { val now = sky(c.optInt("weather_code")); val t = c.optDouble("temperature_2m").roundToInt(); val feels = c.optDouble("apparent_temperature", t.toDouble()).roundToInt(); "*$t°* and ${now.words} in ${p.name}${if (abs(feels - t) >= 3) ", feels like $feels°" else ""}.| Today ${deg("temperature_2m_min")} to ${deg("temperature_2m_max")}.$odds" }
            i == 0 -> "Tonight in ${p.name}: down to *${deg("temperature_2m_min")}*.$odds"
            else -> "$whenever in ${p.name}: *${sky.words}*,| ${deg("temperature_2m_min")} to ${deg("temperature_2m_max")}.$odds"
        }, src, link, guessed = guessed)
    }

    private class Spot(val name: String, val lat: Double, val lon: Double)
    private suspend fun place(name: String): Spot? {
        val a = json("https://geocoding-api.open-meteo.com/v1/search?name=${Net.enc(name)}&count=6&language=en&format=json")?.optJSONArray("results") ?: return if (',' in name || ' ' !in name) null else place(name.substringBeforeLast(' '))
        val all = (0 until a.length()).map { a.getJSONObject(it) }
        // Of several towns with one name, the big one, unless a smaller one is close to home.
        val o = all.maxByOrNull { it.optDouble("population", 0.0) * (if (it.optString("country_code") == here.land) 8 else 1) + (if (it === all[0]) 1 else 0) } ?: return null
        return Spot(o.optString("name", neat(name)), o.optDouble("latitude"), o.optDouble("longitude"))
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
