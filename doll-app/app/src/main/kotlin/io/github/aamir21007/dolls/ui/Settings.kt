package io.github.aamir21007.dolls.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dolls.mind.Roam
import dolls.mind.Sound
import io.github.aamir21007.dolls.core.Mode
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
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Size", Type.BODY); Choice(listOf(0, 1, 2), store.size, { listOf("Tiny", "Just right", "Big")[it] }) { store.size = it } }; Rule()
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Temper", Type.BODY); Choice(Roam.values().toList(), store.roam, { it.label }) { store.roam = it }; Txt(store.roam.blurb, Type.NOTE, t.soft) }; Rule()
            Column(Modifier.padding(vertical = 11.dp), Arrangement.spacedBy(9.dp)) { Txt("Nap when left alone for", Type.BODY); Choice(listOf(30f, 75f, 180f, 600f), store.napAfter, { when (it) { 30f -> "30 s"; 75f -> "1 min"; 180f -> "3 min"; else -> "10 min" } }) { store.napAfter = it } }; Rule()
            Switch("Climb the edges", "Up the side, along the top, and wheee", "map", teal, store.climbs) { store.climbs = it }; Rule()
            Switch("Gravity", "Off: they stay in the air where you put them", "undo", clay, store.gravity) { store.gravity = it }; Rule()
            Switch("Think out loud", "A line now and then without being tapped", "chat", rose, store.thinksAloud) { store.thinksAloud = it }; Rule()
            Switch("Pixel letters", "In their bubbles", "text", t.moss, store.pixelType) { store.pixelType = it }
        }
        Section("Listening", "Speech is turned into text by your phone’s own speech service. Everything after that happens in this app, which has no access to the internet.") {
            Switch("Tap to talk", if (store.tapListens) "A tap listens, holding gets a chat" else "Now: a tap gets a chat, holding listens", "mic", t.persimmon, store.tapListens) { store.tapListens = it }; Rule()
            Switch("Keep listening", "Say a name first: “${store.doll(store.lead).name}, open the camera.” Uses more battery.", "sound", teal, store.keepListening) { store.keepListening = it }; Rule()
            Switch("Only on this phone", "Never use online speech recognition. Needs the offline language pack.", "shield", olive, store.onPhone) { store.onPhone = it }; Rule()
            Switch("Wait before calls and messages", "A few seconds to change your mind", "clock", t.sun, store.asks) { store.asks = it }
        }
        Section("When to hide") {
            Switch("While the phone is sideways", null, "next", clay, store.hideSideways) { store.hideSideways = it }; Rule()
            Switch("In full-screen games and films", null, "star", t.berry, store.hideFull) { store.hideFull = it }; Rule()
            Switch("Come back after a restart", if (o.fussy) "This phone may also want “Autostart” in its app settings" else null, "undo", t.moss, store.boot) { store.boot = it }
        }
        Section("What they may do") { Permits() }
        Section("Name & icon") { Line(NAMES.firstOrNull { it.id == store.appName }?.label ?: "Dollop", "Change what the app is called and how it looks", onTap = { way.naming = true }) { AppIcon(store.appIcon, 46.dp) } }
        Section("About") {
            Line("Version ${o.version}", "Made for you. No account, no ads, no internet access.", "heart", rose); Rule()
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
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Txt("Giving them hands", Type.TITLE)
        Txt("With Android’s accessibility switch a doll can look at the screen, find the button you mean and press it: Send, Play, number 7.", Type.BODY, t.soft)
        for ((g, s) in listOf("check" to "They look only when you ask for something, and to stay clear of the keyboard.", "check" to "Nothing on your screen is saved or sent. This app has no internet access at all.", "check" to "Everything except pressing buttons works without it.")) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Glyph(g, 19.dp, t.moss, modifier = Modifier.padding(top = 2.dp)); Txt(s, Type.BODY, modifier = Modifier.weight(1f)) }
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
    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        Txt("Typefaces", Type.TITLE)
        Txt("Onest: Copyright 2021 The Onest Project Authors (github.com/googlefonts/onest).", Type.NOTE, t.soft); Txt("Jersey 10: Copyright 2023 The Soft Type Project Authors (github.com/scfried/soft-type-jersey).", Type.NOTE, t.soft)
        Txt("Both are licensed under the SIL Open Font License, version 1.1, which is available with a FAQ at openfontlicense.org. They are included unchanged.", Type.NOTE, t.soft)
        Txt("The app is built with Kotlin and Jetpack Compose, both under the Apache License 2.0. The dolls, their sounds, their lines and the meadow were made for this app.", Type.NOTE, t.soft)
    }
}
