package io.github.aamir21007.dolls.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dolls.art.Look
import dolls.art.lift
import dolls.core.Ease
import dolls.core.approach
import dolls.core.clamp
import dolls.core.hash
import dolls.core.lerp
import dolls.mind.*
import dolls.motion.Clip
import dolls.motion.Puff
import dolls.motion.Puppet
import dolls.motion.Souls
import dolls.motion.Where
import dolls.scene.Light
import dolls.scene.Meadow
import dolls.talk.Chatter
import dolls.talk.Marks
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.platform.Film
import io.github.aamir21007.dolls.platform.PixelImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The landscape behind the app with everyone who is not out on the real screen. It is drawn at doll resolution on
 * a background thread; screens only move the camera.
 */
class Scenery(private val store: Store, val w: Int, val seen: Int, private val outside: Outside, seed: Long = System.nanoTime()) : Stage {
    /** The picture reaches below the screen, so that there is still ground when the camera looks down. */
    val h = (seen * 1.36f).toInt()
    private val meadow = Meadow(w + 1, h, level = 0.60f * seen / h); val ground = meadow.ground
    /** Two pictures take turns, so that nothing is ever painted over while it is still on its way to the screen. */
    private val sharps = List(2) { PixelImage(w + 1, h) }; private val sw = (w + 1) / SOFT; private val sh = h / SOFT; private val softs = List(2) { PixelImage(sw, sh) }; private var turn = 0
    private val buffer = IntArray((w + 1) * h); private val low = IntArray(sw * sh); private val r = FloatArray(sw * sh); private val g = FloatArray(sw * sh); private val b = FloatArray(sw * sh); private val tmp = FloatArray(sw * sh)
    val backdrop = Backdrop().also { it.sharp = sharps[0].image; it.soft = softs[0].image; it.fold = SOFT.toFloat() }

    // Where the camera wants to be; it glides there by itself.
    @Volatile var place = 0f; @Volatile var close = 1f
    /** Where on the screen the ground should be, in dots from the top. */
    @Volatile var row = seen * 0.5f
    private var camera = 0f; private var cameraV = 0f; private var zoom = 1f; private var zoomV = 0f; private var level = -1f; private var levelV = 0f
    /** Jumps to where it should be, without travelling. */
    fun settle() = later { camera = place; cameraV = 0f; zoom = close; zoomV = 0f; level = row; levelV = 0f }
    @Volatile var night = 0f; @Volatile var hour = 10f
    private var clock = hash(seed.toInt(), 3) * 500f
    private val todo = ConcurrentLinkedQueue<() -> Unit>()
    /** Runs [f] between two frames, where the dolls can be touched safely. */
    fun later(f: () -> Unit) { todo += f }

    // ---- Who is where --------------------------------------------------------------------------------

    private inner class Spot(val at: Int, val seats: Int) {
        val world = World((w - 0f), seen * 0.42f); val habits = Habits(climbs = false, thinksAloud = false); val senses = Senses(); val troupe = Troupe(world, 77L + at)
        val lanes = HashMap<String, Int>()
    }
    private val spots = listOf(Spot(0, 4), Spot(2, 4), Spot(3, 3))
    private val canvas = dolls.art.Canvas(112, 124, 56, 108); private val bigCanvas = dolls.art.Canvas(112, 136, 56, 118)
    private val chatter = Chatter(today = java.time.LocalDate::now)
    /** Lines spoken in here, by doll. */
    val bubbles = HashMap<String, BubbleState>()
    class Head(val id: String, val x: Float, val y: Float)
    /** Heads of everyone in view, in scene dots, for bubbles and fingers. */
    @Volatile var heads: List<Head> = emptyList(); private set

