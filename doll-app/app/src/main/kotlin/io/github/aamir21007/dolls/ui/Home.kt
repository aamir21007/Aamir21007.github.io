package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dolls.brain.Examples
import io.github.aamir21007.dolls.core.Mode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun names(l: List<String>) = when (l.size) { 0 -> ""; 1 -> l[0]; else -> l.dropLast(1).joinToString(", ") + " and " + l.last() }

@Composable
fun Home() {
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val e = LocalEdges.current; val way = LocalWay.current; val scope = rememberCoroutineScope()
    val who = store.out.map { it.name }; val on = store.on && o.access.overlay
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = constraints.maxHeight; Box(Modifier.fillMaxSize().dolls())
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 18.dp, top = e.top + 14.dp), Arrangement.SpaceBetween, Alignment.Top) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                val h = LocalHour.current; Txt(if (h < 5) "Still up?" else if (h < 12) "Good morning" else if (h < 18) "Good afternoon" else "Good evening", Type.HUGE)
                Txt(when { who.isEmpty() -> "Everyone is staying in today"; on -> "${names(who)} ${if (who.size == 1) "is" else "are"} out on your screen"; else -> "${names(who)} ${if (who.size == 1) "is" else "are"} ready to come out" }, Type.BODY, t.soft)
            }
            Box(Modifier.press(if (t.dark) "Switch to day" else "Switch to night", give = 0.88f) { store.mode = if (t.dark) Mode.DAY else Mode.NIGHT }.size(48.dp).glass(24.dp, high = true), Alignment.Center) {
                val turn by animateFloatAsState(if (t.dark) 1f else 0f, spring(0.7f, 120f))
                Glyph("sun", 26.dp, t.sun, modifier = Modifier.graphicsLayer { alpha = 1f - turn; rotationZ = turn * 120; scaleX = 1 - turn * 0.5f; scaleY = scaleX }); Glyph("moon", 26.dp, t.sun, modifier = Modifier.graphicsLayer { alpha = turn; rotationZ = (turn - 1) * 90; scaleX = 0.5f + turn * 0.5f; scaleY = scaleX })
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { way.stage[0] = (high - it.height).toFloat() }.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = e.bottom + 92.dp), Arrangement.spacedBy(12.dp)) {
            Pane(Modifier.fillMaxWidth(), 30.dp, PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt("Dolls on screen", Type.TITLE); Txt(if (on) "They walk over any app" else if (who.isEmpty()) "Pick someone to send out" else "Tap to let them out", Type.NOTE, t.soft) }
                        Toggle(on, "Dolls on screen", big = true) { v -> if (v && who.isEmpty()) scope.launch { way.go(1) } else o.send(v) }
                    }
                    // Whatever is still missing takes the place of the ideas, so the panel never grows over the dolls.
                    if (!NextStep()) CommandBar()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Quick(if (store.silent) "mute" else "sound", if (store.silent) "Silent Mode" else "Chatty", store.silent, Modifier.weight(1f)) { store.silent = !store.silent }
                        Quick("hanger", "Dress up", false, Modifier.weight(1f)) { way.star = store.out.firstOrNull()?.id ?: store.lead; way.dressing = way.star; scope.launch { way.go(1) } }
                        Quick("star", "Tricks", false, Modifier.weight(1f)) { scope.launch { way.go(2) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Quick(icon: String, label: String, on: Boolean, modifier: Modifier, go: () -> Unit) {
    val t = LocalTones.current; val k by animateFloatAsState(if (on) 1f else 0f, spring(0.8f, 400f)); val ink = androidx.compose.ui.graphics.lerp(t.ink, t.mossInk, k)
    Column(modifier.press(label, give = 0.93f, onTap = go).height(74.dp).drawBehind { drawPath(smooth(size, 20.dp.toPx()), androidx.compose.ui.graphics.lerp(t.sunk, t.moss, k)) }.padding(horizontal = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Glyph(icon, 24.dp, ink); Spacer(Modifier.height(7.dp)); Txt(label, Type.TINY, ink, lines = 1) }
}

/** Ideas that fit on one line. */
private val IDEAS = Examples.ideas.filter { it.length <= 27 }

/** An idea of what to say, typed out one after another. Tapping it does it. */
@Composable
private fun CommandBar() {
    val t = LocalTones.current; val o = LocalOutside.current; var i by remember { mutableIntStateOf(((System.nanoTime() / 1000) % IDEAS.size).toInt().let { if (it < 0) -it else it }) }; val n = remember { Animatable(0f) }; val text = IDEAS[i % IDEAS.size]
    LaunchedEffect(Unit) { while (true) { val l = IDEAS[i % IDEAS.size].length.toFloat(); n.snapTo(0f); n.animateTo(l, tween((l * 42).toInt(), easing = androidx.compose.animation.core.LinearEasing)); delay(3200); n.animateTo(0f, tween(260)); i++ } }
    Row(Modifier.fillMaxWidth().height(52.dp).drawBehind { drawPath(smooth(size, 26.dp.toPx()), t.sunk) }.padding(start = 18.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).press("Try: $text", give = 0.985f) { o.say(text) }, verticalAlignment = Alignment.CenterVertically) { Txt("“" + text.take(n.value.toInt()), Type.BODY, t.ink, Modifier.weight(1f, fill = false), lines = 1); Box(Modifier.padding(start = 2.dp).size(2.dp, 19.dp).drawBehind { drawRect(t.persimmon, Offset.Zero, Size(size.width, size.height)) }) }
        Box(Modifier.press("Talk", give = 0.88f) { o.talk() }.size(42.dp).filled(t.persimmon, 21.dp), Alignment.Center) { Glyph("mic", 22.dp, androidx.compose.ui.graphics.Color.White) }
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
        else -> return false
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).drawBehind { drawPath(smooth(size, 24.dp.toPx()), t.sunk) }.padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Badge(when (need) { Need.OVERLAY -> "home"; Need.MIC -> "mic"; Need.POPUP -> "next"; else -> "hand" }, t.persimmon, 38.dp); Column(Modifier.weight(1f)) { Txt(title, Type.BODY, lines = 2, weight = androidx.compose.ui.text.font.FontWeight.SemiBold); Txt(note, Type.TINY, t.soft, lines = 2) }
        if (need == Need.HANDS) Box(Modifier.press("Not now", give = 0.86f) { store.noHands = true }.size(34.dp), Alignment.Center) { Glyph("cross", 16.dp, t.faint) }
        Knob("Allow", style = Look2.FILLED, small = true) { o.ask(need) }
    }
    return true
}
