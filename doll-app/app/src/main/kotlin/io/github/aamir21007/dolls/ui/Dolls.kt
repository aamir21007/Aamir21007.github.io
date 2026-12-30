package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dolls.art.*
import dolls.core.Hue
import dolls.core.Lch
import dolls.mind.Sound
import dolls.motion.Clip
import io.github.aamir21007.dolls.core.Doll
import io.github.aamir21007.dolls.platform.PixelImage
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Close-ups of dolls, drawn once per look and kept. */
private object Portraits {
    const val W = 60; const val H = 58
    private val kept = object : LinkedHashMap<Any, PixelImage>(64, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Any, PixelImage>) = size > 140 }
    private val canvas = dolls.art.Canvas(W, H, W / 2, 0)
    fun of(m: DollModel, look: Look, mood: Eyes, hatRoom: Boolean): PixelImage = kept.getOrPut(listOf(m.id, look, mood, hatRoom)) {
        val p = DollPainter(m, look); val mid = m.frame.headY + m.skull.b * (if (m.id == "pom") 0.42f else 0.62f); canvas.oy = ((if (hatRoom) 38 else 33) + mid).toInt()
        canvas.clear(); p.draw(canvas, Pose().apply { turn = 0.10f }, Mood(eyes = mood)); PixelImage(W, H).also { it.load(canvas.argb) }
    }
}
@Composable
fun Portrait(m: DollModel, look: Look, size: Dp, modifier: Modifier = Modifier, eyes: Eyes = Eyes.OPEN, hatRoom: Boolean = false) {
    val img = remember(m.id, look, eyes, hatRoom) { Portraits.of(m, look, eyes, hatRoom) }
    Canvas(modifier.size(size)) { val s = maxOf(1f, floor(size.toPx() / (if (hatRoom) 54f else 46f) + 0.35f)); val w = (Portraits.W * s).roundToInt(); val h = (Portraits.H * s).roundToInt(); drawImage(img.image, IntOffset.Zero, IntSize(img.w, img.h), IntOffset(((this.size.width - w) / 2).roundToInt(), (this.size.height - h).roundToInt()), IntSize(w, h), filterQuality = FilterQuality.None) }
}