    /** Seats everyone who is not out. */
    fun seat() = later {
        val gone = if (store.on && outside.access.overlay) store.out.map { it.id }.toSet() else emptySet(); val lead = store.out.map { it.id }
        val order = store.dolls.map { it.id }.sortedBy { if (it in lead) 0 else 1 }; val here = order.filter { it !in gone }
        val seats = HashMap<Spot, List<String>>(); var i = 0
        for (s in spots) { seats[s] = here.drop(i).take(s.seats); i += s.seats }
        for (s in spots) {
            val want = seats.getValue(s)
            for (d in s.troupe.dolls.toList()) if (d.model.id !in want) { bubbles[d.model.id]?.speech = null; if (fresh > 0f) s.troupe.dolls.remove(d) else if (d.state != Critter.State.LEAVING) d.leave { s.troupe.dolls.remove(d) } }
            for ((k, id) in want.withIndex()) if (s.troupe.dolls.none { it.model.id == id }) {
                val d = store.doll(id); val c = Critter(d.model, d.look, s.world, s.habits, s.senses, this, 31L * (k + 1) + s.at * 1009L + System.nanoTime() / 1000)
                val at = 0.5f + (k - (want.size - 1) / 2f) * (if (want.size > 3) 0.235f else 0.28f); s.lanes[id] = 3 + (k * 7) % 17; s.troupe.dolls += c; c.x = s.world.w * at; if (started && fresh <= 0f) c.enter(at)
            }
        }
        started = true
    }
    private var started = false
    /** Counts down after the app was away for a while: whoever left meanwhile is simply gone, without a second goodbye. */
    private var fresh = 0f; private var drawn = 0L
    fun dress(id: String, look: Look) = later { for (s in spots) for (c in s.troupe.dolls) if (c.model.id == id) c.look = look; if (star?.model?.id == id) star?.let { it.look = look; it.burst(Puff.SPARKLE, Where.BODY); it.burst(Puff.SPARKLE, Where.HEAD); it.jolt(1.6f) } }

    // ---- The one on the tree stump -------------------------------------------------------------------

    private var star: Puppet? = null; private var next: String? = null
    private var hop = 1f; private var from = 0f; private var idle = 2f
    var starTop = 0f; private set
    /** Puts [id] on the stump; [side] is the way it comes in from. */
    fun present(id: String, side: Float) = later {
        if (star?.model?.id == id) return@later
        val d = store.doll(id); if (star == null) { star = Puppet(d.model, d.look, Souls.of(id).gait); hop = 1f; star!!.play(Clip.WAVE) } else { next = id; from = side; hop = -1f; star!!.play(Clip.LEAP) }
    }
    fun starDo(c: Clip) = later { star?.play(c, restart = true); idle = c.length + 1.5f }

    private fun starStep(dt: Float) {
        val s = star ?: return; hop += dt / (if (hop < 0f) 0.26f else 0.42f)
        if (hop >= 0f && next != null) { val id = next!!; next = null; val d = store.doll(id); star = Puppet(d.model, d.look, Souls.of(id).gait).also { it.play(Clip.LEAP) }; outside.mumble(id, Sound.YES) }
        if (hop in 1f..1.5f && star!!.clip == Clip.LEAP) { star!!.play(Clip.LAND); star!!.jolt(-3f); star!!.burst(Puff.DUST, Where.FEET, side = 1f); star!!.burst(Puff.DUST, Where.FEET, side = -1f); idle = 0.5f; hop = 2f } else if (hop > 2f) hop = 2f
        idle -= dt
        if (idle <= 0f && star!!.over || idle <= 0f && star!!.clip.loop && star!!.clip != Clip.STAND) { star!!.play(Clip.STAND); idle = 2f + 2.5f * hash(clock.toInt(), 5) } else if (idle <= 0f) { val c = SHOWING[(hash((clock * 10).toInt(), 9) * SHOWING.size).toInt().coerceAtMost(SHOWING.size - 1)]; star!!.play(c, restart = true); idle = if (c.loop) 3.2f else c.length + 0.1f }
        s.talk = outside.mouth(s.model.id); s.update(dt)
    }

    // ---- Frames --------------------------------------------------------------------------------------

    /** True while something moves enough to deserve every frame. */
    val lively get() = abs(cameraV) > 0.02f || abs(zoomV) > 0.02f || abs(levelV) > 1f || held != null || abs(place - camera) > 0.002f

