package io.github.aamir21007.dolls.core

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dolls.art.Backwear
import dolls.art.Cast
import dolls.art.DollModel
import dolls.art.EyeStyle
import dolls.art.Glasses
import dolls.art.Hat
import dolls.art.Look
import dolls.art.Neckwear
import dolls.brain.Recipe
import dolls.mind.Roam
import dolls.mind.Rota
import dolls.mind.Shift
import io.github.aamir21007.dolls.platform.sharesMic
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.reflect.KProperty

enum class Mode(val label: String) { AUTO("Auto"), DAY("Day"), NIGHT("Night") }
/** Languages the dolls listen for. */
enum class Tongue(val label: String) { BOTH("Both"), ENGLISH("English"), HINDI("Hindi") }

/** A timer or a reminder that has not gone off yet, or a command ([order]) that waits for its time. */
data class Later(val id: Int, val at: Long, val what: String, val timer: Boolean, val days: Set<Int> = emptySet(), val every: Int = 0, val order: Boolean = false)

/** Something that remembers its value across restarts, and that screens can watch. */
class Kept<T>(private val state: MutableState<T>, private val changed: () -> Unit) {
    operator fun getValue(owner: Any?, p: KProperty<*>): T = state.value
    operator fun setValue(owner: Any?, p: KProperty<*>, v: T) { if (state.value != v) { state.value = v; changed() } }
}

/** One doll as this person has made it. */
class Doll(val model: DollModel, store: Store) {
    val id get() = model.id
    /** Out on the screen (when dolls are switched on at all). */
    var out by store.kept(false)
    var look by store.kept(Look())
    var name by store.kept(model.name)
    /** Voice, in semitones above or below its own. */
    var pitch by store.kept(0f)
    /** Where it was last put down, as a fraction of the screen width. */
    var home by store.kept(0.5f)
    /** Dropped against an edge: -1 left, 1 right. */
    var edge by store.kept(0)
    /** Put on one spot by hand, where it stays; [high] says how far up, as a fraction of the screen. */
    var pinned by store.kept(false)
    var high by store.kept(0f)

    internal fun write() = JSONObject().put("out", out).put("name", name).put("pitch", pitch.toDouble()).put("home", home.toDouble()).put("edge", edge).put("pinned", pinned).put("high", high.toDouble()).put("look", Looks.write(look))
    internal fun read(j: JSONObject) {
        out = j.optBoolean("out", out); name = j.optString("name", name).ifBlank { model.name }; pitch = j.optDouble("pitch", 0.0).toFloat(); home = j.optDouble("home", 0.5).toFloat(); edge = j.optInt("edge"); pinned = j.optBoolean("pinned"); high = j.optDouble("high", 0.0).toFloat()
        j.optJSONObject("look")?.let { look = Looks.read(it) }
    }
}

object Looks {
    fun write(l: Look): JSONObject = JSONObject().put("tints", JSONObject().also { t -> l.tints.forEach { (k, v) -> t.put("$k", v) } }).put("eyes", l.eyes?.name ?: "").put("cheeks", l.cheeks)
        .put("hat", l.hat.name).put("glasses", l.glasses.name).put("neck", l.neck.name).put("back", l.back.name).put("gear", l.gear ?: -1).put("dyes", JSONObject().also { t -> l.dyes.forEach { (k, v) -> t.put(k, v) } })
    fun read(j: JSONObject): Look {
        val t = HashMap<Int, Int>(); j.optJSONObject("tints")?.let { o -> for (k in o.keys()) k.toIntOrNull()?.let { t[it] = o.optInt(k) } }
        val dyes = HashMap<String, Int>(); j.optJSONObject("dyes")?.let { o -> for (k in o.keys()) dyes[k] = o.optInt(k) }
        return Look(t, one<EyeStyle>(j, "eyes"), j.optBoolean("cheeks", true), one<Hat>(j, "hat") ?: Hat.OWN, one<Glasses>(j, "glasses") ?: Glasses.OWN, one<Neckwear>(j, "neck") ?: Neckwear.OWN, one<Backwear>(j, "back") ?: Backwear.OWN, j.optInt("gear", -1).takeIf { it >= 0 }, dyes)
    }
}

/** An option by name; anything unknown (say, from a newer version) counts as not set. */
internal inline fun <reified E : Enum<E>> one(j: JSONObject, key: String): E? { val n = j.optString(key); return enumValues<E>().firstOrNull { it.name == n } }