@Composable
fun Dolls() {
    val store = LocalStore.current; val way = LocalWay.current; val t = LocalTones.current; val e = LocalEdges.current; val o = LocalOutside.current; val feel = LocalFeel.current; val scenery = LocalScenery.current
    val d = store.doll(way.star); val i = store.dolls.indexOf(d)
    fun step(by: Int) { feel(0.4f); way.star = store.dolls[(i + by + store.dolls.size) % store.dolls.size].id }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = constraints.maxHeight; val stage = with(androidx.compose.ui.platform.LocalDensity.current) { (if (way.stage[1] > 0f) way.stage[1] else high * 0.58f).toDp() }
        // Swiping across the stump brings on the next doll; a tap says hello.
        Box(Modifier.fillMaxWidth().height(stage).dolls(::step))
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 18.dp, top = e.top + 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { Txt("Your dolls", Type.HUGE); val n = store.out.size; Txt(if (n == 0) "Nobody is picked yet" else "$n of ${store.dolls.size} picked for your screen", Type.BODY, t.soft) } }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = (e.top + (stage - e.top) * 0.62f - 22.dp).coerceAtLeast(0.dp)).padding(horizontal = 14.dp), Arrangement.SpaceBetween) {
            for (s in listOf(-1, 1)) Box(Modifier.press(if (s < 0) "Previous doll" else "Next doll", give = 0.86f) { step(s) }.size(44.dp).glass(22.dp), Alignment.Center) { Glyph("next", 20.dp, modifier = Modifier.graphicsLayer { scaleX = s.toFloat() }) }
        }
        Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { way.stage[1] = (high - it.height).toFloat() }.widthIn(max = 560.dp).fillMaxWidth().padding(bottom = e.bottom + 92.dp), Arrangement.spacedBy(12.dp)) {
            Pane(Modifier.fillMaxWidth().padding(horizontal = 18.dp), 30.dp, PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val break_ = store.shifts.firstOrNull { it.away == d.id }; val cover = store.shifts.firstOrNull { it.cover == d.id }
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt(d.name, Type.TITLE); Txt(when { break_ != null -> "Has had enough. Back in ${left(break_.until)}"; cover != null -> "Standing in for ${store.doll(cover.away).name}, ${left(cover.until)} to go"; else -> d.model.blurb }, Type.NOTE, if (break_ != null) t.berry else t.soft) }
                        Toggle(d.out, "${d.name} on your screen", big = true) { v -> if (v && store.out.size >= 5) { feel(0.8f); return@Toggle }; d.out = v; scenery.starDo(if (v) Clip.JOY else Clip.WAVE); o.mumble(d.id, if (v) Sound.YES else Sound.AWW); if (v && !store.on && store.welcomed && o.access.overlay) o.send(true) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val roomy = LocalDensity.current.fontScale < 1.2f
                        Knob("Dress up", Modifier.weight(1f), if (roomy) "hanger" else null, Look2.FILLED) { way.dressing = d.id }
                        Knob("Show off", Modifier.weight(1f), if (roomy) "spark" else null, Look2.QUIET) { scenery.starDo(Clip.SIGNATURE); o.mumble(d.id, Sound.GIGGLE) }
                    }
                }
            }
            val scroll = rememberScrollState(); val dens = androidx.compose.ui.platform.LocalDensity.current; LaunchedEffect(i) { scroll.animateScrollTo(with(dens) { ((i - 1.6f) * 78).dp.roundToPx() }.coerceAtLeast(0), spring(0.9f, 200f)) }
            Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 18.dp, vertical = 2.dp), Arrangement.spacedBy(10.dp)) { for (x in store.dolls) Tile(x, x.id == way.star) { feel(0.3f); way.star = x.id } }
        }
    }
}

/** What is left of somebody's break, counting down. */
@Composable
private fun left(until: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(until) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000 - now % 1000 + 5) } }
    val s = ((until - now + 999) / 1000).coerceAtLeast(0); return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun Tile(d: Doll, on: Boolean, go: () -> Unit) {
    val t = LocalTones.current; val k by animateFloatAsState(if (on) 1f else 0f, spring(0.6f, 420f))
    Box(Modifier.press(d.name, give = 0.9f, onTap = go).size(68.dp).graphicsLayer { scaleX = 0.93f + 0.07f * k; scaleY = scaleX }.glass(21.dp, high = on, shadow = false, lit = k * 0.4f)) {
        Portrait(d.model, d.look, 68.dp, Modifier.align(Alignment.BottomCenter).graphicsLayer { clip = true; shape = Smooth(21.dp) })
        if (k > 0.01f) Box(Modifier.fillMaxSize().drawBehind { drawPath(smooth(size, 21.dp.toPx(), 1.2.dp.toPx()), t.moss.copy(alpha = k.coerceIn(0f, 1f)), style = Stroke(2.6.dp.toPx())) })
        val until = LocalStore.current.shifts.firstOrNull { it.away == d.id }?.until
        if (until != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).filled(t.persimmon, 8.dp).padding(horizontal = 6.dp, vertical = 1.dp)) { Txt(left(until), Type.TINY, Color.White) }
        if (d.out) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(11.dp).drawBehind { drawCircle(Color.White); drawCircle(t.moss, size.width * 0.36f) })
    }
}

// ---- The dressing room -------------------------------------------------------------------------------

private enum class Rack(val label: String, val icon: String) { COLOURS("Colours", "brush"), HATS("Hats", "star"), EYES("Eyes", "spark"), GLASSES("Glasses", "numbers"), NECK("Neck", "bell"), BACK("Back", "shield"), VOICE("Voice & name", "note") }

