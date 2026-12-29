package io.github.aamir21007.dolls.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dolls.mind.Roam
import dolls.mind.Sound
import io.github.aamir21007.dolls.core.Mode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val teal = Color(0xFF3F8FA3); private val clay = Color(0xFFB0764A); private val rose = Color(0xFFD9729A); private val olive = Color(0xFF7A8C4F)

@Composable
private fun Switch(title: String, note: String?, icon: String?, tint: Color, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) = Line(title, note, icon, tint) { Toggle(on, title, enabled = enabled, onChange = set) }

@Composable
fun Settings() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current; val a = o.access
    Page(3, "Settings") {
        Section(null) {
            Switch("Dolls on screen", if (store.on && a.overlay) "Out and about over every app" else "Everyone is at home", "home", t.moss, store.on && a.overlay) { o.send(it) }; Rule()
            Txt("Tap to bring somebody out or send them home. Up to five at once.", Type.NOTE, t.soft, Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth().fadeSides(12.dp).horizontalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 12.dp), Arrangement.spacedBy(10.dp)) { for (d in store.dolls) Who(d.name, d.out, { Portrait(d.model, d.look, 58.dp) }) { if (d.out || store.out.size < 5) { d.out = !d.out; o.mumble(d.id, if (d.out) Sound.YES else Sound.AWW) } } }
        }
        Section("Day & Night") {
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(10.dp)) { Choice(Mode.values().toList(), store.mode, { it.label }, icon = { when (it) { Mode.AUTO -> "clock"; Mode.DAY -> "sun"; Mode.NIGHT -> "moon" } }) { store.mode = it }; Txt("Auto turns in with the sun, or whenever your phone goes dark.", Type.NOTE, t.soft) }
        }
        Section("Sound") {
            Switch("Silent Mode", "They listen and do as they’re told, without a peep", "mute", t.berry, store.silent) { store.silent = it }; Rule()
            Column(Modifier.padding(vertical = 11.dp).graphicsLayer { alpha = if (store.silent) 0.45f else 1f }, Arrangement.spacedBy(6.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt("Mumbling", Type.BODY); Txt("${(store.volume * 100).roundToInt()}%", Type.BODY, t.soft) }; Slide(store.volume, "Mumble volume", done = { o.mumble(store.lead, Sound.CHAT) }) { store.volume = it } }; Rule()
            Switch("Hush with the phone", "No mumbles while it is on silent or vibrate", "bell", t.sun, store.polite) { store.polite = it }; Rule()
            Switch("Little buzzes", "You feel them land", "phone", olive, store.buzz) { store.buzz = it }
        }
        Section("How they live") {
            Switch("Doll physics", if (store.physics) "Let go and they fall, get hurt and cry. Bother one too much and somebody else takes over for five minutes." else "Off: they stay exactly where you put them, even in mid-air", "fall", clay, store.physics) { store.physics = it }; Rule()
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Size", Type.BODY); Choice(listOf(0, 1, 2), store.size, { listOf("Tiny", "Just right", "Big")[it] }) { store.size = it } }; Rule()
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Temper", Type.BODY); Choice(Roam.values().toList(), store.roam, { it.label }) { store.roam = it }; Txt(store.roam.blurb, Type.NOTE, t.soft) }; Rule()
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Nap when left alone for", Type.BODY); Choice(listOf(30f, 75f, 180f, 600f), store.napAfter, { when (it) { 30f -> "30 s"; 75f -> "1 min"; 180f -> "3 min"; else -> "10 min" } }) { store.napAfter = it } }; Rule()
            Switch("Climb the edges", "Up the side, along the top, and wheee", "map", teal, store.climbs) { store.climbs = it }; Rule()
            Switch("Think out loud", "A line now and then without being tapped", "chat", rose, store.thinksAloud) { store.thinksAloud = it }; Rule()
            Switch("Pixel letters", "In their bubbles", "text", t.moss, store.pixelType) { store.pixelType = it }
        }
        Clever()
        Section("Listening", "Your phone’s own speech service turns what you say into text. Most of it is then understood right here on the phone.") {
            Switch("Tap to talk", if (store.tapListens) "A tap listens, holding gets a chat" else "Now: a tap gets a chat, holding listens", "mic", t.persimmon, store.tapListens) { store.tapListens = it }; Rule()
            Switch("Keep listening", "Say a name first: “${store.doll(store.lead).name}, open the camera.” Uses more battery.", "sound", teal, store.keepListening) { store.keepListening = it }; Rule()
            Line("Without internet", when (o.ears) { Ears.READY -> "English is on this phone, so they understand you offline too"; Ears.MISSING -> "Your phone still has to fetch its English for that"; Ears.COMING -> "The English language pack is on its way"; Ears.NONE -> "This phone can’t turn speech into text. Typing always works"; Ears.UNSURE -> "Works once English is downloaded in your phone’s own speech settings. Typing always works" }, "globe", clay) { if (o.ears == Ears.READY) Glyph("check", 22.dp, t.moss) else if (o.ears == Ears.MISSING) Knob("Fetch it", style = Look2.FILLED, small = true) { o.fetchEars() } }; Rule()
            Switch("Only on this phone", "Never send what you say to an online speech service", "shield", olive, store.onPhone) { store.onPhone = it }; Rule()
            Switch("Wait before calls and messages", if (store.pause) "A few seconds to change your mind" else "Off: they do it right away. Say “stop” to call it off", "clock", t.sun, store.pause) { store.pause = it }
        }
        Section("When to hide") {
            Switch("While the phone is sideways", null, "next", clay, store.hideSideways) { store.hideSideways = it }; Rule()
            Switch("In full-screen games and films", null, "star", t.berry, store.hideFull) { store.hideFull = it }; Rule()
            Switch("Come back after a restart", if (o.fussy) "This phone may also want “Autostart” in its app settings" else null, "undo", t.moss, store.boot) { store.boot = it }
        }
        Section("What they may do") { Permits() }
        Section("Name & icon") { Line(NAMES.firstOrNull { it.id == store.appName }?.label ?: "Dollop", "Change what the app is called and how it looks", onTap = { way.naming = true }) { AppIcon(store.appIcon, 46.dp) } }
        Section("About") {
            Line("Version ${o.version}", "Made for you. No account, no ads, no tracking.", "heart", rose); Rule()
            Line("Where answers come from", "Weather, money, news and facts", "globe", teal, onTap = { way.sheet = { Sources() } }) { Glyph("next", 18.dp, t.faint) }; Rule()
            Line("Typefaces", "Onest and Jersey 10, both under the SIL Open Font License", "text", teal, onTap = { way.sheet = { Licence() } }) { Glyph("next", 18.dp, t.faint) }
            if (o.trouble != null) { Rule(); Line("Something went wrong last time", "Tap to copy the details", "bell", t.persimmon, onTap = { o.trouble?.let(o::copy) }) { Knob("Clear", style = Look2.QUIET, small = true) { o.forgetTrouble() } } }
        }
    }
}

