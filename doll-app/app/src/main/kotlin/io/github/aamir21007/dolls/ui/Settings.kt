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
import io.github.aamir21007.dolls.core.Tongue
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
        if (o.canPress) Skydive()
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
        Section("Hey, ${store.doll(store.lead).name}!", "The dolls wait for “hey” and their name by themselves, on this phone alone. Nothing is recorded. The microphone stays on for it, so newer phones show a green dot.") {
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Answer to their names", Type.BODY); Choice(listOf(2, 1, 0), store.answers, { listOf("Never", "Screen on", "Always")[it] }) { store.answers = it }; Txt(when (store.answers) { 0 -> "They only listen when you hold them."; 1 -> "While the screen is on, or with earphones in."; else -> "Even while the screen is off. Takes a little battery." } + if (o.sharesMic || store.answers == 0) "" else " On this Android version no other app can use the microphone meanwhile.", Type.NOTE, t.soft) }; Rule()
            Switch("Through your earphones", if (store.afar) "Bluetooth ones listen when the phone is out of reach. They go into call mode for it, except while music plays" else "Only the phone itself and earphones with a cable listen", "sound", teal, store.afar) { store.afar = it }; Rule()
            Switch("Chat with earphones in", if (store.pals) "They talk like a friend, and you can answer without saying “hey” again" else "Off: they only speak up when something is unclear", "chat", rose, store.pals) { store.pals = it }; Rule()
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("Speaking voice", Type.BODY); Knob("Listen", icon = "sound", small = true) { o.sample() } }; Box(Modifier.fadeSides(12.dp).horizontalScroll(rememberScrollState())) { Choice((-1..7).toList(), store.speaker, { if (it < 0) "Their own" else "${it + 1}" }, Modifier.width(520.dp)) { store.speaker = it; o.sample() } }; Txt("For questions, and for chats through earphones. Everything else stays mumbled. It lives on your phone and needs no internet.", Type.NOTE, t.soft) }
        }
        Section("Listening", "English is written down by the app itself, right here on the phone. Your phone’s own speech service listens along, for Hindi and as a second opinion. What it all means is worked out on the phone.") {
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("You speak", Type.BODY); Choice(Tongue.values().toList(), store.tongue, { it.label }) { store.tongue = it }; Txt("They always answer in English.", Type.NOTE, t.soft) }; Rule()
            Switch("Tap to talk", if (store.tapListens) "A tap listens, holding gets a chat" else "Now: a tap gets a chat, holding listens", "mic", t.persimmon, store.tapListens) { store.tapListens = it }; Rule()
            Line("Without internet", if (store.tongue == Tongue.ENGLISH) "They still understand your English" else when (o.ears) { Ears.READY -> "They still understand your English and your Hindi"; Ears.MISSING -> "They still understand your English. Your phone has to fetch its Hindi first"; Ears.COMING -> "English works. The Hindi language pack is on its way"; Ears.NONE -> "English works. This phone has no speech service for Hindi"; Ears.UNSURE -> "English works. Hindi does once it is downloaded in your phone’s own speech settings" }, "globe", clay) { if (o.ears == Ears.READY || store.tongue == Tongue.ENGLISH) Glyph("check", 22.dp, t.moss) else if (o.ears == Ears.MISSING) Knob("Fetch it", style = Look2.FILLED, small = true) { o.fetchEars() } }; Rule()
            Switch("Only on this phone", "Never send what you say to an online speech service", "shield", olive, store.onPhone) { store.onPhone = it }
        }
        Section("Calls and messages") {
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("“Message Mom” goes out as", Type.BODY); Choice(listOf(false, true), store.chats, { if (it) "WhatsApp" else "Text message" }) { store.chats = it }; Txt(if (store.chats) "They press Send in WhatsApp for you, so they need their hands. Say “text” for a text message." else "Straight from here, without opening anything. Say “on WhatsApp” for WhatsApp.", Type.NOTE, t.soft) }; Rule()
            Switch("Wait before calls and messages", if (store.pause) "A few seconds to change your mind" else "Off: they do it right away. Say “stop” to call it off", "clock", t.sun, store.pause) { store.pause = it }
        }
        Section("Music and films") {
            Line("Songs play in", o.players(false).firstOrNull { it.id == store.player }?.label ?: "They ask the first time", "note", t.berry, onTap = { way.sheet = { Where(false) } }) { Glyph("next", 18.dp, t.faint) }; Rule()
            Line("Films play in", o.players(true).firstOrNull { it.id == store.cinema }?.label ?: "They ask the first time", "film", clay, onTap = { way.sheet = { Where(true) } }) { Glyph("next", 18.dp, t.faint) }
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
            Line("Made with", "Typefaces, ears and voice from open projects", "text", teal, onTap = { way.sheet = { Licence() } }) { Glyph("next", 18.dp, t.faint) }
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

/** Switches Skydive Mode, and asks for the first thing it still lacks. */
fun rockets(on: Boolean, store: io.github.aamir21007.dolls.core.Store, o: Outside, way: Way) {
    store.skydive = on; if (!on) return; val a = o.access
    if (!store.on || !a.overlay) o.send(true); if (!a.overlay) return
    if (!a.hands) way.sheet = { HandsTalk { way.sheet = null } }; if (!a.mic) o.ask(Need.MIC)
}

/** Rockets on: always listening, always looking, and straight to the button. */
@Composable
private fun Skydive() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current; val a = o.access; val on = store.skydive
    Section(null, if (on) "While this is on, the microphone stays open and they follow what is on your screen, so that they can act at once. " + (if (store.onPhone) "What you say is understood right here on the phone. " else "English is understood right here on the phone. " + if (store.tongue == Tongue.ENGLISH) "" else "What makes no sense in English goes to your phone’s own speech service, in case it was Hindi, and that one may use the internet. ") + "Nothing is recorded. You can end it here, on the little flight bar, or by saying so." else null) {
        Switch("Skydive Mode", if (on) "Just talk, no “hey” needed. A second of quiet, and off they fly" else "They put on rockets, listen all the time, and fly straight to whatever you want pressed", "rocket", t.persimmon, on) { rockets(it, store, o, way) }
        if (on) {
            @Composable fun lacks(need: Need, title: String, note: String, icon: String) { Rule(); Line(title, note, icon, clay) { Knob("Allow", style = Look2.FILLED, small = true) { if (need == Need.HANDS) way.sheet = { HandsTalk { way.sheet = null } } else o.ask(need) } } }
            if (!a.hands) lacks(Need.HANDS, "Hands are missing", "Without them there is nothing to fly to", "hand")
            if (!a.mic) lacks(Need.MIC, "Ears are missing", "Without the microphone you can only write", "mic")
            Rule(); Switch("Suggest an app", "“Shall we fly to YouTube?” Say yes, and off they go. They go by which apps you open, and that stays on this phone", "chat", rose, store.ideas) { store.change { ideas = it; if (!it) uses = "" } }
        }
    }
}