/**
 * Everything the person has chosen, in one place. Screens redraw by themselves when something changes, and the
 * dolls on screen follow along through [watch].
 */
class Store(private val disk: Disk) {
    interface Disk { fun read(): String?; fun write(text: String) }

    private val watchers = CopyOnWriteArrayList<() -> Unit>()
    private var quiet = true
    fun watch(f: () -> Unit) { watchers += f }
    fun unwatch(f: () -> Unit) { watchers -= f }
    internal fun <T> kept(v: T) = Kept(mutableStateOf(v), ::changed)
    private fun changed() {
        if (quiet) return
        // Whoever is called back or sent home by hand changes the shifts along with it.
        if (shifts.isNotEmpty()) { quiet = true; try { apply(Rota(out.map { it.id }.toSet(), shifts).tidy()) } finally { quiet = false } }
        disk.write(write().toString()); watchers.forEach { it() }
    }

    // The big switches
    var on by kept(false)
    var silent by kept(false)
    var mode by kept(Mode.AUTO)
    var welcomed by kept(false)
    /** How far the first minutes have come. Android may close the app while one of its own switches is open. */
    var welcomeStep by kept(0)

    // Sound and feel
    var volume by kept(0.75f)
    /** Mumbles stay quiet while the phone is on silent or vibrate. */
    var polite by kept(true)
    var buzz by kept(true)
    var pixelType by kept(true)

    // How the dolls live
    var size by kept(1)
    var roam by kept(Roam.STROLL)
    var climbs by kept(true)
    /** Doll physics: whoever is let go falls, gets hurt and cries. Off: they stay exactly where they are put. */
    var physics by kept(false)
    var napAfter by kept(75f)
    var thinksAloud by kept(true)
    var hideSideways by kept(true)
    var hideFull by kept(true)
    var boot by kept(true)

    // What they talk about
    var facts by kept(true)
    var jokes by kept(true)
    var thoughts by kept(true)
    var ownLines by kept(emptyList<String>())

    // Listening and doing
    var tapListens by kept(false)
    /** Whether they answer to "hey" and their name: 0 never, 1 while the screen is on or earphones are in, 2 always. */
    var answers by kept(if (sharesMic) 2 else 0)
    /** Listen through Bluetooth earphones, so that the phone may lie somewhere else. */
    var afar by kept(true)
    /** Talk like friends do while earphones are in. */
    var pals by kept(true)
    var toldPhones by kept(false)
    /** What the person wants to be called. */
    var you by kept("")
    /** The voice for questions, 0 to 7. -1: everyone has their own. */
    var speaker by kept(-1)
    /** Whether the phone's speech service takes sound from us: 1 yes, 0 nobody knows yet, below that how often it did not. */
    var pipes by kept(0)
    /** What the person speaks. The dolls answer in English either way. */
    var tongue by kept(Tongue.BOTH)
    /** The language that was understood last, if there are two: the next sentence is most likely in the same one. */
    var lately by kept("")

    // Skydive Mode
    /** The dolls wear a rocket, listen all the time, follow the screen and fly to whatever they press. */
    var skydive by kept(false)
    /** They come up with an app to open next. */
    var ideas by kept(true)
    /** Where the little bar for it is, as parts of the screen. Below zero: where it has always been. */
    var barX by kept(-1f)
    var barY by kept(-1f)
    /** Which apps were used at which hour, for a good suggestion, see [dolls.brain.Hunch]. */
    var uses by kept("")
    /** Messages go out as a WhatsApp message instead of a text, unless one of them is asked for. */
    var chats by kept(false)
    /** The app films are watched in, once that has been asked. */
    var cinema by kept("")
    /** The same for songs. */
    var player by kept("")
    /** "Not now" to the hands: stop offering them on the first page. */
    var noHands by kept(false)
    var askedNotes by kept(false)
    /** Has been told once why no mumbling can be heard. */
    var toldHush by kept(false)
    /** How far a doll has got with explaining itself: tap, hold, tap twice, throw. */
    var lesson by kept(0)
    var onPhone by kept(false)
    /** Off by default: a command is carried out right away. On: a few seconds to change one's mind before calls and messages. */
    var pause by kept(false)

    // The internet
    /** Weather, news, rates and facts may be looked up. */
    var looksUp by kept(true)
    /** The town the weather is for; empty means a guess from the clock. */
    var town by kept("")
    var recipes by kept(emptyList<Recipe>())
    var list by kept(emptyList<String>())
    var notes by kept(emptyList<String>())
    var later by kept(emptyList<Later>())

