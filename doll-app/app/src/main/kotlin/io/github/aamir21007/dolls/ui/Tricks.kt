package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dolls.brain.Examples
import dolls.brain.Recipe
import dolls.brain.Subject
import dolls.brain.Times
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Badge colours, one per subject, all from the meadow. */
@Composable private fun tint(i: Int): Color { val t = LocalTones.current; return listOf(t.persimmon, Color(0xFF3F8FA3), t.sun, Color(0xFF7A8C4F), t.moss, t.berry, Color(0xFFB0764A), Color(0xFFD9729A))[i % 8] }

@Composable
fun Tricks() {
    val store = LocalStore.current; val o = LocalOutside.current; val way = LocalWay.current; val t = LocalTones.current
    val subjects = Examples.subjects.filter { !it.hands || o.canPress }
    Page(2, "Tricks") {
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) { Txt("Hold a doll and say it, type it, or tap it here.", Type.BODY, t.soft, Modifier.padding(start = 12.dp, bottom = 2.dp)); for ((r, row) in subjects.chunked(2).withIndex()) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(11.dp)) {
            for ((c, s) in row.withIndex()) { val i = r * 2 + c; Card(s, tint(i), Modifier.weight(1f).fillMaxHeight()) { way.sheet = { Says(s) } } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        } }
        Section("Your own tricks", "One sentence, several things at once. “Bedtime” could dim the screen, silence the phone and put everyone to sleep.") {
            for (r in store.recipes) { Line(r.name, "“${r.says.firstOrNull().orEmpty()}” · ${r.steps.size} ${if (r.steps.size == 1) "step" else "steps"}", "spark", t.berry, onTap = { way.sheet = { Recipes(r) } }) { Toggle(r.on, r.name) { v -> store.recipes = store.recipes.map { if (it === r) it.copy(on = v) else it } } }; Rule() }
            Line("Teach them a trick", if (store.recipes.isEmpty()) "Pick a sentence, then what should happen" else null, "plus", onTap = { way.sheet = { Recipes(null) } }) { Glyph("next", 18.dp, t.faint) }
        }
        Section("What they talk about") {
            Line("Fun facts", icon = "book", tint = tint(1)) { Toggle(store.facts, "Fun facts") { store.facts = it } }; Rule()
            Line("Jokes", icon = "heart", tint = tint(7)) { Toggle(store.jokes, "Jokes") { store.jokes = it } }; Rule()
            Line("Little thoughts", icon = "chat", tint = tint(2)) { Toggle(store.thoughts, "Little thoughts") { store.thoughts = it } }; Rule()
            Line("Your own lines", if (store.ownLines.isEmpty()) "Inside jokes, reminders, compliments" else "${store.ownLines.size} so far", "text", tint(0), onTap = { way.sheet = { Lines() } }) { Glyph("next", 18.dp, t.faint) }
        }
        if (store.later.isNotEmpty()) Section("Coming up") {
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
            for ((i, l) in store.later.sortedBy { it.at }.withIndex()) { if (i > 0) Rule(); Line(l.what.ifBlank { if (l.timer) "Timer" else "Reminder" }, if (l.timer) "in " + Times.show(((l.at - now) / 1000).toInt().coerceAtLeast(0)) else if (l.days.isEmpty()) o.clock(l.at) else Times.days(l.days.map { java.time.DayOfWeek.of(it) }.toSet()).replaceFirstChar { it.uppercase() } + " at " + o.clock(l.at).substringAfterLast(" at "), if (l.timer) "clock" else if (l.order) "spark" else "bell", tint(if (l.order) 4 else 2)) { Round("cross", "Cancel") { o.cancel(l.id) } } }
        }
        Section("List & notes") {
            Line("Your list", if (store.list.isEmpty()) "“Add milk to my list”" else store.list.take(4).joinToString(", ") + (if (store.list.size > 4) "…" else ""), "check", onTap = { way.sheet = { Papers("Your list", "Something to get or do", { store.list }) { store.list = it } } }) { Glyph("next", 18.dp, t.faint) }; Rule()
            Line("Notes", if (store.notes.isEmpty()) "“Take a note: the blue paint was perfect”" else store.notes.first(), "page", tint(6), onTap = { way.sheet = { Papers("Notes", "Something worth keeping", { store.notes }) { store.notes = it } } }) { Glyph("next", 18.dp, t.faint) }
        }
    }
}