/** Which app plays songs, or films. */
@Composable
fun Where(films: Boolean) {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current; val all = remember { o.players(films) }; val now = if (films) store.cinema else store.player
    fun set(id: String) { if (films) store.cinema = id else store.player = id; way.sheet = null }
    Column(Modifier.fillMaxWidth().scrolls(520.dp), Arrangement.spacedBy(4.dp)) {
        Txt(if (films) "Where do films play?" else "Where do songs play?", Type.TITLE, modifier = Modifier.padding(bottom = 6.dp))
        for (a in all) { Line(a.label, null, null, t.moss, onTap = { set(a.id) }) { if (a.id == now) Glyph("check", 22.dp, t.moss) }; Rule() }
        Line("Ask me again", if (all.isEmpty()) "There is no app for it on this phone yet" else "The next time I want " + (if (films) "a film" else "a song"), null, t.moss, onTap = { set("") }) { if (all.none { it.id == now }) Glyph("check", 22.dp, t.moss) }
        Txt(if (films) "“Watch … on Netflix” always goes to Netflix, whatever stands here." else "“Play … on Spotify” always goes to Spotify, whatever stands here.", Type.NOTE, t.soft, Modifier.padding(top = 9.dp))
    }
}

/** Everything that needs the internet. */
@Composable
private fun Clever() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val way = LocalWay.current
    Section("Finding things out", "They think for themselves, right here on your phone. No other AI has a say. Without internet everything works except looking things up.") {
        Switch("Look things up", "Weather, news, exchange rates, facts. Free, without an account", "globe", teal, store.looksUp) { store.looksUp = it }
        Rule(); Line("Your town", store.town.ifBlank { if (o.guess.isEmpty()) "For the weather" else "${o.guess}, going by your clock" }, "map", t.sun, onTap = { way.sheet = { TownSheet() } }) { Glyph("next", 18.dp, t.faint) }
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
        for ((n, about, link) in listOf(Triple("Open-Meteo", "Weather, licensed under CC BY 4.0", "https://open-meteo.com"), Triple("ExchangeRate-API", "Exchange rates, once a day", "https://www.exchangerate-api.com"), Triple("Google News and the BBC", "Headlines, linked to the original", "https://news.google.com"), Triple("Wikipedia, Wiktionary and Wikidata", "Facts and meanings, under CC BY-SA 4.0", "https://www.wikipedia.org"), Triple("MyMemory", "Translations of single phrases", "https://mymemory.translated.net"))) { Line(n, about, onTap = { o.open(link) }) { Glyph("next", 17.dp, t.faint) }; Rule() }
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
    one(Need.MIC, a.mic, "Microphone", "To hear their names, and what you want from them", "mic", t.persimmon)
    if (!a.popup) one(Need.POPUP, false, "Open other apps", "This phone calls it “Display pop-up windows while running in the background”", "next", clay)
    one(Need.NOTES, a.notes, "Notifications", "For the quick buttons, and for bells when nobody is out", "bell", t.sun)
    if (o.canPress) one(Need.HANDS, a.hands, "Hands", "To press the buttons you ask for in other apps", "hand", clay)
    one(Need.PEOPLE, a.people, "Contacts", "So “text Mom” finds Mom", "people", teal)
    one(Need.CALLS, a.calls, "Phone calls", "To ring right away instead of opening the dialler", "phone", olive)
    one(Need.TEXTS, a.texts, "Text messages", "To send what you say right away", "chat", rose)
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
        for ((g, s) in listOf("check" to "They look only when you ask for something, and to stay clear of the keyboard. In Skydive Mode they look all the time.", "check" to "Nothing on your screen is saved or sent anywhere.", "check" to "Everything except pressing buttons works without it.")) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(g, 19.dp, t.moss, modifier = Modifier.padding(top = 2.dp)); Txt(s, Type.BODY, modifier = Modifier.weight(1f)) }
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
        Txt("Made with", Type.TITLE)
        Txt("Onest: Copyright 2021 The Onest Project Authors (github.com/googlefonts/onest).", Type.NOTE, t.soft); Txt("Jersey 10: Copyright 2023 The Soft Type Project Authors (github.com/scfried/soft-type-jersey).", Type.NOTE, t.soft)
        Txt("Both are licensed under the SIL Open Font License, version 1.1, which is available with a FAQ at openfontlicense.org. They are included unchanged.", Type.NOTE, t.soft)
        Txt("Listening, writing down what you say, and speaking happen on this phone with sherpa-onnx and its models, among them the English one from icefall that was trained on GigaSpeech (github.com/k2-fsa/sherpa-onnx, github.com/k2-fsa/icefall), and the KittenTTS voices (github.com/KittenML/KittenTTS), all under the Apache License 2.0, with Silero VAD (Copyright 2020-present Silero Team, github.com/snakers4/silero-vad) and with ONNX Runtime by Microsoft, both under the MIT License.", Type.NOTE, t.soft)
        Txt("The app is built with Kotlin and Jetpack Compose, both under the Apache License 2.0. The dolls, their sounds, their lines and the meadow were made for this app.", Type.NOTE, t.soft)
    }
}