    // Name and face of the app
    var appName by kept("dollop")
    var appIcon by kept("pom")

    /** Who answers when nobody in particular is called. */
    var lead by kept("pom")
    val dolls: List<Doll> = Cast.all.map { Doll(it, this) }
    fun doll(id: String) = dolls.firstOrNull { it.id == id } ?: dolls[0]
    val out get() = dolls.filter { it.out }

    /** Dolls who have had enough and are having a break, and who stands in for them. */
    var shifts by kept(emptyList<Shift>())
    private fun apply(r: Rota) { for (d in dolls) if (d.out != (d.id in r.out)) d.out = d.id in r.out; if (shifts != r.shifts) shifts = r.shifts }
    /** Somebody who could take the place of [id]. */
    fun standIn(): Doll? = Rota(out.map { it.id }.toSet(), shifts).free(dolls.map { it.id }).randomOrNull()?.let(::doll)
    /** [cover] takes over from [doll] for five minutes, on the same spot of the ground. */
    fun swap(doll: String, cover: String, now: Long = System.currentTimeMillis()) = change {
        val at = doll(doll).home; doll(cover).apply { home = at; pinned = false; edge = 0 }
        if (lead == doll) lead = cover
        apply(Rota(out.map { it.id }.toSet(), shifts).swap(doll, cover, now))
    }
    /** Brings back everyone whose break is over; true if there was somebody. */
    fun turn(now: Long = System.currentTimeMillis()): Boolean {
        val over = Rota(emptySet(), shifts).due(now); if (over.isEmpty()) return false
        change { for (s in over) { if (s.cover.isNotEmpty()) doll(s.away).home = doll(s.cover).home; if (lead == s.cover) lead = s.away }; apply(Rota(out.map { it.id }.toSet(), shifts).turn(now)) }
        return true
    }
    /** Ends a break early. */
    fun callBack(id: String) = change { for (s in shifts) if (s.away == id && lead == s.cover) lead = id; doll(id).out = true }

    init {
        dolls[0].out = true
        disk.read()?.let { text -> runCatching { read(JSONObject(text)) } }
        quiet = false
    }

    /** Several changes at once, saved together. */
    fun change(body: Store.() -> Unit) { quiet = true; try { body() } finally { quiet = false }; changed() }

    fun write(): JSONObject = JSONObject().apply {
        put("on", on); put("silent", silent); put("mode", mode.name); put("welcomed", welcomed); put("volume", volume.toDouble()); put("polite", polite); put("buzz", buzz); put("pixelType", pixelType)
        put("size", size); put("roam", roam.name); put("climbs", climbs); put("physics", physics); put("napAfter", napAfter.toDouble()); put("thinksAloud", thinksAloud); put("hideSideways", hideSideways); put("hideFull", hideFull); put("boot", boot)
        put("facts", facts); put("jokes", jokes); put("thoughts", thoughts); put("ownLines", JSONArray(ownLines)); put("tapListens", tapListens); put("answers", answers); put("afar", afar); put("pals", pals); put("toldPhones", toldPhones); put("you", you); put("speaker", speaker); put("pipes", pipes); put("noHands", noHands); put("askedNotes", askedNotes); put("toldHush", toldHush); put("lesson", lesson); put("welcomeStep", welcomeStep); put("onPhone", onPhone); put("pause", pause)
        put("looksUp", looksUp); put("tongue", tongue.name); put("lately", lately); put("skydive", skydive); put("ideas", ideas); put("barX", barX.toDouble()); put("barY", barY.toDouble()); put("uses", uses); put("chats", chats); put("cinema", cinema); put("player", player); put("town", town)
        put("shifts", JSONArray().also { a -> shifts.forEach { a.put(JSONObject().put("away", it.away).put("cover", it.cover).put("until", it.until)) } })
        put("recipes", JSONArray().also { a -> recipes.forEach { a.put(JSONObject().put("name", it.name).put("says", JSONArray(it.says)).put("steps", JSONArray(it.steps)).put("on", it.on)) } })
        put("list", JSONArray(list)); put("notes", JSONArray(notes))
        put("later", JSONArray().also { a -> later.forEach { a.put(JSONObject().put("id", it.id).put("at", it.at).put("what", it.what).put("timer", it.timer).put("days", JSONArray(it.days.toList())).put("every", it.every).put("order", it.order)) } })
        put("appName", appName); put("appIcon", appIcon); put("lead", lead)
        put("dolls", JSONObject().also { o -> dolls.forEach { o.put(it.id, it.write()) } })
    }

