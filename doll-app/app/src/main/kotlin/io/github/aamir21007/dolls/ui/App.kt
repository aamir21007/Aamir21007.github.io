package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dolls.core.lerp
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.platform.OnBack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Room kept free for the status bar and the navigation bar. */
class Edges(val top: Dp, val bottom: Dp)
val LocalEdges = staticCompositionLocalOf { Edges(0.dp, 0.dp) }
val LocalScenery = staticCompositionLocalOf<Scenery> { error("no scenery") }
val LocalStore = staticCompositionLocalOf<Store> { error("no store") }
/** The time of day as a fraction of hours. */
val LocalHour = compositionLocalOf { 12f }

/** Where the app is: one of four places, and possibly something open on top. */
class Way {
    val page = Animatable(0f)
    var tab by mutableIntStateOf(0); private set
    /** Doll being dressed. */
    var dressing by mutableStateOf<String?>(null)
    var naming by mutableStateOf(false)
    /** Drawer of the dressing room to open first. */
    var rack: String? = null
    /** Doll on the tree stump. */
    var star by mutableStateOf("pom")
    var sheet by mutableStateOf<(@Composable () -> Unit)?>(null)

    /** Top edge of the panel on every page, in pixels: that is what the dolls stand on. */
    val stage = mutableStateListOf(0f, 0f, 0f, 0f)
    /** The same for a panel lying on top of the page. */
    var over by mutableFloatStateOf(0f)
    val scrolls = Array<() -> Float>(4) { { 0f } }
    /** How far the scenery is pushed up by scrolling. */
    fun slide(): Float { val p = page.value; var s = 0f; for (i in 2..3) { val k = 1f - abs(p - i); if (k > 0f) s -= k * scrolls[i]() }; return s }

    suspend fun go(i: Int) { tab = i; page.animateTo(i.toFloat(), spring(0.86f, 190f)) }
    fun at(i: Int) { tab = i }
    fun follow(route: String, launch: (suspend () -> Unit) -> Unit) { when { route.startsWith("dress/") -> { star = route.substringAfter('/'); dressing = star; launch { go(1) } }; route == "settings" || route.startsWith("allow") -> launch { go(3) }; route == "name" -> { naming = true; launch { go(3) } }; route == "tricks" -> launch { go(2) }; route == "dolls" -> launch { go(1) }; route == "home" -> launch { go(0) } } }
}
val LocalWay = staticCompositionLocalOf<Way> { error("no way") }

private val TABS = listOf("home" to "Home", "doll" to "Dolls", "star" to "Tricks", "gear" to "Settings")

