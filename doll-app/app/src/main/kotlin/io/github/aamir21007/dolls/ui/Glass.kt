package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.aamir21007.dolls.platform.Film
import io.github.aamir21007.dolls.platform.Lens
import io.github.aamir21007.dolls.platform.Mirror
import io.github.aamir21007.dolls.platform.Sight
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/** What lies behind the glass: the landscape, once sharp and once softly blurred. */
class Backdrop {
    var sharp: ImageBitmap? = null
    var soft: ImageBitmap? = null
    /** Changes with every new picture, so glass knows when to redraw. */
    var frame by mutableIntStateOf(0)
    /** Where the sharp picture lies on screen: size of one of its pixels, and its corner. */
    var scale = 5f; var x = 0f; var y = 0f
    /** How far a scrolled page has pushed the picture up. Read while drawing, so it never lags behind the finger. */
    var slide: () -> Float = { 0f }
    /** What the ground looks like below the end of the picture. */
    var under = Color(0xFF7DB06A)
    /** Both pictures for the graphics chip, where it can bend them; and how many times smaller the soft one is. */
    var film: Film? = null; var fold = 3f
}
val LocalBackdrop = staticCompositionLocalOf { Backdrop() }

/** Draws the landscape behind a pane, squeezed together by [bend] dots on every side. */
private fun DrawScope.behind(b: Backdrop, img: ImageBitmap, at: Offset, bend: Float, strong: Float = 1f) {
    val s = b.sharp ?: return; val w = s.width * b.scale; val h = s.height * b.scale; val c = Offset(size.width / 2, size.height / 2)
    withTransform({ if (bend != 0f) scale((1f - 2 * bend / size.width).coerceAtLeast(0.3f), (1f - 2 * bend / size.height).coerceAtLeast(0.3f), c); translate(b.x - at.x, b.y + b.slide() - at.y) }) { drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset.Zero, IntSize(w.toInt(), h.toInt()), alpha = strong, filterQuality = FilterQuality.Low) }
}

/**
 * A piece of polished glass. The middle is soft and a little milky, so that text on it stays readable; the rim is
 * clear, bends what lies behind it and catches the light. That is what makes it read as a thick piece of glass and not
 * as a pale rectangle.
 */
fun Modifier.glass(radius: Dp = 28.dp, high: Boolean = false, tint: Color = Color.Unspecified, shadow: Boolean = true, lit: Float = 0f, /** What else lies behind it, apart from the landscape. */ through: Mirror? = null, haze: Dp = 6.5.dp): Modifier = composed {
    val b = LocalBackdrop.current; val t = LocalTones.current; var seat by remember { mutableStateOf(Offset.Zero) }; val self = remember { arrayOfNulls<LayoutCoordinates>(1) }; val lens = remember { Lens.grind() }; val sight = remember(through) { if (through == null) null else Sight.grind() }
    onGloballyPositioned { self[0] = it; seat = it.positionInRoot() }.drawWithCache {
        val r = radius.toPx(); val shape = smooth(size, r); val milk = if (tint != Color.Unspecified) tint else if (high) t.glassHigh else t.glass
        val corner = Corner(size, r); val lip = min(17.dp.toPx(), corner.reach * 0.86f); val bend = lip * 1.35f
        val depth = (min(size.width, size.height) / 90.dp.toPx()).coerceIn(0.42f, 1f); val rings = if (shadow) List(7) { i -> val g = (i * i * 0.35f + i + 1) * 1.7.dp.toPx() * depth; smooth(Size(size.width + g * 2, size.height + g * 2), r + g) to g } else emptyList()
        lens?.apply { set("size", size.width, size.height); set("corner", corner.reach, corner.power); set("rim", lip, bend, 1.dp.toPx()); set("dark", t.night); set("milk", milk.red, milk.green, milk.blue, milk.alpha) }
        sight?.apply { set("size", size.width, size.height); set("corner", corner.reach, corner.power); set("rim", lip, bend, 1.dp.toPx()); set("dark", t.night); set("milk", milk.red, milk.green, milk.blue, milk.alpha); set("lit", lit); polish(haze.toPx()) }
        // For older phones: a few rings, each bending the picture more than the one before.
        val steps = 5; val inner = if (lens != null) emptyList() else List(steps) { i -> smooth(size, r, lip * (1f - i / steps.toFloat())) to bend * ((i + 1f) / steps).let { it * it } }
        val line = 1.2.dp.toPx(); val edge = smooth(size, r, line / 2); val rim = Brush.linearGradient(0f to t.rim, 0.30f to t.rim.copy(alpha = t.rim.alpha * 0.34f), 0.62f to t.rim.copy(alpha = t.rim.alpha * 0.14f), 1f to t.rim.copy(alpha = t.rim.alpha * 0.72f), start = Offset.Zero, end = Offset(size.width, size.height))
        val sheen = Brush.verticalGradient(0f to Color.White.copy(alpha = if (t.dark) 0.08f else 0.24f), 0.45f to Color.Transparent, 1f to Color.White.copy(alpha = if (t.dark) 0.02f else 0.08f))
        onDrawBehind {
            // Something that slides in is not told about every step, so ask for the place itself.
            b.frame; val at = seat.let { s -> self[0]?.takeIf { it.isAttached }?.positionInRoot() ?: s }
            if (shadow) clipPath(shape, ClipOp.Difference) { val low = 6.dp.toPx() * depth; for ((p, g) in rings) withTransform({ translate(-g, -g + low) }) { drawPath(p, t.shade.copy(alpha = t.shade.alpha * 0.15f * depth)) } }
            val film = b.film; val soft = b.soft; val sharp = b.sharp
            if (sight != null && through != null && sharp != null) { clipPath(shape) { sight.look(this, through, at) { drawRect(b.under); behind(b, sharp, at, 0f) } }; return@onDrawBehind }
            if (lens != null && film != null && sharp != null) {
                lens.set("org", b.x - at.x, b.y + b.slide() - at.y); lens.set("scale", b.scale); lens.set("fold", b.fold); lens.set("dots", sharp.width.toFloat(), sharp.height.toFloat()); lens.set("lit", lit); lens.set("under", b.under.red, b.under.green, b.under.blue, 1f)
                drawPath(shape, lens.brush(film)); return@onDrawBehind
            }
            clipPath(shape) {
                if (soft != null) {
                    drawRect(b.under); behind(b, soft, at, 0f); drawRect(milk)
                    if (sharp != null) for ((i, x) in inner.withIndex()) clipPath(x.first, ClipOp.Difference) { behind(b, sharp, at, x.second, 0.22f + 0.78f * i / (steps - 1)); drawRect(milk.copy(alpha = milk.alpha * 0.26f)) }
                } else { drawRect(if (t.dark) Color(0xFF1B3A42) else Color(0xFFDDEBE3)); drawRect(milk) }
                drawRect(sheen); if (lit > 0f) drawRect(Color.White.copy(alpha = lit * (if (t.dark) 0.12f else 0.35f)))
            }
            drawPath(edge, rim, style = Stroke(line))
        }
    }
}