@Composable
private fun Card(s: Subject, tint: Color, modifier: Modifier, go: () -> Unit) {
    val t = LocalTones.current
    Column(modifier.press(s.title, give = 0.96f, onTap = go).card(26.dp).padding(15.dp), Arrangement.spacedBy(11.dp)) {
        Badge(s.icon, tint, 42.dp); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Txt(s.title, Type.BODY, weight = FontWeight.Bold); Txt(s.note, Type.NOTE, t.soft) }
    }
}

@Composable
private fun Round(icon: String, label: String, size: Dp = 36.dp, go: () -> Unit) { val t = LocalTones.current; Box(Modifier.press(label, give = 0.86f, onTap = go).size(size).drawBehind { drawPath(smooth(this.size, this.size.height / 2), t.sunk) }, Alignment.Center) { Glyph(icon, size * 0.46f, t.soft) } }

@Composable
private fun SheetTitle(title: String, note: String? = null) { val t = LocalTones.current; Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(2.dp)) { Txt(title, Type.TITLE); if (note != null) Txt(note, Type.BODY, t.soft) } }

/** What to say about one subject. Tapping a line does it, unless it would reach another person. */
@Composable
internal fun Says(s: Subject) {
    val t = LocalTones.current; val o = LocalOutside.current; val way = LocalWay.current; val people = s === Examples.subjects[0]; val store = LocalStore.current; val scope = rememberCoroutineScope(); val lost = s.ai && !(o.keyed && store.smart); val handless = s.hands && !o.access.hands
    SheetTitle(s.title, when {
        people -> "Tap one to put in a name from your contacts. " + if (store.pause) "You have a few seconds to stop it." else "It goes out right away; say “stop” to call it off."
        handless -> "They need their hands for this. You can switch them on in the settings."
        s.hands -> "Say one while the other app is open"
        lost -> "These go to Gemini, so they need a key first. It’s free, and set up in a minute or two."
        else -> "Tap one to try it now"
    })
    /** Puts the words on the bar of the first page, ready to be changed. */
    fun write(x: String) { way.sheet = null; way.follow("type/$x") { scope.launch { it() } } }
    Column(Modifier.fillMaxWidth().scrolls(460.dp)) {
        for ((i, x) in s.says.withIndex()) { if (i > 0) Rule(); Row(Modifier.fillMaxWidth().then(if (s.hands || lost) Modifier else Modifier.press(x, give = 0.98f) { if (people) write(x) else { way.sheet = null; o.say(x) } }).padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Txt("“$x”", Type.BODY, modifier = Modifier.weight(1f)); if (people) Glyph("text", 17.dp, t.faint) else if (!s.hands && !lost) Glyph("next", 17.dp, t.faint) } }
    }
    if (people || s.hands || lost) { Spacer(Modifier.height(12.dp)); Knob(if (lost) "Set up Gemini" else if (handless) "Give them hands" else "Say one now", Modifier.fillMaxWidth(), if (lost) "key" else if (handless) "hand" else "mic", Look2.FILLED) { if (lost) way.sheet = { KeySheet() } else if (handless) way.sheet = { HandsTalk { way.sheet = null } } else { way.sheet = null; o.talk() } } }
}

