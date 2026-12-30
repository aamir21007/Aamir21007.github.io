package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dolls.talk.Marks
import dolls.talk.Move
import io.github.aamir21007.dolls.core.Chip
import io.github.aamir21007.dolls.core.Speech
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What one bubble shows, and where its tail points. */
class BubbleState {
    var speech by mutableStateOf<Speech?>(null)
    var tail by mutableFloatStateOf(0.5f)
    /** Hangs below the doll, tail at the top. */
    var below by mutableStateOf(false)
    var dark by mutableStateOf(false)
    /** Still on its way out. */
    var open by mutableStateOf(false)
    /** Mouth movement while letters are appearing without sound. */
    var murmur = 0f
}

private val paperDay = listOf(Color(0xFFFFFFFB), Color(0xFFF6F4E9)); private val paperNight = listOf(Color(0xFF25484F), Color(0xFF17343B))

/** The bubble itself: thick paper glass with a little tail that points at whoever is talking. Thoughts get a cloud. */
@Composable
fun SpeechBubble(state: BubbleState, pixelType: Boolean, onTap: () -> Unit, gone: () -> Unit) {
    val s = state.speech; var last by remember { mutableStateOf<Speech?>(null) }; if (s != null) last = s
    val open = remember { Animatable(0f) }
    LaunchedEffect(s == null) { if (s != null) open.animateTo(1f, spring(0.52f, 420f)) else { open.animateTo(0f, tween(150)); gone() } }
    // Every new line gives the bubble a small bounce.
    val hop = remember { Animatable(1f) }
    LaunchedEffect(s) { if (s != null && open.value > 0.9f) { hop.snapTo(0.93f); hop.animateTo(1f, spring(0.4f, 600f)) } }
    val t = remember(state.dark) { Tones(if (state.dark) 1f else 0f) }; val show = last ?: return; val cloud = show is Speech.Thought
    CompositionLocalProvider(LocalTones provides t) {
        Box(Modifier.graphicsLayer { val k = (0.35f + 0.65f * open.value) * hop.value; scaleX = k; scaleY = k; alpha = (open.value * 1.6f).coerceIn(0f, 1f); transformOrigin = TransformOrigin(state.tail, if (state.below) 0f else 1f) }
            .padding(6.dp).drawWithCache {
                val foot = (if (cloud) 17.dp else 10.dp).toPx(); val r = 20.dp.toPx(); val body = if (cloud) puffs(Size(size.width, size.height - foot), 9.dp.toPx()) else smooth(Size(size.width, size.height - foot), r)
                onDrawBehind {
                    val top = if (state.below) foot else 0f; val side = minOf(r * 0.9f, size.width / 2); val x = (size.width * state.tail).coerceIn(side, size.width - side)
                    val shape = Path().apply { addPath(body, Offset(0f, top)) }
                    val tail = Path().apply { val w = 9.dp.toPx(); val lean = (size.width / 2 - x) * 0.05f
                        if (cloud) {
                            // Two small bubbles on their way up from the head.
                            fun dot(dx: Float, far: Float, d: Float) { val y = if (state.below) foot - far else size.height - foot + far; addOval(androidx.compose.ui.geometry.Rect(Offset(x + dx, y), d / 2)) }
                            dot(lean * 0.8f + 2.dp.toPx(), 5.5.dp.toPx(), 9.dp.toPx()); dot(lean * 1.5f - 1.dp.toPx(), 13.5.dp.toPx(), 5.5.dp.toPx()); return@apply
                        }
                        if (state.below) { moveTo(x - w, foot + 1f); quadraticBezierTo(x - w * 0.25f, foot * 0.9f, x + lean, 0f); quadraticBezierTo(x + w * 0.35f, foot * 0.9f, x + w, foot + 1f) }
                        else { val b = size.height - foot - 1f; moveTo(x - w, b); quadraticBezierTo(x - w * 0.25f, b + foot * 0.2f, x + lean, size.height); quadraticBezierTo(x + w * 0.35f, b + foot * 0.2f, x + w, b) }; close() }
                    val all = Path().apply { op(shape, tail, PathOperation.Union) }
                    val drop = 1.1.dp.toPx(); for (i in 1..3) withTransform({ translate(0f, i * drop) }) { drawPath(all, Color(0x14102820)) }
                    drawPath(all, Brush.verticalGradient(if (state.dark) paperNight else paperDay)); drawPath(all, if (state.dark) Color(0x55BFE3D6) else Color(0x33284A44), style = Stroke(1.dp.toPx()))
                }
            }.press(give = 0.98f, onTap = onTap).padding(horizontal = if (cloud) 20.dp else 15.dp).padding(top = (if (cloud) 16.dp else 11.dp) + (if (state.below) (if (cloud) 17.dp else 10.dp) else 0.dp), bottom = (if (cloud) 16.dp else 11.dp) + (if (state.below) 0.dp else (if (cloud) 17.dp else 10.dp)))) { Inside(show, state, pixelType) }
    }
}