/** A lighter pane lying on a sheet of glass. */
fun Modifier.card(radius: Dp = 24.dp): Modifier = composed {
    val t = LocalTones.current
    drawWithCache {
        val p = smooth(size, radius.toPx()); val e = smooth(size, radius.toPx(), 0.5.dp.toPx()); val fill = if (t.dark) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.50f)
        val rim = Brush.linearGradient(0f to t.rim.copy(alpha = t.rim.alpha * (if (t.dark) 0.50f else 1f)), 0.4f to t.rim.copy(alpha = t.rim.alpha * 0.16f), 1f to t.rim.copy(alpha = t.rim.alpha * (if (t.dark) 0.20f else 0.55f)), start = Offset.Zero, end = Offset(size.width, size.height))
        onDrawBehind { drawPath(p, fill); drawPath(e, rim, style = Stroke(1.dp.toPx())) }
    }
}

/** A drop of clear glass to press: light collects at its lower edge and shines on the upper one. [k] fills it with colour. */
fun Modifier.pill(radius: Dp, k: Float, colour: Color = Color.Unspecified): Modifier = composed {
    val t = LocalTones.current; val full = if (colour != Color.Unspecified) colour else t.moss; val on = k.coerceIn(0f, 1f)
    drawWithCache {
        val r = radius.toPx(); val p = smooth(size, r); val line = 1.1.dp.toPx(); val e = smooth(size, r, line / 2); val low = 1.6.dp.toPx()
        val clear = if (t.dark) Color(0x1AFFFFFF) else Color(0x5CFFFFFF)
        val body = Brush.verticalGradient(0f to lerp(clear, lerp(full, Color.White, 0.16f), on), 0.55f to lerp(clear.copy(alpha = clear.alpha * 0.55f), full, on), 1f to lerp(clear.copy(alpha = clear.alpha * 1.25f), lerp(full, Color.White, 0.10f), on))
        val shine = if (t.dark) 0.34f else 0.95f; val rim = Brush.linearGradient(0f to Color.White.copy(alpha = shine), 0.35f to Color.White.copy(alpha = shine * 0.22f), 0.7f to Color.White.copy(alpha = shine * 0.10f), 1f to Color.White.copy(alpha = shine * 0.60f), start = Offset.Zero, end = Offset(size.width, size.height))
        onDrawBehind {
            clipPath(p, ClipOp.Difference) { withTransform({ translate(0f, low) }) { drawPath(p, t.shade.copy(alpha = t.shade.alpha * 0.55f)) } }
            drawPath(p, body); drawPath(e, rim, style = Stroke(line))
        }
    }
}

