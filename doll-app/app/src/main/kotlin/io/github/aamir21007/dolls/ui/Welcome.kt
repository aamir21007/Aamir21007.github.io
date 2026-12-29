package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dolls.mind.Sound
import dolls.motion.Clip
import io.github.aamir21007.dolls.platform.OnBack

private enum class Step { PICK, OUT, EARS, HANDS, PEOPLE, NAME }

/** The first minutes: a doll on the tree stump explains one thing at a time and gets steadily more excited. */
@Composable
fun BoxWithConstraintsScope.Welcome() {
    val store = LocalStore.current; val o = LocalOutside.current; val way = LocalWay.current; val e = LocalEdges.current; val scenery = LocalScenery.current; val a = o.access; val t = LocalTones.current; val feel = LocalFeel.current; val high = constraints.maxHeight; val room = (maxHeight * 0.58f).coerceAtMost(500.dp)
    val steps = remember { Step.values().filter { it != Step.HANDS || o.canPress } }; var i by remember { mutableIntStateOf(store.welcomeStep.coerceIn(0, steps.lastIndex)) }; val s = steps[i]; val d = store.doll(way.star)
    var name by remember { mutableStateOf(store.appName) }; var icon by remember { mutableStateOf(store.appIcon) }
    LaunchedEffect(Unit) { way.at(1); way.page.snapTo(1f) }
    fun next() { if (i < steps.lastIndex) { i++; store.welcomeStep = i } else { o.mumble(d.id, Sound.TADA); store.change { lead = d.id; dolls.forEach { it.out = it.id == d.id }; welcomed = true }; way.at(0); if (name != store.appName || icon != store.appIcon) o.wear(name, icon); if (a.overlay) o.send(true) } }
    OnBack(i > 0) { i--; store.welcomeStep = i }
    // The doll acts out what is being talked about.
    LaunchedEffect(s) { scenery.starDo(when (s) { Step.PICK -> Clip.WAVE; Step.OUT -> Clip.JOY; Step.EARS -> Clip.LISTEN; Step.HANDS -> Clip.POINT; Step.PEOPLE -> Clip.CLAP; Step.NAME -> Clip.PROUD }); if (i > 0) o.mumble(d.id, Sound.HUH) }
    // Something was just allowed: cheer, and move on by itself.
    val granted = when (s) { Step.OUT -> a.overlay; Step.EARS -> a.mic; Step.HANDS -> a.hands; Step.PEOPLE -> a.people; else -> false }
    var was by remember(s) { mutableStateOf(granted) }
    LaunchedEffect(s, granted) { if (granted && !was) { was = true; feel(0.7f); scenery.starDo(Clip.JOY); o.mumble(d.id, Sound.YES); kotlinx.coroutines.delay(900); next() } }

    fun by(k: Int) { feel(0.4f); way.star = store.dolls[(store.dolls.indexOf(d) + k + store.dolls.size) % store.dolls.size].id }
    Box(Modifier.fillMaxSize().dolls { if (s == Step.PICK) by(it) })
    Row(Modifier.align(Alignment.TopCenter).padding(top = e.top + 20.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { for (k in steps.indices) { val on by animateFloatAsState(if (k == i) 1f else 0f, spring(0.7f, 400f)); val done = k < i; Box(Modifier.size((9 + 19 * on).dp, 9.dp).drawBehind { drawPath(smooth(size, size.height / 2), if (done || on > 0.5f) t.moss else t.ink.copy(alpha = 0.22f)) }) } }

    val swap = remember { Animatable(1f) }; LaunchedEffect(i) { swap.snapTo(0f); swap.animateTo(1f, spring(0.82f, 260f)) }
    Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { way.stage[1] = (high - it.height).toFloat() }.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = e.bottom.coerceAtLeast(8.dp)).glass(34.dp, high = true).padding(20.dp).graphicsLayer { alpha = swap.value.coerceIn(0f, 1f); translationY = (1 - swap.value) * 26.dp.toPx() }, Arrangement.spacedBy(14.dp)) {
        when (s) {
            Step.PICK -> {
                Txt("Who’s coming with you?", Type.TITLE); Txt("They live on your phone from now on: they wander about, nap, chat, and do things when you ask.", Type.BODY, t.soft)
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Box(Modifier.press("Previous doll", give = 0.86f) { by(-1) }.size(46.dp).drawBehind { drawPath(smooth(size, 23.dp.toPx()), t.sunk) }, Alignment.Center) { Glyph("next", 20.dp, modifier = Modifier.graphicsLayer { scaleX = -1f }) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Txt(d.name, Type.HEAD, pixel = true); Txt(d.model.blurb, Type.NOTE, t.soft, align = androidx.compose.ui.text.style.TextAlign.Center) }
                    Box(Modifier.press("Next doll", give = 0.86f) { by(1) }.size(46.dp).drawBehind { drawPath(smooth(size, 23.dp.toPx()), t.sunk) }, Alignment.Center) { Glyph("next", 20.dp) }
                }
                Knob("Start with ${d.name}", Modifier.fillMaxWidth(), "heart", Look2.FILLED) { store.lead = d.id; next() }
                Txt("You can bring out the others later.", Type.NOTE, t.faint, Modifier.align(Alignment.CenterHorizontally))
            }
            Step.OUT -> Ask("Let ${d.name} out", "Android calls it “Display over other apps”. Find this app in the list, flip the switch, and come back.", a.overlay, "Open the switch", "home", { o.ask(Need.OVERLAY) }, ::next) { GreyedOut(false) }
            Step.EARS -> Ask("Lend ${d.name} an ear", "Say “Hey ${d.name}” and what you want, from anywhere in the room, or hold a doll and speak. Names are listened for on this phone alone, and nothing is kept. Newer phones show a green dot meanwhile. You can turn this off in the settings.", a.mic, "Allow the microphone", "mic", { o.ask(Need.MIC) }, ::next)
            Step.HANDS -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { if (a.hands) Ask("${d.name} has hands!", "Say “show numbers” in any app and then “tap 7”.", true, "", "hand", {}, ::next) else HandsTalk(::next) }
            Step.PEOPLE -> Ask("Who is Mom?", "With your contacts, “text Mom I’m late” knows where to go. The list never leaves your phone.", a.people, "Allow contacts", "people", { o.ask(Need.PEOPLE) }, ::next)
            Step.NAME -> { Txt("Last thing: a name and a face", Type.TITLE); Column(Modifier.heightIn(max = room).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) { NameAndIcon(name, icon, { name = it }, { icon = it }) }; Knob("All done", Modifier.fillMaxWidth(), "check", Look2.FILLED) { next() } }
        }
    }
}

@Composable
private fun Ask(title: String, text: String, ok: Boolean, button: String, icon: String, ask: () -> Unit, next: () -> Unit, more: @Composable () -> Unit = {}) {
    val t = LocalTones.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Txt(title, Type.TITLE); Txt(text, Type.BODY, t.soft); if (!ok) more()
        if (ok) Knob("Next", Modifier.fillMaxWidth(), "check", Look2.FILLED, onTap = next) else { Knob(button, Modifier.fillMaxWidth(), icon, Look2.FILLED, onTap = ask); Knob("Not now", Modifier.fillMaxWidth(), style = Look2.QUIET, onTap = next) }
    }
}