private val SWATCHES = intArrayOf(0xF7F0DF, 0xF4C6BE, 0xEE8F86, 0xDE5A4E, 0xF08A4B, 0xF6B94E, 0xF3DC7C, 0xB9CE6A, 0x6FAE62, 0x3E8E66, 0x9FDCC4, 0x57B5AE, 0x2F7F8C, 0x8CC7E3, 0x4F86B8, 0x33506B, 0xC7A7D0, 0xE48BAA, 0xC98B5E, 0x8A5A3F, 0xA9B2AD, 0x5D676B, 0x2E3338)

@Composable
fun BoxWithConstraintsScope.Dressing(way: Way) {
    val id = way.dressing; var last by remember { mutableStateOf(id) }; if (id != null) last = id
    val up by animateFloatAsState(if (id != null) 1f else 0f, spring(0.86f, 260f)); if (up < 0.01f && id == null) return
    val store = LocalStore.current; val d = store.doll(last ?: return); val t = LocalTones.current; val e = LocalEdges.current; val scenery = LocalScenery.current; val o = LocalOutside.current; val feel = LocalFeel.current
    var rack by remember { mutableStateOf(way.rack.let { r -> Rack.values().firstOrNull { it.name == r } ?: Rack.COLOURS }) }; val high = constraints.maxHeight; val tall = (maxHeight * 0.42f).coerceAtMost(322.dp)
    fun wear(l: Look) { d.look = l; scenery.dress(d.id, l) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = e.top + 12.dp).graphicsLayer { alpha = up.coerceIn(0f, 1f); translationY = (1 - up) * -80f }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Box(Modifier.press("Done", give = 0.88f) { way.dressing = null }.size(46.dp).glass(23.dp, high = true), Alignment.Center) { Glyph("check", 22.dp) }
        Txt(d.name, Type.TITLE)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.press("Surprise me", give = 0.88f) { wear(surprise(d.model)); scenery.starDo(Clip.SPIN); o.mumble(d.id, Sound.WHEE) }.size(46.dp).glass(23.dp, high = true), Alignment.Center) { Glyph("dice", 23.dp) }
            Box(Modifier.press("Start over", give = 0.88f) { wear(Look()); scenery.starDo(Clip.SHRUG) }.size(46.dp).glass(23.dp, high = true), Alignment.Center) { Glyph("undo", 23.dp) }
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).imePadding().onSizeChanged { way.over = (high - it.height).toFloat() }.widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { translationY = (1 - up) * size.height * 1.1f }.padding(horizontal = 8.dp).padding(bottom = e.bottom.coerceAtLeast(8.dp)).glass(34.dp, high = true).padding(vertical = 14.dp)) {
        val racks = rememberScrollState(); val dens = androidx.compose.ui.platform.LocalDensity.current; LaunchedEffect(rack) { racks.animateScrollTo(with(dens) { ((rack.ordinal - 1.4f) * 84).dp.roundToPx() }.coerceAtLeast(0), spring(0.9f, 200f)) }
        Row(Modifier.fillMaxWidth().fadeSides(14.dp).horizontalScroll(racks).padding(horizontal = 14.dp), Arrangement.spacedBy(7.dp)) {
            for (r in Rack.values()) { val k by animateFloatAsState(if (r == rack) 1f else 0f, spring(0.8f, 420f)); val ink = androidx.compose.ui.graphics.lerp(t.ink, t.mossInk, k); Box(Modifier.press(r.label, give = 0.92f) { rack = r }.height(38.dp).drawBehind { drawPath(smooth(size, 19.dp.toPx()), androidx.compose.ui.graphics.lerp(t.sunk, t.moss, k)) }.padding(horizontal = 15.dp), Alignment.Center) { Txt(r.label, Type.NOTE, ink, lines = 1, weight = FontWeight.SemiBold) } }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(tall)) { key(rack) {
            val l = d.look
            when (rack) {
                Rack.COLOURS -> Colours(d, ::wear)
                Rack.HATS -> Dyed(d, Spot.HAT, ::wear) { Options(Hat.values().toList(), l.hat, { it.label }, { l.copy(hat = it) }, d, true) { wear(l.copy(hat = it)); scenery.starDo(Clip.PROUD) } }
                Rack.EYES -> Options(listOf<EyeStyle?>(null) + EyeStyle.values().toList(), l.eyes, { it?.label ?: "Own" }, { l.copy(eyes = it) }, d) { wear(l.copy(eyes = it)); scenery.starDo(Clip.WINK) }
                Rack.GLASSES -> Dyed(d, Spot.GLASSES, ::wear) { Options(Glasses.values().toList(), l.glasses, { it.label }, { l.copy(glasses = it) }, d) { wear(l.copy(glasses = it)); scenery.starDo(Clip.PROUD) } }
                Rack.NECK -> Dyed(d, Spot.NECK, ::wear) { Words(Neckwear.values().toList(), l.neck, { it.label }) { wear(l.copy(neck = it)); scenery.starDo(Clip.NOD) } }
                Rack.BACK -> Dyed(d, Spot.BACK, ::wear) { Words(Backwear.values().toList(), l.back, { it.label }) { wear(l.copy(back = it)); scenery.starDo(Clip.SPIN) } }
                Rack.VOICE -> VoiceAndName(d)
            }
        } }
    }
}