/** Lets a row that scrolls sideways fade out at both ends instead of being cut. */
fun Modifier.fadeSides(edge: Dp = 18.dp): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent(); val k = edge.toPx() / size.width
    drawRect(Brush.horizontalGradient(0f to Color.Transparent, k to Color.Black, 1f - k to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Lets a list fade out where there is more of it. */
fun Modifier.fadeEnd(s: ScrollState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); val k = 18.dp.toPx() / size.height; if (s.maxValue == 0 || size.height <= 0f) return@drawWithContent
    drawRect(Brush.verticalGradient(0f to (if (s.value > 0) Color.Transparent else Color.Black), k to Color.Black, 1f - k to Color.Black, 1f to (if (s.value < s.maxValue) Color.Transparent else Color.Black)), blendMode = BlendMode.DstIn)
}
/** A list of any length in a space of at most [max]. */
fun Modifier.scrolls(max: Dp): Modifier = composed { val s = rememberScrollState(); heightIn(max = max).fadeEnd(s).verticalScroll(s) }

/** Taps with weight: the thing gives way a little and springs back. */
fun Modifier.press(label: String? = null, enabled: Boolean = true, give: Float = 0.955f, onPress: (Boolean) -> Unit = {}, onTap: () -> Unit): Modifier = composed {
    val s = remember { Animatable(1f) }; val scope = rememberCoroutineScope(); val tap by rememberUpdatedState(onTap); val feel = LocalFeel.current
    graphicsLayer { scaleX = s.value; scaleY = s.value }.semantics { role = Role.Button; if (label != null) contentDescription = label; onClick { tap(); true } }.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(); onPress(true); scope.launch { s.animateTo(give, spring(0.9f, 900f)) }
            val up = waitForUpOrCancellation(); onPress(false); scope.launch { s.animateTo(1f, spring(0.45f, 520f)) }
            if (up != null) { up.consume(); feel(0.3f); tap() }
        }
    }
}
/** Haptics, given by the phone. */
val LocalFeel = staticCompositionLocalOf<(Float) -> Unit> { {} }

@Composable fun Pane(modifier: Modifier = Modifier, radius: Dp = 28.dp, padding: PaddingValues = PaddingValues(18.dp), high: Boolean = false, content: @Composable BoxScope.() -> Unit) = Box(modifier.glass(radius, high).padding(padding), content = content)

enum class Look2 { GLASS, FILLED, QUIET }

@Composable
fun Knob(label: String, modifier: Modifier = Modifier, icon: String? = null, style: Look2 = Look2.GLASS, enabled: Boolean = true, small: Boolean = false, tint: Color = Color.Unspecified, onTap: () -> Unit) {
    val t = LocalTones.current; val fill = if (tint != Color.Unspecified) tint else t.moss; val ink = if (style == Look2.FILLED) t.mossInk else t.ink
    val h = if (small) 38.dp else 50.dp
    val back = when (style) { Look2.GLASS -> Modifier.glass(h / 2, high = true, shadow = false); Look2.FILLED -> Modifier.filled(fill, h / 2); Look2.QUIET -> Modifier.clip(Capsule).drawBehind { drawRect(t.sunk) } }
    Row(modifier.press(label, enabled, onTap = onTap).graphicsLayer { alpha = if (enabled) 1f else 0.45f }.height(h).then(back).padding(horizontal = if (small) 14.dp else 20.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Glyph(icon, if (small) 16.dp else 20.dp, ink); if (label.isNotEmpty()) Spacer(Modifier.width(8.dp)) }
        if (label.isNotEmpty()) Txt(label, if (small) Type.NOTE else Type.BODY, ink, lines = 1, weight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

/** A coloured pill with the same polish as the glass around it. */
fun Modifier.filled(color: Color, radius: Dp): Modifier = drawWithCache {
    val p = smooth(size, radius.toPx()); val line = 1.dp.toPx(); val e = smooth(size, radius.toPx(), line / 2)
    val body = Brush.verticalGradient(listOf(lerp(color, Color.White, 0.14f), color, lerp(color, Color.Black, 0.07f))); val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.16f)))
    onDrawBehind { drawPath(p, body); drawPath(e, rim, style = Stroke(line)) }
}