@Composable
private fun Inside(s: Speech, state: BubbleState, pixel: Boolean) {
    val t = LocalTones.current
    when (s) {
        is Speech.Line -> Column(horizontalAlignment = Alignment.Start) {
            Script(s.text, pixel, 250.dp) { state.murmur = it }
            if (s.chips.isNotEmpty()) Chips(s.chips)
        }
        is Speech.Thought -> Thinking(s, pixel)
        is Speech.Careful -> Careful(s, pixel)
        is Speech.Watch -> Column(Modifier.widthIn(min = 116.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            var now by remember(s) { mutableStateOf(s.text) }
            LaunchedEffect(s, s.going) { now = s.text; while (s.going) { kotlinx.coroutines.delay(if (s.until == null) 100 else 250); now = s.text } }
            if (s.title.isNotBlank()) Txt(s.title, Type.NOTE, t.soft, lines = 1); Txt(now, Type.TITLE, pixel = pixel, lines = 1); Chips(s.chips(s))
        }
        is Speech.Paper -> {
            // Short things look like a shopping list; recipes and headlines get a wider sheet that scrolls.
            val long = s.lines.any { it.length > 26 }; val scroll = rememberScrollState()
            Column(Modifier.width(if (long) 268.dp else 220.dp), Arrangement.spacedBy(6.dp)) {
                Txt(s.title, Type.HEAD, pixel = pixel, lines = 3)
                Column(Modifier.heightIn(max = 250.dp).fadeEnd(scroll).verticalScroll(scroll), Arrangement.spacedBy(if (long) 8.dp else 4.dp)) {
                    for ((i, l) in s.lines.withIndex()) Row(Modifier.fillMaxWidth().then(s.tap?.let { go -> Modifier.press(l, give = 0.98f) { go(i) } } ?: Modifier), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.padding(top = if (long) 7.dp else 9.dp).size(5.dp).drawBehind { drawRect(t.persimmon) }); Txt(l, if (long) Type.NOTE else Type.BODY, lines = 5, pixel = pixel && !long)
                    }
                }
                Chips(s.chips)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(chips: List<Chip>) {
    val t = LocalTones.current
    FlowRow(Modifier.padding(top = 9.dp).widthIn(max = 260.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (c in chips) Box(Modifier.press(c.label, onTap = c.go).then(if (c.main) Modifier.filled(t.moss, 17.dp) else Modifier.drawBehind { drawPath(smooth(size, 17.dp.toPx()), t.sunk) }).padding(horizontal = 14.dp, vertical = 8.dp)) { Txt(c.label, Type.NOTE, if (c.main) t.mossInk else t.ink, lines = 1) }
    }
}

/**
 * The words appear while they are being said, so that everybody can see what has been understood: dark is certain,
 * light may still change. Afterwards they stay on top, and below them stands what is being done about it.
 */
@Composable private fun Thinking(s: Speech.Thought, pixel: Boolean) {
    val t = LocalTones.current; val stop = s.stop
    Row(Modifier.widthIn(max = 290.dp), Arrangement.spacedBy(11.dp), if (s.heard) Alignment.Top else Alignment.CenterVertically) {
        if (!s.heard) Waves(s.level)
        Column(Modifier.weight(1f, fill = false), Arrangement.spacedBy(if (s.heard) 6.dp else 2.dp)) {
            if (s.words.isNotEmpty()) Heard(s, pixel) else if (!s.heard) Txt("Listening…", Type.BODY, t.soft, pixel = pixel)
            if (!s.heard) Txt(if (s.held) "let go when you’re done" else "tap me to finish", Type.TINY, t.faint)
            else Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (p in s.past) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Glyph("check", 13.dp, t.moss); Txt(p, Type.NOTE, t.soft, lines = 1) }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { if (s.doing.isNotBlank()) Txt(s.doing, Type.NOTE, if (t.dark) t.moss else t.moss, Modifier.weight(1f, fill = false), lines = 2, weight = androidx.compose.ui.text.font.FontWeight.SemiBold); Dots() }
                if (s.next.isNotBlank()) Txt("then ${s.next}", Type.TINY, t.faint, lines = 2)
            }
        }
        if (stop != null) Box(Modifier.press(if (s.heard) "Stop" else "Forget that", give = 0.84f, onTap = stop).size(30.dp).drawBehind { drawCircle(t.sunk) }, Alignment.Center) { Glyph("cross", 13.dp, t.soft) }
    }
}
@Composable private fun Heard(s: Speech.Thought, pixel: Boolean) {
    val t = LocalTones.current; val f = LocalFaces.current; val words = s.words; val sure = s.loose.coerceIn(0, words.length); val count = words.count { it == ' ' }
    // The newest word fades in instead of jumping.
    val fresh = remember { Animatable(1f) }; LaunchedEffect(count) { if (!s.heard) { fresh.snapTo(0f); fresh.animateTo(1f, tween(180)) } }
    val last = words.trimEnd().lastIndexOf(' ') + 1; val light = t.soft.copy(alpha = 0.78f)
    val text = androidx.compose.ui.text.buildAnnotatedString {
        append("“$words" + if (s.heard) "”" else "")
        if (!s.heard) { if (sure < words.length) addStyle(androidx.compose.ui.text.SpanStyle(color = light), 1 + sure, 1 + words.length); if (fresh.value < 1f && last < words.length) addStyle(androidx.compose.ui.text.SpanStyle(color = light.copy(alpha = light.alpha * fresh.value)), 1 + last, 1 + words.length) }
    }
    androidx.compose.foundation.text.BasicText(text, style = TextStyle(color = t.ink, fontFamily = if (pixel) f.pixel else f.app, fontSize = if (pixel) 21.sp else 16.sp, lineHeight = if (pixel) 23.sp else 21.sp, fontWeight = if (pixel) androidx.compose.ui.text.font.FontWeight.Normal else androidx.compose.ui.text.font.FontWeight.Medium), maxLines = 7, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/** A cloud: a soft body with a row of puffs all around it, each a little different from the next. */
private fun puffs(size: Size, deep: Float): Path {
    val w = size.width; val h = size.height; if (w < deep * 4 || h < deep * 4) return smooth(Size(maxOf(w, 0f), maxOf(h, 0f)), deep)
    var all = Path().apply { addPath(smooth(Size(w - deep * 2, h - deep * 2), min(w, h) * 0.3f), Offset(deep, deep)) }
    fun puff(x: Float, y: Float, r: Float) { val o = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(x, y), r)) }; all = Path().also { it.op(all, o, PathOperation.Union) } }
    // Bigger clouds have more puffs, not bigger ones.
    val across = maxOf(3, (w / (deep * 4.1f)).roundToInt()); val stepX = (w - deep * 2.4f) / across; val down = maxOf(1, ((h - deep * 2) / (deep * 3.6f)).roundToInt()); val stepY = (h - deep * 2) / down
    for (i in 0 until across) { val a = 0.94f + 0.12f * dolls.core.hash(i, 3); val b = 0.94f + 0.12f * dolls.core.hash(i, 8); val r = stepX * 0.60f; val x = deep * 1.2f + stepX * (i + 0.5f); val edge = if (i == 0 || i == across - 1) deep * 0.45f else 0f; puff(x, edge + r * a, r * a); puff(x, h - edge - r * b, r * b) }
    for (i in 0 until down) { val r = stepY * 0.58f; val y = deep + stepY * (i + 0.5f); puff(r.coerceAtMost(w / 2), y, r); puff(w - r.coerceAtMost(w / 2), y, r) }
    return all
}
@Composable private fun Careful(s: Speech.Careful, pixel: Boolean) {
    val t = LocalTones.current; val left = remember(s) { Animatable(1f) }; LaunchedEffect(s) { left.animateTo(0f, tween((s.seconds * 1000).toInt(), easing = LinearEasing)) }
    Column(Modifier.widthIn(max = 250.dp), Arrangement.spacedBy(3.dp)) {
        Txt(s.text, Type.HEAD, pixel = pixel); if (s.detail.isNotBlank()) Txt(s.detail, Type.BODY, t.soft, lines = 5)
        Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.press("Cancel", onTap = s.stop).drawBehind { drawPath(smooth(size, 17.dp.toPx()), t.sunk) }.padding(horizontal = 14.dp, vertical = 8.dp)) { Txt("Cancel", Type.NOTE) }
            Row(Modifier.press("Go", onTap = s.go).filled(t.moss, 17.dp).padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                Canvas(Modifier.size(15.dp)) { val w = 2.4.dp.toPx(); drawArc(t.mossInk.copy(alpha = 0.3f), 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w)); drawArc(t.mossInk, -90f, 360f * left.value, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w)) }; Txt("Go", Type.NOTE, t.mossInk)
            }
        }
    }
}