@Composable
fun Everything(store: Store, outside: Outside, edges: Edges, systemDark: Boolean, feel: (Float) -> Unit, route: String? = null, routed: () -> Unit = {}, clock: () -> Float = { LocalTime.now().let { it.hour + it.minute / 60f } }, live: Boolean = true, seed: Long = System.nanoTime(), way: Way = remember { Way().also { it.star = store.lead } }) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val d = LocalDensity.current; val wide = with(d) { maxWidth.toPx() }; val high = with(d) { maxHeight.toPx() }
    val unit = (d.density * 1.8f).roundToInt().coerceAtLeast(2)
    val scenery = remember(wide, high) { Scenery(store, (wide / unit).roundToInt().coerceIn(120, 420), (high / unit).roundToInt().coerceIn(160, 900), outside, seed) }
    var hour by remember { mutableFloatStateOf(clock()) }; LaunchedEffect(Unit) { while (true) { delay(20_000); hour = clock() } }
    val dark = store.dark(systemDark, hour); val night by animateFloatAsState(if (dark) 1f else 0f, tween(1100)); val tones = remember(night) { Tones(night) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(route) { if (route != null) { if (store.welcomed) { way.sheet = null; way.naming = false; way.dressing = null; way.follow(route) { scope.launch { it() } } }; if (route == "allow/mic") outside.ask(Need.MIC); routed() } }
    SideEffect { scenery.night = night; scenery.hour = if (dark) 23f else hour.coerceIn(7.4f, 17.4f); scenery.mayTalk = way.tab != 3 && !way.naming; scenery.backdrop.slide = way::slide }
    LaunchedEffect(scenery) { scenery.onTell = { id, text -> scope.launch { val b = scenery.bubbles.getOrPut(id) { BubbleState() }; b.dark = store.dark(systemDark, clock()); val s = Speech.Line(text); b.open = true; b.speech = s; tick++; delay(2300L + dolls.talk.Marks.words(text) * 340L); if (b.speech === s) b.speech = null } } }
    LaunchedEffect(dark) { outside.shade(dark) }
    // Dolls that are out stand on the edge of the glass while the app is open, never in front of buttons, and make room for panels.
    val ledge = when {
        !store.welcomed || way.dressing != null || way.naming || way.sheet != null -> null
        way.tab < 2 && way.stage[way.tab] > 0f -> (high - with(d) { edges.bottom.toPx() + 3.dp.toPx() } - way.stage[way.tab]).roundToInt()
        else -> with(d) { 78.dp.roundToPx() }
    }
    LaunchedEffect(ledge, outside.out) { outside.ledge(ledge) }
    // The welcome plays on the tree stump; afterwards everything starts at home.
    var newcomer by remember { mutableStateOf(!store.welcomed) }; LaunchedEffect(store.welcomed) { if (store.welcomed && newcomer) { newcomer = false; way.go(0) } }
    val out = store.out.map { it.id }; LaunchedEffect(scenery, out, store.on, outside.access.overlay) { scenery.seat() }
    Follow(way, scenery, wide, high, with(d) { (edges.top + (if (way.dressing != null || !store.welcomed) 58.dp else 86.dp)).toPx() })
    var before by remember { mutableIntStateOf(0) }
    LaunchedEffect(scenery, way.star) { val i = store.dolls.indexOfFirst { it.id == way.star }; scenery.present(way.star, if (i >= before) 1f else -1f); before = i }

    // Every text is English, so everything also reads from left to right on phones set to Arabic or Urdu.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalStore provides store, LocalOutside provides outside, LocalTones provides tones, LocalBackdrop provides scenery.backdrop, LocalScenery provides scenery, LocalEdges provides edges, LocalHour provides hour, LocalFeel provides { if (store.buzz) feel(it) }, LocalWay provides way) {
        SceneryView(scenery, store, live = live)
        if (!store.welcomed) Welcome() else {
            Pages(way, wide)
            // Leaving the dressing room or the name picker goes back a step, not out of the app.
            OnBack(way.sheet != null || way.dressing != null || way.naming || way.tab != 0) { when { way.sheet != null -> way.sheet = null; way.naming -> way.naming = false; way.dressing != null -> way.dressing = null; else -> scope.launch { way.go(0) } } }
            val hidden = way.dressing != null || way.naming; val down by animateFloatAsState(if (hidden) 1f else 0f, spring(0.9f, 260f))
            TabBar(way, Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = down * 140.dp.toPx(); alpha = (1f - down).coerceIn(0f, 1f) })
            Dressing(way); Naming(way)
        }
        var lastSheet by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }; way.sheet?.let { lastSheet = it }
        Sheet(way.sheet != null, { way.sheet = null }) { lastSheet?.invoke() }
    }
}
/** Lets the scenery notice that a new bubble exists. */
internal var tick by mutableIntStateOf(0)

/** Points the camera so that whoever is on this page stands on the edge of its panel. */
@Composable
private fun Follow(way: Way, s: Scenery, wide: Float, high: Float, header: Float) {
    val head by rememberUpdatedState(header)
    LaunchedEffect(s, wide, high) {
        val b = s.base(wide, high); var first = true
        fun edge(i: Int): Float { val e = if (i == 1 && way.dressing != null && way.over > 0f) way.over else way.stage[i]; return if (e > 0f) e else high * (if (i < 2) 0.58f else 0.30f) }
        fun zoom(i: Int) = if (i == 1) ((edge(1) - head) / (117 * b)).coerceIn(1f, 1.75f) else 1f
        fun row(i: Int) = if (i == 1) { val z = zoom(1) * b; maxOf(edge(1) - 21 * z, head + 92 * z) } else edge(i) - 22 * b
        snapshotFlow { val p = way.page.value.coerceIn(0f, 3f); val a = floor(p).toInt(); val c = (a + 1).coerceAtMost(3); val u = (p - a).let { it * it * (3 - 2 * it) }; Triple(p, lerp(zoom(a), zoom(c), u), lerp(row(a), row(c), u)) }
            .collect { (p, z, r) -> s.place = p; s.close = z; s.row = r / (high / s.seen); if (first && way.stage[p.roundToInt()] > 0f) { first = false; s.settle() } }
    }
}

