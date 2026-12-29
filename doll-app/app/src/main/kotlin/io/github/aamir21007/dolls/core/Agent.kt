package io.github.aamir21007.dolls.core

import dolls.talk.Marks
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/** Something the AI may do on this phone, written as plainly as possible because it is all the AI knows about it. */
class Tool(val name: String, val about: String, val wants: List<Want> = emptyList(), val go: suspend (JSONObject) -> Shown)
class Want(val name: String, val about: String, val type: String = "string", val needed: Boolean = true, val options: List<String> = emptyList())
/** What came of it. [picture] is a JPEG in Base64. [screen]: the text is what the screen shows, so an older one is out of date. */
class Shown(val text: String, val picture: String? = null, val screen: Boolean = false)

/**
 * Lets the AI work through a request: it picks a tool, sees what came of it, picks the next one, until it has
 * nothing left to do and answers in words. Only cancelling the coroutine stops it early.
 */
class Agent(private val ai: Gemini, private val tools: List<Tool>, private val steps: Int = 30, /** Busy or used up for the moment: waits for a while and says true to go on. */ private val rest: suspend (Gemini.Trouble) -> Boolean = { false }) {
    private suspend fun ask(system: String, turns: List<Gemini.Turn>, able: JSONArray?): Gemini.Answer { var n = 0; while (true) try { return ai.ask(system, turns, able) } catch (t: Gemini.Trouble) { if (t.why != Gemini.Why.LIMIT && t.why != Gemini.Why.BUSY || n++ >= 2 || !rest(t)) throw t } }
    private class Old(val turn: JSONObject, val at: Int)

    /** [past]: what was said just before, so that "and tomorrow?" makes sense. */
    suspend fun work(system: String, past: List<Pair<String, String>>, wish: String): Gemini.Answer {
        val turns = ArrayList<Gemini.Turn>(); for ((q, a) in past) { turns += Gemini.Turn.person(q); turns += Gemini.Turn.doll(a) }; turns += Gemini.Turn.person(wish)
        val able = declare(tools); val screens = ArrayList<Old>(); val done = HashMap<String, Int>()
        for (n in 0 until steps) {
            val a = ask(system, turns, able); if (a.calls.isEmpty()) return a
            turns += a.turn; val parts = JSONArray()
            for (c in a.calls) {
                val what = c.name + c.args; val again = (done[what] ?: 0) + 1; done[what] = again
                val t = tools.firstOrNull { it.name == c.name }
                val r = if (t == null) Shown("There is no tool called ${c.name}.") else try { t.go(c.args) } catch (e: CancellationException) { throw e } catch (e: Gemini.Trouble) { throw e } catch (e: Exception) { Shown("That did not work: ${e.message ?: e.javaClass.simpleName}") }
                val text = if (again >= 3 && !r.screen) r.text + "\nYou have done exactly this $again times. Try another way, or finish and say how far you got." else r.text
                val f = JSONObject().put("name", c.name).put("response", JSONObject().put("result", text)); if (c.id.isNotEmpty()) f.put("id", c.id)
                if (r.picture != null) f.put("parts", JSONArray().put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", r.picture))))
                parts.put(JSONObject().put("functionResponse", f)); if (r.screen || r.picture != null) screens += Old(f, n)
            }
            turns += Gemini.Turn(JSONObject().put("role", "user").put("parts", parts))
            // Only the latest view of the screen counts; older ones would just get in the way.
            while (screens.size > 2) { val old = screens.removeAt(0).turn; old.getJSONObject("response").put("result", "(what the screen showed then)"); old.remove("parts") }
        }
        turns += Gemini.Turn.person("That is as many steps as you get. Say in one sentence how far you got and what is left to do.")
        return ask(system, turns, null)
    }

    companion object {
        fun declare(tools: List<Tool>): JSONArray = JSONArray().put(JSONObject().put("functionDeclarations", JSONArray().also { all ->
            for (t in tools) all.put(JSONObject().put("name", t.name).put("description", t.about).also { d ->
                if (t.wants.isEmpty()) return@also
                val p = JSONObject(); val must = JSONArray()
                for (w in t.wants) { p.put(w.name, JSONObject().put("type", w.type).put("description", w.about).also { if (w.options.isNotEmpty()) it.put("enum", JSONArray(w.options)); if (w.type == "array") it.put("items", JSONObject().put("type", "string")) }); if (w.needed) must.put(w.name) }
                d.put("parametersJsonSchema", JSONObject().put("type", "object").put("properties", p).put("required", must))
            })
        }))

        /** Turns what the AI wrote into something a doll would say: no lists, no links, one or two loud words at most. */
        fun spoken(text: String, most: Int = 260): String {
            var t = text.replace(Regex("```.*?```", RegexOption.DOT_MATCHES_ALL), " ").replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace(Regex("https?://\\S+"), "").replace(Regex("(?m)^\\s*(?:[-•*]|\\d+[.)])\\s+"), "").replace(Regex("(?m)^#+\\s*"), "").replace("**", "*").replace(Regex("[`~^|_]"), "").replace(Regex("\\s+"), " ").trim()
            if (t.count { it == '*' } % 2 != 0 || t.count { it == '*' } > 6) t = t.replace("*", "")
            if (t.length > most) { t = Finder.short(t, most); if (t.count { it == '*' } % 2 != 0) t = t.replace("*", "") }
            // A breath between two sentences, the way dolls talk.
            return t.replaceFirst(Regex("(?<=[a-z0-9*°%][.!?]) (?=\\p{Lu})"), "| ")
        }
        /** How long such a line needs to be read. */
        fun reading(text: String) = 2.6f + Marks.words(text) * 0.34f
    }
}