@Composable private fun Waves(level: Float) {
    val t = LocalTones.current; val l by animateFloatAsState(level, spring(0.6f, 500f)); var clock by remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { while (true) withFrameNanos { clock = (it / 1e9).rem(1000.0).toFloat() } }
    Canvas(Modifier.size(26.dp, 24.dp)) { val n = 5; val w = size.width / (n * 2 - 1); for (i in 0 until n) { val k = 0.22f + (0.12f + l * 0.85f) * (0.55f + 0.45f * sin(clock * 9f + i * 1.3f)); val h = size.height * k.coerceIn(0.14f, 1f); drawRect(if (i % 2 == 0) t.moss else t.sun, Offset(i * w * 2, (size.height - h) / 2), Size(w, h)) } }
}
@Composable private fun Dots() {
    val t = LocalTones.current; var clock by remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { while (true) withFrameNanos { clock = (it / 1e9).rem(1000.0).toFloat() } }
    Canvas(Modifier.size(24.dp, 14.dp)) { val d = 5.dp.toPx(); for (i in 0..2) { val u = sin(clock * 7f - i * 0.9f).coerceAtLeast(0f); drawRect(if (i == 1) t.sun else t.moss, Offset(i * d * 1.55f, size.height * 0.62f - u * 5.dp.toPx()), Size(d, d)) } }
}