@Composable
private fun Who(name: String, on: Boolean, face: @Composable () -> Unit, go: () -> Unit) {
    val t = LocalTones.current
    Column(Modifier.press(name, give = 0.9f, onTap = go).width(64.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp).then(if (on) Modifier.filled(t.moss, 20.dp) else Modifier.card(20.dp)), Alignment.BottomCenter) { Box(Modifier.graphicsLayer { clip = true; shape = Smooth(18.dp); alpha = if (on) 1f else 0.62f }) { face() } }
        Txt(name, Type.TINY, if (on) t.ink else t.soft, lines = 1)
    }
}

/** Everything that needs the internet: looking things up, and the AI. */
@Composable
private fun Clever() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current
    Section("The clever part", if (o.keyed && store.smart) "Gemini gets what you ask, what was said in the few minutes before, and the names of your apps and of people that fit. It works out the rest from there." else "Without internet they still do everything on the Tricks page that doesn’t say otherwise.") {
        val sulk = o.sulk
        if (!o.keyed) Line("Make them smarter", "With a free Gemini key they work out anything you ask, in any words", "spark", t.berry, onTap = { way.sheet = { KeySheet() } }) { Knob("Set up", style = Look2.FILLED, small = true) { way.sheet = { KeySheet() } } }
        else Switch("Gemini", if (!store.smart) "Resting" else sulk ?: "Helps with whatever they can’t work out themselves", "spark", t.berry, store.smart) { store.smart = it }
        if (o.keyed) {
            Rule(); Switch("Work in other apps", if (o.canPress) "It may read the screen and press buttons to finish what you asked. What it reads goes to Google" else "Not in this edition", "hand", clay, store.sees && o.canPress, enabled = store.smart && o.canPress) { store.sees = it }
            Rule(); Line("Your key", "Kept on this phone only", "key", olive, onTap = { way.sheet = { KeySheet() } }) { Glyph("next", 18.dp, t.faint) }
        }
        Rule(); Switch("Look things up", "Weather, news, exchange rates, facts. Free, without an account", "globe", teal, store.looksUp) { store.looksUp = it }
        Rule(); Line("Your town", store.town.ifBlank { if (o.guess.isEmpty()) "For the weather" else "${o.guess}, going by your clock" }, "map", t.sun, onTap = { way.sheet = { TownSheet() } }) { Glyph("next", 18.dp, t.faint) }
    }
}

