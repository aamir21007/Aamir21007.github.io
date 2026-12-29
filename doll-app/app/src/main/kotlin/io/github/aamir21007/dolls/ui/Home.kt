package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dolls.brain.Examples
import io.github.aamir21007.dolls.core.Mode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun names(l: List<String>) = when (l.size) { 0 -> ""; 1 -> l[0]; else -> l.dropLast(1).joinToString(", ") + " and " + l.last() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Home() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val e = LocalEdges.current; val way = LocalWay.current; val scope = rememberCoroutineScope()
    val who = store.out.map { it.name }; val on = store.on && o.access.overlay
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = constraints.maxHeight; Box(Modifier.fillMaxSize().dolls())
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 18.dp, top = e.top + 14.dp), Arrangement.SpaceBetween, Alignment.Top) {
            Column(Modifier.weight(1f).drift(0.35f), Arrangement.spacedBy(3.dp)) {
                val h = LocalHour.current; Txt(if (h < 5) "Still up?" else if (h < 12) "Good morning" else if (h < 18) "Good afternoon" else "Good evening", Type.HUGE)
                Txt(when { who.isEmpty() -> "Everyone is staying in today"; on -> "${names(who)} ${if (who.size == 1) "is" else "are"} out on your screen"; else -> "${names(who)} ${if (who.size == 1) "is" else "are"} ready to come out" }, Type.BODY, t.soft)
            }
            Box(Modifier.press(if (t.dark) "Switch to day" else "Switch to night", give = 0.88f) { store.mode = if (t.dark) Mode.DAY else Mode.NIGHT }.size(48.dp).glass(24.dp, high = true), Alignment.Center) {
                val turn by animateFloatAsState(if (t.dark) 1f else 0f, spring(0.7f, 120f))
                Glyph("sun", 26.dp, t.sun, modifier = Modifier.graphicsLayer { alpha = 1f - turn; rotationZ = turn * 120; scaleX = 1 - turn * 0.5f; scaleY = scaleX }); Glyph("moon", 26.dp, t.sun, modifier = Modifier.graphicsLayer { alpha = turn; rotationZ = (turn - 1) * 90; scaleX = 0.5f + turn * 0.5f; scaleY = scaleX })
            }
        }
        // The panel rests above the tab bar, and rides up on the keyboard as soon as somebody types.
        val below = e.bottom + 92.dp; val roomy = maxHeight > 640.dp; val broad = maxWidth >= 384.dp && LocalDensity.current.fontScale < 1.1f; var writing by remember { mutableStateOf(false) }
        Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { way.stage[0] = (high - it.height).toFloat() }.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = below).consumeWindowInsets(PaddingValues(bottom = below - 10.dp)).imePadding(), Arrangement.spacedBy(12.dp)) {
            Pane(Modifier.fillMaxWidth().drift(0.06f), 30.dp, PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt("Dolls on screen", Type.TITLE); Txt(if (on) "They walk over any app" else if (who.isEmpty()) "Pick someone to send out" else "Tap to let them out", Type.NOTE, t.soft) }
                        Toggle(on, "Dolls on screen", big = true) { v -> if (v && who.isEmpty()) scope.launch { way.go(1) } else o.send(v) }
                    }
                    CommandBar { writing = it }
                    // While somebody types, ideas take the place of the buttons. On small phones so does whatever is still missing, so that the panel never grows over the dolls.
                    val missing = !writing && NextStep()
                    if (writing) Ideas() else if (!missing || roomy) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Quick(if (store.silent) "mute" else "sound", if (store.silent) "Silent Mode" else "Chatty", store.silent, Modifier.weight(1f).drift(0.05f)) { store.silent = !store.silent }
                        Quick("fall", if (broad) "Doll physics" else "Physics", store.physics, Modifier.weight(1f).drift(0.10f)) { store.physics = !store.physics }
                        Quick("hanger", "Dress up", false, Modifier.weight(1f).drift(0.15f)) { way.star = store.out.firstOrNull()?.id ?: store.lead; way.dressing = way.star; scope.launch { way.go(1) } }
                        Quick("star", "Tricks", false, Modifier.weight(1f).drift(0.20f)) { scope.launch { way.go(2) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Quick(icon: String, label: String, on: Boolean, modifier: Modifier, go: () -> Unit) {
    val t = LocalTones.current; val k by animateFloatAsState(if (on) 1f else 0f, spring(0.8f, 400f)); val ink = lerp(t.ink, t.mossInk, k)
    Column(modifier.press(label, give = 0.93f, onTap = go).height(74.dp).pill(20.dp, k).padding(horizontal = 2.dp), Arrangement.Center, Alignment.CenterHorizontally) { Glyph(icon, 24.dp, ink); Spacer(Modifier.height(7.dp)); Txt(label, Type.TINY, ink, lines = 1) }
}

/** Ideas that fit on one line. */
private val IDEAS = Examples.ideas.filter { it.length <= 27 }

/**
 * Where commands come from inside the app: typed, or spoken with the button at the end. While nobody writes, ideas type
 * themselves out as a hint of what is possible.
 */
@Composable
private fun CommandBar(writing: (Boolean) -> Unit) {
    val t = LocalTones.current; val f = LocalFaces.current; val o = LocalOutside.current; val way = LocalWay.current; val focus = remember { FocusRequester() }; val eyes = LocalFocusManager.current; val feel = LocalFeel.current
    var here by remember { mutableStateOf(false) }; var i by remember { mutableIntStateOf(((System.nanoTime() / 1000) % IDEAS.size).toInt().let { if (it < 0) -it else it }) }; val n = remember { Animatable(0f) }; val idea = IDEAS[i % IDEAS.size]; val still = way.tab != 0
    LaunchedEffect(here, way.draft.text.isEmpty(), still) { if (here || way.draft.text.isNotEmpty() || still) return@LaunchedEffect; while (true) { val l = IDEAS[i % IDEAS.size].length.toFloat(); n.snapTo(0f); n.animateTo(l, tween((l * 42).toInt(), easing = androidx.compose.animation.core.LinearEasing)); delay(3200); n.animateTo(0f, tween(260)); i++ } }
    LaunchedEffect(way.write) { if (way.write > 0) { delay(350); runCatching { focus.requestFocus() }; way.write = 0 } }
    LaunchedEffect(here) { writing(here) }
    fun send() { val x = way.draft.text.trim(); if (x.isEmpty()) return; way.draft = TextFieldValue(""); eyes.clearFocus(); o.say(x) }
    val glow by animateFloatAsState(if (here) 1f else 0f, spring(0.8f, 300f)); val full by animateFloatAsState(if (way.draft.text.isBlank()) 0f else 1f, spring(0.62f, 480f))
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).drawBehind { val r = 27.dp.toPx(); drawPath(smooth(size, r), t.sunk); if (t.dark) drawPath(smooth(size, r), Color(0x12FFFFFF)) else drawPath(smooth(size, r), Color.White.copy(alpha = 0.30f + 0.25f * glow)); if (glow > 0.01f) drawPath(smooth(size, r, 0.9.dp.toPx()), t.moss.copy(alpha = glow.coerceIn(0f, 1f)), style = Stroke(1.8.dp.toPx())) }.padding(start = 19.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(way.draft, { way.draft = it }, Modifier.weight(1f).focusRequester(focus).onFocusChanged { here = it.isFocused }.semantics { contentDescription = "Type a command" }.padding(vertical = 15.dp), textStyle = TextStyle(color = t.ink, fontFamily = f.app, fontSize = Type.BODY.size, fontWeight = FontWeight.Medium, lineHeight = Type.BODY.high), maxLines = 3, cursorBrush = SolidColor(t.persimmon),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() })) { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (way.draft.text.isEmpty()) { if (here) Txt("Type anything…", Type.BODY, t.faint, lines = 1) else Hint(idea, n) }
                inner()
            }
        }
        Spacer(Modifier.width(8.dp))
        // The microphone turns into a send button as soon as there is something to send.
        Box(Modifier.press(if (full > 0.5f) "Send" else "Talk", give = 0.88f) { if (way.draft.text.isNotBlank()) send() else { eyes.clearFocus(); o.talk() } }.size(44.dp).filled(lerp(t.persimmon, t.moss, full.coerceIn(0f, 1f)), 22.dp), Alignment.Center) {
            Glyph("mic", 22.dp, Color.White, modifier = Modifier.graphicsLayer { alpha = (1f - full * 1.4f).coerceIn(0f, 1f); scaleX = 1f - 0.5f * full; scaleY = scaleX }); Glyph("send", 20.dp, if (t.dark) t.mossInk else Color.White, modifier = Modifier.graphicsLayer { alpha = (full * 1.4f - 0.4f).coerceIn(0f, 1f); scaleX = 0.5f + 0.5f * full; scaleY = scaleX; translationY = (1f - full) * 14.dp.toPx() })
        }
    }
}