/** The switch: a bead that stretches while it travels. */
@Composable
fun Toggle(on: Boolean, label: String, modifier: Modifier = Modifier, big: Boolean = false, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val t = LocalTones.current; val k = if (big) 1.32f else 1f; val w = 54.dp * k; val h = 32.dp * k
    val at by animateFloatAsState(if (on) 1f else 0f, spring(0.72f, 380f)); val colour by animateFloatAsState(if (on) 1f else 0f, spring(1f, 500f)); var down by remember { mutableStateOf(false) }; val fat by animateFloatAsState(if (down) 1f else 0f, spring(0.7f, 600f))
    Box(modifier.press(label, enabled, 1f, { down = it }) { onChange(!on) }.semantics { stateDescription = if (on) "On" else "Off" }.size(w, h).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.drawBehind {
        val track = smooth(size, size.height / 2); drawPath(track, lerp(if (t.dark) Color(0x55CFE6DC) else Color(0x3817302C), t.moss, colour.coerceIn(0f, 1f)))
        drawPath(smooth(size, size.height / 2, 0.5.dp.toPx()), Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent, Color.White.copy(alpha = 0.35f))), style = Stroke(1.dp.toPx()))
        val pad = 2.6.dp.toPx() * k; val d = size.height - pad * 2; val move = 1f - abs(at * 2 - 1f).coerceAtMost(1f); val bw = d * (1f + 0.30f * move + 0.22f * fat); val x = pad + (size.width - pad * 2 - bw) * at.coerceIn(-0.05f, 1.05f)
        val bead = smooth(Size(bw, d * (1f - 0.06f * move)), d / 2)
        val low = 1.4.dp.toPx(); withTransform({ translate(x, pad + d * 0.03f * move + low) }) { drawPath(bead, Color(0x33102820)) }
        withTransform({ translate(x, pad + d * 0.03f * move) }) { drawPath(bead, Brush.verticalGradient(listOf(Color.White, Color(0xFFF3F1E8)), endY = d)) }
    })
}

/** A few choices side by side, with a glass bead that flows to the chosen one. */
@Composable
fun <T> Choice(all: List<T>, now: T, label: (T) -> String, modifier: Modifier = Modifier, icon: (T) -> String? = { null }, onPick: (T) -> Unit) {
    val t = LocalTones.current; val i = all.indexOf(now).coerceAtLeast(0); val at by animateFloatAsState(i.toFloat(), spring(0.74f, 420f))
    Box(modifier.height(44.dp).fillMaxWidth().drawBehind {
        drawPath(smooth(size, 22.dp.toPx()), t.sunk); val p = 3.dp.toPx(); val w = (size.width - p * 2) / all.size; val away = abs(at - i).coerceAtMost(1f); val ww = w * (1f + 0.16f * (1f - abs(away * 2 - 1f)))
        val s = smooth(Size(ww, size.height - p * 2), 19.dp.toPx())
        val low = 1.dp.toPx(); withTransform({ translate(p + w * at - (ww - w) / 2, p + low) }) { drawPath(s, Color(0x22102820)) }
        withTransform({ translate(p + w * at - (ww - w) / 2, p) }) { drawPath(s, if (t.dark) Color(0xFF3B646A) else Color(0xF2FFFFFF)); drawPath(s, Brush.verticalGradient(listOf(t.rim, Color.Transparent), endY = size.height), style = Stroke(1.dp.toPx())) }
    }) {
        Row(Modifier.fillMaxWidth().height(44.dp)) { for ((k, c) in all.withIndex()) Row(Modifier.weight(1f).height(44.dp).press(label(c), give = 0.93f) { onPick(c) }, Arrangement.Center, Alignment.CenterVertically) {
            val ink = if (k == i) t.ink else t.soft; icon(c)?.let { Glyph(it, 17.dp, ink); Spacer(Modifier.width(6.dp)) }; Txt(label(c), Type.NOTE, ink, lines = 1, weight = androidx.compose.ui.text.font.FontWeight.SemiBold) } }
    }
}

/** A line in a settings card. */
@Composable
fun Line(title: String, note: String? = null, icon: String? = null, tint: Color = Color.Unspecified, modifier: Modifier = Modifier, onTap: (() -> Unit)? = null, end: @Composable RowScope.() -> Unit = {}) {
    val t = LocalTones.current
    Row(modifier.fillMaxWidth().then(if (onTap != null) Modifier.press(title, give = 0.98f, onTap = onTap) else Modifier).padding(vertical = 11.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        if (icon != null) Badge(icon, if (tint != Color.Unspecified) tint else t.moss)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt(title, Type.BODY); if (note != null) Txt(note, Type.NOTE, t.soft) }
        end()
    }
}
@Composable fun Badge(icon: String, tint: Color, size: Dp = 36.dp) = Box(Modifier.size(size).filled(tint, size * 0.32f), Alignment.Center) { Glyph(icon, size * 0.56f, Color.White, Color.White.copy(alpha = 0.34f)) }
@Composable fun Rule() { val t = LocalTones.current; Box(Modifier.fillMaxWidth().height(1.dp).drawBehind { drawRect(t.line) }) }