/** Getting a key, step by step, on the phone itself. */
@Composable
fun KeySheet() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current; val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }; var wrong by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; var done by remember { mutableStateOf(false) }
    fun tryOut() { if (busy || text.isBlank()) return; busy = true; wrong = null; scope.launch { val w = o.key(text); busy = false; wrong = w; if (w == null) { done = true; store.smart = true; o.mumble(store.lead, Sound.TADA) } } }
    Column(Modifier.fillMaxWidth().scrolls(600.dp), Arrangement.spacedBy(13.dp)) {
        Txt(if (done) "They just got smarter" else if (o.keyed) "Your Gemini key" else "Smarter with Gemini", Type.TITLE)
        if (done) {
            Txt("Say anything, the way you would say it to a friend. If they can’t work it out alone, Gemini helps them until it’s done.", Type.BODY, t.soft)
            for (x in listOf("Let Mom know I’m running late and put on something calm", "Find a quick pasta recipe and add what I need to my list")) Txt("“$x”", Type.BODY)
            Knob("Lovely", Modifier.fillMaxWidth(), "check", Look2.FILLED) { way.sheet = null }
            return@Column
        }
        Txt("Your dolls understand a lot by themselves. With a key from Google, the rest goes to Gemini: it works out what you mean, looks things up and finishes the whole errand. The free plan is enough for everyday use.", Type.BODY, t.soft)
        @Composable fun step(n: String, title: String, content: @Composable () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Txt(n, Type.HEAD, t.moss); Column(Modifier.weight(1f), Arrangement.spacedBy(9.dp)) { Txt(title, Type.BODY); content() } }
        step("1", "Sign in with your Google account and tap “Create API key”.") { Knob("Open Google AI Studio", icon = "globe", style = Look2.QUIET, small = true) { o.open("https://aistudio.google.com/apikey") } }
        step("2", "Copy the key, come back and paste it here.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Field(text, "AIza…", Modifier.weight(1f), plain = true, done = ::tryOut) { text = it.trim(); wrong = null }; Knob("Paste", style = Look2.QUIET, small = true) { text = o.pasted().take(200); wrong = null; if (text.length > 20) tryOut() } }
            wrong?.let { Txt(it, Type.NOTE, t.persimmon) }
        }
        Knob(if (busy) "Asking Google…" else "Check and save", Modifier.fillMaxWidth(), "key", Look2.FILLED, enabled = text.isNotBlank() && !busy) { tryOut() }
        Box(Modifier.fillMaxWidth().card(22.dp).padding(14.dp)) { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Txt("Good to know", Type.BODY)
            Txt("What Gemini helps with goes to Google, and in other apps that includes what the screen shows. On the free plan Google may read along and use it to improve its products, so keep secrets out of it.", Type.NOTE, t.soft)
            Txt("Password fields are never read, and card numbers and codes are blanked out. The last tap that pays or deletes something is always yours.", Type.NOTE, t.soft)
        } }
        if (o.keyed) Knob("Forget the key I have", Modifier.fillMaxWidth(), "trash", Look2.QUIET) { o.forgetKey(); way.sheet = null }
    }
}