    /** Moves the world on and draws it. Runs off the main thread. */
    fun step(dt: Float) {
        val now = System.nanoTime(); if (now - drawn > 1_500_000_000L) fresh = 1.2f; drawn = now; fresh -= dt
        while (true) (todo.poll() ?: break)()
        clock += dt
        // Critically damped springs: the camera leans into a move and settles without wobbling.
        run { val h = dt / 3; repeat(3) { cameraV += (70f * (place - camera) - 16.4f * cameraV) * h; camera += cameraV * h; zoomV += (60f * (close - zoom) - 15.2f * zoomV) * h; zoom += zoomV * h; if (level < 0f) level = row; levelV += (70f * (row - level) - 16.4f * levelV) * h; level += levelV * h } }
        for (s in spots) { s.senses.night = night > 0.5f; if (abs(camera - s.at) < 1.25f || s.troupe.dolls.any { it.state == Critter.State.LEAVING }) { s.troupe.dolls.forEach { it.puppet.talk = outside.mouth(it.model.id).let { m -> if (m > 0f) m else bubbles[it.model.id]?.murmur ?: 0f } }; s.troupe.update(dt) } }
        if (camera in 0.35f..1.65f) starStep(dt)
        paint()
    }

    private fun paint() {
        val pan = camera * Meadow.GAP; meadow.camera = floor(pan) / Meadow.GAP
        meadow.draw(if (night <= 0f) Light.at(hour) else if (night >= 1f) DARK else Light.mix(Light.at(hour), DARK, night), clock)
        val a = meadow.argb; val heads = ArrayList<Head>(); val rim = if (night > 0.5f) 0xFF9CC9D6.toInt() else 0xFFFFE9B8.toInt()
        for (s in spots) {
            val off = s.at * Meadow.GAP - floor(pan); if (abs(off) > w + 60) continue
            for (c in s.troupe.dolls.sortedBy { s.lanes[it.model.id] ?: 0 }) {
                val lane = s.lanes[c.model.id] ?: 6; val x = (off + c.x).roundToInt(); val y = ground + lane - c.y.roundToInt()
                if (x < -50 || x > w + 50) continue
                if (c.state != Critter.State.LEAVING || c.y > -4f) shadow(a, x, ground + lane, c.y)
                c.puppet.draw(canvas, rim, 0.8f); stamp(a, canvas, x - 56 - c.puppet.shift.toInt(), y - 108 + c.puppet.raise.toInt(), if (c.state == Critter.State.LEAVING) ground + lane + 1 else h)
                if (x in 6..w - 6) heads += Head(c.model.id, x.toFloat(), y - c.puppet.painter.standing() - maxOf(0f, c.puppet.pose.lift - c.puppet.raise))
            }
        }
        val s = star
        if (s != null && camera in 0.05f..1.95f) {
            val off = Meadow.GAP - floor(pan); val u = if (hop < 0f) 1f + hop else 1f - hop.coerceIn(0f, 1f); val dir = if (hop < 0f) -from else from
            val x = (off + w * 0.5f + dir * u * (w * 0.62f)).roundToInt(); val y = ground - 12 - (Ease.hump(1f - u) * (if (hop >= 1f) 0f else 34f)).roundToInt()
            if (hop >= 1f) shadow(a, x, ground - 12, 0f); s.draw(bigCanvas, rim, 0.8f); stamp(a, bigCanvas, x - 56, y - 118, h); starTop = y - s.painter.standing() - maxOf(0f, s.pose.lift); if (camera in 0.6f..1.4f) heads += Head(s.model.id, x.toFloat(), starTop)
        }
        this.heads = heads
        System.arraycopy(a, 0, buffer, 0, a.size); blur(a)
    }
    private fun stamp(to: IntArray, c: dolls.art.Canvas, x: Int, y: Int, cut: Int) { val ww = w + 1; for (yy in 0 until c.h) { val py = y + yy; if (py !in 0 until min(h, cut)) continue; for (xx in 0 until c.w) { val p = c.argb[yy * c.w + xx]; if (p ushr 24 == 0) continue; val px = x + xx; if (px in 0 until ww) to[py * ww + px] = lit(p) } } }
    private fun lit(p: Int): Int { if (night <= 0f) return p; val k = night * 0.30f; val rr = (p shr 16 and 255) * (1 - k * 1.15f); val gg = (p shr 8 and 255) * (1 - k * 0.72f); val bb = (p and 255) * (1 - k * 0.42f); return OPAQUE or (rr.toInt() shl 16) or (gg.toInt() shl 8) or bb.toInt() }
    private fun shadow(a: IntArray, x: Int, y: Int, high: Float) { val k = clamp(1f - high / 90f, 0f, 1f); val rx = (15 * (0.5f + 0.5f * k)).toInt(); val ww = w + 1; for (yy in -2..2) for (xx in -rx..rx) if (xx * xx / (rx * rx + 1f) + yy * yy / 6f <= 1f) { val px = x + xx; val py = y + yy; if (px in 0 until ww && py in 0 until h) a[py * ww + px] = dolls.core.Hue.mix(a[py * ww + px], 0xFF17302C.toInt(), 0.30f * k) } }

