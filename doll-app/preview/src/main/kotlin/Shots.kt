@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.*
import dolls.brain.App
import dolls.brain.Examples
import dolls.brain.Recipe
import dolls.mind.*
import io.github.aamir21007.dolls.core.*
import io.github.aamir21007.dolls.platform.faces
import io.github.aamir21007.dolls.ui.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class Pretend(private val store: Store) : Outside {
    override var access by mutableStateOf(Access()); override val canPress = true; override var out by mutableStateOf(false); override val version = "1.0"; override var trouble: String? = null
    override fun ask(n: Need) {}; override fun send(out: Boolean) { store.on = out }; override fun say(text: String) {}; override fun talk() {}
    override fun mumble(c: Critter, s: Sound, words: Int, question: Boolean, pitch: Float) {}; override fun mumble(id: String, s: Sound, words: Int, question: Boolean) {}; override fun muffled(): String? = null; override fun ledge(px: Int?) {}; override fun shade(dark: Boolean) {}
    override fun mouth(id: String) = 0f
    override fun wear(name: String, icon: String) {}; override fun pin(label: String, art: IntArray) {}; override suspend fun understands(text: String) = true; override fun clock(at: Long) = "Tomorrow at 9:00"; override fun copy(text: String) {}; override fun forgetTrouble() {}; override fun cancel(later: Int) {}; override fun open(link: String) {}
    override fun players(films: Boolean) = if (films) listOf(App("JioHotstar", "a/a"), App("Netflix", "b/b"), App("YouTube", "c/c")) else listOf(App("Spotify", "d/d"), App("YT Music", "e/e"), App("YouTube", "c/c")); override val guess = "Karachi"; override var ears = Ears.MISSING; override fun fetchEars() {}; override fun sample() {}
}

/** Runs every coroutine on this one thread, on a clock that only moves when a frame is drawn. */
@OptIn(InternalCoroutinesApi::class)
class Loop : CoroutineDispatcher(), Delay {
    private class Later(val at: Long, val r: () -> Unit)
    private val queue = ArrayDeque<Runnable>(); private val later = java.util.PriorityQueue<Later>(compareBy { it.at }); private var now = 0L
    override fun dispatch(context: CoroutineContext, block: Runnable) { queue.addLast(block) }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) { later += Later(now + timeMillis * 1_000_000) { continuation.resume(Unit) {} } }
    fun pump(to: Long) { now = to; while (true) { val r = queue.removeFirstOrNull(); if (r != null) { r.run(); continue }; val l = later.peek() ?: break; if (l.at > now) break; later.poll().r() } }
}

private fun platformFilming(on: Boolean) { io.github.aamir21007.dolls.platform.filming = on }
fun store(json: String? = null) = Store(object : Store.Disk { override fun read() = json; override fun write(text: String) {} })

/** Renders [content] for [frames] steps of 1/30 s and saves the last one, plus any listed in [also]. */
fun shot(file: String, w: Int = 1080, h: Int = 2340, density: Float = 2.75f, frames: Int = 60, also: Map<Int, String> = emptyMap(), letters: Float = 1f, step: (ImageComposeScene, Int) -> Unit = { _, _ -> }, content: @Composable () -> Unit) {
    val loop = Loop(); val s = ImageComposeScene(w, h, Density(density, letters), coroutineContext = loop) { CompositionLocalProvider(LocalFaces provides faces, LocalWorker provides EmptyCoroutineContext) { content() } }
    loop.pump(0); var img = s.render(0)
    for (i in 1..frames) { val t = i * 33_333_333L; platformFilming(i > frames - 3 || also.keys.any { it - i in 0..2 }); loop.pump(t); step(s, i); loop.pump(t); img = s.render(t); also[i]?.let { File(it).writeBytes(img.encodeToData()!!.bytes) } }
    File(file).apply { parentFile?.mkdirs() }.writeBytes(img.encodeToData()!!.bytes); s.close(); println(file)
}

