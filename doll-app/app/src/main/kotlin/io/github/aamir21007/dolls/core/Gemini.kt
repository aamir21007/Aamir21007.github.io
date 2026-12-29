package io.github.aamir21007.dolls.core

import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Google's Gemini, asked straight from the phone with the person's own key. Uses the cheapest model of the newest
 * generation and moves on to the next one when that is busy or used up for now.
 */
class Gemini(private val key: () -> String, private val net: Net = Net(45_000), private val base: String = "https://generativelanguage.googleapis.com/v1beta") {
    enum class Why { KEY, LIMIT, OFFLINE, BUSY, REFUSED, OTHER }
    class Trouble(val why: Why, val detail: String = "", val wait: Int = 0) : Exception(detail)

    /** One turn of a conversation. [by]: the model that wrote it; signatures in it only mean something to that one. */
    class Turn(val content: JSONObject, val by: String? = null) {
        companion object {
            fun person(text: String) = Turn(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
            fun doll(text: String) = Turn(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", text))))
        }
    }
    class Call(val name: String, val id: String, val args: JSONObject)
    class Link(val title: String, val url: String)
    class Answer(val turn: Turn, val text: String, val calls: List<Call>, val links: List<Link>)

    /** Models to try, best first. Replaced by what the key really offers, see [look]. */
    @Volatile var models: List<String> = USUAL

    /** Asks which models there are. Also the quickest way to find out whether a key works. */
    suspend fun look(): List<String> {
        val r = send { net.get("$base/models?pageSize=200", head()) }
        if (!r.ok) throw trouble(r)
        val all = JSONObject(r.text).optJSONArray("models") ?: JSONArray()
        val names = (0 until all.length()).map { all.getJSONObject(it) }.filter { m -> m.optJSONArray("supportedGenerationMethods")?.let { a -> (0 until a.length()).any { a.optString(it) == "generateContent" } } ?: true }.map { it.optString("name").removePrefix("models/") }
        val best = rank(names); if (best.isNotEmpty()) models = best
        return models
    }

    suspend fun ask(system: String, turns: List<Turn>, tools: JSONArray? = null, think: String = "LOW", long: Int = 2048, only: List<String>? = null): Answer {
        var last: Trouble? = null
        for (m in only ?: models) {
            var plain = false; var tries = 0
            while (true) {
                val r = send { net.post("$base/models/$m:generateContent", body(m, system, turns, tools, if (plain) "" else think, long).toString(), head()) }
                if (r.ok) { val a = read(m, r.text); if (a != null) return a; if (tries++ < 1) continue; last = Trouble(Why.BUSY, "an empty answer"); break }
                val t = trouble(r); last = t
                if (t.why == Why.KEY) throw t
                if (r.code == 400 && !plain && "think" in t.detail.lowercase()) { plain = true; continue }
                if (r.code >= 500 && tries++ < 1) { delay(900); continue }
                break
            }
        }
        throw last ?: Trouble(Why.BUSY)
    }

    /** A question answered with Google Search. Null if this key cannot do that (any more today). */
    suspend fun search(question: String, about: String): Answer? {
        if (System.currentTimeMillis() < dry) return null
        val a = try { ask("Answer from the web, in English, in at most three short sentences of plain text without any markup. Give the concrete fact, number, name or time first. $about", listOf(Turn.person(question)), JSONArray().put(JSONObject().put("googleSearch", JSONObject())), "", 1024, SEARCHERS.filter { it in models } + models.take(1)) }
            catch (e: Trouble) { if (e.why == Why.OFFLINE) throw e; if (e.why != Why.BUSY) dry = System.currentTimeMillis() + 3 * 3_600_000L; return null }
        return a.takeIf { it.text.isNotBlank() }
    }
    private var dry = 0L

    // ---- Letters back and forth ----------------------------------------------------------------------

    private fun head() = mapOf("x-goog-api-key" to key().trim())
    private inline fun send(go: () -> Net.Reply): Net.Reply = try { go() } catch (e: IOException) { throw Trouble(Why.OFFLINE, e.javaClass.simpleName) }

    private fun body(model: String, system: String, turns: List<Turn>, tools: JSONArray?, think: String, long: Int): JSONObject {
        val c = JSONArray(); for (t in turns) c.put(if (t.by == null || t.by == model) t.content else foreign(t.content))
        val g = JSONObject().put("maxOutputTokens", long); if (think.isNotEmpty() && thinks(model)) g.put("thinkingConfig", JSONObject().put("thinkingLevel", think))
        return JSONObject().put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))).put("contents", c).put("generationConfig", g).also { if (tools != null) it.put("tools", tools) }
    }
    /** The third generation takes a level; the second counts in tokens and is quick enough by itself. */
    private fun thinks(m: String) = !m.startsWith("gemini-2") && !m.startsWith("gemini-1")
    /** Another model wrote this. Its signatures are swapped for the one that says "never mind". */
    private fun foreign(c: JSONObject): JSONObject { val o = JSONObject(c.toString()); val p = o.optJSONArray("parts") ?: return o; for (i in 0 until p.length()) p.optJSONObject(i)?.let { if (it.has("thoughtSignature")) it.put("thoughtSignature", "skip_thought_signature_validator") }; return o }

    private fun read(model: String, text: String): Answer? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val c = o.optJSONArray("candidates")?.optJSONObject(0) ?: throw Trouble(Why.REFUSED, o.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty())
        val content = c.optJSONObject("content"); val parts = content?.optJSONArray("parts")
        if (content == null || parts == null || parts.length() == 0) { if (c.optString("finishReason") in STOPPED) throw Trouble(Why.REFUSED, c.optString("finishReason")); return null }
        if (content.optString("role").isEmpty()) content.put("role", "model")
        val said = StringBuilder(); val calls = ArrayList<Call>()
        for (i in 0 until parts.length()) { val p = parts.optJSONObject(i) ?: continue; p.optJSONObject("functionCall")?.let { f -> calls += Call(f.optString("name"), f.optString("id"), f.optJSONObject("args") ?: JSONObject()) }; if (!p.optBoolean("thought")) said.append(p.optString("text")) }
        if (said.isBlank() && calls.isEmpty()) return null
        val links = ArrayList<Link>(); c.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")?.let { g -> for (i in 0 until g.length()) g.optJSONObject(i)?.optJSONObject("web")?.let { w -> if (w.optString("uri").startsWith("http")) links += Link(w.optString("title"), w.optString("uri")) } }
        return Answer(Turn(content, model), said.toString().trim(), calls, links)
    }

    private fun trouble(r: Net.Reply): Trouble {
        val e = runCatching { JSONObject(r.text).optJSONObject("error") }.getOrNull(); val detail = e?.optString("message").orEmpty().take(300); val whole = r.text.take(4000)
        val wait = r.wait.takeIf { it > 0 } ?: Regex("\"retryDelay\"\\s*:\\s*\"(\\d+)").find(whole)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return Trouble(when { r.code == 401 || r.code == 403 || r.code == 400 && ("API_KEY" in whole || "API key" in whole) -> Why.KEY; r.code == 429 -> Why.LIMIT; r.code >= 500 -> Why.BUSY; else -> Why.OTHER }, detail, wait)
    }

    companion object {
        val USUAL = listOf("gemini-3.5-flash-lite", "gemini-flash-lite-latest", "gemini-2.5-flash-lite", "gemini-flash-latest")
        /** The free tier only searches with this one. */
        private val SEARCHERS = listOf("gemini-2.5-flash-lite")
        private val STOPPED = setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII", "RECITATION")
        private val LITE = Regex("gemini-(\\d+(?:\\.\\d+)?)-flash-lite"); private val FLASH = Regex("gemini-(\\d+(?:\\.\\d+)?)-flash")

        /** The newest small model first, then its relatives; previews are left alone. */
        fun rank(names: List<String>): List<String> {
            fun by(r: Regex) = names.mapNotNull { n -> r.matchEntire(n)?.let { n to it.groupValues[1].toDouble() } }.sortedByDescending { it.second }.map { it.first }
            return (by(LITE).take(3) + by(FLASH).take(1) + names.filter { it == "gemini-flash-lite-latest" }).distinct()
        }
    }
}