@Composable
fun TownSheet() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current; var text by remember { mutableStateOf(store.town) }
    fun save() { store.town = text.trim().take(60); way.sheet = null }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Txt("Where are you?", Type.TITLE); Txt("So that “will it rain?” is about your own sky. The app never asks the phone for your position.", Type.BODY, t.soft)
        Field(text, o.guess.ifEmpty { "Your town" }, done = ::save) { text = it }
        Knob("Save", Modifier.fillMaxWidth(), "check", Look2.FILLED) { save() }
    }
}

@Composable
private fun Sources() {
    val t = LocalTones.current; val o = LocalOutside.current
    Column(Modifier.fillMaxWidth().scrolls(520.dp), Arrangement.spacedBy(4.dp)) {
        Txt("Where answers come from", Type.TITLE, modifier = Modifier.padding(bottom = 6.dp))
        for ((n, about, link) in listOf(Triple("Open-Meteo", "Weather, licensed under CC BY 4.0", "https://open-meteo.com"), Triple("ExchangeRate-API", "Exchange rates, once a day", "https://www.exchangerate-api.com"), Triple("Google News and the BBC", "Headlines, linked to the original", "https://news.google.com"), Triple("Wikipedia, Wiktionary and Wikidata", "Facts and meanings, under CC BY-SA 4.0", "https://www.wikipedia.org"), Triple("MyMemory", "Translations of single phrases", "https://mymemory.translated.net"), Triple("Gemini", "Everything else, with your own key", "https://ai.google.dev"))) { Line(n, about, onTap = { o.open(link) }) { Glyph("next", 17.dp, t.faint) }; Rule() }
        Txt("Only the question itself is sent there. Answers can be wrong or out of date; have a second look when it matters.", Type.NOTE, t.soft, Modifier.padding(top = 9.dp))
    }
}

/** Everything Android has to be asked for, and what each thing is good for. */
@Composable
fun ColumnScope.Permits() {
    val o = LocalOutside.current; val a = o.access; val t = LocalTones.current; val way = LocalWay.current
    @Composable fun one(need: Need, ok: Boolean, title: String, note: String, icon: String, tint: Color, last: Boolean = false) {
        Line(title, note, icon, tint, onTap = if (ok) null else ({ if (need == Need.HANDS) way.sheet = { HandsTalk { way.sheet = null } } else o.ask(need) })) { if (ok) Glyph("check", 22.dp, t.moss) else Knob("Allow", style = Look2.FILLED, small = true) { if (need == Need.HANDS) way.sheet = { HandsTalk { way.sheet = null } } else o.ask(need) } }
        if (!last) Rule()
    }
    one(Need.OVERLAY, a.overlay, "Walk over other apps", "Without it they stay in here", "home", t.moss)
    one(Need.MIC, a.mic, "Microphone", "To hear you, only while a doll is listening", "mic", t.persimmon)
    if (!a.popup) one(Need.POPUP, false, "Open other apps", "This phone calls it “Display pop-up windows while running in the background”", "next", clay)
    one(Need.NOTES, a.notes, "Notifications", "For the quick buttons, and for bells when nobody is out", "bell", t.sun)
    if (o.canPress) one(Need.HANDS, a.hands, "Hands", "To press the buttons you ask for in other apps", "hand", clay)
    one(Need.PEOPLE, a.people, "Contacts", "So “text Mom” finds Mom", "people", teal)
    one(Need.CALLS, a.calls, "Phone calls", "To ring right away instead of opening the dialler", "phone", olive)
    one(Need.BRIGHT, a.bright, "Screen brightness", "“Make it darker”", "sun", t.sun)
    one(Need.QUIET, a.quiet, "Do not disturb", "“Not now, world”", "moon", teal)
    if (!a.exact) one(Need.EXACT, false, "Exact timers", "So bells ring to the second", "clock", rose)
    one(Need.AWAKE, a.awake, "Stay awake", "Keeps some phones from sending them home by themselves", "shield", t.berry, last = true)
}