@Composable
private fun BoxScope.Pages(way: Way, wide: Float) {
    val scope = rememberCoroutineScope(); val busy = way.dressing != null || way.naming; val fade by animateFloatAsState(if (busy) 0f else 1f, spring(1f, 320f))
    Box(Modifier.fillMaxSize().draggable(rememberDraggableState { delta -> scope.launch { way.page.snapTo((way.page.value - delta / wide).coerceIn(-0.08f, 3.08f)) } }, Orientation.Horizontal, enabled = !busy, onDragStopped = { v -> val now = way.page.value; val to = (if (v < -900) floor(now).toInt() + 1 else if (v > 900) kotlin.math.ceil(now).toInt() - 1 else now.roundToInt()).coerceIn(0, 3); way.go(to) })) {
        for (i in 0..3) {
            val near by remember { derivedStateOf { abs(way.page.value - i) < 0.999f } }
            if (near) key(i) { Box(Modifier.fillMaxSize().graphicsLayer { val u = i - way.page.value; translationX = u * wide; alpha = (1f - abs(u) * 1.15f).coerceIn(0f, 1f) * fade.coerceIn(0f, 1f) }) { if (!busy || fade > 0.02f) when (i) { 0 -> Home(); 1 -> Dolls(); 2 -> Tricks(); else -> Settings() } } }
        }
    }
}

/**
 * A page of lists: the title stands in the sky, the dolls on the rim of a tall sheet of glass, and the sheet
 * comes up over all of it while scrolling.
 */
@Composable
fun Page(i: Int, title: String, content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val e = LocalEdges.current; val way = LocalWay.current; val scroll = rememberScrollState(); val d = LocalDensity.current
    val window = maxOf(maxHeight * 0.29f, e.top + 206.dp); val rim = with(d) { window.roundToPx() }
    SideEffect { way.scrolls[i] = { scroll.value.toFloat() }; if (way.stage[i] != rim.toFloat()) way.stage[i] = rim.toFloat() }
    Txt(title, Type.HUGE, modifier = Modifier.offset { IntOffset(0, -scroll.value) }.padding(start = 24.dp, end = 24.dp, top = e.top + 14.dp))
    // A little wider than the screen, so that only its top edge shows.
    Box(Modifier.layoutWider(3.dp, 110.dp).offset { IntOffset(0, (rim - scroll.value).coerceAtLeast(-60.dp.roundToPx())) }.glass(34.dp))
    Column(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent(); val h = size.height; val a = e.top.toPx() * 0.7f; val b = (e.top + 18.dp).toPx(); val c = h - (e.bottom + 82.dp).toPx(); val f = h - (e.bottom + 34.dp).toPx()
        // Lists fade out under the clock and behind the tab bar.
        drawRect(Brush.verticalGradient(0f to Color.Transparent, a / h to Color.Transparent, b / h to Color.Black, c / h to Color.Black, f / h to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }.verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.fillMaxWidth().height(window).dolls())
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 14.dp), Arrangement.spacedBy(20.dp)) { Spacer(Modifier.height(0.dp)); content(); Spacer(Modifier.height(e.bottom + 92.dp)) }
    }
}
/** Lets something stick out on both sides by [by], and at the bottom by [below]. */
private fun Modifier.layoutWider(by: Dp, below: Dp) = this.then(Modifier.fillMaxSize().layoutBy(by, below))
private fun Modifier.layoutBy(by: Dp, below: Dp) = layout { m, c -> val x = by.roundToPx(); val w = c.maxWidth + 2 * x; val h = c.maxHeight + below.roundToPx(); val p = m.measure(c.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h)); layout(c.maxWidth, c.maxHeight) { p.place(-x, 0) } }

