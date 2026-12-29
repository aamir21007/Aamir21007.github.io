package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.aamir21007.dolls.core.Speech
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the little flight bar of Skydive Mode shows. */
class BarState {
    var dark by mutableStateOf(false)
    /** The ears are open. */
    var ears by mutableStateOf(true)
    /** This phone can listen all the time. If not, it listens when somebody calls. */
    var always by mutableStateOf(true)
    var level by mutableFloatStateOf(0f)
    /** The words that are being said, and then what is being done about them. */
    var thought by mutableStateOf<Speech.Thought?>(null)
    /** Somebody would rather write. */
    var writing by mutableStateOf(false)
    /** Fades in and out. */
    var open by mutableStateOf(true)
}

/** What can be done with it. */
class BarKeys(val ears: () -> Unit, val write: (Boolean) -> Unit, val say: (String) -> Unit, val stop: () -> Unit, val off: () -> Unit, val move: (Float, Float) -> Unit, val put: () -> Unit)

/**
 * A strip of glass at the edge of the screen while the rockets are on: a little rocket whose flame follows the voice,
 * the words as they are heard, and the buttons for everything that has to be within reach. It can be pushed anywhere.
 */
@Composable
fun FlightBar(s: BarState, keys: BarKeys, gone: () -> Unit = {}) {
    val t = remember(s.dark) { Tones(if (s.dark) 1f else 0f) }; val open = remember { Animatable(0f) }
    LaunchedEffect(s.open) { if (s.open) open.animateTo(1f, spring(0.6f, 420f)) else { open.animateTo(0f, tween(160)); gone() } }
    CompositionLocalProvider(LocalTones provides t) {
        Row(Modifier.graphicsLayer { val k = 0.7f + 0.3f * open.value; scaleX = k; scaleY = k; alpha = open.value.coerceIn(0f, 1f); translationY = (1f - open.value) * -18.dp.toPx() }.padding(7.dp)
            .pointerInput(keys) { detectDragGestures(onDragEnd = keys.put, onDragCancel = keys.put) { c, d -> c.consume(); keys.move(d.x, d.y) } }
            .growing(Modifier.strip(s.dark)).height(IntrinsicSize.Min).heightIn(min = 46.dp).padding(start = 7.dp, end = 5.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            Flame(s)
            if (s.writing) Writing(keys, Modifier.weight(1f, fill = false)) else {
                val x = s.thought
                if (x != null && (x.words.isNotBlank() || x.doing.isNotBlank())) Words(x, Modifier.weight(1f, fill = false)) else if (!s.ears) Txt("Ears closed", Type.NOTE, t.soft, Modifier.padding(horizontal = 4.dp), lines = 1) else if (!s.always) Txt("Call me", Type.NOTE, t.soft, Modifier.padding(horizontal = 4.dp), lines = 1)
                if (x != null && x.heard) Key("Stop", "stop", t.berry, filled = true, go = keys.stop)
                else { val words = x != null && x.words.isNotBlank(); Key(if (s.ears) "Close the ears" else "Open the ears", if (s.ears) "mic" else "micoff", if (s.ears) t.ink else t.berry, go = keys.ears); if (!words) Key("Write", "keys", t.ink) { keys.write(true) }; if (x == null) Key("End Skydive Mode", "power", t.soft, go = keys.off) }
            }
        }
    }
}

/**
 * Grows and shrinks smoothly out of its middle, dressed in [skin]. The window around it cannot do that: one that gets
 * another size with every picture tears the strip apart. So it takes the larger size at once, and the smaller one at the end.
 */
@Composable
private fun Modifier.growing(skin: Modifier): Modifier {
    val size = remember { Animatable(IntSize.Zero, IntSize.VectorConverter) }; var goal by remember { mutableStateOf(IntSize.Zero) }; val room = remember { intArrayOf(0, 0) }
    LaunchedEffect(goal) { if (size.value == IntSize.Zero) size.snapTo(goal) else if (size.value != goal) size.animateTo(goal, spring(1f, 640f)) }
    return layout { m, c ->
        val p = m.measure(c); if (size.value == goal && !size.isRunning) { room[0] = 0; room[1] = 0 }
        room[0] = maxOf(room[0], goal.width, p.width); room[1] = maxOf(room[1], goal.height, p.height)
        layout(room[0], room[1]) { p.place((room[0] - p.width) / 2, 0) }
    }.then(skin).clip(RoundedCornerShape(24.dp)).layout { m, c ->
        val p = m.measure(c.copy(minWidth = 0, minHeight = 0)); goal = IntSize(p.width, p.height); val now = size.value.takeIf { it != IntSize.Zero } ?: goal
        // Words that were there already stay where they are, and what is new comes to light behind them.
        layout(now.width, now.height) { p.place(maxOf(0, (now.width - p.width) / 2), 0) }
    }
}

/** Glass for a window that floats over somebody else's app: nothing behind it can be bent, so it is thick and milky. */
private fun Modifier.strip(dark: Boolean): Modifier = drawWithCache {
    val r = minOf(size.height / 2, 24.dp.toPx()); val body = smooth(size, r); val edge = smooth(size, r, 0.6.dp.toPx())
    val milk = Brush.verticalGradient(if (dark) listOf(Color(0xF02A4F56), Color(0xF017343B)) else listOf(Color(0xF7FFFFFB), Color(0xF2EFF1E4)))
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) 0.5f else 1f), Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = if (dark) 0.28f else 0.7f)), Offset.Zero, Offset(size.width, size.height)); val drop = 1.dp.toPx()
    onDrawBehind {
        for (i in 1..4) withTransform({ translate(0f, i * drop) }) { drawPath(body, Color(0x12102820)) }
        drawPath(body, milk); drawPath(body, if (dark) Color(0x40BFE3D6) else Color(0x24284A44), style = Stroke(1.dp.toPx())); drawPath(edge, rim, style = Stroke(1.2.dp.toPx()))
    }
}