/** What pressing buttons means, before the phone's own warning comes up. */
@Composable
fun HandsTalk(then: () -> Unit) {
    val o = LocalOutside.current; val t = LocalTones.current; var stuck by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().scrolls(560.dp), Arrangement.spacedBy(12.dp)) {
        Txt("Giving them hands", Type.TITLE)
        Txt("With Android’s accessibility switch a doll can look at the screen, find the button you mean and press it: Send, Play, number 7.", Type.BODY, t.soft)
        for ((g, s) in listOf("check" to "They look only when you ask for something, and to stay clear of the keyboard.", "check" to "Nothing on your screen is saved. It is sent nowhere either, unless you connect Gemini and ask for something it has to work out inside another app.", "check" to "Everything except pressing buttons works without it.")) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(g, 19.dp, t.moss, modifier = Modifier.padding(top = 2.dp)); Txt(s, Type.BODY, modifier = Modifier.weight(1f)) }
        Knob("Open the switch", Modifier.fillMaxWidth(), "hand", Look2.FILLED) { stuck = true; o.ask(Need.HANDS); }
        Txt("In the list, look under “Installed apps” or “Downloaded apps”.", Type.NOTE, t.soft)
        GreyedOut(stuck)
        Knob("Not now", Modifier.fillMaxWidth(), style = Look2.QUIET, onTap = then)
    }
}

/** Android blocks some switches for apps that came from outside a shop, until this is done once. */
@Composable
fun GreyedOut(open: Boolean) {
    val o = LocalOutside.current; val t = LocalTones.current; var show by remember { mutableStateOf(false) }; val on = open || show
    Box(Modifier.fillMaxWidth().card(22.dp).padding(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth().press("Is the switch greyed out?", give = 0.98f) { show = !show }, Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("Is the switch greyed out?", Type.BODY); Glyph("next", 17.dp, t.faint, modifier = Modifier.graphicsLayer { rotationZ = if (on) 90f else 0f }) }
            if (on) {
                Txt("Android does this to every app that was not installed from a shop. Once is enough:", Type.NOTE, t.soft)
                for ((i, s) in listOf("Try the switch once, so Android shows “Restricted setting”.", "Open the app info with the button below.", "Tap the three dots at the top right, then “Allow restricted settings”.", "Come back and flip the switch.").withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Txt("${i + 1}", Type.BODY, t.moss, weight = androidx.compose.ui.text.font.FontWeight.Bold); Txt(s, Type.NOTE, modifier = Modifier.weight(1f).padding(top = 2.dp)) }
                Knob("App info", icon = "gear", style = Look2.QUIET, small = true) { o.ask(Need.ABOUT) }
            }
        }
    }
}

@Composable
private fun Licence() {
    val t = LocalTones.current
    Column(Modifier.fillMaxWidth().scrolls(520.dp), Arrangement.spacedBy(10.dp)) {
        Txt("Typefaces", Type.TITLE)
        Txt("Onest: Copyright 2021 The Onest Project Authors (github.com/googlefonts/onest).", Type.NOTE, t.soft); Txt("Jersey 10: Copyright 2023 The Soft Type Project Authors (github.com/scfried/soft-type-jersey).", Type.NOTE, t.soft)
        Txt("Both are licensed under the SIL Open Font License, version 1.1, which is available with a FAQ at openfontlicense.org. They are included unchanged.", Type.NOTE, t.soft)
        Txt("The app is built with Kotlin and Jetpack Compose, both under the Apache License 2.0. The dolls, their sounds, their lines and the meadow were made for this app.", Type.NOTE, t.soft)
    }
}