/** An idea on its way onto the line, letter by letter. Screen readers get to know nothing of it: they have the name of the field. */
@Composable
private fun Hint(idea: String, n: Animatable<Float, *>) {
    val t = LocalTones.current; val shown by remember(n) { derivedStateOf { n.value.toInt() } }
    Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) { Txt("“" + idea.take(shown), Type.BODY, t.soft, Modifier.weight(1f, fill = false), lines = 1); Box(Modifier.padding(start = 2.dp).size(2.dp, 19.dp).drawBehind { drawRect(t.persimmon) }) }
}

/** A handful of things to try, one tap each. */
@Composable
private fun Ideas() {
    val t = LocalTones.current; val o = LocalOutside.current; val way = LocalWay.current; val eyes = LocalFocusManager.current; val some = remember { (Examples.ideas.shuffled().take(5) + (if (o.keyed) Examples.subjects.first { it.ai }.says.shuffled().take(1) else emptyList())).sortedBy { it.length } }
    Row(Modifier.fillMaxWidth().fadeSides(10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        for (x in some) Box(Modifier.press(x, give = 0.94f) { way.draft = TextFieldValue(""); eyes.clearFocus(); o.say(x) }.height(38.dp).pill(19.dp, 0f).padding(horizontal = 14.dp), Alignment.Center) { Txt(x, Type.NOTE, t.ink, lines = 1) }
    }
}

/** The one thing that would help most right now, if anything is still missing. */
@Composable
private fun NextStep(): Boolean {
    val o = LocalOutside.current; val a = o.access; val t = LocalTones.current; val store = LocalStore.current
    val (need, title, note) = when {
        !a.overlay -> Triple(Need.OVERLAY, "Let them out", "“Display over other apps”")
        !a.mic -> Triple(Need.MIC, "Let them listen", "Only while you hold one")
        !a.popup -> Triple(Need.POPUP, "Let them open apps", "“Pop-ups in the background”")
        o.canPress && !a.hands && !store.noHands -> Triple(Need.HANDS, "Give them hands", "To press Send for you")
        !o.keyed && !store.noKey -> Triple(null, "Smarter dolls", "With a free Gemini key")
        else -> return false
    }; val way = LocalWay.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).drawBehind { drawPath(smooth(size, 24.dp.toPx()), t.sunk) }.padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Badge(when (need) { Need.OVERLAY -> "home"; Need.MIC -> "mic"; Need.POPUP -> "next"; Need.HANDS -> "hand"; else -> "spark" }, if (need == null) t.berry else t.persimmon, 38.dp); Column(Modifier.weight(1f)) { Txt(title, Type.BODY, lines = 2, weight = FontWeight.SemiBold); Txt(note, Type.TINY, t.soft, lines = 2) }
        if (need == Need.HANDS || need == null) Box(Modifier.press("Not now", give = 0.86f) { if (need == null) store.noKey = true else store.noHands = true }.size(34.dp), Alignment.Center) { Glyph("cross", 16.dp, t.faint) }
        Knob(if (need == null) "Set up" else "Allow", style = Look2.FILLED, small = true) { if (need == null) way.sheet = { KeySheet() } else if (need == Need.HANDS) way.sheet = { HandsTalk { way.sheet = null } } else o.ask(need) }
    }
    return true
}
