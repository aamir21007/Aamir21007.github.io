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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dolls.core.lerp
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.platform.Mirror
import io.github.aamir21007.dolls.platform.OnBack
import io.github.aamir21007.dolls.platform.mirrored
import io.github.aamir21007.dolls.platform.rememberMirror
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

    /** What is being typed on the first page, and how often somebody asked to write there. */
    var draft by mutableStateOf(TextFieldValue(""))
    var write by mutableIntStateOf(0)

    /** A step over several pages: only its two ends are shown, while the landscape travels all the way. */
    var jump by mutableStateOf<Pair<Int, Int>?>(null); private set
    suspend fun go(i: Int) {
        tab = i; val from = page.value; val near = from.roundToInt(); jump = if (abs(i - from) > 1.01f && abs(from - near) < 0.02f) near to i else null
        try { page.animateTo(i.toFloat(), spring(0.88f, 230f)) } finally { if (tab == i) jump = null }
    }
    fun at(i: Int) { tab = i }
    /** How far page [i] is from the middle of the screen: 0 is here, 1 is one screen to the right. */
    fun far(i: Int): Float { val p = page.value; val (a, b) = jump ?: return i - p; val k = (p - a) / (b - a); val s = if (b > a) 1f else -1f; return when (i) { a -> -k * s; b -> (1f - k) * s; else -> 9f } }

    fun follow(route: String, launch: (suspend () -> Unit) -> Unit) { when { route.startsWith("dress/") -> { star = route.substringAfter('/'); dressing = star; launch { go(1) } }; route == "settings" || route.startsWith("allow") -> launch { go(3) }; route == "name" -> { naming = true; launch { go(3) } }; route == "tricks" -> launch { go(2) }; route == "dolls" -> launch { go(1) }; route == "home" -> launch { go(0) }
        // Words to put right, on the bar of the first page; the town the weather is for.
        route.startsWith("type/") -> { val x = route.substringAfter('/'); draft = TextFieldValue(x, TextRange(x.length)); write++; launch { go(0) } }
        route == "town" -> { sheet = { TownSheet() }; launch { go(3) } }
    } }
}
val LocalWay = staticCompositionLocalOf<Way> { error("no way") }
/** The tab bar lets the page shine through. */
private val LocalClear = staticCompositionLocalOf { false }

private val TABS = listOf("home" to "Home", "doll" to "Dolls", "star" to "Tricks", "gear" to "Settings")

@Composable
fun Everything(store: Store, outside: Outside, edges: Edges, systemDark: Boolean, feel: (Float) -> Unit, route: String? = null, routed: () -> Unit = {}, clock: () -> Float = { LocalTime.now().let { it.hour + it.minute / 60f } }, live: Boolean = true, seed: Long = System.nanoTime(), way: Way = remember { Way().also { it.star = store.lead } }) = BoxWithConstraints(Modifier.fillMaxSize().focusTarget()) {
    // Old phones hand the cursor to the first thing that takes it, which would be the text field, keyboard and all. So the whole
    // app takes it first. Going somewhere else puts the keyboard away.
    val eyes = LocalFocusManager.current; LaunchedEffect(way.tab, way.sheet != null, way.dressing, way.naming) { eyes.clearFocus() }
    val d = LocalDensity.current; val wide = with(d) { maxWidth.toPx() }; val high = with(d) { maxHeight.toPx() }
    val unit = (d.density * 1.8f).roundToInt().coerceAtLeast(2)
    val scenery = remember(wide, high) { Scenery(store, (wide / unit).roundToInt().coerceIn(120, 420), (high / unit).roundToInt().coerceIn(160, 900), outside, seed) }
    var hour by remember { mutableFloatStateOf(clock()) }; LaunchedEffect(Unit) { while (true) { delay(20_000); hour = clock() } }
    val dark = store.dark(systemDark, hour); val night by animateFloatAsState(if (dark) 1f else 0f, tween(1100)); val tones = remember(night) { Tones(night) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(route) { if (route != null) { if (store.welcomed) { way.sheet = null; way.naming = false; way.dressing = null; way.follow(route) { scope.launch { it() } } }; if (route == "allow/mic") outside.ask(Need.MIC); if (route == "allow/hands" && store.welcomed) way.sheet = { HandsTalk { way.sheet = null } }; routed() } }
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
        val behind = rememberMirror()
        if (!store.welcomed) Welcome() else Box(Modifier.fillMaxSize().mirrored(behind)) {
            val lift by animateFloatAsState(if (way.sheet != null) 1f else 0f, spring(0.9f, 260f))
            // The page steps back a little while a sheet lies in front of it.
            val mirror = rememberMirror()
            Box(Modifier.fillMaxSize().mirrored(mirror).graphicsLayer { val k = lift.coerceIn(0f, 1f); scaleX = 1f - 0.055f * k; scaleY = scaleX; translationY = -9.dp.toPx() * k }) { CompositionLocalProvider(LocalClear provides (mirror != null)) { Pages(way, wide) } }
            // Leaving the dressing room or the name picker goes back a step, not out of the app.
            OnBack(way.sheet != null || way.dressing != null || way.naming || way.tab != 0) { when { way.sheet != null -> way.sheet = null; way.naming -> way.naming = false; way.dressing != null -> way.dressing = null; else -> scope.launch { way.go(0) } } }
            val hidden = way.dressing != null || way.naming; val down by animateFloatAsState(if (hidden) 1f else 0f, spring(0.9f, 260f))
            TabBar(way, mirror, Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = down * 140.dp.toPx(); alpha = (1f - down).coerceIn(0f, 1f) })
            this@BoxWithConstraints.Dressing(way); Naming(way)
        }
        var lastSheet by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }; way.sheet?.let { lastSheet = it }
        Sheet(way.sheet != null, { way.sheet = null }, behind.takeIf { store.welcomed }) { lastSheet?.invoke() }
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
        snapshotFlow { val p = way.page.value.coerceIn(0f, 3f); val j = way.jump; val a = j?.first ?: floor(p).toInt(); val c = j?.second ?: (a + 1).coerceAtMost(3); val u = (if (a == c) 0f else ((p - a) / (c - a)).coerceIn(0f, 1f)).let { it * it * (3 - 2 * it) }; Triple(p, lerp(zoom(a), zoom(c), u), lerp(row(a), row(c), u)) }
            .collect { (p, z, r) -> s.place = p; s.close = z; s.row = r / (high / s.seen); if (first && way.stage[p.roundToInt()] > 0f) { first = false; s.settle() } }
    }
}