    /** Shrinks the picture and blurs it, for the glass. */
    private fun blur(a: IntArray) {
        val ww = w + 1
        for (y in 0 until sh) for (x in 0 until sw) { var rr = 0; var gg = 0; var bb = 0; for (j in 0 until SOFT step 2) for (i in 0 until SOFT step 2) { val p = a[(y * SOFT + j) * ww + x * SOFT + i]; rr += p shr 16 and 255; gg += p shr 8 and 255; bb += p and 255 }; val n = ((SOFT + 1) / 2) * ((SOFT + 1) / 2); val o = y * sw + x; r[o] = rr / n.toFloat(); g[o] = gg / n.toFloat(); b[o] = bb / n.toFloat() }
        for (c in arrayOf(r, g, b)) repeat(2) { pass(c, tmp, sw, sh, 2); pass(tmp, c, sh, sw, 2) }
        val last = (sh - 1) * sw; under = OPAQUE or (ch(r[last + sw / 2]) shl 16) or (ch(g[last + sw / 2]) shl 8) or ch(b[last + sw / 2])
        // A little extra colour survives the milk better.
        for (o in low.indices) { val l = r[o] * 0.3f + g[o] * 0.59f + b[o] * 0.11f; low[o] = OPAQUE or (ch(l + (r[o] - l) * 1.35f) shl 16) or (ch(l + (g[o] - l) * 1.35f) shl 8) or ch(l + (b[o] - l) * 1.35f) }
    }
    private var under = 0
    private fun ch(v: Float) = clamp(v, 0f, 255f).toInt()
    /** One running-average pass along x, written out transposed so the next pass does y. */
    private fun pass(src: FloatArray, dst: FloatArray, w: Int, h: Int, rad: Int) { val n = rad * 2 + 1f; for (y in 0 until h) { val o = y * w; var s = src[o] * (rad + 1); for (i in 1..rad) s += src[o + min(i, w - 1)]; for (x in 0 until w) { dst[x * h + y] = s / n; s += src[o + min(x + rad + 1, w - 1)] - src[o + (x - rad).coerceAtLeast(0)] } } }

    /** Shows the finished frame. Main thread only. */
    fun publish(width: Float, height: Float) {
        turn = 1 - turn; val sharp = sharps[turn].also { it.load(buffer) }.image; val soft = softs[turn].also { it.load(low) }.image
        val s = base(width, height) * zoom; val b = backdrop; b.scale = s; b.sharp = sharp; b.soft = soft; b.film = Film.of(sharp, soft)
        val frac = camera * Meadow.GAP - floor(camera * Meadow.GAP)
        b.x = width / 2 - (w * 0.5f + frac) * s; b.y = min(0f, level * (height / seen) - ground * s); b.under = Color(under); b.frame++
    }
    fun base(width: Float, height: Float) = maxOf(width / w, height / seen)

    // ---- Life in here --------------------------------------------------------------------------------

