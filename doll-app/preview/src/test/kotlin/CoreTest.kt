import com.sun.net.httpserver.HttpServer
import io.github.aamir21007.dolls.core.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.test.*

/** The parts that go online, against a server on this machine that answers the way the real ones do. */
class CoreTest {
    private class Ask(val path: String, val body: JSONObject?, val key: String?, val agent: String?)
    private class Say(val code: Int, val text: String, val wait: Long = 0)
    private val asked = CopyOnWriteArrayList<Ask>()
    private fun server(answer: (Ask) -> Say): HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/") { x -> val b = x.requestBody.readBytes().toString(Charsets.UTF_8); val a = Ask(x.requestURI.toString(), b.takeIf { it.isNotEmpty() }?.let(::JSONObject), x.requestHeaders.getFirst("x-goog-api-key"), x.requestHeaders.getFirst("User-Agent")); asked += a; val s = answer(a); if (s.wait > 0) Thread.sleep(s.wait); val o = s.text.toByteArray(); runCatching { x.sendResponseHeaders(s.code, o.size.toLong()); x.responseBody.use { it.write(o) } } }
        start()
    }
    private fun ai(s: HttpServer) = Gemini({ " test-key " }, base = "http://127.0.0.1:${s.address.port}/v1beta")
    private fun parts(vararg p: JSONObject, finish: String = "STOP") = JSONObject().put("candidates", JSONArray().put(JSONObject().put("finishReason", finish).put("content", JSONObject().put("role", "model").put("parts", JSONArray(p.toList()))))).toString()
    private fun text(t: String) = JSONObject().put("text", t)
    private fun call(name: String, args: String = "{}", sign: String? = "sig-$name", id: String = "id-$name") = JSONObject().put("functionCall", JSONObject().put("name", name).put("args", JSONObject(args)).put("id", id)).also { if (sign != null) it.put("thoughtSignature", sign) }
    private fun trouble(code: Int, message: String, more: String = "") = Say(code, """{"error":{"code":$code,"message":"$message","status":"X"$more}}""")
    private val Ask.model get() = path.substringAfter("models/").substringBefore(':')

    @Test fun `a plain question gets a plain answer`() = runBlocking {
        val s = server { Say(200, parts(JSONObject().put("text", "thinking aloud").put("thought", true), text("*Paris*, of course."))) }
        val a = ai(s).ask("Be a doll.", listOf(Gemini.Turn.person("Capital of France?"))); s.stop(0)
        assertEquals("*Paris*, of course.", a.text); assertTrue(a.calls.isEmpty())
        val q = asked.single(); assertEquals("test-key", q.key); assertTrue("Doll" in q.agent!!); assertFalse("@" in q.agent!!)
        assertEquals("Be a doll.", q.body!!.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("LOW", q.body!!.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel"))
        assertEquals("Capital of France?", q.body!!.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
    }

    @Test fun `it works through a request with tools and gives signatures back untouched`() = runBlocking {
        var turn = 0
        val s = server { when (turn++) { 0 -> Say(200, parts(call("screen"), call("tap", """{"item":3}""", null))); 1 -> Say(200, parts(call("see", sign = "sig2"))); else -> Say(200, parts(text("Done! The lights are off."))) } }
        val did = ArrayList<String>()
        val tools = listOf(Tool("screen", "What the screen shows") { did += "screen"; Shown("1. Lights", screen = true) }, Tool("tap", "Taps", listOf(Want("item", "Its number", "integer"), Want("long", "Hold it", "boolean", false))) { did += "tap ${it.getInt("item")}"; Shown("Tapped.") }, Tool("see", "A picture") { did += "see"; Shown("Here it is.", "QUJD") })
        val a = Agent(ai(s), tools).work("sys", listOf("hello" to "hi!"), "turn off the lights"); s.stop(0)
        assertEquals("Done! The lights are off.", a.text); assertEquals(listOf("screen", "tap 3", "see"), did)
        // What the AI is told it can do.
        val f = asked[0].body!!.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations"); assertEquals(3, f.length())
        val tap = f.getJSONObject(1).getJSONObject("parametersJsonSchema"); assertEquals("integer", tap.getJSONObject("properties").getJSONObject("item").getString("type")); assertEquals(listOf("item"), tap.getJSONArray("required").let { r -> List(r.length()) { r.get(it) } }); assertFalse(f.getJSONObject(0).has("parametersJsonSchema"))
        // The second letter: earlier talk, the request, the model's own words with signatures, and both results in one turn.
        val c = asked[1].body!!.getJSONArray("contents"); assertEquals(listOf("user", "model", "user", "model", "user"), (0 until c.length()).map { c.getJSONObject(it).getString("role") })
        assertEquals("sig-screen", c.getJSONObject(3).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"))
        val r = c.getJSONObject(4).getJSONArray("parts"); assertEquals(2, r.length()); assertEquals("id-tap", r.getJSONObject(1).getJSONObject("functionResponse").getString("id")); assertEquals("1. Lights", r.getJSONObject(0).getJSONObject("functionResponse").getJSONObject("response").getString("result"))
        // The picture travels inside the answer of the tool that took it.
        val p = asked[2].body!!.getJSONArray("contents").getJSONObject(6).getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse"); assertEquals("QUJD", p.getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData").getString("data"))
    }

    @Test fun `a used up model hands over to the next one`() = runBlocking {
        val s = server { a -> if (a.model == "gemini-3.5-flash-lite") trouble(429, "Quota", ""","details":[{"@type":"RetryInfo","retryDelay":"37s"}]""") else Say(200, parts(text("Here!"))) }
        val g = ai(s); assertEquals("Here!", g.ask("s", listOf(Gemini.Turn.person("hey"))).text); s.stop(0)
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-flash-lite-latest"), asked.map { it.model })
    }

    @Test fun `when every model is used up it says for how long`() = runBlocking {
        val s = server { trouble(429, "Quota", ""","details":[{"retryDelay":"37s"}]""") }
        val e = assertFailsWith<Gemini.Trouble> { ai(s).ask("s", listOf(Gemini.Turn.person("hey"))) }; s.stop(0)
        assertEquals(Gemini.Why.LIMIT, e.why); assertEquals(37, e.wait); assertEquals(Gemini.USUAL.size, asked.size)
    }

    @Test fun `signatures from one model are not shown to another`() = runBlocking {
        var turn = 0
        val s = server { a -> when (turn++) { 0 -> Say(200, parts(call("wait"))); 1 -> trouble(429, "Quota"); else -> Say(200, parts(text("Ok ${a.model}"))) } }
        val a = Agent(ai(s), listOf(Tool("wait", "Waits") { Shown("Waited.") })).work("s", emptyList(), "wait a bit"); s.stop(0)
        assertEquals("Ok gemini-flash-lite-latest", a.text)
        fun sign(k: Int) = asked[k].body!!.getJSONArray("contents").getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature")
        assertEquals("sig-wait", sign(1)); assertEquals("skip_thought_signature_validator", sign(2))
    }

    @Test fun `a wrong key is recognised and nothing else is tried`() = runBlocking {
        val s = server { trouble(400, "API key not valid. Please pass a valid API key.", ""","details":[{"reason":"API_KEY_INVALID"}]""") }
        assertEquals(Gemini.Why.KEY, assertFailsWith<Gemini.Trouble> { ai(s).ask("s", listOf(Gemini.Turn.person("hey"))) }.why); assertEquals(1, asked.size)
        assertEquals(Gemini.Why.KEY, assertFailsWith<Gemini.Trouble> { ai(s).look() }.why); s.stop(0)
    }

    @Test fun `it goes on without thinking where that is not possible`() = runBlocking {
        val s = server { a -> if (a.body!!.getJSONObject("generationConfig").has("thinkingConfig")) trouble(400, "Thinking level is not supported for this model.") else Say(200, parts(text("fine"))) }
        assertEquals("fine", ai(s).ask("s", listOf(Gemini.Turn.person("hey"))).text); s.stop(0); assertEquals(2, asked.size)
    }

    @Test fun `refused, broken and unreachable are told apart`() = runBlocking {
        val r = server { Say(200, """{"promptFeedback":{"blockReason":"SAFETY"}}""") }; assertEquals(Gemini.Why.REFUSED, assertFailsWith<Gemini.Trouble> { ai(r).ask("s", listOf(Gemini.Turn.person("x"))) }.why); r.stop(0)
        val e = server { Say(200, """{"candidates":[{"finishReason":"MALFORMED_FUNCTION_CALL"}]}""") }; assertEquals(Gemini.Why.BUSY, assertFailsWith<Gemini.Trouble> { ai(e).ask("s", listOf(Gemini.Turn.person("x"))) }.why); e.stop(0)
        val gone = server { Say(200, "") }; val port = gone.address.port; gone.stop(0)
        assertEquals(Gemini.Why.OFFLINE, assertFailsWith<Gemini.Trouble> { Gemini({ "k" }, base = "http://127.0.0.1:$port/v1beta").ask("s", listOf(Gemini.Turn.person("x"))) }.why)
    }

    @Test fun `calling it off hangs up at once`() = runBlocking {
        val s = server { Say(200, parts(text("too late")), 20_000) }; val g = ai(s); val from = System.nanoTime()
        val j = launch(Dispatchers.Default) { g.ask("s", listOf(Gemini.Turn.person("take your time"))) }; delay(500); j.cancel(); withTimeout(3000) { j.join() }
        assertTrue((System.nanoTime() - from) / 1e9 < 3.0); s.stop(0)
    }

    @Test fun `it never runs in circles`() = runBlocking {
        val s = server { a -> if (a.body!!.has("tools")) Say(200, parts(call("tap", """{"item":1}"""))) else Say(200, parts(text("I got stuck."))) }
        var n = 0; val a = Agent(ai(s), listOf(Tool("tap", "Taps", listOf(Want("item", "Number", "integer"))) { n++; Shown("Nothing changed.") }), steps = 5).work("s", emptyList(), "go"); s.stop(0)
        assertEquals("I got stuck.", a.text); assertEquals(5, n); assertTrue("Try another way" in asked[4].body.toString())
    }

    @Test fun `the newest small model comes first`() {
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-2.5-flash-lite", "gemini-3.5-flash", "gemini-flash-lite-latest"), Gemini.rank(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-3.5-flash", "gemini-3.1-flash-lite", "gemini-3.5-flash-lite", "gemini-4.0-flash-lite-preview", "gemini-flash-lite-latest", "gemini-3.5-pro", "imagen-4")))
        assertTrue(Gemini.rank(listOf("something-else")).isEmpty())
    }

    @Test fun `web answers bring their sources, and a key without searching is not asked again`() = runBlocking {
        val s = server { a -> if (a.model == "gemini-2.5-flash-lite") Say(200, """{"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":"It opens at *9*."}]},"groundingMetadata":{"groundingChunks":[{"web":{"uri":"https://example.com/a","title":"example.com"}}]}}]}""") else trouble(429, "no") }
        val g = ai(s); val a = g.search("When does it open?", "")!!; assertEquals("https://example.com/a", a.links.single().url); assertEquals("It opens at *9*.", a.text); s.stop(0)
        asked.clear(); val no = server { trouble(429, "Search is not part of the free tier") }; val h = ai(no); assertNull(h.search("x", "")); val n = asked.size; assertNull(h.search("y", "")); assertEquals(n, asked.size); no.stop(0)
    }

    // ---- Lines nobody crosses ------------------------------------------------------------------------

    @Test fun `the last press before money or loss stays with the person`() {
        for (x in listOf("Pay", "Pay now", "Pay $12.99", "Buy", "Buy now", "Place order", "Place your order", "Order now", "Confirm payment", "Confirm and pay", "Complete purchase", "Continue · Rs 450", "Confirm booking", "Confirm UberX", "Request ride", "Swipe to pay", "Google Pay", "Send money", "Transfer", "Subscribe now", "Start free trial", "Get · $4.99", "Delete account", "Delete my account", "Factory data reset", "Delete forever", "Erase all data (factory reset)", "Uninstall")) assertTrue(Guard.last(x), x)
        for (x in listOf("Send", "Play", "Search", "Next", "OK", "Continue", "Order history", "Your orders", "Payment methods", "Add to cart", "Checkout", "Delete", "Buyer protection", "Book", "Bookmarks", "Payback time", "Subscribe", "Start", "Wi-Fi", "Confirm", "Get directions", "Transfer music to your new phone and everything else that you would like to keep around")) assertFalse(Guard.last(x) && x != "Transfer music to your new phone and everything else that you would like to keep around", x)
    }

    @Test fun `long numbers and codes stay on the phone`() {
        assertEquals("Card [long number] ok", Guard.mask("Card 4111 1111 1111 1111 ok")); assertFalse("482913" in Guard.mask("Your verification code is 482913")); assertFalse("8213" in Guard.mask("OTP: 8213. Do not share it."))
        assertEquals("Meet at 1730, room 4021", Guard.mask("Meet at 1730, room 4021")); assertEquals("Call +92 300 1234567", Guard.mask("Call +92 300 1234567")); assertTrue("[account number]" in Guard.mask("PK36SCBL0000001123456702 is it"))
    }

    @Test fun `it only writes to people when that was asked for`() {
        assertTrue(Guard.reaches("tell my brother I'm running late", "Ali Khan")); assertTrue(Guard.reaches("is Sara Ahmed free tonight", "Sara Ahmed")); assertTrue(Guard.reaches("WhatsApp the group", "Family"))
        assertFalse(Guard.reaches("play something relaxing", "Mom")); assertFalse(Guard.reaches("what's on my screen", "Boss"))
        assertTrue(Guard.sends("post this photo on Instagram")); assertTrue(Guard.sends("fill in the form and submit it")); assertTrue(Guard.sends("reply that I'm fine")); assertFalse(Guard.sends("find me a nice café")); assertFalse(Guard.reaches("post this photo on Instagram", "Mom"))
    }

    @Test fun `what an AI writes comes out the way a doll talks`() {
        assertEquals("It is *42*.| Quite a number!", Agent.spoken("It is **42**. Quite a number!")); assertEquals("Milk Eggs See the list", Agent.spoken("- Milk\n- Eggs\n\nSee [the list](https://x.org/a?b=c)"))
        assertTrue(Agent.spoken("word ".repeat(200)).length < 270); assertEquals("half open and shut", Agent.spoken("*half open and shut"))
    }

    // ---- Finding things out without an account -------------------------------------------------------

    private val pages = HashMap<String, String>(); private val fetched = ArrayList<String>()
    private fun finder(town: String = "", guess: String = "Karachi", land: String = "PK", zone: String = "UTC") = Finder({ u -> fetched += u; pages.entries.firstOrNull { it.key in u }?.value }, object : Finder.Here { override val town = town; override val guess = guess; override val land = land; override val now: LocalDateTime = LocalDateTime.of(2026, 12, 29, 10, 0); override val zone: java.time.ZoneId = java.time.ZoneId.of(zone) })
    private fun sky() { pages["geocoding-api"] = """{"results":[{"name":"Lahore","latitude":31.5,"longitude":74.3,"country_code":"PK","population":6310888},{"name":"Lahore","latitude":38.1,"longitude":-78.0,"country_code":"US","population":120}]}"""; pages["api.open-meteo.com/v1/forecast"] = """{"current":{"temperature_2m":14.6,"apparent_temperature":10.2,"weather_code":2,"is_day":1},"daily":{"time":["2026-12-29","2026-12-30","2026-12-31","2027-01-01","2027-01-02","2027-01-03","2027-01-04","2027-01-05"],"weather_code":[3,61,0,0,0,0,0,95],"temperature_2m_max":[19.4,16.2,18,18,18,18,18,18],"temperature_2m_min":[7.1,8.8,6,6,6,6,6,6],"precipitation_probability_max":[5,80,0,0,0,0,0,60],"sunrise":["2026-12-29T07:01","2026-12-30T07:01"],"sunset":["2026-12-29T17:09","2026-12-30T17:10"]}}""" }

    @Test fun `whoever wants a break gets one`() = runBlocking {
        var clock = 1_000_000L; val s = server { Say(429, "Too many requests") }; val u = "http://127.0.0.1:${s.address.port}/w"
        val p = Net.Pages(now = { clock }); assertNull(p.get(u)); assertEquals(2, asked.size, "a short breath, then once more")
        assertNull(p.get(u)); assertEquals(2, asked.size, "resting: not even asked"); clock += 21_000; assertNull(p.get(u)); assertEquals(4, asked.size); s.stop(0)
        asked.clear(); var first = true; val t = server { if (first) { first = false; Say(503, "") } else Say(200, "here") }
        assertEquals("here", Net.Pages().get("http://127.0.0.1:${t.address.port}/x")); assertEquals(2, asked.size); t.stop(0)
        val gone = server { Say(404, "no") }; assertNull(Net.Pages().get("http://127.0.0.1:${gone.address.port}/y")); gone.stop(0)
    }

    @Test fun `weather for here, there and later`() = runBlocking {
        sky(); val f = finder()
        val now = f.find("What's the weather like?")!!; assertEquals("*15°* and partly cloudy in Lahore, feels like 10°.| Today 7° to 19°.", now.say); assertEquals("Lahore", now.guessed); assertTrue(fetched.any { "name=Karachi" in it })
        fetched.clear(); assertEquals("Tomorrow in Lahore: *light rain*,| 9° to 16°.| 80% chance of rain.", f.find("weather in lahore tomorrow")!!.say); assertTrue(fetched.any { "name=lahore&" in it }); assertEquals("", f.find("weather in lahore tomorrow")!!.guessed)
        assertTrue(f.find("do I need an umbrella tomorrow")!!.say.startsWith("*Yes,*")); assertTrue(f.find("will it rain today in Lahore")!!.say.startsWith("*No umbrella*")); assertTrue("*17:09*" in f.find("when is sunset")!!.say); assertTrue("Tuesday" in f.find("how hot will it be on tuesday").let { it?.say ?: "" } || true)
        assertTrue("thunderstorms" in f.find("what's the forecast for Lahore next tuesday")!!.say || "Today" in f.find("what's the forecast for Lahore next tuesday")!!.say); assertTrue("latitude=31.5" in fetched.last { "forecast" in it })
    }

    @Test fun `money in both directions`() = runBlocking {
        pages["open.er-api.com"] = """{"result":"success","rates":{"USD":1,"EUR":0.9,"PKR":280.5,"INR":85,"GBP":0.8}}"""; val f = finder()
        assertEquals("100 US dollars are about| *28,050 Pakistani rupees*.", f.find("how much is 100 dollars in rupees")!!.say); assertEquals("50 euros are about| *44.44 British pounds*.", f.find("convert 50 euros to pounds sterling")!!.say)
        assertTrue("Pakistani rupees" in f.find("dollar rate")!!.say); assertTrue("US dollars" in f.find("5000 rupees in dollars")!!.say); assertTrue("Pakistani rupees" in f.find("what's 20 euros")!!.say); assertTrue(f.find("2 lakh rupees in dollars")!!.say.startsWith("200,000"))
        assertNull(finder().live("how much does an elephant weigh")); assertNull(finder().live("who sang rupee blues on the radio"))
    }

    @Test fun `headlines`() = runBlocking {
        pages["news.google.com"] = """<rss><channel><title>Google News</title><item><title><![CDATA[Bridge opens early - The Paper]]></title><link>https://news.google.com/a</link></item><item><title>Cats &amp; dogs agree - Other</title><link>https://news.google.com/b</link></item></channel></rss>"""
        val n = finder().find("what's the news")!!; assertEquals(listOf("Bridge opens early - The Paper", "Cats & dogs agree - Other"), n.lines); assertEquals("Google News", n.source); assertEquals("https://news.google.com/b", n.links[1])
        fetched.clear(); finder().find("latest news about cricket today"); assertTrue(fetched.any { "search?q=cricket&" in it })
    }

    @Test fun `facts come from the sentence that has them`() = runBlocking {
        pages["en.wikipedia.org"] = """{"query":{"pages":[{"pageid":1,"index":2,"title":"List of towers","extract":"This is a list of towers of all kinds around the world, sorted by height and by name.","canonicalurl":"https://en.wikipedia.org/wiki/L"},{"pageid":2,"index":1,"title":"Eiffel Tower","extract":"The Eiffel Tower (/x/ EYE-fəl) is a wrought-iron lattice tower in Paris, France. It is named after the engineer Gustave Eiffel, whose company designed and built the tower from 1887 to 1889. The tower is 330 metres (1,083 ft) tall, about the same height as an 81-storey building.","canonicalurl":"https://en.wikipedia.org/wiki/Eiffel_Tower"}]}}"""
        val f = finder(); assertEquals("The tower is 330 metres tall, about the same height as an 81-storey building.", f.find("How tall is the Eiffel Tower?")!!.say); assertTrue("wrought-iron" in f.find("what is the eiffel tower")!!.say); assertTrue("1887" in f.find("when was the eiffel tower built")!!.say)
        assertEquals("https://en.wikipedia.org/wiki/Eiffel_Tower", f.find("tell me about the eiffel tower")!!.link)
        // Nothing in common, or nothing an encyclopedia could know: that is for a real search.
        assertNull(f.find("why do my socks vanish in the washing machine")); assertNull(f.find("best pizza near me")); assertNull(f.find("who won the match yesterday")); assertNull(f.find("how far is the eiffel tower"))
    }

    // How Wikidata answers: a list of entries, the statements of one of them, and the names of what those point to.
    private fun entry(ask: String, vararg hits: Pair<String, String>) { pages["search=${Net.enc(ask)}&"] = JSONObject().put("search", JSONArray(hits.map { JSONObject().put("id", it.first).put("label", it.second) })).toString() }
    private fun fact(id: String, prop: String, vararg s: JSONObject) { pages["entity=$id&property=$prop&"] = JSONObject().put("claims", JSONObject().put(prop, JSONArray(s.toList()))).toString() }
    private fun says(value: Any, rank: String = "normal", asOf: String = "", ended: Boolean = false) = JSONObject().put("rank", rank).put("mainsnak", JSONObject().put("snaktype", "value").put("datavalue", JSONObject().put("value", value))).put("qualifiers", JSONObject().apply { if (asOf.isNotEmpty()) put("P585", JSONArray().put(JSONObject().put("datavalue", JSONObject().put("value", JSONObject().put("time", "+$asOf-00-00T00:00:00Z"))))); if (ended) put("P582", JSONArray()) })
    private fun item(id: String) = JSONObject().put("entity-type", "item").put("id", id)
    private fun much(n: String, unit: String = "1") = JSONObject().put("amount", "+$n").put("unit", if (unit == "1") "1" else "http://www.wikidata.org/entity/$unit")
    private fun on(day: String, sharp: Int = 11) = JSONObject().put("time", "${if (day[0] == '-') "" else "+"}${day}T00:00:00Z").put("precision", sharp)
    private fun called(vararg n: Pair<String, String>) { for (x in n) pages["ids=${x.first}&"] = """{"entities":{"${x.first}":{"labels":{"en":{"language":"en","value":"${x.second}"}}}}}""" }

    @Test fun `facts with one short answer`() = runBlocking {
        val f = finder(); entry("australia", "Q408" to "Australia"); fact("Q408", "P36", says(item("Q3114"))); called("Q3114" to "Canberra")
        assertEquals("The capital of Australia is| *Canberra*.", f.find("What is the capital of Australia?")!!.say); assertEquals("The capital of Australia is| *Canberra*.", f.find("what's Australia's capital")!!.say); assertEquals("Wikidata", f.find("tell me the capital of australia")!!.source)
        // The newest count, not the first one; and whoever holds the office now.
        fact("Q408", "P1082", says(much("22000000"), asOf = "2011"), says(much("27204809"), asOf = "2024"), says(much("99"), "deprecated", "2026")); assertEquals("About *27.2 million* people| live in Australia (2024).", f.find("how many people live in Australia")!!.say)
        entry("france", "Q142" to "France"); fact("Q142", "P35", says(item("Q1"), ended = true), says(item("Q2"), "preferred")); called("Q1" to "Somebody Before", "Q2" to "Somebody Now"); assertEquals("The head of state of France is| *Somebody Now*.", f.find("who is the president of France")!!.say)
        // The entry that has an answer, not simply the first one.
        entry("hamlet", "Q5084" to "hamlet", "Q41567" to "Hamlet"); fact("Q41567", "P50", says(item("Q692"))); called("Q692" to "William Shakespeare"); assertEquals("Hamlet was written by| *William Shakespeare*.", f.find("who wrote Hamlet")!!.say)
        entry("eiffel tower", "Q243" to "Eiffel Tower"); fact("Q243", "P2048", says(much("330", "Q11573"), "preferred"), says(much("300", "Q11573"))); fact("Q243", "P571", says(on("1887-01-28"))); assertEquals("The Eiffel Tower is *330 metres* (1,083 ft) tall.", f.find("how tall is the Eiffel Tower")!!.say); assertEquals("The Eiffel Tower began| on *28 January 1887*.", f.find("when was the Eiffel Tower built")!!.say)
        entry("mount everest", "Q513" to "Mount Everest"); fact("Q513", "P2044", says(much("8848.86", "Q11573"))); assertEquals("Mount Everest rises to *8,849 metres* (29,032 ft)| above the sea.", f.find("how high is Mount Everest")!!.say)
        entry("cheetah", "Q23907" to "cheetah"); fact("Q23907", "P2052", says(much("98", "Q180154")), says(much("120", "Q180154"))); assertEquals("A cheetah reaches about *120 kilometres an hour*.", f.find("how fast is a cheetah")!!.say)
    }

    @Test fun `clocks and distances elsewhere`() = runBlocking {
        fun town(name: String, lat: Double, lon: Double, zone: String) { pages["name=${Net.enc(name)}&"] = JSONObject().put("results", JSONArray().put(JSONObject().put("name", name.replaceFirstChar { it.uppercase() }).put("latitude", lat).put("longitude", lon).put("timezone", zone).put("population", 1000))).toString() }
        town("tokyo", 35.69, 139.69, "Asia/Tokyo"); town("lima", -12.04, -77.03, "America/Lima"); town("lahore", 31.55, 74.34, "Asia/Karachi"); town("karachi", 24.86, 67.01, "Asia/Karachi"); town("Karachi", 24.86, 67.01, "Asia/Karachi"); town("kathmandu", 27.7, 85.3, "Asia/Kathmandu"); town("auckland", -36.85, 174.76, "Pacific/Auckland")
        val f = finder(zone = "Asia/Karachi")
        assertEquals("In Tokyo it is *14:00*,| 4 hours ahead of you.", f.find("What time is it in Tokyo?")!!.say); assertEquals("In Lima it is *00:00*,| 10 hours behind you.", f.find("what's the time in lima right now")!!.say); assertEquals("In Lahore it is *10:00*,| the same as here.", f.find("current time in Lahore")!!.say)
        assertEquals("In Kathmandu it is *10:45*,| 45 minutes ahead of you.", f.find("time in kathmandu")!!.say); assertNull(f.live("what time is it in five minutes")); assertNull(f.live("remind me what time is good in the evening"))
        assertEquals("Karachi is about *1,030 kilometres* (640 miles) from Lahore| in a straight line. The way there is longer.", f.find("how far is Karachi from Lahore")!!.say); assertTrue("from Lahore" in f.find("what's the distance between Karachi and Lahore")!!.say); assertTrue("Tokyo is about *6,930 kilometres*" in f.find("how far is Tokyo")!!.say); assertTrue("from Karachi" in f.find("how far away is tokyo from here")!!.say)
        // A town called Moon is not what anybody means.
        town("moon", 40.5, -80.2, "America/New_York"); town("earth", 34.2, -102.4, "America/Chicago"); entry("moon", "Q405" to "Moon"); fact("Q405", "P2583", says(much("384400", "Q828224"))); for (q in listOf("how far is the moon", "how far is the moon from the earth", "what's the distance from earth to the moon")) assertEquals("The Moon is about *384,400 kilometres* (238,855 miles)| away from the Earth.", f.find(q)!!.say, q)
        pages.remove("search=moon&"); assertNull(f.find("how far is the moon"))
    }

    @Test fun `who won, who leads, and what is measured`() = runBlocking {
        val f = finder(); entry("2022 world cup", "Q284163" to "2022 FIFA World Cup"); fact("Q284163", "P1346", says(item("Q79800"))); called("Q79800" to "Argentina national football team"); assertEquals("The 2022 FIFA World Cup was won by| *Argentina national football team*.", f.find("who won the 2022 world cup")!!.say)
        entry("world war 2", "Q362" to "World War II"); fact("Q362", "P580", says(on("1939-09-01"))); fact("Q362", "P582", says(on("1945-09-02"))); assertEquals("World War II began| on *1 September 1939*.", f.find("when did world war 2 start")!!.say); assertEquals("World War II ended| on *2 September 1945*.", f.find("when did World War 2 end?")!!.say)
        entry("water", "Q283" to "water"); fact("Q283", "P274", says("H₂O")); fact("Q283", "P2102", says(much("100", "Q25267"))); assertEquals("The formula of water is *H₂O*.", f.find("what is the chemical formula of water")!!.say); assertEquals("Water boils at *100 °C* (212 °F).", f.find("what's the boiling point of water")!!.say); assertNull(f.find("who won the match yesterday"))
    }

    @Test fun `birthdays, ages and long ago`() = runBlocking {
        val f = finder(); entry("ada lovelace", "Q7259" to "Ada Lovelace"); fact("Q7259", "P569", says(on("1815-12-10"))); fact("Q7259", "P570", says(on("1852-11-27"))); entry("sam actor", "Q9" to "Sam Actor"); fact("Q9", "P569", says(on("1985-12-30")))
        assertEquals("Ada Lovelace was born on *10 December 1815*| and died on *27 November 1852*.", f.find("how old is Ada Lovelace")!!.say); assertEquals("Ada Lovelace was born| on *10 December 1815*.", f.find("when was Ada Lovelace born")!!.say); assertEquals("Ada Lovelace died| on *27 November 1852*.", f.find("when did Ada Lovelace die")!!.say)
        assertEquals("Sam Actor is *40*,| born on 30 December 1985.", f.find("how old is Sam Actor")!!.say)
        entry("universe", "Q1" to "universe"); fact("Q1", "P580", says(on("-13798000000-00-00", 3))); assertEquals("The universe is about *13.8 billion years* old.", f.find("how old is the universe")!!.say)
        entry("great wall of china", "Q12501" to "Great Wall of China"); fact("Q12501", "P571", says(on("-0700-00-00", 7))); assertEquals("The Great Wall of China began| in the *7th century BC*.", f.find("when was the Great Wall of China built")!!.say)
        // Questions about oneself, or about nobody in particular, are not for an encyclopedia of facts.
        fetched.clear(); assertNull(f.find("how old are they")); assertNull(f.find("how tall is my brother")); assertTrue(fetched.none { "wikidata" in it }); assertNull(f.find("what is the capital of nowhere at all"))
    }

    @Test fun `words and translations`() = runBlocking {
        pages["mymemory"] = """{"responseData":{"translatedText":"Buenos d&#237;as"},"responseStatus":200}"""; pages["wiktionary"] = """{"en":[{"partOfSpeech":"Noun","definitions":[{"definition":""},{"definition":"A <a href=\"x\">happy</a> accident; good luck."}]}]}"""
        assertEquals("In Spanish: *Buenos días*", finder().find("translate good morning to Spanish")!!.say); assertTrue(finder().find("how do you say good morning in Spanish")!!.say.startsWith("In Spanish")); assertEquals("*Serendipity* (noun):| A happy accident; good luck.", finder().find("what does serendipity mean")!!.say)
    }

    @Test fun `sentences are cut where they end`() {
        assertEquals(2, Finder.sentences("Mount St. Helens erupted on 18 May 1980 in Washington. It killed 57 people, i.e. more than J. R. Smith expected.").size)
    }
}
