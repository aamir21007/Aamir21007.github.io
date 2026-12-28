package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dolls.art.Badge as IconBadge
import dolls.art.Eyes
import io.github.aamir21007.dolls.platform.PixelImage
import io.github.aamir21007.dolls.platform.iconLayers
import kotlin.math.roundToInt

class AppName(val id: String, val label: String, val why: String)
/** The same names as in tools/looks.py, which writes them into the app's manifest. */
val NAMES = listOf(AppName("dollop", "Dollop", "A small helping of company"), AppName("poppet", "Poppet", "An old English word for a little doll"), AppName("pipsqueak", "Pipsqueak", "Tiny, and full of opinions"), AppName("cubbit", "Cubbit", "A little cube with a heartbeat"), AppName("mumbles", "Mumbles", "After the way they talk"), AppName("boopling", "Boopling", "Small creature, made to be booped"), AppName("nubbins", "Nubbins", "Small, round and stubborn"))
val ICONS = listOf("pom" to "Pom", "miso" to "Miso", "lolo" to "Lolo", "boba" to "Boba", "puddle" to "Puddle", "ember" to "Ember", "dot" to "Dot", "quip" to "Quip", "coral" to "Coral", "dune" to "Dune", "night" to "Sleepy")

/** An icon the way home screens show it: the outer sixth of the picture is cut away. */
@Composable
fun AppIcon(id: String, size: Dp, modifier: Modifier = Modifier) { val (b, f) = iconLayers(id); IconShape(size, modifier, listOf(b, f), FilterQuality.Medium) }
@Composable
private fun IconShape(size: Dp, modifier: Modifier, layers: List<ImageBitmap>, quality: FilterQuality) = Canvas(modifier.size(size)) {
    val p = smooth(this.size, this.size.width * 0.27f); val w = (this.size.width * 1.5f).roundToInt(); val o = (-(w - this.size.width) / 2).roundToInt()
    clipPath(p) { for (l in layers) drawImage(l, IntOffset.Zero, IntSize(l.width, l.height), IntOffset(o, o), IntSize(w, w), filterQuality = quality) }
    drawPath(smooth(this.size, this.size.width * 0.27f, 0.5.dp.toPx()), Color(0x2217302C), style = Stroke(1.dp.toPx()))
}