    override fun sound(doll: Critter, sound: Sound) { val s = spots.firstOrNull { doll in it.troupe.dolls } ?: return; if (abs(camera - s.at) < 0.4f && mayTalk) outside.mumble(doll, sound, 5, false, store.doll(doll.model.id).pitch) }
    override fun say(doll: Critter, topic: Topic, to: Critter?) { if (!store.silent && mayTalk) (if (topic == Topic.TAP && !store.toldHush) outside.muffled()?.also { store.toldHush = true } else null).let { it ?: chatter.line(topic, doll.model.id, to?.model?.id, hour.toInt()) }?.let { tell(doll.model.id, it); if (chatter.party()) repeat(12) { doll.puppet.burst(dolls.motion.Puff.CONFETTI) } } }
    /** Sounds only follow a finger or a visible page. */
    @Volatile var mayTalk = true
    @Volatile var onTell: (String, String) -> Unit = { _, _ -> }
    private fun tell(id: String, text: String) { onTell(id, text) }

    // ---- Fingers -------------------------------------------------------------------------------------

    private var held: Critter? = null; private var heldAt = 0
    fun toScene(p: Offset) = Offset((p.x - backdrop.x) / backdrop.scale, (p.y - backdrop.y - backdrop.slide()) / backdrop.scale)
    fun hit(p: Offset): String? { val q = toScene(p); return heads.filter { abs(q.x - it.x) < 21 && q.y > it.y - 8 && q.y < it.y + 66 }.minByOrNull { abs(q.x - it.x) }?.id }
    private fun find(id: String): Pair<Spot, Critter>? { for (s in spots) for (c in s.troupe.dolls) if (c.model.id == id && abs(camera - s.at) < 0.6f) return s to c; return null }
    fun poke(id: String) = later { val f = find(id); if (f != null) f.second.poke() else if (star?.model?.id == id) { val c = REACT[(hash((clock * 100).toInt(), 2) * REACT.size).toInt().coerceAtMost(REACT.size - 1)]; star!!.play(c, restart = true); star!!.jolt(-2.6f); idle = c.length + 1f; if (!store.silent) { val l = chatter.line(Topic.TAP, id, null, hour.toInt()); if (l != null) { outside.mumble(id, Sound.CHAT, Marks.words(l).coerceIn(2, 11), l.trimEnd().endsWith("?")); tell(id, l) } } } }
    fun grab(id: String, p: Offset) = later { find(id)?.let { (s, c) -> held = c; heldAt = s.at; val q = world(p); c.grab(q.x, q.y); bubbles[id]?.speech = null } }
    fun drag(p: Offset) = later { held?.let { val q = world(p); it.dragTo(q.x, q.y) } }
    fun drop() = later { held?.drop(); held = null }
    private fun world(p: Offset): Offset { val q = toScene(p); return Offset(q.x - (heldAt * Meadow.GAP - floor(camera * Meadow.GAP)), ground + 6f - q.y) }

    companion object {
        private const val SOFT = 3
        private const val OPAQUE = 0xFF000000.toInt()
        val DARK = Light.at(23f)
        private val SHOWING = listOf(Clip.LOOK_AROUND, Clip.WAVE, Clip.SIGNATURE, Clip.HUM, Clip.JOY, Clip.STAND, Clip.EAT, Clip.DRINK, Clip.SPIN, Clip.DANCE_BOUNCE, Clip.JUGGLE, Clip.PROUD, Clip.SIT, Clip.GUM, Clip.STRUM, Clip.MAGIC)
        private val REACT = listOf(Clip.GIGGLE, Clip.JOY, Clip.WAVE, Clip.WINK, Clip.LOVE, Clip.SPIN, Clip.PROUD, Clip.FLIP, Clip.CLAP, Clip.BOW, Clip.SALUTE, Clip.SIGNATURE)
    }
}

/** Where the scenery is drawn; the design preview keeps everything on one thread. */
val LocalWorker = staticCompositionLocalOf<kotlin.coroutines.CoroutineContext> { Dispatchers.Default }