/** How far the page something belongs to is away from the middle of the screen. Read it while drawing. */
val LocalFar = staticCompositionLocalOf<() -> Float> { { 0f } }
/** Lets something lag behind its page (or run ahead, below 0) while pages change, as if it lay deeper in the glass. */
fun Modifier.drift(by: Float): Modifier = composed { val far = LocalFar.current; graphicsLayer { translationX = far().coerceIn(-1f, 1f) * by * 380.dp.toPx() } }

@Composable
private fun BoxScope.Pages(way: Way, wide: Float) {
    val scope = rememberCoroutineScope(); val busy = way.dressing != null || way.naming; val fade by animateFloatAsState(if (busy) 0f else 1f, spring(1f, 320f))
    // The other pages are built while nobody is waiting for them, so that changing to one never has to stop and think.
    var ready by remember { mutableIntStateOf(1 shl way.tab) }; LaunchedEffect(Unit) { delay(900); for (i in listOf(0, 1, 2, 3)) if (ready shr i and 1 == 0) { ready = ready or (1 shl i); delay(260) } }
    Box(Modifier.fillMaxSize().draggable(rememberDraggableState { delta -> if (way.jump == null) scope.launch { way.page.snapTo((way.page.value - delta / wide).coerceIn(-0.08f, 3.08f)) } }, Orientation.Horizontal, enabled = !busy, onDragStopped = { v -> val now = way.page.value; val to = (if (v < -900) floor(now).toInt() + 1 else if (v > 900) kotlin.math.ceil(now).toInt() - 1 else now.roundToInt()).coerceIn(0, 3); way.go(to) })) {
        for (i in 0..3) key(i) {
            val near by remember { derivedStateOf { abs(way.far(i)) < 0.999f } }; val far = remember { { way.far(i) } }
            if (near || ready shr i and 1 == 1) CompositionLocalProvider(LocalFar provides far) {
                Box(Modifier.fillMaxSize().layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { if (near) p.placeWithLayer(0, 0) { val u = way.far(i); val k = abs(u).coerceAtMost(1f); translationX = u * wide; val z = 1f - 0.075f * k; scaleX = z; scaleY = z; alpha = (1f - k * 1.25f).coerceIn(0f, 1f).let { it * (2f - it) } * fade.coerceIn(0f, 1f) } } }) { if (!busy || fade > 0.02f) when (i) { 0 -> Home(); 1 -> Dolls(); 2 -> Tricks(); else -> Settings() } }
            }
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
    val window = maxOf(maxHeight * 0.29f, e.top + 206.dp); val rim = with(d) { window.roundToPx() }; val clear = LocalClear.current
    SideEffect { way.scrolls[i] = { scroll.value.toFloat() }; if (way.stage[i] != rim.toFloat()) way.stage[i] = rim.toFloat() }
    Txt(title, Type.HUGE, modifier = Modifier.drift(0.35f).offset { IntOffset(0, -scroll.value) }.padding(start = 24.dp, end = 24.dp, top = e.top + 14.dp))
    // A little wider than the screen, so that only its top edge shows.
    Box(Modifier.layoutWider(3.dp, 110.dp).offset { IntOffset(0, (rim - scroll.value).coerceAtLeast(-60.dp.roundToPx())) }.glass(34.dp))
    Column(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent(); val h = size.height; val a = e.top.toPx() * 0.7f; val b = (e.top + 18.dp).toPx(); val c = h - (e.bottom + (if (clear) 50 else 82).dp).toPx(); val f = h - (e.bottom + (if (clear) 14 else 34).dp).toPx()
        // Lists fade out under the clock and behind the tab bar; where its glass lets them shine through, a little later.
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
    Column(Modifier.fillMaxWidth().drift(0.07f), Arrangement.spacedBy(9.dp)) { if (title != null) Txt(title, Type.HEAD, modifier = Modifier.padding(start = 12.dp)); Column(Modifier.fillMaxWidth().card().padding(horizontal = 16.dp, vertical = 5.dp), content = content); if (note != null) Txt(note, Type.NOTE, t.soft, Modifier.padding(horizontal = 12.dp)) }
}

/**
 * The four places. Under the current one lies a drop of clear glass that magnifies what is below it. It stretches on its
 * way to another place, swells under a finger, and can be pulled along the bar.
 */
@Composable
private fun TabBar(way: Way, mirror: Mirror?, modifier: Modifier) {
    val t = LocalTones.current; val scope = rememberCoroutineScope(); val e = LocalEdges.current; val feel = LocalFeel.current; var held by remember { mutableStateOf(false) }; val swell by animateFloatAsState(if (held) 1f else 0f, spring(0.62f, 420f))
    // The drop runs a little ahead of the page and settles with a tiny wobble.
    val drop = remember { Animatable(way.page.value) }
    LaunchedEffect(way.tab) { if (abs(way.page.value - way.tab) > 0.01f) drop.animateTo(way.tab.toFloat(), spring(0.70f, 300f)) }
    LaunchedEffect(Unit) { snapshotFlow { way.page.value }.collect { p -> if (!drop.isRunning && way.jump == null && (held || !way.page.isRunning)) drop.snapTo(p) } }
    val last = remember { intArrayOf(way.tab) }; fun rush() = (abs(drop.velocity) / 9f).coerceAtMost(1f)
    @Composable fun row(on: Boolean) = Row(Modifier.fillMaxSize().padding(5.dp).then(if (on) Modifier.clearAndSetSemantics { } else Modifier)) {
        for ((i, tab) in TABS.withIndex()) Column(Modifier.weight(1f).fillMaxHeight().then(if (on) Modifier else Modifier.press(tab.second, give = 0.92f, onPress = { held = it }) { scope.launch { way.go(i) } }), Arrangement.Center, Alignment.CenterHorizontally) {
            Glyph(tab.first, 24.dp, if (on) t.ink else t.soft, if (on) t.moss.copy(alpha = 0.9f) else t.soft.copy(alpha = 0.16f)); Spacer(Modifier.height(3.dp)); Txt(tab.second, Type.TINY, if (on) t.ink else t.soft, lines = 1)
        }
    }
    BoxWithConstraints(modifier.padding(start = 18.dp, end = 18.dp, bottom = e.bottom + 12.dp).widthIn(max = 420.dp).fillMaxWidth().height(66.dp).glass(33.dp, high = true, through = mirror)) {
        val step = (constraints.maxWidth - with(LocalDensity.current) { 10.dp.toPx() }) / 4
        Box(Modifier.fillMaxSize().draggable(rememberDraggableState { dx -> scope.launch { val x = (way.page.value + dx / step).coerceIn(0f, 3f); way.page.snapTo(x); drop.snapTo(x); val n = x.roundToInt(); if (n != last[0]) { last[0] = n; feel(0.25f) } } }, Orientation.Horizontal, onDragStarted = { held = true }, onDragStopped = { v -> held = false; way.go((way.page.value + (v / step * 0.12f).coerceIn(-0.6f, 0.6f)).roundToInt().coerceIn(0, 3)) })) {
            /** Where the drop is right now: its corner and its size. */
            fun DrawScope.drop(): Pair<Offset, Size> { val p = 5.dp.toPx(); val w = (size.width - p * 2) / 4; val at = drop.value; val rush = rush(); val away = abs(at - at.roundToInt()) * 2; val ww = w * (1f + 0.20f * rush + 0.16f * away + 0.14f * swell); val hh = (size.height - p * 2) * (1f - 0.13f * rush + 0.17f * swell); return Offset(p + w * at + (w - ww) / 2, (size.height - hh) / 2) to Size(ww, hh) }
            Box(Modifier.fillMaxSize().drawWithContent { val (at, s) = drop(); clipPath(Path().apply { addPath(smooth(s, s.height / 2), at) }, ClipOp.Difference) { this@drawWithContent.drawContent() } }) { row(false) }
            Box(Modifier.fillMaxSize().drawWithContent {
                val (at, big) = drop(); val s = smooth(big, big.height / 2); val line = 1.2.dp.toPx(); val low = 2.dp.toPx(); val grow = 1.05f + 0.07f * swell + 0.04f * rush()
                withTransform({ translate(at.x, at.y) }) {
                    clipPath(s, ClipOp.Difference) { withTransform({ translate(0f, low) }) { drawPath(s, t.shade.copy(alpha = t.shade.alpha * (0.45f + 0.3f * swell))) } }
                    drawPath(s, Brush.verticalGradient(if (t.dark) listOf(Color(0x3DE9FFF4), Color(0x24E9FFF4), Color(0x33E9FFF4)) else listOf(Color(0xB8FFFFFF), Color(0x73FFFFFF), Color(0xA6FFFFFF)), endY = big.height))
                }
                // Inside the drop everything is a bit larger, and in colour.
                clipPath(Path().apply { addPath(s, at) }) { withTransform({ scale(grow, grow, Offset(at.x + big.width / 2, size.height / 2)) }) { this@drawWithContent.drawContent() } }
                withTransform({ translate(at.x, at.y) }) { drawPath(smooth(big, big.height / 2, line / 2), Brush.linearGradient(0f to t.rim, 0.35f to t.rim.copy(alpha = t.rim.alpha * 0.18f), 0.7f to t.rim.copy(alpha = t.rim.alpha * 0.12f), 1f to t.rim.copy(alpha = t.rim.alpha * 0.75f), start = Offset.Zero, end = Offset(big.width, big.height)), style = Stroke(line)) }
            }) { row(true) }
        }
    }
}

/** Slides up from below, follows the finger down, and closes when let go low enough. */
@Composable
fun BoxScope.Sheet(open: Boolean, close: () -> Unit, behind: Mirror? = null, content: @Composable () -> Unit) {
    val at = remember { Animatable(1f) }; val scope = rememberCoroutineScope(); val e = LocalEdges.current; val t = LocalTones.current; var tall by remember { mutableFloatStateOf(1000f) }
    LaunchedEffect(open) { at.animateTo(if (open) 0f else 1f, spring(0.84f, 300f)) }
    val shown by remember { derivedStateOf { at.value < 0.995f } }; if (!open && !shown) return
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF0A1E22).copy(alpha = 0.42f * (1f - at.value.coerceIn(0f, 1f)))) }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val ev = awaitPointerEvent(); if (ev.changes.any { !it.pressed && it.previousPressed && !it.isConsumed }) close(); ev.changes.forEach { it.consume() } } } })
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().imePadding().padding(horizontal = 8.dp).padding(bottom = e.bottom.coerceAtLeast(8.dp)).onSizeChanged { tall = it.height.toFloat() }.graphicsLayer { translationY = at.value * (tall + 60f) }.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { if (!it.pressed) it.consume() } } }.glass(34.dp, high = true, through = behind, haze = 20.dp)
        .draggable(rememberDraggableState { dy -> scope.launch { at.snapTo((at.value + dy / tall).coerceAtLeast(-0.03f)) } }, Orientation.Vertical, onDragStopped = { v -> if (at.value > 0.28f || v > 1400) close() else at.animateTo(0f, spring(0.7f, 380f)) }).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 9.dp, bottom = 12.dp).size(38.dp, 5.dp).drawBehind { drawPath(smooth(size, 3.dp.toPx()), t.faint.copy(alpha = 0.55f)) })
        content(); Spacer(Modifier.height(20.dp))
    }
}