/**
 * A line of dialogue performed letter by letter: words pop, wobble, shiver or whisper the way the line asks.
 * The box has its final size from the start, so nothing jumps while the letters arrive.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun Script(line: String, pixel: Boolean, wide: androidx.compose.ui.unit.Dp, murmur: (Float) -> Unit = {}) {
    // Narrow screens, such as the outer one of a foldable, get shorter lines.
    BoxWithConstraints { Written(line, pixel, minOf(wide, maxWidth), murmur) }
}

@Composable
private fun Written(line: String, pixel: Boolean, wide: androidx.compose.ui.unit.Dp, murmur: (Float) -> Unit) {
    val t = LocalTones.current; val f = LocalFaces.current; val m = rememberTextMeasurer(); val d = LocalDensity.current
    val bits = remember(line) { Marks.read(line.trim()) }; val text = remember(bits) { bits.joinToString("") { it.text } }
    val style = TextStyle(color = t.ink, fontFamily = if (pixel) f.pixel else f.app, fontSize = if (pixel) 21.sp else 16.sp, lineHeight = if (pixel) 23.sp else 21.sp, letterSpacing = if (pixel) 0.01.em else 0.em)
    val box: TextLayoutResult = remember(text, style, d) { m.measure(AnnotatedString(text), style, constraints = Constraints(maxWidth = with(d) { wide.roundToPx() })) }
    // One unit per letter; scripts whose letters join up move as whole words instead.
    val units = remember(bits) { units(bits) }; val drawn = remember(units, style, d) { units.map { m.measure(AnnotatedString(it.text), if (it.move == Move.WHISPER) style.copy(color = t.soft) else if (it.move == Move.POP) style.copy(color = if (t.dark) t.sun else t.persimmon) else style) } }
    var clock by remember(line) { mutableFloatStateOf(0f) }
    LaunchedEffect(line) { val begin = withFrameNanos { it }; while (true) withFrameNanos { n -> clock = (n - begin) / 1e9f; val u = units.lastOrNull { it.at <= clock }; murmur(if (u != null && clock < units.last().at + 0.05f && u.text.isNotBlank()) (0.35f + 0.4f * abs(sin(clock * 17f))) else 0f) } }
    Canvas(with(d) { Modifier.size(box.size.width.toDp(), box.size.height.toDp()) }) {
        val c = clock
        for ((i, u) in units.withIndex()) {
            val age = c - u.at; if (age <= 0f || u.text.isBlank()) continue
            val at = box.getBoundingBox(u.from.coerceAtMost(maxOf(0, text.length - 1))); val g = drawn[i]; var k = (age / 0.16f).coerceAtMost(1f); var x = at.left; var y = at.top; var turn = 0f; var alpha = k
            when (u.move) {
                Move.POP -> { val p = (age / 0.34f).coerceAtMost(1f); k = 1f + sin(p * PI).toFloat() * 0.42f * (1 - p * 0.4f); y -= sin(p * PI).toFloat() * 4.dp.toPx() }
                Move.WAVE -> { y += sin(c * 5.2f - u.from * 0.55f) * 2.1.dp.toPx() }
                Move.SHAKE -> { val z = (c * 26f).toInt(); x += (((z * 7 + u.from * 13) % 5) - 2) * 0.42.dp.toPx(); y += (((z * 11 + u.from * 5) % 5) - 2) * 0.42.dp.toPx() }
                Move.WHISPER -> { k = 0.94f; alpha *= 0.85f }
                Move.PLAIN -> { y += (1 - k) * 5.dp.toPx(); k = 0.7f + 0.3f * k }
            }
            val px = x + g.size.width / 2f; val py = y + g.size.height * 0.6f
            withTransform({ if (k != 1f) scale(k, k, Offset(px, py)); if (turn != 0f) rotate(turn, Offset(px, py)) }) { drawText(g, topLeft = Offset(x, y), alpha = alpha.coerceIn(0f, 1f)) }
        }
    }
}

private class Glyf(val text: String, val from: Int, val move: Move, val at: Float)
private fun units(bits: List<dolls.talk.Bit>): List<Glyf> {
    val out = ArrayList<Glyf>(); var clock = 0.10f; var at = 0; val joined = bits.any { b -> b.text.any { it.code in 0x0590..0x1FFF } }
    for (b in bits) {
        if (b.beat) clock += 0.32f; val step = when (b.move) { Move.POP -> 0.046f; Move.WHISPER -> 0.042f; else -> 0.030f }
        var i = 0
        while (i < b.text.length) {
            var e = i + 1; if (joined) { while (e < b.text.length && b.text[e] != ' ' && b.text[i] != ' ') e++ } else { while (e < b.text.length && (Character.isLowSurrogate(b.text[e]) || b.text[e].code == 0xFE0F || b.text[e].code == 0x200D || b.text[e - 1].code == 0x200D)) e++ }
            val s = b.text.substring(i, e); out += Glyf(s, at + i, b.move, clock); clock += step * (e - i).coerceAtMost(4) + (if (s == "." || s == "!" || s == "?" || s == "…") 0.16f else if (s == ",") 0.08f else 0f); i = e
        }
        at += b.text.length
    }
    return out
}

class MenuItem(val icon: String, val label: String, val on: Boolean = false, val go: () -> Unit)

/** The quick menu above a doll. [live] = the phone itself blurs what is behind the window. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickMenu(title: String, hint: String, items: List<MenuItem>, dark: Boolean, live: Boolean, leaving: Boolean, close: () -> Unit) {
    val t = remember(dark) { Tones(if (dark) 1f else 0f) }; val open = remember { Animatable(0f) }; LaunchedEffect(leaving) { if (leaving) open.animateTo(0f, tween(140)) else open.animateTo(1f, spring(0.62f, 380f)) }
    CompositionLocalProvider(LocalTones provides t) {
        Column(Modifier.graphicsLayer { val k = 0.8f + 0.2f * open.value; scaleX = k; scaleY = k; alpha = open.value.coerceIn(0f, 1f) }.width(292.dp).drawWithCache {
            val p = smooth(size, 30.dp.toPx()); val e = smooth(size, 30.dp.toPx(), 0.6.dp.toPx()); val rim = Brush.linearGradient(listOf(t.rim, t.rim.copy(alpha = 0.1f), t.rim.copy(alpha = t.rim.alpha * 0.6f)), Offset.Zero, Offset(size.width, size.height))
            val milk = if (dark) Color(0xFF17343B).copy(alpha = if (live) 0.62f else 0.96f) else Color(0xFFFAFBF3).copy(alpha = if (live) 0.60f else 0.96f)
            onDrawBehind { drawPath(p, milk); drawPath(p, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.08f else 0.4f), Color.Transparent))); drawPath(e, rim, style = Stroke(1.2.dp.toPx())) }
        }.padding(horizontal = 11.dp, vertical = 16.dp), Arrangement.spacedBy(13.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(title, Type.HEAD, lines = 1); Txt(hint, Type.NOTE, t.soft, lines = 1) }
            for ((r, row) in items.chunked(4).withIndex()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
                for ((c, i) in row.withIndex()) {
                    val pop = remember { Animatable(0f) }; LaunchedEffect(Unit) { kotlinx.coroutines.delay(30L + (r * 4 + c) * 26L); pop.animateTo(1f, spring(0.5f, 460f)) }
                    Column(Modifier.weight(1f).graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }.press(i.label, give = 0.9f) { close(); i.go() }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.size(52.dp).then(if (i.on) Modifier.filled(t.moss, 26.dp) else Modifier.drawBehind { drawPath(smooth(size, 26.dp.toPx()), if (dark) Color(0x2EFFFFFF) else Color(0x99FFFFFF)); drawPath(smooth(size, 26.dp.toPx(), 0.5.dp.toPx()), Brush.verticalGradient(listOf(t.rim, Color.Transparent)), style = Stroke(1.dp.toPx())) }), Alignment.Center) { Glyph(i.icon, 24.dp, if (i.on) t.mossInk else t.ink) }
                        Txt(i.label, Type.TINY, t.soft, align = TextAlign.Center, lines = 2)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