@Composable
private fun <T> Options(all: List<T>, now: T, label: (T) -> String, look: (T) -> Look, d: Doll, hats: Boolean = false, pick: (T) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val t = LocalTones.current; val gap = 9.dp; val tile = (maxWidth - 28.dp - gap * 3) / 4
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(gap)) {
        for (row in all.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (x in row) { val k by animateFloatAsState(if (x == now) 1f else 0f, spring(0.6f, 420f))
                Column(Modifier.width(tile).press(label(x), give = 0.92f) { pick(x) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    Box(Modifier.size(tile).drawBehind { drawPath(smooth(size, 20.dp.toPx()), t.sunk); if (k > 0.01f) drawPath(smooth(size, 20.dp.toPx(), 1.3.dp.toPx()), t.moss.copy(alpha = k.coerceIn(0f, 1f)), style = Stroke(2.8.dp.toPx())) }) { Portrait(d.model, look(x), tile, Modifier.graphicsLayer { clip = true; shape = Smooth(20.dp) }, hatRoom = hats) }
                    Txt(label(x), Type.TINY, if (x == now) t.ink else t.soft, lines = 1)
                } }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Choices that do not show on a face close-up; the doll on the stump models them instead. */
@Composable
private fun <T> Words(all: List<T>, now: T, label: (T) -> String, pick: (T) -> Unit) {
    val t = LocalTones.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(9.dp)) {
        for (row in all.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (x in row) { val k by animateFloatAsState(if (x == now) 1f else 0f, spring(0.8f, 420f)); Box(Modifier.weight(1f).press(label(x), give = 0.92f) { pick(x) }.height(46.dp).drawBehind { drawPath(smooth(size, 18.dp.toPx()), androidx.compose.ui.graphics.lerp(t.sunk, t.moss, k)) }, Alignment.Center) { Txt(label(x), Type.NOTE, androidx.compose.ui.graphics.lerp(t.ink, t.mossInk, k), lines = 1, weight = FontWeight.SemiBold) } }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Colours(d: Doll, wear: (Look) -> Unit) {
    val t = LocalTones.current; val m = d.model; val l = d.look
    // The doll's own colours first, then one for each thing it wears; what is not worn right now is left out.
    val body = m.tints.indices.filter { i -> m.tints[i].spot.let { it == null || m.tintAt(l, it) == i } }; val worn = Spot.values().filter { m.dyeable(l, it) && m.tintAt(l, it) < 0 }
    var part by remember(d.id) { mutableIntStateOf(body.firstOrNull() ?: 0) }; val spot = worn.firstOrNull { -1 - it.ordinal == part }; val tint = if (part in body) part else body[0]
    val picked = if (spot != null) m.picked(l, spot) else l.tints[tint]; val now = picked ?: if (spot != null) m.natural(l, spot) else m.colours[m.tints[tint].slots[0]]
    fun set(c: Int?) = wear(if (spot != null) m.dyed(d.look, spot, c) else d.look.copy(tints = if (c == null) d.look.tints - tint else d.look.tints + (tint to c)))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(13.dp)) {
        Row(Modifier.fillMaxWidth().fadeSides(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (i in body + worn.map { -1 - it.ordinal }) { val at = if (i < 0) Spot.values()[-1 - i] else null; val n = if (at != null) m.label(l, at) else m.tints[i].label; val c = if (at != null) m.shade(l, at) else l.tints[i] ?: m.colours[m.tints[i].slots[0]]; val on = i == if (spot != null) part else tint
                Row(Modifier.press(n, give = 0.93f) { part = i }.height(42.dp).drawBehind { drawPath(smooth(size, 21.dp.toPx()), if (on) (if (t.dark) Color(0x33FFFFFF) else Color(0xD9FFFFFF)) else t.sunk) }.padding(start = 8.dp, end = 15.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.size(26.dp).drawBehind { drawPath(smooth(size, 9.dp.toPx()), Color(0xFF000000.toInt() or c)); drawPath(smooth(size, 9.dp.toPx(), 1f), Color(0x3317302C), style = Stroke(1.dp.toPx())) }); Txt(n, Type.NOTE, if (on) t.ink else t.soft, lines = 1) } }
        }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(13.dp)) {
        Swatches(now, picked == null, ::set)
        Mixer(now, ::set)
        Row(Modifier.fillMaxWidth().press("Rosy cheeks", give = 0.98f) { wear(d.look.copy(cheeks = !d.look.cheeks)) }, verticalAlignment = Alignment.CenterVertically) { Txt("Rosy cheeks", Type.BODY, modifier = Modifier.weight(1f)); Toggle(d.look.cheeks, "Rosy cheeks") { wear(d.look.copy(cheeks = it)) } }
        Spacer(Modifier.height(2.dp)) }
    }
}

/** One colour; null stands for the original one. */
@Composable
private fun Swatch(c: Int?, now: Int, own: Boolean, modifier: Modifier, pick: (Int?) -> Unit) {
    val t = LocalTones.current; val on = if (c == null) own else !own && c == now; val k by animateFloatAsState(if (on) 1f else 0f, spring(0.5f, 500f))
    Box(modifier.press(if (c == null) "Original colour" else "Colour", give = 0.84f) { pick(c) }.drawBehind {
        val r = size.width * 0.33f; if (c == null) drawPath(smooth(size, r), androidx.compose.ui.graphics.lerp(t.sunk, t.moss, k.coerceIn(0f, 1f))) else { drawPath(smooth(size, r, 3.4.dp.toPx() * k), Color(0xFF000000.toInt() or c)); if (k > 0.01f) drawPath(smooth(size, r, 0.9.dp.toPx()), t.ink.copy(alpha = k.coerceIn(0f, 1f)), style = Stroke(1.8.dp.toPx())) else drawPath(smooth(size, r, 0.5.dp.toPx()), Color(0x2217302C), style = Stroke(1.dp.toPx())) }
    }, Alignment.Center) { if (c == null) Glyph("undo", 17.dp, if (own) t.mossInk else t.ink) }
}

/** Things to wear, under a strip with the colour of the one that is on. Nothing else changes with it. */
@Composable
private fun Dyed(d: Doll, s: Spot, wear: (Look) -> Unit, things: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
    val t = LocalTones.current; val m = d.model; val l = d.look; val now = m.shade(l, s); val own = m.picked(l, s) == null
    if (m.dyeable(l, s)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(16.dp).drawBehind { drawPath(smooth(size, 6.dp.toPx()), Color(0xFF000000.toInt() or now)) }); Txt("Colour: ${m.label(l, s)} only", Type.NOTE, t.soft, lines = 1) }
        Row(Modifier.fillMaxWidth().fadeSides(14.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(7.dp)) { for (c in listOf<Int?>(null) + SWATCHES.toList()) Swatch(c, now, own, Modifier.size(36.dp)) { wear(m.dyed(d.look, s, it)) } }
        Spacer(Modifier.height(12.dp))
    }
    Box(Modifier.fillMaxWidth().weight(1f)) { things() }
}

@Composable
private fun Swatches(now: Int, own: Boolean, pick: (Int?) -> Unit) {
    val t = LocalTones.current
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (row in (listOf<Int?>(null) + SWATCHES.toList()).chunked(8)) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            for (c in row) Swatch(c, now, own, Modifier.weight(1f).aspectRatio(1f), pick)
            repeat(8 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Free choice: slide through all hues, then from dark to light. */
@Composable
private fun Mixer(now: Int, pick: (Int?) -> Unit) {
    val c = Lch.of(now); var hue by remember(now) { mutableFloatStateOf(((c.h / (2 * Math.PI) + 1) % 1).toFloat()) }; var light by remember(now) { mutableFloatStateOf(((c.l - 0.30f) / 0.66f).coerceIn(0f, 1f)) }
    fun make(h: Float, l: Float) = Lch(0.30f + 0.66f * l, 0.115f, (h * 2 * Math.PI).toFloat()).toRgb() and 0xFFFFFF
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val hues = remember { List(13) { Color(0xFF000000.toInt() or make(it / 12f, 0.62f)) } }
        Slide(hue, "Hue", Brush.horizontalGradient(hues), Color(0xFF000000.toInt() or make(hue, 0.62f))) { hue = it; pick(make(it, light)) }
        Slide(light, "Lightness", Brush.horizontalGradient(List(7) { Color(0xFF000000.toInt() or make(hue, it / 6f)) }), Color(0xFF000000.toInt() or make(hue, light))) { light = it; pick(make(hue, it)) }
    }
}

/** A slider with a glass bead. With [track] unset it fills up in green. */
@Composable
fun Slide(value: Float, label: String, track: Brush? = null, bead: Color = Color.White, done: () -> Unit = {}, change: (Float) -> Unit) {
    val t = LocalTones.current; val set by rememberUpdatedState(change); val end by rememberUpdatedState(done); var down by remember { mutableStateOf(false) }; val k by animateFloatAsState(if (down) 1f else 0f, spring(0.55f, 500f))
    Canvas(Modifier.fillMaxWidth().height(34.dp).pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitFirstDown(); val r = 15.dp.toPx(); fun to(x: Float) = set(((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f))
            down = true; var sliding = false
            // Sideways is sliding and a tap picks a spot. A finger on its way up or down the page is scrolling: hands off.
            while (true) {
                val p = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                if (!sliding) {
                    val dx = abs(p.position.x - first.position.x); val dy = abs(p.position.y - first.position.y)
                    if (p.isConsumed || (dy > viewConfiguration.touchSlop && dy > dx)) break
                    if (dx > viewConfiguration.touchSlop) sliding = true else if (!p.pressed) { to(p.position.x); end(); break } else continue
                }
                if (!p.pressed) break
                to(p.position.x); p.consume()
            }
            down = false; if (sliding) end()
        }
    }) {
        val r = 15.dp.toPx(); val x = r + (size.width - 2 * r) * value; val h = 12.dp.toPx(); val bar = smooth(Size(size.width, h), h / 2)
        withTransform({ translate(0f, (size.height - h) / 2) }) { if (track != null) drawPath(bar, track) else { drawPath(bar, t.sunk); drawPath(smooth(Size(x + h / 2, h), h / 2), t.moss) }; drawPath(bar, Color(0x1F17302C), style = Stroke(1.dp.toPx())) }
        val br = r * (0.86f + 0.16f * k); drawCircle(Color(0x33102820), br, Offset(x, size.height / 2 + 1.5.dp.toPx())); drawCircle(Color.White, br, Offset(x, size.height / 2)); if (track != null) drawCircle(bead, br * 0.72f, Offset(x, size.height / 2))
    }
}

@Composable
private fun VoiceAndName(d: Doll) {
    val t = LocalTones.current; val o = LocalOutside.current; val scenery = LocalScenery.current; var name by remember(d.id) { mutableStateOf(d.name) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        Txt("Name", Type.BODY, t.soft); Field(name, d.model.name) { name = it.take(18); d.name = name.trim().ifEmpty { d.model.name } }
        Txt("Voice", Type.BODY, t.soft, Modifier.padding(top = 6.dp))
        Slide((d.pitch + 6f) / 12f, "Voice pitch", done = { scenery.starDo(Clip.WAVE); o.mumble(d.id, Sound.CHAT) }) { d.pitch = (it * 12f - 6f).let { v -> if (abs(v) < 0.4f) 0f else (v * 2).roundToInt() / 2f } }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("Deeper", Type.NOTE, t.faint); Knob("Listen", icon = "sound", style = Look2.QUIET, small = true) { scenery.starDo(Clip.WAVE); o.mumble(d.id, Sound.CHAT) }; Txt("Higher", Type.NOTE, t.faint) }
    }
}

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, single: Boolean = true, /** For keys and the like: no capitals and no suggestions. */ plain: Boolean = false, done: (() -> Unit)? = null, change: (String) -> Unit) {
    val t = LocalTones.current; val f = LocalFaces.current
    BasicTextField(value, change, modifier.fillMaxWidth(), textStyle = TextStyle(color = t.ink, fontFamily = f.app, fontSize = Type.BODY.size, fontWeight = FontWeight.Medium, lineHeight = Type.BODY.high), singleLine = single, cursorBrush = SolidColor(t.persimmon), keyboardOptions = KeyboardOptions(capitalization = if (plain) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, keyboardType = if (plain) KeyboardType.Password else KeyboardType.Text, imeAction = if (done != null) ImeAction.Done else ImeAction.Default), keyboardActions = KeyboardActions(onDone = { done?.invoke() })) { inner -> Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).drawBehind { drawPath(smooth(size, 18.dp.toPx()), t.sunk) }.padding(horizontal = 16.dp, vertical = 13.dp), Alignment.CenterStart) { if (value.isEmpty()) Txt(hint, Type.BODY, t.faint); inner() } }
}