/** Choosing a name and an icon; also the last step of the welcome. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NameAndIcon(name: String, icon: String, setName: (String) -> Unit, setIcon: (String) -> Unit, own: (() -> Unit)? = null) {
    val t = LocalTones.current; val feel = LocalFeel.current; val n = NAMES.first { it.id == name }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        val pop = remember { androidx.compose.animation.core.Animatable(1f) }; LaunchedEffect(icon, name) { pop.snapTo(0.9f); pop.animateTo(1f, spring(0.42f, 420f)) }
        AppIcon(icon, 78.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }); Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt(n.label, Type.HUGE); Txt(n.why, Type.NOTE, t.soft) }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (x in NAMES) { val k by animateFloatAsState(if (x.id == name) 1f else 0f, spring(0.8f, 420f)); Box(Modifier.press(x.label, give = 0.92f) { setName(x.id) }.height(38.dp).drawBehind { drawPath(smooth(size, 19.dp.toPx()), androidx.compose.ui.graphics.lerp(t.sunk, t.moss, k)) }.padding(horizontal = 14.dp), Alignment.Center) { Txt(x.label, Type.NOTE, androidx.compose.ui.graphics.lerp(t.ink, t.mossInk, k), lines = 1, weight = FontWeight.SemiBold) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in ICONS.chunked(4)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            for ((id, label) in row) { val k by animateFloatAsState(if (id == icon) 1f else 0f, spring(0.55f, 420f))
                BoxWithConstraints(Modifier.weight(1f).press(label, give = 0.9f) { feel(0.2f); setIcon(id) }.aspectRatio(1f).drawBehind { if (k > 0.01f) drawPath(smooth(size, size.width * 0.29f, 1.2.dp.toPx()), t.moss.copy(alpha = k.coerceIn(0f, 1f)), style = Stroke(2.8.dp.toPx())) }, Alignment.Center) { AppIcon(id, maxWidth - 10.dp * k.coerceIn(0f, 1f)) } }
            // The twelfth place is for an icon of one's own.
            if (row.size == 3 && own != null) Box(Modifier.weight(1f).press("Make your own", give = 0.9f, onTap = own).aspectRatio(1f).drawBehind { drawPath(smooth(size, size.width * 0.27f), t.sunk) }, Alignment.Center) { Glyph("brush", 28.dp, t.soft) } else repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private val GROUNDS = intArrayOf(0xF6B94E, 0xF08A4B, 0xDE5A4E, 0xE48BAA, 0xC7A7D0, 0x8CC7E3, 0x57B5AE, 0x3E8E66, 0xB9CE6A, 0xF7F0DF, 0x33506B, 0x2E3338)

@Composable
fun BoxScope.Naming(way: Way) {
    val up by animateFloatAsState(if (way.naming) 1f else 0f, spring(0.86f, 260f)); if (up < 0.01f && !way.naming) return
    val store = LocalStore.current; val o = LocalOutside.current; val t = LocalTones.current; val e = LocalEdges.current
    var name by remember { mutableStateOf(store.appName) }; var icon by remember { mutableStateOf(store.appIcon) }; var own by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 18.dp, top = e.top + 14.dp).graphicsLayer { alpha = up.coerceIn(0f, 1f); translationY = (1 - up) * -60f }, Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("Name & icon", Type.HUGE, modifier = Modifier.weight(1f)); Box(Modifier.press("Close", give = 0.88f) { way.naming = false }.size(46.dp).glass(23.dp, high = true), Alignment.Center) { Glyph("cross", 20.dp) } }
    Column(Modifier.align(Alignment.BottomCenter).imePadding().widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { translationY = (1 - up) * size.height * 1.1f }.padding(horizontal = 8.dp).padding(bottom = e.bottom.coerceAtLeast(8.dp)).glass(34.dp, high = true).heightIn(max = 660.dp).padding(horizontal = 18.dp, vertical = 18.dp), Arrangement.spacedBy(16.dp)) {
        Choice(listOf(false, true), own, { if (it) "Make your own" else "Ready-made" }) { own = it }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) { if (!own) {
            NameAndIcon(name, icon, { name = it }, { icon = it }) { own = true }
            Txt("The home screen may blink while it changes. If the old icon vanishes from it, you’ll find the new one among your apps.", Type.NOTE, t.soft)
        } else OwnIcon() }
        if (!own) Knob(if (name == store.appName && icon == store.appIcon) "That’s the one you have" else "Use this one", Modifier.fillMaxWidth(), "check", Look2.FILLED, enabled = name != store.appName || icon != store.appIcon) { o.wear(name, icon); way.naming = false }
    }
}

/** Any name, any colour, and a doll exactly as it is dressed right now. */
@Composable
private fun OwnIcon() {
    val t = LocalTones.current; val store = LocalStore.current; val o = LocalOutside.current; val way = LocalWay.current
    var who by remember { mutableStateOf(way.star) }; var ground by remember { mutableIntStateOf(GROUNDS[0]) }; var label by remember { mutableStateOf(store.doll(who).name) }; var wink by remember { mutableStateOf(Eyes.OPEN) }
    val d = store.doll(who); val art = remember(who, d.look, ground, wink) { IconBadge.whole(d.model, d.look, ground, wink) }; val img = remember(art) { PixelImage(IconBadge.SIZE, IconBadge.SIZE).also { it.load(art) }.image }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { IconShape(78.dp, Modifier, listOf(img), FilterQuality.None); Field(label, "Its name", Modifier.weight(1f)) { label = it.take(20) } }
    Row(Modifier.fillMaxWidth().fadeSides(10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(9.dp)) { for (x in store.dolls) { val on = x.id == who; Box(Modifier.press(x.name, give = 0.9f) { who = x.id; if (store.dolls.any { it.name == label } || label.isBlank()) label = x.name }.size(58.dp).then(if (on) Modifier.filled(t.moss, 18.dp) else Modifier.drawBehind { drawPath(smooth(size, 18.dp.toPx()), t.sunk) }), Alignment.BottomCenter) { Portrait(x.model, x.look, 58.dp, Modifier.graphicsLayer { clip = true; shape = Smooth(18.dp) }) } } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((m, l) in listOf(Eyes.OPEN to "Awake", Eyes.HAPPY to "Happy", Eyes.WINK to "Wink", Eyes.SHUT to "Asleep")) { val on = m == wink; Box(Modifier.weight(1f).press(l, give = 0.92f) { wink = m }.height(38.dp).drawBehind { drawPath(smooth(size, 19.dp.toPx()), if (on) t.moss else t.sunk) }, Alignment.Center) { Txt(l, Type.NOTE, if (on) t.mossInk else t.ink, lines = 1) } } }
    for (row in GROUNDS.toList().chunked(6)) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { for (c in row) { val on = c == ground; Box(Modifier.press("Background", give = 0.84f) { ground = c }.size(42.dp).drawBehind { drawPath(smooth(size, 14.dp.toPx(), if (on) 4.dp.toPx() else 0f), Color(0xFF000000.toInt() or c)); if (on) drawPath(smooth(size, 14.dp.toPx(), 1.dp.toPx()), t.ink, style = Stroke(2.dp.toPx())) }) } }
    Knob("Put it on the home screen", Modifier.fillMaxWidth(), "plus", Look2.FILLED, enabled = label.isNotBlank()) { o.pin(label.trim(), art) }
    Txt("This adds a second icon that opens the app. Android keeps the first one in the list of apps.", Type.NOTE, t.soft)
}