/** Draws the scenery across the whole window, keeps it moving, and passes touches on dolls to it. */
@Composable
fun SceneryView(s: Scenery, store: Store, modifier: Modifier = Modifier, live: Boolean = true) {
    val worker = LocalWorker.current
    Box(modifier.fillMaxSize()) {
        var size by remember { mutableStateOf(IntSize.Zero) }
        LaunchedEffect(s, live, size) {
            if (size == IntSize.Zero) return@LaunchedEffect
            var last = 0L; var cost = 6f
            while (true) {
                val now = withFrameNanos { it }; if (last == 0L) last = now - 16_000_000L
                // Pixel art is happy with thirty frames; only moving cameras and carried dolls get all of them. Where a
                // picture takes too long for every frame of a fast screen, every other one is steadier than now and then.
                if (now - last < (if (!s.lively) 30_000_000L else if (cost < 4.5f) 7_000_000L else 14_000_000L)) continue
                val dt = ((now - last) / 1e9f).coerceAtMost(0.1f); last = now
                val began = System.nanoTime(); withContext(worker) { s.step(dt) }; cost += ((System.nanoTime() - began) / 1e6f - cost) * 0.15f
                s.publish(size.width.toFloat(), size.height.toFloat()); if (!live) break
            }
        }
        Canvas(Modifier.fillMaxSize().layout { m, c -> val p = m.measure(c); size = IntSize(p.width, p.height); layout(p.width, p.height) { p.place(0, 0) } }) {
            val b = s.backdrop; b.frame; val img = b.sharp ?: return@Canvas
            // Pushed up by a scrolled page, the picture ends before the screen does; the ground goes on.
            val end = b.y + b.slide() + img.height * b.scale; if (end < this.size.height) drawRect(b.under, Offset(0f, end - 1f), Size(this.size.width, this.size.height - end + 1f))
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(b.x.roundToInt(), (b.y + b.slide()).roundToInt()), IntSize((img.width * b.scale).roundToInt(), (img.height * b.scale).roundToInt()), filterQuality = FilterQuality.None)
        }
        // Whoever talks in here gets a bubble in here.
        for ((id, b) in s.bubbles.toMap()) if (b.speech != null || b.open) key(id) {
            Box(Modifier.layout { m, c -> val p = m.measure(c.copy(minWidth = 0, minHeight = 0)); layout(c.maxWidth, c.maxHeight) {
                s.backdrop.frame; val head = s.heads.firstOrNull { it.id == id } ?: return@layout; val hx = s.backdrop.x + head.x * s.backdrop.scale; val hy = s.backdrop.y + s.backdrop.slide() + head.y * s.backdrop.scale; val edge = 10.dp.roundToPx()
                val x = (hx - p.width / 2).roundToInt().coerceIn(edge, maxOf(edge, c.maxWidth - p.width - edge)); b.tail = ((hx - x) / p.width).coerceIn(0.09f, 0.91f); p.place(x, (hy - p.height - 2.dp.toPx()).roundToInt().coerceAtLeast(edge))
            } }) { SpeechBubble(b, store.pixelType, { b.speech = null }) { b.open = false } }
        }
    }
}

/**
 * Makes the dolls behind this part of a page touchable: tap for a chat, drag to carry. Everything that is not a
 * doll is left to the page. [swipe] is told when a finger flicks past the doll on the stump.
 */
fun Modifier.dolls(swipe: ((Int) -> Unit)? = null): Modifier = composed {
    val s = LocalScenery.current; val feel = LocalFeel.current; var at by remember { mutableStateOf(Offset.Zero) }; val flick by rememberUpdatedState(swipe)
    onGloballyPositioned { at = it.positionInRoot() }.pointerInput(s) {
        awaitEachGesture {
            val d = awaitFirstDown(); val id = s.hit(d.position + at); val f = flick; if (id == null && f == null) return@awaitEachGesture
            var dragging = false; var far = Offset.Zero
            while (true) {
                val e = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!e.pressed) { if (!dragging && id != null) { e.consume(); feel(0.35f); s.poke(id) }; break }
                far += e.positionChange(); if (!dragging && far.getDistance() > viewConfiguration.touchSlop) { dragging = true; if (f == null) { feel(0.5f); s.grab(id!!, d.position + at) } }
                if (dragging && (f == null || abs(far.x) > abs(far.y))) { if (f == null) s.drag(e.position + at); e.consume() }
            }
            if (dragging) { if (f == null) s.drop() else if (abs(far.x) > 42.dp.toPx() && abs(far.x) > abs(far.y)) f(if (far.x < 0) 1 else -1) }
        }
    }
}