private fun surprise(m: DollModel): Look {
    fun <T> List<T>.any1() = this[(Math.random() * size).toInt().coerceAtMost(size - 1)]
    // Neighbouring hues for the body and one bold accent look deliberate; pure chance does not.
    val base = Math.random().toFloat(); val tints = HashMap<Int, Int>()
    for (i in m.tints.indices) { val own = Lch.of(m.colours[m.tints[i].slots[0]]); if (own.c < 0.035f && Math.random() < 0.7) continue; val h = base + (if (i == 0) 0f else listOf(0.08f, -0.08f, 0.5f, 0.42f).any1()); tints[i] = Lch((own.l + (Math.random().toFloat() - 0.5f) * 0.10f).coerceIn(0.35f, 0.95f), own.c.coerceIn(0.06f, 0.15f), (h * 2 * Math.PI).toFloat()).toRgb() and 0xFFFFFF }
    return Look(tints, if (Math.random() < 0.35) EyeStyle.values().toList().any1() else null, true, (Hat.values().toList() - Hat.NIGHTCAP).any1(), if (Math.random() < 0.4) Glasses.values().toList().any1() else Glasses.OWN, if (Math.random() < 0.55) Neckwear.values().toList().any1() else Neckwear.OWN, if (Math.random() < 0.35) Backwear.values().toList().any1() else Backwear.OWN, SWATCHES.toList().any1())
}