/** Building a command of one's own. */
@Composable
internal fun Recipes(old: Recipe?) {
    val t = LocalTones.current; val store = LocalStore.current; val way = LocalWay.current; val o = LocalOutside.current; val scope = rememberCoroutineScope()
    var says by remember { mutableStateOf(old?.says?.joinToString(", ").orEmpty()) }; val steps = remember { mutableStateListOf<String>().also { it += old?.steps ?: emptyList() } }; var next by remember { mutableStateOf("") }; var puzzled by remember { mutableStateOf(false) }
    fun add() { val x = next.trim(); if (x.isEmpty()) return; scope.launch { if (o.understands(x)) { steps += x; next = ""; puzzled = false } else puzzled = true } }
    SheetTitle(if (old == null) "A new trick" else "Your trick")
    Column(Modifier.fillMaxWidth().scrolls(500.dp), Arrangement.spacedBy(10.dp)) {
        Txt("When I say", Type.NOTE, t.soft); Field(says, "Bedtime, good night everyone") { says = it }
        Txt("they do", Type.NOTE, t.soft)
        for ((i, x) in steps.withIndex()) Row(Modifier.fillMaxWidth().drawBehind { drawPath(smooth(size, 18.dp.toPx()), t.sunk) }.padding(start = 16.dp, end = 7.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Txt("${i + 1}", Type.BODY, t.moss, weight = FontWeight.Bold); Txt(x, Type.BODY, modifier = Modifier.weight(1f)); Round("cross", "Remove step") { steps.removeAt(i) } }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(next, if (steps.isEmpty()) "Set the brightness to 10 percent" else "And then…", Modifier.weight(1f)) { next = it; puzzled = false }; Box(Modifier.press("Add step", give = 0.88f) { add() }.size(50.dp).filled(t.moss, 18.dp), Alignment.Center) { Glyph("plus", 22.dp, t.mossInk) } }
        if (puzzled) Txt("They don’t know that one. Anything from the Tricks page works here" + (if (o.keyed) "." else ", and with Gemini nearly everything else."), Type.NOTE, t.persimmon)
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        if (old != null) Knob("Forget it", Modifier.weight(1f), "trash", Look2.QUIET) { store.recipes = store.recipes.filter { it !== old }; way.sheet = null }
        val phrases = says.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        Knob("Save", Modifier.weight(1f), "check", Look2.FILLED, enabled = phrases.isNotEmpty() && steps.isNotEmpty()) { val r = Recipe(phrases[0].replaceFirstChar { it.uppercase() }, phrases, steps.toList(), old?.on ?: true); store.recipes = if (old == null) store.recipes + r else store.recipes.map { if (it === old) r else it }; way.sheet = null }
    }
}

@Composable
internal fun Lines() { val store = LocalStore.current; Papers("Your own lines", "You’ve got this!", { store.ownLines }, "They come up when you tap a doll. *Stars* make a word pop, ~tildes~ make it wave.") { store.ownLines = it } }

/** A list to add to and cross things off. */
@Composable
private fun Papers(title: String, hint: String, all: () -> List<String>, note: String? = null, set: (List<String>) -> Unit) {
    val t = LocalTones.current; var next by remember { mutableStateOf("") }; val list = all()
    SheetTitle(title, note)
    Column(Modifier.fillMaxWidth().scrolls(400.dp)) {
        for ((i, x) in list.withIndex()) { if (i > 0) Rule(); Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Txt(x, Type.BODY, modifier = Modifier.weight(1f)); Round("cross", "Remove $x") { set(list.filterIndexed { k, _ -> k != i }) } } }
        if (list.isEmpty()) Txt("Nothing here yet.", Type.BODY, t.faint, Modifier.padding(vertical = 10.dp))
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(next, hint, Modifier.weight(1f)) { next = it }; Box(Modifier.press("Add", give = 0.88f) { if (next.isNotBlank()) { set(list + next.trim()); next = "" } }.size(50.dp).filled(t.moss, 18.dp), Alignment.Center) { Glyph("plus", 22.dp, t.mossInk) } }
}