/** The bar while somebody speaks: every size its window had, and if [file] is given, picture by picture what it looked like. */
fun barFilm(file: String? = null): List<IntSize> {
    val b = BarState(); val sizes = ArrayList<IntSize>(); val w = 900; val h = 200; val shots = ArrayList<org.jetbrains.skia.Image>(); val loop = Loop()
    val s = ImageComposeScene(w, h, Density(2.5f), coroutineContext = loop) { CompositionLocalProvider(LocalFaces provides faces, LocalWorker provides EmptyCoroutineContext) {
        Box(Modifier.fillMaxSize().background(Color(0xFFB9C7CF)), Alignment.TopCenter) { Box(Modifier.onSizeChanged { sizes += it }.border(1.dp, Color.Red)) { FlightBar(b, BarKeys({}, {}, {}, {}, {}, { _, _ -> }, {})) } }
    } }
    val t = Speech.Thought(); loop.pump(0); s.render(0)
    for (i in 1..150) {
        when (i) { 30 -> { b.thought = t; t.hear("open YouTube") }; 55 -> t.hear("open YouTube and search for train videos"); 80 -> { t.heard = true; t.step("Opening YouTube") }; 110 -> b.thought = null }
        val at = i * 16_666_667L; loop.pump(at); val img = s.render(at)
        if (file != null && i >= 29 && (i - 30) % 25 in listOf(-1, 0, 1, 2, 4, 6, 9, 13, 20)) shots += img
    }
    s.close()
    if (file != null) { val sheet = org.jetbrains.skia.Surface.makeRasterN32Premul(w * 4, h * ((shots.size + 3) / 4)); for ((i, x) in shots.withIndex()) sheet.canvas.drawImage(x, (i % 4) * w.toFloat(), (i / 4) * h.toFloat()); File(file).apply { parentFile?.mkdirs() }.writeBytes(sheet.makeImageSnapshot().encodeToData()!!.bytes); println("$file $sizes") }
    return sizes
}