/** The rocket on the bar. Its flame is as long as the voice is loud; while something is being done it burns by itself. */
@Composable
private fun Flame(s: BarState) {
    val t = LocalTones.current; val busy = s.thought?.heard == true; val goal = if (!s.ears) 0f else if (busy) 0.8f else s.level; val burn by animateFloatAsState(goal, spring(0.6f, 700f)); val time = remember { Animatable(0f) }
    LaunchedEffect(busy) { if (busy) while (true) { time.snapTo(0f); time.animateTo(1f, tween(620, easing = LinearEasing)) } else time.snapTo(0f) }
    Canvas(Modifier.size(34.dp, 38.dp).semantics { contentDescription = if (busy) "Working" else if (s.ears) "Listening" else "Not listening" }) {
        val p = maxOf(1f, floor(size.minDimension / 17f)); val left = floor((size.width - 16 * p) / 2); val shake = if (busy) sin(time.value * 6.2832f) * p * 0.6f else 0f
        val long = (burn.coerceIn(0f, 1f) * 7 + if (busy) sin(time.value * 18.85f) * 0.8f else 0f).roundToInt().coerceIn(0, 8)
        // The longer the flame, the higher the rocket: it takes off when somebody speaks.
        val top = floor((size.height - (12 + long.coerceAtMost(7)) * p) / 2) - shake
        fun dot(x: Int, y: Int, w: Int, h: Int, c: Color) = drawRect(c, Offset(left + x * p, top + y * p), Size(w * p, h * p))
        val red = t.persimmon; val shell = if (t.dark) Color(0xFFF3EFE0) else Color(0xFFFFFFFF); val line = if (t.dark) Color(0xFF0D2328) else Color(0xFF17302C); val glow = Color(0xFFFFC76B)
        // Nose, body, window, fins.
        dot(7, 0, 2, 1, line); dot(6, 1, 4, 1, line); dot(5, 2, 6, 9, line); dot(3, 7, 2, 5, line); dot(11, 7, 2, 5, line); dot(6, 11, 4, 1, line)
        dot(7, 1, 2, 2, red); dot(6, 3, 4, 7, shell); dot(9, 3, 1, 7, Color(0xFFD9D2C0)); dot(7, 4, 2, 2, Color(0xFF5CB8B2)); dot(7, 4, 1, 1, Color(0xFFBFEDE4)); dot(6, 9, 4, 1, red); dot(4, 8, 1, 3, red); dot(11, 8, 1, 3, red)
        if (long > 0) { dot(6, 12, 4, minOf(long, 3), glow); dot(7, 12, 2, minOf(long, 2), Color(0xFFFFF3CF)); if (long > 3) dot(7, 15, 2, long - 3, Color(0xFFFF9B5A)) }
    }
}

/** What was heard, and below it what is happening right now. */
@Composable
private fun Words(x: Speech.Thought, modifier: Modifier) {
    val t = LocalTones.current
    Column(modifier.widthIn(max = 214.dp).padding(start = 3.dp, end = 5.dp), Arrangement.spacedBy(1.dp)) {
        // The newest words are the ones to read, so a long sentence moves up line by line.
        val words = x.words.trim(); val two = with(LocalDensity.current) { (Type.NOTE.high * 2).toDp() }
        if (words.isNotEmpty()) Box(Modifier.heightIn(max = two).clipToBounds(), Alignment.BottomStart) { Txt(words, Type.NOTE, if (x.heard) t.soft else t.ink, Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true), weight = FontWeight.SemiBold) }
        if (x.heard && x.doing.isNotBlank()) Txt(x.doing, Type.NOTE, t.moss, lines = 1, weight = FontWeight.SemiBold)
        if (x.heard && x.next.isNotBlank()) Txt("then ${x.next}", Type.TINY, t.faint, lines = 1)
    }
}

@Composable
private fun Key(label: String, icon: String, color: Color, filled: Boolean = false, size: Dp = 38.dp, go: () -> Unit) {
    val t = LocalTones.current
    Box(Modifier.press(label, give = 0.84f, onTap = go).size(size).then(if (filled) Modifier.filled(color, size / 2) else Modifier.drawBehind { drawPath(smooth(this.size, this.size.height / 2), t.sunk.copy(alpha = t.sunk.alpha * 0.7f)) }), Alignment.Center) { Glyph(icon, 18.dp, if (filled) t.mossInk else color) }
}

/** A line to write in, for places where nobody wants to speak. */
@Composable
private fun Writing(keys: BarKeys, modifier: Modifier) {
    val t = LocalTones.current; val f = LocalFaces.current; var text by remember { mutableStateOf("") }; val focus = remember { FocusRequester() }
    fun send() { val x = text.trim(); keys.write(false); if (x.isNotEmpty()) keys.say(x) }
    LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }
    BasicTextField(text, { text = it }, modifier.width(196.dp).focusRequester(focus).semantics { contentDescription = "Write a command" }.padding(horizontal = 6.dp, vertical = 8.dp), textStyle = TextStyle(color = t.ink, fontFamily = f.app, fontSize = Type.BODY.size, fontWeight = FontWeight.Medium, lineHeight = Type.BODY.high), maxLines = 3, cursorBrush = SolidColor(t.persimmon),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() })) { inner -> Box(contentAlignment = Alignment.CenterStart) { if (text.isEmpty()) Txt("Write it here…", Type.BODY, t.faint, lines = 1); inner() } }
    if (text.isBlank()) Key("Close", "cross", t.soft) { keys.write(false) } else Key("Send", "send", t.moss, filled = true) { send() }
}