/** A titled group of lines on the sheet. */
@Composable fun Section(title: String?, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTones.current
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { if (title != null) Txt(title, Type.HEAD, modifier = Modifier.padding(start = 12.dp)); Column(Modifier.fillMaxWidth().card().padding(horizontal = 16.dp, vertical = 5.dp), content = content); if (note != null) Txt(note, Type.NOTE, t.soft, Modifier.padding(horizontal = 12.dp)) }
}

@Composable
private fun TabBar(way: Way, modifier: Modifier) {
    val t = LocalTones.current; val scope = rememberCoroutineScope(); val e = LocalEdges.current
    Box(modifier.padding(start = 18.dp, end = 18.dp, bottom = e.bottom + 12.dp).widthIn(max = 420.dp).fillMaxWidth().height(66.dp).glass(33.dp, high = true)) {
        Box(Modifier.fillMaxSize().drawBehind {
            // The bead under the current place stretches while it is on its way, like a drop of water.
            val p = 5.dp.toPx(); val w = (size.width - p * 2) / 4; val at = way.page.value; val away = abs(at - at.roundToInt()); val ww = w * (1f + 0.42f * away * 2 * (1f - away * 0.5f)); val hh = (size.height - p * 2) * (1f - 0.14f * away * 2)
            val s = smooth(Size(ww, hh), hh / 2)
            withTransform({ translate(p + w * at + (w - ww) / 2, (size.height - hh) / 2) }) { drawPath(s, if (t.dark) Color(0x30E9FFF4) else Color(0x9CFFFFFF)); drawPath(s, Brush.verticalGradient(listOf(t.rim, t.rim.copy(alpha = 0.08f), t.rim.copy(alpha = 0.3f)), endY = hh), style = Stroke(1.dp.toPx())) }
        })
        Row(Modifier.fillMaxSize().padding(5.dp)) {
            for ((i, tab) in TABS.withIndex()) Column(Modifier.weight(1f).fillMaxHeight().press(tab.second, give = 0.9f) { scope.launch { way.go(i) } }, Arrangement.Center, Alignment.CenterHorizontally) {
                val on = (1f - abs(way.page.value - i)).coerceIn(0f, 1f); val ink = androidx.compose.ui.graphics.lerp(t.soft, t.ink, on)
                Glyph(tab.first, 24.dp, ink, androidx.compose.ui.graphics.lerp(ink.copy(alpha = 0.16f), t.moss.copy(alpha = 0.85f), on), Modifier.graphicsLayer { translationY = -1.5f * on * density }); Spacer(Modifier.height(3.dp)); Txt(tab.second, Type.TINY, ink)
            }
        }
    }
}

/** Slides up from below, follows the finger down, and closes when let go low enough. */
@Composable
fun BoxScope.Sheet(open: Boolean, close: () -> Unit, content: @Composable () -> Unit) {
    val at = remember { Animatable(1f) }; val scope = rememberCoroutineScope(); val e = LocalEdges.current; val t = LocalTones.current; var tall by remember { mutableFloatStateOf(1000f) }
    LaunchedEffect(open) { at.animateTo(if (open) 0f else 1f, spring(0.84f, 300f)) }
    val shown by remember { derivedStateOf { at.value < 0.995f } }; if (!open && !shown) return
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF0A1E22).copy(alpha = 0.42f * (1f - at.value.coerceIn(0f, 1f)))) }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); if (ev.changes.any { !it.pressed && it.previousPressed && !it.isConsumed }) close(); ev.changes.forEach { it.consume() } } } })
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().imePadding().padding(horizontal = 8.dp).padding(bottom = e.bottom.coerceAtLeast(8.dp)).onSizeChanged { tall = it.height.toFloat() }.graphicsLayer { translationY = at.value * (tall + 60f) }.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { if (!it.pressed) it.consume() } } }.glass(34.dp, high = true)
        .draggable(rememberDraggableState { dy -> scope.launch { at.snapTo((at.value + dy / tall).coerceAtLeast(-0.03f)) } }, Orientation.Vertical, onDragStopped = { v -> if (at.value > 0.28f || v > 1400) close() else at.animateTo(0f, spring(0.7f, 380f)) }).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 9.dp, bottom = 12.dp).size(38.dp, 5.dp).drawBehind { drawPath(smooth(size, 3.dp.toPx()), t.faint.copy(alpha = 0.55f)) })
        content(); Spacer(Modifier.height(20.dp))
    }
}