    private fun texts(j: JSONObject, key: String): List<String> = j.optJSONArray(key)?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
    fun read(j: JSONObject) {
        on = j.optBoolean("on", on); silent = j.optBoolean("silent", silent); mode = one<Mode>(j, "mode") ?: mode; welcomed = j.optBoolean("welcomed", welcomed); volume = j.optDouble("volume", 0.75).toFloat(); polite = j.optBoolean("polite", polite); buzz = j.optBoolean("buzz", buzz); pixelType = j.optBoolean("pixelType", pixelType)
        size = j.optInt("size", size); roam = one<Roam>(j, "roam") ?: roam; climbs = j.optBoolean("climbs", climbs); physics = j.optBoolean("physics", physics); napAfter = j.optDouble("napAfter", 75.0).toFloat(); thinksAloud = j.optBoolean("thinksAloud", thinksAloud); hideSideways = j.optBoolean("hideSideways", hideSideways); hideFull = j.optBoolean("hideFull", hideFull); boot = j.optBoolean("boot", boot)
        facts = j.optBoolean("facts", facts); jokes = j.optBoolean("jokes", jokes); thoughts = j.optBoolean("thoughts", thoughts); ownLines = texts(j, "ownLines"); tapListens = j.optBoolean("tapListens", tapListens); answers = j.optInt("answers", answers); afar = j.optBoolean("afar", afar); pals = j.optBoolean("pals", pals); toldPhones = j.optBoolean("toldPhones", toldPhones); you = j.optString("you", you); speaker = j.optInt("speaker", speaker); pipes = j.optInt("pipes", pipes); onPhone = j.optBoolean("onPhone", onPhone); pause = j.optBoolean("pause", pause)
        looksUp = j.optBoolean("looksUp", looksUp); tongue = one<Tongue>(j, "tongue") ?: tongue; lately = j.optString("lately", lately); skydive = j.optBoolean("skydive", skydive); ideas = j.optBoolean("ideas", ideas); barX = j.optDouble("barX", -1.0).toFloat(); barY = j.optDouble("barY", -1.0).toFloat(); uses = j.optString("uses", uses); chats = j.optBoolean("chats", chats); cinema = j.optString("cinema", cinema); player = j.optString("player", player); town = j.optString("town", town)
        shifts = j.optJSONArray("shifts")?.let { a -> List(a.length()) { a.getJSONObject(it) }.map { Shift(it.optString("away"), it.optString("cover"), it.optLong("until")) }.filter { s -> dolls.any { it.id == s.away } } } ?: emptyList()
        recipes = j.optJSONArray("recipes")?.let { a -> List(a.length()) { a.getJSONObject(it) }.map { Recipe(it.optString("name"), texts(it, "says"), texts(it, "steps"), it.optBoolean("on", true)) } } ?: emptyList()
        list = texts(j, "list"); notes = texts(j, "notes"); noHands = j.optBoolean("noHands", noHands); askedNotes = j.optBoolean("askedNotes", askedNotes); toldHush = j.optBoolean("toldHush", toldHush); lesson = j.optInt("lesson", lesson); welcomeStep = j.optInt("welcomeStep", 0)
        later = j.optJSONArray("later")?.let { a -> List(a.length()) { a.getJSONObject(it) }.map { o -> Later(o.optInt("id"), o.optLong("at"), o.optString("what"), o.optBoolean("timer"), o.optJSONArray("days")?.let { d -> List(d.length()) { d.optInt(it) }.toSet() } ?: emptySet(), o.optInt("every"), o.optBoolean("order")) } } ?: emptyList()
        appName = j.optString("appName", appName); appIcon = j.optString("appIcon", appIcon); lead = j.optString("lead", lead)
        j.optJSONObject("dolls")?.let { o -> dolls.forEach { d -> o.optJSONObject(d.id)?.let(d::read) } }
    }

    /** Dark or light right now, given the clock and what the phone itself is set to. */
    fun dark(system: Boolean, hour: Float): Boolean = when (mode) { Mode.DAY -> false; Mode.NIGHT -> true; Mode.AUTO -> system || hour < 6.2f || hour >= 19.6f }
}