fun main(args: Array<String>) {
    val out = args[0]; val which = args.drop(1).toSet(); fun on(n: String) = which.isEmpty() || n in which
    if (on("bubbles")) shot("$out/bubbles.png", 1500, 1500, 2.5f, 90) {
        Column(Modifier.fillMaxSize().background(Color(0xFF8FB8A0)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            for (dark in listOf(false, true)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                @Composable fun one(sp: Speech, below: Boolean = false, tail: Float = 0.5f) { val b = remember { BubbleState().also { it.dark = dark; it.speech = sp; it.below = below; it.tail = tail } }; SpeechBubble(b, true, {}) {} }
                one(Speech.Line("Octopuses have *three* hearts.| Imagine the ~love songs~."), tail = 0.3f); one(Speech.Thought().also { it.hear("text mom I'm"); it.hear("text mom I'm running"); it.level = 0.7f; it.stop = {} }); one(Speech.Thought("Turn on the torch", true).also { it.step("Working on it"); it.stop = {} }, true)
            }
            for (dark in listOf(false, true)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                @Composable fun one(sp: Speech, below: Boolean = false, tail: Float = 0.5f) { val b = remember { BubbleState().also { it.dark = dark; it.speech = sp; it.below = below; it.tail = tail } }; SpeechBubble(b, true, {}) {} }
                one(Speech.Careful("To Mom", "I'm running late, start without me!", 6f, {}, {})); one(Speech.Paper("Your list", listOf("Milk", "Eggs", "Birthday candles"), listOf(Chip("Clear") {}, Chip("Done", true) {})))
                QuickMenu("Pom", "10:24 · 82%", listOf(MenuItem("mic", "Talk") {}, MenuItem("mute", "Silent", true) {}, MenuItem("hanger", "Dress up") {}, MenuItem("numbers", "Numbers") {}, MenuItem("moon", "Nap") {}, MenuItem("clock", "Hide 10 min") {}, MenuItem("home", "Send home") {}, MenuItem("gear", "Settings") {}), dark, false, false) {}
            }
        }
    }
    if (on("thoughts")) shot("$out/thoughts.png", 1500, 1720, 2.5f, 60) {
        Column(Modifier.fillMaxSize().background(Color(0xFF8FB8A0)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            for (dark in listOf(false, true)) {
                @Composable fun one(sp: Speech, tail: Float = 0.5f, below: Boolean = false) { val b = remember { BubbleState().also { it.dark = dark; it.speech = sp; it.tail = tail; it.below = below } }; SpeechBubble(b, !dark, {}) {} }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    one(Speech.Thought().also { it.held = true; it.level = 0.4f }); one(Speech.Thought().also { it.hear("find a quick pasta recipe and add"); it.hear("find a quick pasta recipe and add what I need"); it.level = 0.8f; it.stop = {} }, 0.3f)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    one(Speech.Thought("Find a quick pasta recipe and add what I need to my list", true).also { it.step("Looking for recipes"); it.step("Reading the best one"); it.step("Adding six things to your list"); it.next = "text Mom that dinner is at seven"; it.stop = {} }, 0.7f)
                    one(Speech.Paper("Quick tomato pasta", listOf("Cook 200 g of pasta in salted water, a minute less than the packet says", "Warm garlic in olive oil until it smells good, add a tin of tomatoes", "Let it simmer for ten minutes while the pasta cooks", "Mix, and tear some basil over it"), listOf(Chip("Done", true) {})), 0.4f)
                }
            }
        }
    }
    if (on("bubbles2")) shot("$out/bubbles2.png", 1500, 1300, 2.5f, 130) {
        Column(Modifier.fillMaxSize().background(Color(0xFF8FB8A0)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            for (dark in listOf(false, true)) {
                @Composable fun one(sp: Speech, tail: Float = 0.5f) { val b = remember { BubbleState().also { it.dark = dark; it.speech = sp; it.tail = tail } }; SpeechBubble(b, true, {}) {} }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    one(Speech.Watch("") { w -> if (w.going) listOf(Chip("Stop", true) { w.stop() }) else emptyList() }); one(Speech.Watch("Pasta", System.currentTimeMillis() + 252_000) { listOf(Chip("Stop it") {}, Chip("Fine", true) {}) })
                    one(Speech.Line("*Rock, paper or scissors?*", listOf(Chip("Rock") {}, Chip("Paper") {}, Chip("Scissors") {}, Chip("Never mind") {})))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    one(Speech.Line(dolls.talk.Lines.beaten[1].replace("{mine}", "Paper") + "| _You 2, me 1._", listOf(Chip("Again", true) {}, Chip("Enough") {}))); one(Speech.Line(dolls.talk.Lines.asked.getValue("HEAVY")[0], listOf(Chip("Find someone to talk to", true) {}, Chip("Okay") {})))
                }
            }
        }
    }
    if (on("bar")) shot("$out/bar.png", 1500, 1300, 2.5f, 45) {
        Row(Modifier.fillMaxSize()) {
            for (dark in listOf(false, true)) Column(Modifier.weight(1f).fillMaxHeight().background(if (dark) Color(0xFF26323A) else Color(0xFFB9C7CF)).padding(14.dp), Arrangement.spacedBy(8.dp)) {
                @Composable fun one(level: Float = 0f, make: BarState.() -> Unit = {}) { val b = remember { BarState().also { it.dark = dark; it.level = level; it.make() } }; FlightBar(b, BarKeys({}, {}, {}, {}, {}, { _, _ -> }, {})) }
                one(); one(0.9f) { thought = Speech.Thought().also { it.hear("open YouTube and search for"); it.hear("open YouTube and search for train videos") } }
                one { thought = Speech.Thought("Write to Mom that I'm on my way", true).also { it.step("Opening the chat"); it.next = "play some jazz" } }; one { ears = false }; one { always = false }; one { writing = true }
            }
        }
    }
    if (on("barfilm")) barFilm("$out/barfilm.png")
    if (on("glyphs")) shot("$out/glyphs.png", 1200, 700, 2f, 2) { CompositionLocalProvider(LocalTones provides Tones(0f)) { @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.fillMaxSize().background(Color(0xFFEAF1EA)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { for (n in Glyphs.all.keys) { Glyph(n, 48.dp); Badge(n, Color(0xFF3E8E66)) } } } }
    fun app(name: String, dark: Boolean, st: Store, frames: Int = 70, w: Int = 1080, h: Int = 2340, tap: Offset? = null, wheel: Float = 0f, letters: Float = 1f, setup: (Way, Pretend) -> Unit = { _, _ -> }) {
        if (!on(name)) return; val o = Pretend(st).also { it.access = Access(true, true, true, true, true, true, true, true, true, true) }; val way = Way().also { it.star = st.lead }; setup(way, o); st.mode = if (dark) Mode.NIGHT else Mode.DAY
        shot("$out/$name.png", w, h, w / 392f, frames, letters = letters, step = { sc, i -> if (tap != null && i == 45) sc.sendPointerEvent(PointerEventType.Press, tap); if (tap != null && i == 47) sc.sendPointerEvent(PointerEventType.Release, tap); if (wheel != 0f && i in 20..29) sc.sendPointerEvent(PointerEventType.Scroll, Offset(w / 2f, h * 0.6f), scrollDelta = Offset(0f, wheel)) }) { Everything(st, o, Edges(36.dp, 20.dp), dark, {}, clock = { if (dark) 22f else 11f }, seed = 5L, way = way) }
    }
    fun old() = store().also { it.change { welcomed = true; on = true; doll("miso").out = true } }
    fun Way.to(i: Int) { at(i); kotlinx.coroutines.runBlocking { page.snapTo(i.toFloat()) } }
    app("home-day", false, old()); app("home-night", true, old())
    app("dolls-day", false, old()) { w, _ -> w.to(1); w.star = "quip" }; app("dolls-night", true, old()) { w, _ -> w.to(1); w.star = "coral" }
    app("dress-day", false, old()) { w, _ -> w.to(1); w.star = "ember"; w.dressing = "ember" }
    // Everything worn has a colour of its own.
    val dressed = dolls.art.Cast.dune.run { dyed(dyed(dolls.art.Look(hat = dolls.art.Hat.CAP, neck = dolls.art.Neckwear.SCARF), dolls.art.Spot.HAT, 0xDE5A4E), dolls.art.Spot.NECK, 0x6FAE62) }
    for ((i, r) in listOf("HATS", "NECK", "COLOURS").withIndex()) app("worn-${r.lowercase()}", i == 1, old().also { it.doll("dune").look = dressed }) { w, _ -> w.to(1); w.star = "dune"; w.dressing = "dune"; w.rack = r }
    app("tricks-day", false, old()) { w, _ -> w.to(2) }; app("tricks-night", true, old()) { w, _ -> w.to(2) }
    app("dolls-break", false, old().also { it.swap("pom", "rumpus") }) { w, _ -> w.to(1); w.star = "pom" }
    app("home-physics", true, old().also { it.physics = true })
    app("home-skydive", true, old().also { it.skydive = true })
    app("settings-skydive", false, old().also { it.skydive = true }) { w, o -> w.to(3); o.access = o.access.copy(hands = false) }; app("settings-skydive-night", true, old().also { it.skydive = true }) { w, _ -> w.to(3) }
    app("sheet-hindi", true, old(), 90) { w, _ -> w.to(2); w.sheet = { Says(Examples.subjects.first { it.title == "Hindi, too" }) } }
    // A phone with large letters.
    app("big-home", false, old(), letters = 1.3f) { _, o -> o.access = o.access.copy(popup = false) }; app("big-dolls", true, old(), letters = 1.3f) { w, _ -> w.to(1) }; app("big-tricks", false, old(), letters = 1.3f) { w, _ -> w.to(2) }; app("big-settings", true, old(), letters = 1.3f) { w, o -> w.to(3); o.access = o.access.copy(popup = false) }; app("big-dress", false, old(), letters = 1.3f) { w, _ -> w.to(1); w.dressing = "pom" }; app("big-name", false, old(), letters = 1.3f) { w, _ -> w.to(3); w.naming = true }; app("big-welcome", false, store(), letters = 1.3f)
    app("settings-end", false, old(), wheel = 60f) { w, _ -> w.to(3) }; app("settings-end-night", true, old(), wheel = 60f) { w, _ -> w.to(3) }; app("settings-mid", false, old(), wheel = 1.2f) { w, _ -> w.to(3) }; app("settings-hey", false, old(), wheel = 6.6f) { w, _ -> w.to(3) }; app("settings-hey-night", true, old(), wheel = 9f) { w, _ -> w.to(3) }; app("tricks-end", true, old(), wheel = 60f) { w, _ -> w.to(2) }
    val soon = System.currentTimeMillis() + 252_000L; val planned = listOf(io.github.aamir21007.dolls.core.Later(1, soon, "Pasta", true), io.github.aamir21007.dolls.core.Later(2, soon + 9_000_000, "Water the plants", false), io.github.aamir21007.dolls.core.Later(3, soon + 60_000_000, "Text Mom good morning", false, (1..7).toSet(), order = true))
    app("tricks-later", false, old().also { it.later = planned }, wheel = 60f) { w, _ -> w.to(2) }
    app("settings-day", false, old()) { w, _ -> w.to(3) }; app("settings-night", true, old()) { w, _ -> w.to(3) }
    app("name-day", false, old()) { w, _ -> w.to(3); w.naming = true }
    app("welcome-day", false, store()); app("welcome-night", true, store())
    for (i in 1..5) app("welcome-$i", i % 2 == 0, store().also { it.change { welcomeStep = i; lead = listOf("pom", "miso", "dot", "quip", "coral", "lolo")[i] } }) { _, o -> o.access = Access() }
    for ((i, r) in listOf("HATS", "EYES", "GLASSES", "NECK", "BACK", "VOICE").withIndex()) app("rack-${r.lowercase()}", i % 2 == 1, old()) { w, _ -> w.to(1); w.star = listOf("miso", "boba", "dune", "pom", "puddle", "coral")[i]; w.dressing = w.star; w.rack = r }
    val taught = Recipe("Bedtime", listOf("Bedtime"), listOf("Set the brightness to 10 percent", "Do not disturb", "Go to sleep"))
    app("sheet-says", false, old(), 90) { w, _ -> w.to(2); w.sheet = { Says(Examples.subjects[0]) } }
    app("sheet-recipe", true, old(), 90) { w, _ -> w.to(2); w.sheet = { Recipes(taught) } }
    app("sheet-songs", false, old(), 90) { w, _ -> w.to(3); w.sheet = { Where(false) } }
    app("sheet-hands", false, old(), 90) { w, _ -> w.to(3); w.sheet = { HandsTalk {} } }
    app("sheet-lines", true, old().also { it.ownLines = listOf("You’ve got *this*!", "Water. Now.") }, 90) { w, _ -> w.to(2); w.sheet = { Lines() } }
    app("own-day", false, old(), 90, tap = Offset(760f, 585f)) { w, _ -> w.to(3); w.star = "miso"; w.naming = true }
    app("home-new", false, store().also { it.change { welcomed = true } }) { _, o -> o.access = Access() }
    app("small-home", false, old(), w = 720, h = 1280); app("small-settings", true, old(), w = 720, h = 1280) { w, _ -> w.to(3) }; app("small-dress", false, old(), w = 720, h = 1280) { w, _ -> w.to(1); w.dressing = "pom" }; app("small-dolls", false, old(), w = 720, h = 1280) { w, _ -> w.to(1) }
}
