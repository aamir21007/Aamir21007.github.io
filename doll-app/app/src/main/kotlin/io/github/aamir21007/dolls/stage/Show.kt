package io.github.aamir21007.dolls.stage

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import dolls.art.Backwear
import dolls.art.Glasses
import dolls.art.Hat
import dolls.art.Neckwear
import dolls.brain.*
import dolls.core.approach
import dolls.mind.*
import dolls.motion.Clip
import dolls.motion.Puff
import dolls.motion.Where as Spot
import dolls.talk.Chatter
import dolls.talk.Lines
import dolls.talk.Marks
import dolls.talk.Pal
import io.github.aamir21007.dolls.MainActivity
import io.github.aamir21007.dolls.core.Chip
import io.github.aamir21007.dolls.core.Found
import io.github.aamir21007.dolls.core.Guard
import io.github.aamir21007.dolls.core.Later
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.core.Tongue
import io.github.aamir21007.dolls.doer.Doer
import io.github.aamir21007.dolls.doer.Hands
import io.github.aamir21007.dolls.doer.Laters
import io.github.aamir21007.dolls.doer.Mind
import io.github.aamir21007.dolls.doer.Outcome
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.sys
import io.github.aamir21007.dolls.ui.MenuItem
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/** Directs everything that happens on the real screen: the dolls, their bubbles, and what they are asked to do. */
class Show(private val service: DollService, private val store: Store) : Stage, Pane.Fingers, Ear.Listener, Choreographer.FrameCallback {
    private val context: Context = service
    private val wm = context.sys<WindowManager>(); private val loft = Loft(wm)
    private val audio = context.sys<AudioManager>()
    private val power = context.sys<PowerManager>()
    private val main = Handler(context.mainLooper)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val painter = Executors.newSingleThreadExecutor { Thread(it, "dolls").apply { priority = Thread.NORM_PRIORITY + 1 } }
    private val owner = Owner()

    private val world = World(); private val habits = Habits(); private val senses = Senses()
    private val troupe = Troupe(world)
    private val panes = LinkedHashMap<String, Pane>(); private val balloons = HashMap<String, Balloon>(); private val playing = HashMap<String, Mouth>()
    private val chatter = Chatter(today = java.time.LocalDate::now); private val brain = Brain(); private val voice = Voice(context, store); private val doer = Doer(context, store); private val mind = Mind(context, store)
    private val mic = Mic(context, ::called); private val scribe = Scribe(context, mic); private val ear = Ear(context, store, mic, scribe, this, ::sense); private val phones = Phones(context, ::plugged); private val talker = Talker(context, store); private val pal = Pal { chatter.pick(it) }.also { it.you = store.you }

    private var screenW = 1080; private var screenH = 2400; private var floor = 2340; private var roof = 80; private var scale = 4; private var sideways = false
    private var full = false; private var away = 0L; private var asleep = false; private var rolling = false
    private var last = 0L

    // ---- Curtain up, curtain down --------------------------------------------------------------------

    fun open() {
        Hands.aside = ::aside; talker.others = { ear.taken }; store.turn(); measure(); phones.open(); sync(); store.watch(watcher); scope.launch { refreshBook() }; pulse.run(); probe(); roll()
        runCatching { context.sys<ConnectivityManager>().registerDefaultNetworkCallback(wires) }
    }
    fun close() {
        store.unwatch(watcher); runCatching { context.sys<ConnectivityManager>().unregisterNetworkCallback(wires) }; rolling = false; Choreographer.getInstance().removeFrameCallback(this); main.removeCallbacksAndMessages(null); scope.cancel(); ear.end(); scribe.close(); mic.close(); phones.close(); menu?.dismiss(); Hands.aside = null; Hands.seen = null; if (diving) runCatching { Hands.now?.watch(false) }; bar.drop()
        balloons.values.forEach { it.drop() }; panes.values.forEach { it.close() }; panes.clear(); listOfNotNull(probe, corner).forEach { runCatching { wm.removeViewImmediate(it) } }; voice.close(); talker.close(); owner.close(); painter.shutdown()
    }
    /** Everyone waves and hops off before the service ends. */
    fun farewell(then: () -> Unit) {
        val n = panes.size; if (n == 0 || !visible) { then(); return }
        var left = n; val once = Runnable { then() }; main.postDelayed(once, 2600)
        for (p in panes.values.toList()) p.doll.leave { if (--left == 0) { main.removeCallbacks(once); then() } }
    }

    private val watcher: () -> Unit = { sync() }
    private var wasSilent = store.silent

    /** Brings the stage in line with the settings. */
    private fun sync() {
        habits.roam = store.roam; habits.climbs = store.climbs; habits.physics = store.physics; habits.napAfter = store.napAfter; habits.thinksAloud = store.thinksAloud && !store.silent && !diving
        chatter.taste.apply { facts = store.facts; jokes = store.jokes; thoughts = store.thoughts; own = store.ownLines }
        brain.book = Book(brain.book.apps, brain.book.people, store.dolls.associate { d -> d.id to listOf(d.name, d.model.name).distinct() }, store.recipes)
        if (store.silent && !wasSilent) { voice.hush(); talker.hush(); balloons.values.forEach { if (it.state.speech is Speech.Line) it.hide() } }
        wasSilent = store.silent
        val s = scaleFor(); if (s != scale) measure()
        val want = store.out.map { it.id }
        for (id in panes.keys.toList()) if (id !in want) panes[id]?.let { p -> if (p.doll.state != Critter.State.LEAVING) if (visible) p.doll.leave { drop(id) } else drop(id) }
        for ((i, d) in store.out.withIndex()) {
            val p = panes[d.id]
            if (p == null) {
                val c = Critter(d.model, d.look, world, habits, senses, this, System.nanoTime() + i * 7919L)
                troupe.dolls += c; panes[d.id] = Pane(context, loft, c, this, painter).also { it.scale = scale }
                if (d.edge != 0) c.tuck(d.edge, d.high) else if (d.pinned) c.appear(d.home, d.high) else c.enter(d.home.coerceIn(0.1f, 0.9f))
                greeting.remove(d.id)?.let { hello -> main.postDelayed({ if (panes[d.id]?.doll === c) hello(c) }, 1500) }
            } else {
                if (p.doll.look != d.look) { p.doll.look = d.look; p.doll.puppet.burst(Puff.SPARKLE, Spot.BODY); p.doll.puppet.burst(Puff.SPARKLE, Spot.HEAD); p.doll.puppet.jolt(2f) }
                p.scale = scale
            }
        }
        attend(); dive(); roll(); service.refresh()
    }
    /** What somebody says as soon as it has arrived. */
    private val greeting = HashMap<String, (Critter) -> Unit>()
    /** Writes down where a doll has been put, or that it is walking about again. */
    private fun remember(c: Critter) {
        if (c.state == Critter.State.HELD || c.state == Critter.State.LEAVING) return; val d = mine(c)
        if (d.pinned != c.pinned || d.edge != c.edge || c.pinned && (abs(d.home - c.home) > 0.0005f || abs(d.high - c.high) > 0.0005f)) store.change { d.home = c.home; d.edge = c.edge; d.pinned = c.pinned; d.high = c.high }
    }
    private fun drop(id: String) {
        val gone = panes.remove(id); gone?.close(); balloons.remove(id)?.drop(); playing.remove(id); troupe.dolls.removeAll { it.model.id == id }
        if (listener === gone?.doll) stopListening(); if (ringing === gone?.doll) ringing = null
        // Somebody else picks up the work.
        leader()?.let { l -> (queue + listOfNotNull(errand)).forEach { if (it.c === gone?.doll) it.c = l }; resume(l) }
    }

    private fun scaleFor(): Int { val d = context.resources.displayMetrics.density; return (d * floatArrayOf(1.05f, 1.45f, 1.95f)[store.size.coerceIn(0, 2)]).roundToInt().coerceAtLeast(2) }

    fun measure() {
        val m = context.resources.displayMetrics; val nav: Int; val status: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val w = wm.maximumWindowMetrics; screenW = w.bounds.width(); screenH = w.bounds.height()
            val i = w.windowInsets; nav = i.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom; status = i.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
        } else {
            val p = android.graphics.Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(p); screenW = p.x; screenH = p.y
            fun d(n: String): Int { val id = context.resources.getIdentifier(n, "dimen", "android"); return if (id != 0) context.resources.getDimensionPixelSize(id) else 0 }; nav = d("navigation_bar_height"); status = d("status_bar_height")
        }
        sideways = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && screenW > screenH && screenH / m.density < 600
        scale = scaleFor(); floor = screenH - nav; roof = status
        val w = screenW / scale.toFloat(); val k = w / world.w
        world.w = w; world.h = (floor - roof) / scale.toFloat(); for (c in troupe.dolls) c.x *= k
        panes.values.forEach { it.scale = scale }
        survey(); decide(); if (bar.open) bar.show(screenW, screenH, roof, area)
    }
    fun turned() { measure(); menu?.close() }

    /** A hair-wide window that notices when an app takes over the whole screen. */
    private var probe: View? = null
    @SuppressLint("ViewConstructor") private fun probe() {
        val v = View(context); probe = v
        if (Build.VERSION.SDK_INT >= 30) v.setOnApplyWindowInsetsListener { _, i -> val f = !i.isVisible(WindowInsets.Type.statusBars()); if (f != full) { full = f; decide() }; i }
        else @Suppress("DEPRECATION") v.setOnSystemUiVisibilityChangeListener { s -> val f = s and View.SYSTEM_UI_FLAG_FULLSCREEN != 0; if (f != full) { full = f; decide() } }
        runCatching { wm.addView(v, floating(1, 1, touch = false).apply { alpha = 0f }) }
        if (Build.VERSION.SDK_INT < 30) { val w = View(context); corner = w; runCatching { wm.addView(w, floating(1, 1, touch = false).apply { alpha = 0f; gravity = Gravity.BOTTOM or Gravity.RIGHT }) } }
    }
    /** What windows are measured against: the whole screen, but before Android 11 without the navigation bar. Its twin in the far corner tells. */
    private val area = Rect(); private var corner: View? = null; private val spot = IntArray(2)
    private fun survey() {
        area.set(0, 0, screenW, screenH); val a = probe; val b = corner; if (a == null || b == null || a.width == 0 || b.width == 0) return
        b.getLocationOnScreen(spot); val r = spot[0] + b.width; val f = spot[1] + b.height; a.getLocationOnScreen(spot)
        if (r - spot[0] > screenW / 2 && f - spot[1] > screenH / 2) area.set(spot[0], spot[1], r, f)
    }

    /** Our own app is in front: the dolls stand on its tab bar, or stay out of the way of its panels. */
    fun visit(ledge: Int?, inside: Boolean) { val h = ledge == null; this.ledge = ledge ?: 0; world.tidy = inside; lift(); if (h != crowded) { crowded = h; decide() } }
    /** A page of our own app that is there to be read: only the lead stays, and keeps to itself. */
    private val reading get() = world.tidy && world.floor < 150f
    private var ledge = 0; private var crowded = false; private var keys: Int? = null
    private fun lift() { val k = keys; world.floor = maxOf(ledge, if (k != null && k < floor) floor - k else 0).div(scale.toFloat()).coerceAtMost(world.h * 0.7f) }
    /** Something new was allowed. */
    fun news() { scope.launch { refreshBook() }; pulse.run(); borrowed = false; attend(); dive() }

    private val visible get() = !asleep && !ducked && (summoned || !crowded && !(sideways && store.hideSideways) && !(full && store.hideFull) && System.currentTimeMillis() > away)
    /** The phone is put away or shows its lock screen, which is above everything. */
    private val locked get() = asleep || context.sys<KeyguardManager>().isKeyguardLocked
    /** Somebody has called and may be at the other end of the room: things go on by ear, whatever is on the screen. */
    private var summoned = false; private var calm = 0
    private val reachable get() = visible || summoned
    private fun summon() { calm = 0; if (!summoned) { summoned = true; decide() }; main.removeCallbacks(settle); main.postDelayed(settle, 1500) }
    /** When nothing has gone on for a moment, everything is as it was before the call. */
    private val settle = object : Runnable { override fun run() {
        val busy = errand != null || listener != null || awaited != null || ringing != null || talker.busy || asking?.isActive == true || balloons.values.any { it.open }
        if (busy) calm = 0 else if (++calm > 2) { summoned = false; decide(); return }; main.postDelayed(this, 700)
    } }
    private fun decide() {
        val v = visible
        panes.values.forEach { it.hidden = !v }
        // Work goes on out of sight; its cloud and its news come back together with the dolls.
        if (!v) { if (!summoned) refuse(); if (!ducked && !summoned) stopListening(); balloons.values.forEach { it.drop() }; menu?.close() } else { errand?.let { resume(it.c) }; missed?.let { m -> missed = null; if (System.currentTimeMillis() - since < 180_000) main.postDelayed(m, 700) } }
        bars(); roll()
    }
    /** Out of sight for a moment, so that a screenshot shows the screen and nobody on it. */
    private var ducked = false
    fun screen(on: Boolean) { asleep = !on; if (!on) { if (!summoned) ear.close(); voice.hush(); ear.follow(false); hoist(null) } else { borrowed = false; pulse.run(); main.removeCallbacks(catchUp); main.postDelayed(catchUp, 900) }; decide(); attend() }
    fun hideFor(minutes: Int) { away = System.currentTimeMillis() + minutes * 60_000L; decide(); main.removeCallbacks(back); main.postDelayed(back, minutes * 60_000L) }
    private val back = Runnable { comeBack(); leader()?.react(Clip.WAVE, Sound.YES) }
    fun comeBack() { main.removeCallbacks(back); away = 0; decide() }

    // ---- Frames --------------------------------------------------------------------------------------

    private fun roll() {
        val want = panes.isNotEmpty() && (visible || panes.values.any { it.doll.state == Critter.State.LEAVING })
        if (want && !rolling) { rolling = true; last = System.nanoTime(); Choreographer.getInstance().let { it.removeFrameCallback(this); it.postFrameCallback(this) } } else if (!want) rolling = false
    }

    private var spare = false
    override fun doFrame(now: Long) {
        if (!rolling) return
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f); last = now
        var busy = 8; val lead = leader(); if (Build.VERSION.SDK_INT < 30) survey()
        for (p in panes.values.toList()) {
            val id = p.doll.model.id; val sound = playing[id]
            p.doll.puppet.talk = if (sound != null) { if (sound.over) { playing.remove(id); 0f } else sound.mouth } else (balloons[id]?.state?.murmur ?: 0f)
            p.shy = reading && p.doll !== lead && p.age > 5f && p.doll.state != Critter.State.SERVING && p.doll.state != Critter.State.LEAVING
            p.step(dt, floor, thrifty); busy = maxOf(busy, p.rate(thrifty))
            balloons[id]?.let { b -> if (b.open && p.shy) b.hide() else if (b.open) b.follow(p.screenX, p.headY, p.screenY, screenW, roof, area) }
        }
        spread(dt)
        troupe.mingle(dt)
        // On screens with more than a hundred pictures a second every other one will do, unless somebody is in your hand or in the air.
        spare = busy >= 60 && (spare || dt < 0.0098f) && panes.values.none { it.doll.state == Critter.State.HELD || it.doll.state == Critter.State.AIR || it.doll.flying }
        Choreographer.getInstance().postFrameCallbackDelayed(this, if (spare) 8 else if (busy >= 60) 0 else 1000L / busy - 14)
    }

    /** Bubbles never cover each other: an older one slides up and makes room, like messages in a chat. */
    private fun spread(dt: Float) {
        val open = balloons.values.filter { it.open && it.width > 0 }.sortedByDescending { it.born }; val gap = 3 * scale; val placed = ArrayList<Balloon>(open.size)
        for (b in open) {
            var top = b.rest
            if (!b.state.below) for (o in placed.sortedByDescending { it.goal }) if (b.x < o.x + o.width && b.x + b.width > o.x && top < o.goal + o.height + gap && top + b.height + gap > o.goal) top = o.goal - gap - b.height
            b.goal = top; b.push = approach(b.push, (b.rest - top).toFloat(), 11f, dt); b.settle(); placed += b
        }
    }

    /** On the first day a doll explains itself, one small thing at a time, and waits until each has been tried. */
    private fun teach() {
        val now = System.currentTimeMillis(); val n = store.lesson
        // Inside the app only where they stand high on the glass, so that nothing to read is covered.
        if (n > 3 || diving || now < next || store.silent || !visible || reading || talker.busy || ringing != null || menu != null || listener != null || errand != null || balloons.values.any { it.open }) return
        val c = leader() ?: return; if (c.state != Critter.State.FREE) return
        if (next == 0L) { next = now + 3500; return }
        // Nobody wants to be told a fourth time.
        if (told++ >= 3 || n == 1 && !(ear.allowed && ear.possible)) { store.lesson = n + 1; told = 0; return }
        next = now + 40_000L * told
        c.react(listOf(Clip.WAVE, Clip.LISTEN, Clip.NOD, Clip.WINK)[n]); speak(c, when (n) { 0 -> if (store.tapListens) "*Hold me!*| I like that." else "*Tap me!*| I like that."; 1 -> if (store.tapListens) "Now *tap me*| and say “tell me a joke”." else "Now *hold me*| and say “tell me a joke”."; 2 -> "Tap me *twice*| to see what else I've got."; else -> if (store.physics) "Pick me up and *let go.*| Actually, please don't." else "Put me *anywhere* you like.| I stay right there!" }, hold = 9f)
    }
    private var next = 0L; private var told = 0
    /** Lesson [n] has just been tried; the next one waits [pause] seconds. */
    private fun learned(n: Int, pause: Int) { if (store.lesson == n) { store.lesson = n + 1; told = 0; next = System.currentTimeMillis() + pause * 1000L } }

    /** Things that change slowly: battery, music, the hour, the keyboard. */
    private var battery = -1; private var charging = false; private var thrifty = false
    private val pulse = object : Runnable {
        override fun run() {
            main.removeCallbacks(this); if (asleep) return
            val hour = LocalDateTime.now().hour; senses.night = hour >= 22 || hour < 6
            senses.music = audio.isMusicActive; thrifty = power.isPowerSaveMode
            val h = Hands.now; keys = h?.keyboard; lift(); dive(); teach(); suggest(); relieve(); panes.values.forEach { remember(it.doll) }
            // A stopwatch stays in sight as long as it runs. Once it has been stopped, a minute is enough to read it.
            watch?.let { w ->
                if (!w.going && System.currentTimeMillis() - w.halted > 60_000) { watch = null; balloons.values.forEach { if (it.state.speech === w) it.hide() } }
                else if (visible && listener == null && ringing == null && menu == null && errand == null && balloons.values.none { it.open }) leader()?.let { show(it, w) }
            }
            fresh(900_000)
            main.postDelayed(this, if (h != null) 400 else 1500)
        }
    }
    fun power(level: Int, plugged: Boolean) {
        val first = battery < 0; val lead = panes.values.firstOrNull()?.doll
        senses.battery = level; senses.charging = plugged
        if (!first && lead != null && visible) {
            if (plugged && !charging) lead.react(Clip.EAT, Sound.MUNCH, Topic.CHARGING) else if (level >= 100 && battery < 100 && plugged) lead.react(Clip.PROUD, Sound.TADA, Topic.FULL) else if (level <= 15 && battery > 15 && !plugged) lead.react(Clip.OOPS, Sound.GASP, Topic.LOW)
        }
        battery = level; charging = plugged
    }

    /** Reads the phone's apps and people again if that was longer than [age] milliseconds ago. */
    private fun fresh(age: Long) { if (System.currentTimeMillis() - read > age) scope.launch { refreshBook() } }
    private var read = 0L
    /** An app came or went. When many do at once, one look at the end is enough. */
    fun shelves() { shelf?.cancel(); shelf = scope.launch { delay(1200); refreshBook() } }
    private var shelf: Job? = null
    suspend fun refreshBook() { read = System.currentTimeMillis(); val b = withContext(Dispatchers.IO) { runCatching { Phone.book(context, store) }.getOrNull() } ; if (b != null) { brain.book = b; hint() }; loaded.complete(Unit) }
    /** The first look at the phone's apps and people takes a moment; commands wait for it. */
    private val loaded = CompletableDeferred<Unit>()

    // ---- What dolls ask for --------------------------------------------------------------------------

    private fun mine(c: Critter) = store.doll(c.model.id)
    /** When somebody last touched a doll. */
    private var petted = 0L
    private fun pet() { petted = SystemClock.elapsedRealtime() }
    // With a rocket on, the ears are always open. Whoever only mumbles to itself then gets in the way of what somebody says.
    override fun sound(doll: Critter, sound: Sound) { if (sound.moves && ear.follows && !phones.on && SystemClock.elapsedRealtime() - petted > 4000) return; hum(doll, sound) }
    private fun hum(c: Critter, s: Sound, words: Int = 5, question: Boolean = false, alarm: Boolean = false) {
        if (!alarm && (!reachable || store.silent || panes[c.model.id]?.shy == true)) return
        // Nobody mumbles while somebody speaks, and with ears that never close nobody whistles then either.
        if (!alarm && s != Sound.LISTEN && (s.moves || ear.follows) && (ear.busy || ear.taken || ear.open)) return
        voice.play(c.model.id, s, c.soul, words, question, mine(c).pitch, alarm) { if (s.moves) playing[c.model.id] = it }
    }

    override fun say(doll: Critter, topic: Topic, to: Critter?) {
        if (store.silent || !visible || talker.busy || watch != null && balloons[doll.model.id]?.state?.speech === watch) return
        // On pages of our own app that are there to be read, nobody speaks unless spoken to.
        if ((reading || diving) && topic in ALOUD) return
        if (topic == Topic.TAP && !store.toldHush) voice.muffled()?.let { store.toldHush = true; speak(doll, it); return }
        val text = chatter.line(topic, doll.model.id, to?.model?.id, LocalDateTime.now().hour, senses.battery) ?: return
        speak(doll, text.replace("{other}", to?.let { mine(it).name } ?: "Somebody"), topic == Topic.REPLY || topic == Topic.MEET)
        if (chatter.party()) repeat(12) { doll.puppet.burst(Puff.CONFETTI, Spot.HEAD) }
    }

    override fun haptic(doll: Critter, strength: Float) {
        if (!store.buzz || !visible) return
        Buzz.go(context, strength)
    }

    private val ALOUD = setOf(Topic.THOUGHT, Topic.MEET, Topic.REPLY, Topic.SLEEPY, Topic.HIDING)
    private fun balloon(c: Critter) = balloons.getOrPut(c.model.id) { Balloon(context, loft, owner, store, { service.dark() }) { tapBubble(c) } }
    private val closers = HashMap<String, Runnable>()
    /** Hearing somebody out or ringing a bell: what it is working on has to wait with its news. */
    private fun taken(c: Critter) = listener === c && hearing != null || ringing === c
    private fun show(c: Critter, s: Speech, seconds: Float = 0f) {
        // A doll with a rocket is all over the place. What it hears and does stands on the bar, and its bubble is for questions and answers.
        if (diving && s is Speech.Thought) { bar.state.thought = s; balloons[c.model.id]?.let { if (it.state.speech is Speech.Thought) it.hide() }; return }
        if (!visible || panes[c.model.id]?.doll !== c) return
        val b = balloon(c); panes[c.model.id]?.let { b.follow(it.screenX, it.headY, it.screenY, screenW, roof, area) }; b.show(s)
        closers.remove(c.model.id)?.let(main::removeCallbacks)
        if (seconds > 0f) { val r = Runnable { if (b.state.speech === s) b.hide() }; closers[c.model.id] = r; main.postDelayed(r, (seconds * 1000).toLong()) }
    }
    private fun hush(c: Critter) { balloons[c.model.id]?.hide(); if (diving && errand == null && listener == null) bar.state.thought = null }

    /** Says a line: mumbles it and writes it out. */
    fun speak(c: Critter, text: String, brief: Boolean = false, chips: List<Chip> = emptyList(), hold: Float = 0f) {
        val words = Marks.words(text); hum(c, Sound.CHAT, words.coerceIn(2, if (ear.follows && !phones.on) 5 else 11), text.trimEnd().trimEnd('*', '~', '^', '_').endsWith('?'))
        show(c, Speech.Line(text, chips), if (hold > 0f) hold else (if (brief) 1.6f else 2.4f) + words * 0.36f)
    }
    private fun tapBubble(c: Critter) { val s = balloons[c.model.id]?.state?.speech; if (s is Speech.Line && s.chips.isEmpty()) hush(c) else if (s is Speech.Thought && !s.heard) ear.finish() }
    /**
     * Whether this is a moment for real words instead of mumbling. That is so for questions and trouble, with earphones
     * in, and for whoever cannot see the screen. Everything else is said the way dolls say things.
     */
    private fun worded(urgent: Boolean) = !store.silent && (urgent || chatting || summoned && (!visible || locked)) && (phones.on || voice.audible())
    /** Earphones are in: now they talk like friends do. */
    private val chatting get() = phones.on && store.pals
    /** Says it in real words, and comes back when that is over. False if there is no voice, or somebody cut in. */
    private suspend fun talk(c: Critter, text: String): Boolean = talker.say(text, c.model.id) { playing[c.model.id] = it }
    /** A word on the side while the work goes on. If the last one is still being said, this one is left out. */
    private var aside: Job? = null
    private fun remark(c: Critter, text: String) { if (aside?.isActive != true) aside = scope.launch { talk(c, text) } }
    /** Something that has to be understood: in real words if possible, and written down in any case. */
    private fun report(c: Critter, text: String, chips: List<Chip> = emptyList(), hold: Float = 0f) {
        if (!worded(true)) { speak(c, text, chips = chips, hold = hold); return }
        show(c, Speech.Line(text, chips), if (hold > 0f) hold else Speech.reading(text) + 2f); aside?.cancel(); aside = scope.launch { talk(c, text) }
    }
    /** Tries out the voice that is set. */
    fun sample() { leader()?.let { c -> scope.launch { talk(c, "Hi, I'm ${mine(c).name}.| Is this how you *imagined* me?") } } }

    /** In Silent Mode only written, otherwise with a mumble. */
    private fun tell(c: Critter, text: String, chips: List<Chip> = emptyList(), hold: Float = 0f) { val h = if (hold > 0f) hold else Speech.reading(text) + (if (chips.isEmpty()) 0f else 3f); if (store.silent) show(c, Speech.Line(text, chips), h) else speak(c, text, chips = chips, hold = h) }

    // ---- Doll physics --------------------------------------------------------------------------------

    /** Has had enough: somebody else takes over for five minutes, and the clock is running. */
    override fun fedUp(doll: Critter) {
        val id = doll.model.id; val cover = store.standIn()
        if (cover == null || !visible) { say(doll, Topic.GRUMPY); return }
        chatter.line(Topic.FED_UP, id)?.let { tell(doll, it.replace("{other}", cover.name), hold = 2.5f) }
        main.postDelayed({
            if (panes[id]?.doll !== doll || store.doll(cover.id).out) return@postDelayed
            val gone = mine(doll).name; mine(doll).home = (doll.x / world.w).coerceIn(0.1f, 0.9f)
            greeting[cover.id] = { c ->
                c.react(Clip.SALUTE, Sound.YES); chatter.line(Topic.STAND_IN, cover.id)?.let { tell(c, it.replace("{other}", gone), hold = 4f) }
                // The clock comes up once that has been read.
                main.postDelayed({ store.shifts.firstOrNull { it.cover == cover.id }?.let { s -> if (panes[cover.id]?.doll === c && !taken(c) && errand?.c !== c) show(c, Speech.Watch("Standing in for $gone", s.until) { listOf(Chip("Call $gone back") { hush(c); store.callBack(s.away) }, Chip("Fine", true) { hush(c) }) }, 12f) } }, 4300)
            }
            store.swap(id, cover.id)
        }, 2600)
    }
    private var changing = false
    /** Breaks that are over: the stand-in says goodbye and the other one comes back in a better mood. */
    private fun relieve() {
        val s = store.shifts.firstOrNull { it.until <= System.currentTimeMillis() } ?: return; if (changing) return
        fun back() { changing = false; greeting[s.away] = { c -> c.react(Clip.LOVE, Sound.AWW, Topic.BACK) }; store.turn() }
        val c = panes[s.cover]?.doll; if (c == null || !visible || taken(c) || errand?.c === c) { if (errand?.c !== c || c == null) back(); return }
        changing = true; c.react(Clip.WAVE, Sound.YES); chatter.line(Topic.SHIFT_OVER, s.cover)?.let { tell(c, it.replace("{other}", store.doll(s.away).name), hold = 2.4f) }; main.postDelayed({ if (changing) back() }, 2500)
    }

    // ---- Fingers -------------------------------------------------------------------------------------

    private fun toWorld(rawX: Float, rawY: Float) = rawX / scale to (floor - rawY) / scale
    private var listener: Critter? = null
    private var sinceTap = 0L
    /** Whoever is being held down right now. Getting hold of the microphone can take longer than that. */
    private var finger: Critter? = null

    override fun tap(p: Pane) {
        menu?.close(); pet()
        if (ringing != null) { stopRinging(); return }
        if (refuse()) return
        if (listener === p.doll && ear.open) { ear.finish(); return }
        if (talker.busy) { talker.hush(); return }
        if (store.tapListens) { listen(p.doll, false); return }
        learned(0, 7)
        // At work for you: a tap shows how far it has got, and disturbs nothing.
        val e = errand; if (e != null && e.c === p.doll) { haptic(p.doll, 0.2f); show(e.c, e.thought) } else p.doll.poke()
    }
    override fun doubleTap(p: Pane) { pet(); learned(2, 12); refuse(); hush(p.doll); voice.hush(); talker.hush(); openMenu(p) }
    override fun hold(p: Pane) { menu?.close(); pet(); if (ringing != null) { stopRinging(); return }; if (store.tapListens && refuse()) return; haptic(p.doll, 0.6f); sinceTap = System.currentTimeMillis(); finger = p.doll; if (store.tapListens) { learned(0, 7); p.doll.poke() } else listen(p.doll, true) }
    override fun letGo(p: Pane) {
        finger = null; if (listener !== p.doll) return
        // A short hold means "listen", a long one works like a walkie-talkie.
        hearing?.held = false; ear.held = false; if (!ear.open) return
        if (System.currentTimeMillis() - sinceTap > 1400) ear.finish()
    }
    override fun grab(p: Pane, rawX: Float, rawY: Float) { finger = null; pet(); learned(3, 0); refuse(); menu?.close(); stopListening(); hush(p.doll); val (x, y) = toWorld(rawX, rawY); p.doll.grab(x, y) }
    override fun drag(p: Pane, rawX: Float, rawY: Float) { val (x, y) = toWorld(rawX, rawY); p.doll.dragTo(x, y) }
    override fun drop(p: Pane) { pet(); p.doll.drop(); remember(p.doll); val d = mine(p.doll); if (d.home != p.doll.home) d.home = p.doll.home; errand?.let { e -> if (e.c === p.doll && !taken(e.c)) main.postDelayed({ if (errand === e) show(e.c, e.thought) }, 900) } }

    private var menu: MenuWindow? = null
    private fun openMenu(p: Pane) {
        if (menu != null) { menu?.close(); return }
        val c = p.doll; val d = mine(c); c.wait(Clip.STAND)
        val items = ArrayList<MenuItem>()
        if (errand != null) items += MenuItem("stop", "Stop it", true) { halt() }
        items += MenuItem("mic", "Talk") { listen(c, false) }
        items += MenuItem(if (store.silent) "sound" else "mute", if (store.silent) "Unmute" else "Silent", store.silent) { store.silent = !store.silent; c.release() }
        items += MenuItem("hanger", "Dress up") { openApp("dress/${d.id}") }
        val still = c.pinned || c.edge != 0; items += MenuItem("pin", if (still) "Walk about" else "Stay here", still) { c.release(); if (still) c.roam() else { c.stay(); c.react(Clip.SALUTE, Sound.YES) }; remember(c) }
        if (io.github.aamir21007.dolls.BuildConfig.HANDS) items += MenuItem("rocket", "Skydive", store.skydive) { c.release(); order(if (store.skydive) "turn off skydive mode" else "turn on skydive mode") }
        items += MenuItem("fall", "Physics", store.physics) { c.release(); order(if (store.physics) "turn off doll physics" else "turn on doll physics") }
        items += MenuItem("moon", "Nap") { c.release(); c.sleepNow() }
        items += MenuItem("clock", "Hide 10 min") { hideFor(10) }
        if (panes.size > 1) items += MenuItem("home", "Send home") { d.out = false }
        items += MenuItem("gear", "Settings") { openApp("settings") }
        val t = java.time.LocalTime.now(); val next = store.later.minByOrNull { it.at }
        val shift = store.shifts.firstOrNull { it.cover == d.id }
        val hint = if (shift != null) "${store.doll(shift.away).name} back in " + Times.show(((shift.until - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(1)) else if (next != null) (next.what.ifBlank { if (next.timer) "Timer" else "Reminder" }) + " in " + Times.show(((next.at - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(1)) else "${Times.clock(t, android.text.format.DateFormat.is24HourFormat(context))} · ${senses.battery}%"
        menu = MenuWindow(context, store, service.dark(), d.name, hint, items) { menu = null; if (errand?.c === c) resume(c) else if (c.state == Critter.State.SERVING && !taken(c) && balloons[c.model.id]?.open != true) c.release() }.also { it.open(p.screenX, p.headY, p.screenY, screenW, roof) }
    }
    fun openApp(where: String) { context.startActivity(Intent(context, MainActivity::class.java).putExtra("go", where).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }

    // ---- Listening -----------------------------------------------------------------------------------

    private fun leader() = (panes[store.lead] ?: panes.values.firstOrNull())?.doll
    /** From the notification, a tile, a shortcut or a button on the earphones. */
    fun talk() { if (locked || phones.on) summon(); comeBack(); (listener ?: leader())?.let { listen(it, false) } }

    /** The words that are being said right now, in the cloud above whoever is listening. */
    private var hearing: Speech.Thought? = null
    private fun names() = store.out.associate { it.id to listOf(it.name, it.model.name).distinct() }

    /** [since]: the doll was called by name, in a sentence that began there, and [until] is about where the name ended. [brief]: a talk goes on, but nobody has to say anything. */
    fun listen(c: Critter, held: Boolean, since: Long = -1L, brief: Boolean = false, until: Long = since) {
        stopRinging(); menu?.close(); stopListening()
        balloons.values.forEach { if (it !== balloons[c.model.id] && it.state.speech !== errand?.thought) it.hide() }
        if (!ear.allowed) { c.succeed(Clip.SHRUG); speak(c, "I need to *borrow the microphone* first.", chips = listOf(Chip("Allow", true) { hush(c); openApp("allow/mic") }), hold = 9f); return }
        if (!ear.possible) { c.fail(); speak(c, "This phone has no *speech service.*| The Google app brings one!", hold = 8f); return }
        if (!service.canHear()) { service.needEars { listen(c, held) }; return }
        // Whoever is at work goes on with it, quietly, behind these words.
        fresh(20_000); learned(1, 14); voice.hush(); talker.hush(); lend(c, since < 0 && !brief); easy = since >= 0 || brief; scribe.warm(); look()
        val by = names()[c.model.id].orEmpty(); hearing?.held = held && finger === c; if (!brief) hearing?.let { show(c, it) }
        ear.start(since = since, brief = brief, cut = if (since >= 0) Ear.Call(until) { Names.after(it, c.model.id, by) } else null); ear.held = held && finger === c
        if (worded(true)) talker.warm()
        // In the middle of a sentence nobody wants to hear a "hm?".
        if (since >= 0) main.postDelayed({ if (listener === c && hearing?.words.isNullOrEmpty() && mic.level < 0.4f) hum(c, Sound.LISTEN) }, 450)
    }
    /** All ears for whatever comes next. */
    private fun lend(c: Critter, sound: Boolean = true) { asking?.cancel(); sensed.clear(); listener = c; easy = false; c.listen(); if (sound) hum(c, Sound.LISTEN); hearing = Speech.Thought().also { it.stop = { stopListening() } } }
    /** Nobody minds if nothing is said now. */
    private var easy = false

    // ---- Answering to a name -------------------------------------------------------------------------

    private var awaiting: Map<String, List<String>> = emptyMap(); private var tuning: Job? = null; private var borrowed = false
    /** Everyone who is out listens for "hey" and their name, if that is wanted. */
    private fun attend() {
        val want = ear.allowed && ear.possible && (store.answers == 2 || store.answers == 1 && (!asleep || phones.on))
        // After a restart Android hands over the microphone only once something of ours can be seen.
        if ((want || diving && ear.allowed && !asleep) && !service.canHear() && !borrowed && !locked) { borrowed = true; service.needEars { attend(); follow() } }
        val who = if (want && service.canHear()) names().filterKeys { it in panes } else emptyMap()
        phones.hold(who.isNotEmpty() && store.afar); if (who == awaiting) return
        awaiting = who; tuning?.cancel(); tuning = scope.launch { mic.listen(if (who.isEmpty()) emptyList() else withContext(Dispatchers.Default) { Talker.sounds(context).calls(who) }) }
    }
    /** "Hey Miso!" The sentence it was part of began at [since], and [at] is where that was noticed: between a seventh and two thirds of a second after the name. */
    private fun called(id: String, since: Long, at: Long) {
        val c = panes[id]?.doll ?: return
        // The phone's loudspeaker has just said that name itself, or somebody is being listened to already.
        if (ear.open || c.state == Critter.State.LEAVING || c.state == Critter.State.HELD || !phones.on && talker.said(names()[id].orEmpty())) return
        android.util.Log.i("dolls", "called $id"); stopRinging(); summon(); if (away > System.currentTimeMillis()) comeBack()
        // Ears that never close have heard it as well, and are writing the rest of the sentence down already.
        if (ear.follows) { callee = id; firm = false; calledTo = at - NOTICED; addressed = SystemClock.elapsedRealtime() + 9000; prick(c); return }
        listen(c, false, since, until = at - NOTICED)
    }
    /** Earphones were put in or taken out, or music has begun or stopped in them. */
    private fun plugged() {
        attend(); if (!phones.on || !chatting || store.toldPhones || !visible || store.silent) return
        val c = leader() ?: return; if (errand != null || listener != null || store.answers == 0 || !service.canHear()) return
        store.toldPhones = true; val text = "Ooh, it's *cosy* in your ears!| Say “Hey ${mine(c).name}” whenever you want to talk."; c.succeed(Clip.WAVE); show(c, Speech.Line(text), 12f); scope.launch { talk(c, text) }
    }
    /** For trying it out without a microphone: the voice of a doll calls, and the ears hear it. */
    fun echo(text: String, earphones: Boolean) { if (Phones.pretend != earphones) { Phones.pretend = earphones; phones.look() }; if (text.isNotEmpty()) talker.make(text, "miso") { v -> android.util.Log.i("dolls", "echo ${v.size}"); mic.play(ShortArray(8000)); mic.play(ShortArray(v.size * 2 / 3) { i -> val at = i * 1.5f; val k = at.toInt(); ((v[k] + (v.getOrElse(k + 1) { 0f } - v[k]) * (at - k)) * 9000).toInt().toShort() }); mic.play(ShortArray(16000)) } }

    /** How far somebody has got with their sentence. Thinking about that takes a moment, so it happens on the side. */
    private val sensed = HashMap<String, Heard.Sense>(); private var sensing = ""
    private fun sense(said: String): Heard.Sense {
        sensed[said]?.let { return it }
        if (sensing != said) { sensing = said; scope.launch { val x = withContext(Dispatchers.Default) { runCatching { brain.sense(said) }.getOrDefault(Heard.Sense.WORDS) }; sensed[said] = x; if (sensing == said) sensing = "" } }
        return Heard.Sense.WORDS
    }
    /** Ears shut; whatever was said is forgotten. */
    private fun stopListening() { ear.close(); val c = listener ?: return; val t = hearing; listener = null; hearing = null; c.puppet.level = 0f; if (t != null) leave(c, t) }
    /** Takes a cloud away again. The doll goes back to its work, or to whatever it likes. */
    private fun leave(c: Critter, t: Speech.Thought) { if (balloons[c.model.id]?.state?.speech === t) hush(c); if (errand?.c === c) resume(c) else if (c.state == Critter.State.SERVING && ringing !== c) c.release() }

    override fun partial(text: String) { val c = listener ?: return murmur(text); hearing?.let { it.hear(text); if (balloons[c.model.id]?.state?.speech !== it) show(c, it) } }
    override fun level(value: Float) { if (diving) bar.state.level = value; val t = hearing ?: return; listener?.puppet?.level = value; t.level = value }
    override fun done(guesses: List<String>, sound: Ear.Sound?) { val c = listener ?: return; val t = hearing; listener = null; hearing = null; c.puppet.level = 0f; hear(c, guesses, t ?: Speech.Thought(), doubt = !ear.named, spoken = true, sound = sound) }
    override fun lost() { val c = listener ?: return; hum(c, Sound.LISTEN) }
    override fun trouble(what: Ear.Trouble) {
        val c = listener ?: return; val t = hearing
        // The line went dead in the middle of a sentence: what has arrived is worth trying.
        if (t != null && t.words.isNotBlank() && what != Ear.Trouble.MIC) { done(listOf(t.words), null); return }
        listener = null; hearing = null; c.puppet.level = 0f
        if (easy && awaited == null && what == Ear.Trouble.NOTHING) { if (t != null) leave(c, t); return }
        // No answer yet: the question stays where it is, and a tap opens the ears again.
        if (awaited != null && what == Ear.Trouble.NOTHING) { posed?.let { hum(c, Sound.HUH); c.wait(Clip.THINK); show(c, it, 40f) }; return }
        when (what) {
            Ear.Trouble.NOTHING -> { hum(c, Sound.NOPE); c.succeed(Clip.SHRUG); if (store.silent) hush(c) else report(c, chatter.pick(Lines.nothing)) }
            Ear.Trouble.MIC -> { c.fail(); report(c, "Something else is using the *microphone.*") }
            Ear.Trouble.NETWORK -> { c.fail(); report(c, "I can't hear without *internet* here.| Offline listening is in my settings!", chips = listOf(Chip("Type instead", true) { hush(c); openApp("type/") }, Chip("Okay") { hush(c) }), hold = 9f) }
            Ear.Trouble.NONE -> { c.fail(); report(c, "This phone has no *speech service.*") }
            Ear.Trouble.OFFLINE -> { c.fail(); report(c, "I have no *offline ears* for this yet.| Use the phone's usual ones?", chips = listOf(Chip("Yes, do", true) { store.onPhone = false; listen(c, false) }, Chip("No") { hush(c); c.release() }), hold = 12f) }
            Ear.Trouble.BUSY -> { c.fail(); report(c, "My ears are *busy.*| Try once more?") }
        }
        if (errand?.c === c) main.postDelayed({ if (balloons[c.model.id]?.open != true) resume(c) }, 3500)
    }

    private var asking: Job? = null
    /** Puts a question, and opens the ears again by itself once that has been read. [other]: maybe it was the other language. */
    private fun inquire(c: Critter, text: String, chips: List<Chip>, other: Boolean = false, open: () -> Boolean) {
        val real = worded(true); c.wait(Clip.THINK); posed = Speech.Line(text, chips); if (!real) hum(c, Sound.CHAT, Marks.words(text).coerceIn(2, 11), true); show(c, posed!!, 60f); asking?.cancel()
        // Whoever cannot see the buttons is told what stands on them.
        val all = if (visible && !locked || chips.size < 3) text else text + "| " + chips.dropLast(1).joinToString(", ") { it.label } + "?"
        asking = scope.launch {
            if (!real || !talk(c, all)) delay(if (diving) 500L else 1000 + Marks.words(text) * 120L)
            if (open() && reachable && ringing == null && listener == null && ear.allowed && service.canHear()) { asking = null; lend(c); if (chips.size < 2) hearing?.let { show(c, it) }; ear.start(other = other) }
        }
    }

    // ---- Asking back in the middle of a job ----------------------------------------------------------

    /** Whoever is waiting for an answer: the next thing that is said, typed or tapped goes there. */
    private var awaited: CompletableDeferred<List<String>?>? = null
    private var posed: Speech.Line? = null
    /** Asks and waits. Null means "never mind", or no answer for a long time. */
    private suspend fun question(e: Errand, text: String, options: List<String> = emptyList(), other: Boolean = false): List<String>? {
        while (taken(e.c) || !reachable) delay(150); val c = e.c
        // Somebody has gone on talking meanwhile. Either that is the answer already, or it is the next wish, and wishes do not wait behind a question.
        queue.firstOrNull()?.let { n ->
            if (replies(n, options)) { queue.removeFirst(); waiting(); if (balloons[n.c.model.id]?.state?.speech === n.thought) hush(n.c); if (n.c !== c) leave(n.c, n.thought); return n.said }
            val short = text.split('|').firstOrNull { !it.trim().trimEnd('*', '~', '^', '_').endsWith("?") } ?: text
            c.fail(); speak(c, short.trim(), hold = 2.2f); delay(if (diving) 1300 else 2200); return null
        }
        val answer = CompletableDeferred<List<String>?>(); awaited = answer; android.util.Log.i("dolls", "asks back")
        inquire(c, text, options.take(4).map { o -> Chip(o, o == options[0]) { answer.complete(listOf(o)) } } + Chip("Never mind") { answer.complete(null) }, other) { awaited === answer }
        try { return withTimeoutOrNull(if (diving) 40_000 else 75_000) { answer.await() } } finally { if (awaited === answer) { awaited = null; posed = null; asking?.cancel(); if (listener === c && ear.open) stopListening() }; if (errand === e && !taken(c)) { hush(c); show(c, e.thought) } }
    }

    /** Whether [n] was said as an answer rather than as something new: it makes no sense alone, or is one of the [options]. */
    private fun replies(n: Errand, options: List<String>): Boolean {
        val t = plain(n.said[0]); val p = n.plan; if (SKIP.matches(t) || p == null || brain.unsure(p) || p.steps.any { it is Act.Huh } || p.steps.all { it is Act.Say || it is Act.TapNumber }) return true
        return options.any { Like.score(t.lowercase(), it) > 0.86f } || Hands.now?.numbered == true && Numbers.all(t.lowercase().removePrefix("number ")) != null
    }

    private suspend fun think(said: List<String>, open: Act.Ask? = null): Plan? = gate.withLock { brain.open = open; withContext(Dispatchers.Default) { runCatching { brain.understand(said) }.getOrNull() } }

    /** Something is missing or made no sense: asks, and gives back what to do instead. Null if there is nothing to go on. */
    private suspend fun clear(e: Errand, a: Act): List<Act>? {
        val ask = a as? Act.Ask ?: (a as? Act.Cannot)?.ask; val lost = (a as? Act.Huh)?.said?.let(::plain)
        var text = ask?.question ?: chatter.pick(Lines.unknown).replace("{said}", lost.orEmpty())
        repeat(3) { n ->
            val said = question(e, text, ask?.options ?: if (n == 0) emptyList() else listOf("Search the web"), other = lost != null && n < 2) ?: return null.also { if (ask != null) brain.open = ask }
            val p = think(said, ask)
            if (p != null && p.steps.all { it is Act.Cancel }) { halt(e); throw CancellationException("stopped") }
            if (lost != null && WEB.matches(said[0].trim())) return listOf(Act.Search(lost, Where.WEB))
            if (p != null && !brain.unsure(p) && p.steps.none { it is Act.Huh }) { if (lost != null) learn(e, lost, said[0], p); return p.steps }
            // Between friends one may just as well change the subject.
            if (lost != null && chatting) pal.reply(plain(said[0]), mine(e.c).name)?.let { r -> e.ends = r.last; if (store.you != pal.you) store.you = pal.you; return listOf(Act.Say(r.text, "NOD")) }
            text = if (ask != null) "Sorry, that went *past* me.| ${ask.question}" else chatter.pick(Lines.still)
        }
        present(e, Outcome(false, chatter.pick(Lines.given), Clip.SHRUG, quiet = false)); delay(1500); return null
    }
    private fun plain(said: String) = said.replace(Regex("\\s*¦\\s*"), " ").trim()

    /** A new way of saying something: next time nobody has to ask. It can be seen and changed on the Tricks page. */
    private fun learn(e: Errand, said: String, means: String, p: Plan) {
        val words = said.count { it == ' ' } + 1; if (words !in 2..9 || store.recipes.any { r -> r.says.any { it.equals(said, true) } }) return
        if (p.steps.any { it is Act.Send || it is Act.Call || it is Act.Ask || it is Act.Cannot || it is Act.Cancel || it is Act.Again || it is Act.Look || it is Act.Type || it is Act.Note || it is Act.Remind || it is Act.At || it is Act.Quit || it is Act.TapNumber }) return
        store.recipes = store.recipes + Recipe(said.replaceFirstChar { it.uppercase() }, listOf(said), listOf(plain(means))); e.learned = true; scope.launch { refreshBook() }
    }

    // ---- Doing ---------------------------------------------------------------------------------------

    /** Something that has been asked for, from the first word to the last step. */
    private class Errand(var c: Critter, var said: List<String>, val thought: Speech.Thought, /** It came in through the ears. */ val spoken: Boolean = false) { var plan: Plan? = null; /** Steps it has talked about. */ var told = 0; /** Now there is something to hear or to do; no time for a chat. */ var ends = false; /** It now knows a new way of saying this. */ var learned = false; /** An answer has settled which way a message goes. */ var texted = false; /** All is done, only the last words are still being said. */ var closing = false; /** Somebody has talked into them. */ var cut = false }
    /** What is being done right now. Only "stop" ends it early; everything else that is said meanwhile waits in the [queue]. */
    private var errand: Errand? = null
    private var job: Job? = null
    private val queue = ArrayDeque<Errand>()
    /** Sentences are thought about one at a time, in the order they were said. */
    private val gate = Mutex()
    private var before: List<String> = emptyList()

    /** A typed or tapped command. */
    fun order(text: String) { comeBack(); leader()?.let { hear(it, listOf(text), Speech.Thought()) } }

    /** [doubt]: its name may have come up by chance, in a talk that has nothing to do with it. */
    private fun hear(first: Critter, guesses: List<String>, thought: Speech.Thought, doubt: Boolean = false, spoken: Boolean = false, sound: Ear.Sound? = null, ready: Plan? = null) {
        // Somebody is waiting for exactly this.
        awaited?.let { a -> if (a.complete(guesses)) { if (balloons[first.model.id]?.state?.speech === thought) hush(first); return } }
        // "Shall I put some music on?" "Yes!"
        val said = if (chatting) pal.taken(guesses[0])?.let { listOf(it) } ?: guesses else guesses
        // "Miso, dance!" is for Miso.
        val c = said.take(4).firstNotNullOfOrNull { Names.called(it, names()) }?.let { panes[it.id]?.doll } ?: first; if (c !== first) leave(first, thought)
        val e = Errand(c, said.map { it.replace(MEANT, "").ifBlank { it } }, thought, spoken); val sight = if (diving) null else look()
        val offered = idea != null; if (offered) { idea = null; ignored = 0; nextIdea = SystemClock.elapsedRealtime() + 240_000; balloons.values.forEach { it.hide() }; talker.hush() }
        val idle = errand == null; thought.heard(plain(guesses[0])); thought.stop = { halt(e) }; if (idle) { asking?.cancel(); c.wait(Clip.HEARD) }; show(c, thought)
        scope.launch {
            withTimeoutOrNull(5000) { loaded.await() }
            // Whoever speaks has been listened to, and everything was read meanwhile. Typed words come without a warning.
            if (System.currentTimeMillis() - read > 60_000) { val j = scope.launch { refreshBook() }; withTimeoutOrNull(1200) { j.join() } }
            gate.withLock {
                sight?.let { withTimeoutOrNull(500) { it.join() } }
                e.plan = ready ?: withContext(Dispatchers.Default) { runCatching { brain.understand(e.said) }.getOrNull() }
                if (ready == null) reconsider(e, sound)
                // "No, thanks": then it keeps its ideas to itself for a good while.
                if ((offered || late != null) && e.plan?.steps?.firstOrNull() is Act.Say) nextIdea = SystemClock.elapsedRealtime() + 1_500_000
                if (brain.open !== late) late = null
                // "Stop", while nothing is going on but a song: then the song is meant.
                if (idle && !offered && songOnly(e.plan)) e.plan = Plan(listOf(Act.Media(Key.PAUSE)), 1f, e.said[0])
                val plan = e.plan
                if (doubt && (brain.unsure(plan) || plan?.steps?.any { it is Act.Huh } == true)) { leave(c, thought); return@withLock }
                // "Stop!" is the one thing that never waits for its turn.
                if (plan != null && plan.steps.all { it is Act.Cancel } && errand != null) { halt(); return@withLock }
                val now = errand; if (now == null) { begin(e); return@withLock }
                queue.addLast(e); waiting(); if (now.closing && talker.busy) { now.cut = true; talker.hush() }; if (e.c !== now.c) { e.thought.step("Right after ${mine(now.c).name}"); e.c.succeed(Clip.NOD) }
                main.postDelayed({ if (errand !== e) { if (e.c !== errand?.c) { if (balloons[e.c.model.id]?.state?.speech === e.thought) hush(e.c) } else resume(e.c) } }, 1100)
            }
        }
    }
    private fun songOnly(p: Plan?) = p != null && p.steps.isNotEmpty() && p.steps.all { it is Act.Cancel } && ringing == null && watch?.going != true && audio.isMusicActive
    /** Makes no sense in English? Then it may have been Hindi, or the other way round. The phone listens to the same sound once more. */
    private suspend fun reconsider(e: Errand, sound: Ear.Sound?) {
        if (store.tongue != Tongue.BOTH) return; val plan = e.plan
        if (plan != null && !brain.unsure(plan) && plan.steps.none { it is Act.Huh }) { if (e.spoken) tongue(dolls.brain.Hindi.devanagari(plan.heard)); return }
        if (sound == null || !ear.asks) return
        val hindi = store.lately != Ear.HINDI; e.thought.step("Listening once more"); val more = ear.again(sound, hindi); if (more.isEmpty()) return
        val p = withContext(Dispatchers.Default) { runCatching { brain.understand(more) }.getOrNull() }
        if (p != null && !brain.unsure(p) && p.steps.none { it is Act.Huh }) { e.plan = p; e.said = more; e.thought.heard(plain(more[0])); tongue(hindi) } else if (hindi) e.said = e.said + more
    }
    /** Which of two languages was understood. The other one has to be right a few times in a row to take over again. */
    private fun tongue(hindi: Boolean) { if (hindi) { english = 0; store.lately = Ear.HINDI } else if (store.lately == Ear.HINDI && ++english >= 3) { english = 0; store.lately = "" } }
    private var english = 0

    private fun waiting() { errand?.thought?.next = queue.joinToString(", ") { "“" + plain(it.said[0]) + "”" } }

    private fun begin(e: Errand) {
        errand = e; e.thought.stop = { halt(e) }; waiting(); android.util.Log.i("dolls", "busy")
        job = scope.launch(start = CoroutineStart.LAZY) {
            try { if (balloons[e.c.model.id]?.state?.speech !== e.thought && !taken(e.c)) show(e.c, e.thought); fulfil(e) }
            catch (x: CancellationException) { throw x } catch (x: Exception) { android.util.Log.w("dolls", "errand", x); present(e, Outcome(false, chatter.pick(Lines.oops), quiet = false)) }
            if (errand !== e) return@launch
            errand = null; val next = queue.removeFirstOrNull()
            // Whoever waits lets the last line be read first, unless somebody has already gone on talking.
            if (next != null) { errand = next; delay(if (diving) 120 else if (e.cut) 200 else 900); if (errand === next) begin(next); return@launch }
            if (diving) { bar.state.thought = null; served = SystemClock.elapsedRealtime() }
            android.util.Log.i("dolls", "free"); freeAt = SystemClock.elapsedRealtime(); if (chatting && e.spoken && !e.ends && listener == null && ringing == null && !ear.follows) listen(e.c, false, brief = true)
        }.also { it.start() }
    }

    /** "Stop!": what is being done ends here, and what was waiting is forgotten. */
    private fun halt(only: Errand? = null) {
        refuse(); val e = errand; if (e == null || only != null && only !== e) { if (only != null) { queue.remove(only); waiting(); leave(only.c, only.thought) }; return }
        queue.clear(); errand = null; android.util.Log.i("dolls", "free"); asking?.cancel(); tending?.cancel(); brain.open = null; job?.cancel(); job = null; Hands.now?.numbers(false); bar.state.thought = null
        if (taken(e.c)) return
        e.c.succeed(Clip.NOD); talker.hush(); aside = null; if (store.silent) hush(e.c) else speak(e.c, chatter.pick(Lines.cancel))
    }
    /** Back to work after something else had the doll's attention. */
    private fun resume(c: Critter) { val e = errand ?: return; if (e.c !== c || taken(c)) return; show(c, e.thought); if (c.state == Critter.State.FREE || c.state == Critter.State.SERVING) c.work() }

    /** The next thing it does for somebody: written into its cloud, and played. */
    private fun step(e: Errand, what: String, clip: Clip = Clip.WORK) {
        e.thought.step(what); val c = e.c; if (taken(c)) return
        if (c.state != Critter.State.HURT && c.state != Critter.State.AIR) when (clip) { Clip.WORK -> c.work(); Clip.SEARCH -> c.search(); Clip.THINK -> c.ponder(); else -> c.wait(clip) }
        if (balloons[c.model.id]?.state?.speech !== e.thought) show(c, e.thought)
    }

    /** Good news that nobody could see yet, because the dolls were out of sight. */
    private var missed: (() -> Unit)? = null; private var since = 0L
    /** Says how it went, as soon as the doll has a mouth free for it. [again]: it has been said before, but nobody could see it. */
    private suspend fun present(e: Errand, r: Outcome, trick: Boolean = false, again: Boolean = false) {
        while (taken(e.c)) delay(120); val c = e.c; val line = r.say ?: if (trick || !r.ok) null else chatter.pick(Lines.done)
        val paper = r.paper; val aloud = if (paper != null) (r.say?.takeIf { it.isNotBlank() } ?: paper.title) + "| " + (if (visible && !locked) emptyList() else paper.lines.take(3)).joinToString("| ") { "$it." } else line
        val real = !again && aloud != null && (r.say != null || paper != null || !visible || chatting && e.spoken) && worded(!r.ok); if (real) aside?.join()
        if (!visible) {
            if (real) talk(c, aloud!!)
            if (!r.quiet && (r.say != null || paper != null) && (!real || paper != null)) { since = System.currentTimeMillis(); missed = { scope.launch { present(e, r, trick, real) } } }; return
        }
        // Flying home is answer enough when something simple has just been done.
        val plain = diving && r.ok && r.say == null && paper == null && r.clip == null && r.chips.isEmpty(); if (plain) { if (c.away) { c.release(); hush(c) } else { c.succeed(Clip.NOD); hush(c) }; return }
        if (!trick) if (r.ok) c.succeed(r.clip ?: Clip.DONE) else { c.fail(); if (!real) hum(c, Sound.NO) }
        if (paper != null) { if (!real) hum(c, Sound.CHAT, 7); show(c, paper, 60f); if (real) talk(c, aloud!!); return }
        val hold = if (r.quiet) 0f else Speech.reading(line.orEmpty()) + if (r.chips.isEmpty()) 1f else 5f
        if (line == null || store.silent && r.quiet) hush(c)
        else if (!real) speak(c, line, brief = r.say == null, chips = r.chips, hold = hold)
        else { val l = Speech.Line(line, r.chips); show(c, l, 60f); val t = System.currentTimeMillis(); if (!talk(c, line)) { if (balloons[c.model.id]?.state?.speech !== l) return; if (System.currentTimeMillis() - t < 400) { speak(c, line, chips = r.chips, hold = hold); return } }; if (balloons[c.model.id]?.state?.speech === l) show(c, l, if (r.chips.isEmpty()) 1.6f else 6f) }
    }

    /** Gets it done, whatever that takes: with its own wits, with a look into the internet, or by asking what was meant. */
    private suspend fun fulfil(e: Errand) {
        var plan = e.plan; if (plan == null || plan.steps.none { it is Act.Again }) before = e.said
        // Nobody can be found in an address book that is closed: ask Android for it, then go on.
        if (plan != null && plan.steps.any { (it as? Act.Cannot)?.ask?.gap == Gap.PERSON } && !Phone.contacts(context)) { step(e, "Opening the address book"); if (Blink.allow(context, android.Manifest.permission.READ_CONTACTS)) { refreshBook(); plan = think(e.said) ?: plan } }
        val question = (plan?.steps?.singleOrNull() as? Act.Look)?.what
        if (question != null && store.looksUp && !mind.online) {
            wishes += Wish(e.said, System.currentTimeMillis()); if (wishes.size > 3) wishes.removeAt(0); val w = wishes.last()
            present(e, Outcome(true, "No *internet* right now.| I'll find out as soon as it's back!", Clip.SHRUG, quiet = false, chips = listOf(Chip("Good", true) { hush(e.c) }, Chip("Forget it") { wishes.remove(w); hush(e.c) }))); return
        }
        if (plan == null || question == null && brain.unsure(plan)) {
            if (chatting) pal.reply(plain(e.said[0]), mine(e.c).name)?.let { r -> e.ends = r.last; if (store.you != pal.you) store.you = pal.you; e.closing = true; present(e, Outcome(true, r.text, Clip.NOD, quiet = false, chips = r.offer?.let { o -> listOf(Chip("Yes!", true) { hush(e.c); order(o) }, Chip("Not now") { hush(e.c) }) }.orEmpty())); return }
            hum(e.c, Sound.HMM); perform(e, Plan(listOf(Act.Huh(plain(e.said[0]))), 1f, e.said[0]))
        } else perform(e, plan)
    }

    /** Something was found out: says it, or pins it on the notepad if it is longer. */
    private fun news(c: Critter, f: Found): Outcome {
        val chips = ArrayList<Chip>(); if (f.guessed.isNotEmpty()) chips += Chip("Not ${f.guessed}?") { hush(c); openApp("town") }
        if (f.link.isNotEmpty()) chips += Chip(if (f.source.length in 1..14) f.source else "Read more") { hush(c); browse(f.link) }
        if (f.lines.isEmpty()) return Outcome(true, f.say, quiet = false, chips = chips)
        return Outcome(true, f.say, quiet = false, paper = Speech.Paper(f.title.ifBlank { Marks.plain(f.say) }, f.lines, chips + Chip("Thanks", true) { hush(c); c.release() }) { i -> f.links.getOrNull(i)?.let { hush(c); browse(it) } })
    }
    private fun browse(url: String) { Phone.open(context, Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }

    /** Questions that came while there was no internet. */
    private class Wish(val said: List<String>, val at: Long)
    private val wishes = ArrayList<Wish>()
    private val wires = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(n: Network) { main.postDelayed({ connected() }, 2000) } }
    private fun connected() {
        if (!mind.online) return; val all = wishes.filter { System.currentTimeMillis() - it.at < 1_800_000 }; wishes.clear(); val c = leader() ?: return
        for (w in all) hear(c, w.said, Speech.Thought().also { it.step("The internet is back!") })
    }

    /**
     * Runs through all steps of a plan. What is unclear on the way is asked about, and the answer goes in at that very
     * place. A step that fails does not keep the others from being done, unless they build on it.
     */
    private suspend fun perform(e: Errand, plan: Plan) {
        // Numbers on the buttons wait for "tap 7"; anything else clears them away.
        if (plan.steps.none { it is Act.TapNumber || it is Act.Scroll || it is Act.Hand && it.press == Press.NUMBERS }) Hands.now?.numbers(false)
        val todo = ArrayDeque(plan.steps); var bad: Outcome? = null; var asks = 0; var any = false; var calling = false
        while (todo.isNotEmpty()) {
            val a = todo.removeFirst()
            if (calling && a !is Act.Wait && a !is Act.Tap) { calling = false; step(e, "Waiting until you’ve hung up"); doer.over() }
            if (a is Act.Ask || a is Act.Huh || a is Act.Cannot && a.ask != null) {
                val more = if (asks++ < 5) clear(e, a) else null
                if (more != null) todo.addAll(0, more) else { e.ends = true; if (todo.isEmpty() && !any) { hush(e.c); e.c.succeed(Clip.NOD); return } }
                continue
            }
            val r = carry(e, a); any = true; if (r.ok) todo.addAll(0, r.then); if (a is Act.Call) calling = r.ok; r.tend?.let { t -> tending?.cancel(); tending = scope.launch { runCatching { t() } } }; val lastOne = todo.isEmpty(); val trick = a is Act.Do || a is Act.Walk
            if (r.stop) return
            if (!r.ok && r.stuck != null && asks++ < 5) { val more = unstick(e, a, r.stuck, r.options); if (!more.isNullOrEmpty()) { todo.addAll(0, more + r.then); continue }; if (a !is Act.Tap && a !is Act.TapNumber) loosen(todo); if (todo.isEmpty()) { hush(e.c); return }; continue }
            // What builds on it makes no sense any more. Everything else does.
            if (!r.ok) { bad = r; loosen(todo); e.closing = todo.isEmpty(); present(e, r); if (todo.isEmpty()) return; delay(if (diving) 900 else 1700); continue }
            if (lastOne) { val done = if (bad != null && r.say == null) Outcome(true, "The rest is *done!*") else if (e.learned && r.say == null && !r.shown) Outcome(true, chatter.pick(Lines.learned)) else if (chatting && r.say == null && r.paper == null && !r.shown && !trick) pal.done(a)?.let { Outcome(true, it, r.clip, quiet = false) } ?: r else r; e.closing = true; if (!r.shown) present(e, done, trick); return }
            // Something worth reading in the middle stays for a moment.
            if (r.shown) delay(if (diving) 1200 else 2000) else if (trick) delay(1100) else if (r.paper != null || r.say != null && !r.quiet) { present(e, r); delay(((Speech.reading(r.say ?: "") * 700).toLong()).coerceAtMost(if (diving) 900 else 4000)) } else delay(if (diving) 90 else 300)
        }
    }

    /** Whether a step builds on the one before it: there is nothing to pick from when the search did not work. */
    /** Takes away everything that made sense only with the step before. */
    private fun loosen(todo: ArrayDeque<Act>) { while (true) { val i = if (todo.firstOrNull() is Act.Wait) 1 else 0; if (todo.getOrNull(i)?.let(::leans) != true) return; repeat(i + 1) { todo.removeFirst() } } }
    private fun leans(a: Act) = a is Act.Tap || a is Act.TapNumber || a is Act.Type || a is Act.Scroll || a is Act.Swipe || a is Act.Pick && a.app == null || a is Act.Start || a is Act.Skip || a is Act.Part && a.app == null || a is Act.Search && a.where == Where.APP && a.app == null || a is Act.Hand && (a.press == Press.ENTER || a.press == Press.BACK || a.press == Press.READ || a.press == Press.NUMBERS) || a is Act.Here || a is Act.Show || a is Act.Each

    /** Keeps an eye on something in the background, such as an advertisement that can be skipped soon. */
    private var tending: Job? = null

    /** Something is in the way in the middle of a job. The person sees what, says what to do, and it goes on from there. */
    private suspend fun unstick(e: Errand, a: Act, text: String, options: List<String>): List<Act>? {
        val said = question(e, text, options) ?: return null.also { Hands.now?.numbers(false) }; val t = plain(said[0])
        if (a is Act.Send && t.length < 40) { val w = t.lowercase(); if ("whatsapp" in w) return listOf(a.copy(via = Via.WHATSAPP)); if (TEXTED.containsMatchIn(w)) { e.texted = true; return listOf(a.copy(via = Via.SMS)) }; if (AGAIN.containsMatchIn(w)) return listOf(a) }
        Numbers.all(t.lowercase().removePrefix("number ").removePrefix("tap ").removePrefix("press "))?.let { return listOf(Act.TapNumber(it.toInt())) }
        val p = think(said); if (p != null && p.steps.all { it is Act.Cancel }) { halt(e); throw CancellationException("stopped") }
        if (SKIP.matches(t)) return emptyList()
        return if (p != null && !brain.unsure(p)) p.steps else if (Hands.now != null) listOf(Act.Tap(t)) else null
    }

    /** Does one thing. [strict]: the doll has come up with this step by itself, so the last tap on paying or deleting is not its to make. */
    private suspend fun carry(e: Errand, a: Act, strict: Boolean = false): Outcome {
        if (a.careful && store.pause && !confirm(e.c, a)) return Outcome(true, stop = true).also { e.c.succeed(Clip.NOD); if (store.silent) hush(e.c) else speak(e.c, chatter.pick(Lines.cancel)) }
        if (locked && sight(a) && !unlock(e)) return Outcome(false, "Your phone is still *locked.*", quiet = false)
        if (a is Act.Look) {
            if (store.looksUp) { if (!mind.online) return Outcome(false, "I can't look that up without *internet.*", quiet = false); step(e, "Looking it up", Clip.SEARCH); mind.look(a.what)?.let { return news(e.c, it) } }
            return carry(e, Act.Search(a.what, Where.WEB), strict)
        }
        own(e.c, a)?.let { return it }
        // "Tell Mom …" goes the way that is set, "text Mom …" is always a text.
        if (a is Act.Send && a.via == Via.SMS && store.chats && !e.texted && doer.chats && e.said.none { TEXTED.containsMatchIn(it) }) return carry(e, a.copy(via = Via.WHATSAPP), strict)
        // Where does music play, and where are films watched? Asked once, then it knows.
        if (a is Act.Play && a.app == null && a.what.isNotBlank()) { val all = Phone.players(context); val app = all.firstOrNull { it.id == store.player } ?: if (all.size < 2) all.firstOrNull() else question(e, "*Music!*| Where do I play it?", all.map { it.label }.take(4))?.let { x -> Like.best(plain(x[0]).lowercase(), all) { it.label }?.takeIf { it.second > 0.6f }?.first } ?: return Outcome(true, stop = true); if (app != null && all.size > 1) store.player = app.id; if (app != null) return carry(e, a.copy(app = app), strict) }
        if (a is Act.Watch && a.app == null) { val all = doer.cinemas(a.what); val app = all.firstOrNull { it.id == store.cinema } ?: if (all.size < 2) all.firstOrNull() else question(e, "Ooh, a *film!*| Where do I look?", all.map { it.label }.take(4))?.let { x -> Like.best(plain(x[0]).lowercase(), all) { it.label }?.takeIf { it.second > 0.6f }?.first } ?: return Outcome(true, stop = true); if (app != null && all.size > 1) store.cinema = app.id; if (app != null) return carry(e, a.copy(app = app), strict) }
        if (a is Act.Play || a is Act.Watch || a is Act.Start || a is Act.Call || a is Act.Go || a is Act.Shoot || a is Act.Media && a.key != Key.PAUSE && a.key != Key.STOP) e.ends = true
        val title = doer.title(a); step(e, title)
        if (chatting && title != "On it") remark(e.c, pal.going(title, e.told++ == 0)); if (!diving) delay(60)
        return try { doer.act(a) { t -> if (strict && Guard.last(t.label)) throw Final(t.label); aim(e.c, t) } } catch (x: CancellationException) { throw x } catch (x: Final) { Outcome(false, "“${x.label}” is the last step, and that one is *yours.*", quiet = false) } catch (x: Exception) { android.util.Log.w("dolls", "$a", x); Outcome(false, chatter.pick(Lines.oops), quiet = false) }
    }
    /** Whether this happens on the screen, or is nobody else's business while the phone is locked. */
    private fun sight(a: Act) = when (a) {
        is Act.Open, is Act.Search, is Act.Site, is Act.Part, is Act.Talk, is Act.Pick, is Act.Start, is Act.Skip, is Act.Go, is Act.Watch, is Act.Mail, is Act.Alarm, is Act.Event, is Act.Calls, is Act.Agenda, is Act.Panel, is Act.Shoot, is Act.About, is Act.Tap, is Act.TapNumber, is Act.Type, is Act.Scroll, is Act.Swipe, is Act.Hand, is Act.Snooze, is Act.Page, is Act.Help, is Act.Here, is Act.Show, is Act.Each -> true
        is Act.Play -> a.what.isNotBlank(); is Act.Call -> !phones.on || a.via == Via.WHATSAPP; is Act.Send -> !phones.on || a.via == Via.WHATSAPP; else -> false
    }
    /** Wakes the screen. If it needs a finger or a code, it says so and waits a while. */
    private suspend fun unlock(e: Errand): Boolean {
        if (context.sys<KeyguardManager>().let { it.isKeyguardLocked && it.isKeyguardSecure }) { step(e, "Waiting for you to unlock"); if (worded(true)) remark(e.c, "Your phone is *locked.*| Unlock it, and I'll go on.") }
        return Blink.wake(context).also { if (it) delay(500) }
    }
    /** The last press that spends money or wipes something. */
    private class Final(val label: String) : Exception()

    /** Only with "Wait before calls and messages" switched on: a countdown before something that reaches another person. */
    private var pending: CompletableDeferred<Boolean>? = null
    private fun refuse(): Boolean = pending?.complete(false) == true
    private suspend fun confirm(c: Critter, a: Act): Boolean {
        if (!reachable) return false
        val answer = CompletableDeferred<Boolean>(); pending = answer
        val (title, text) = when (a) { is Act.Call -> (if (a.video) "Video call ${a.who.name}?" else "Call ${a.who.name}?") to (if (a.via == Via.WHATSAPP) "with WhatsApp" else a.who.number); is Act.Send -> "To ${a.who.name}" to a.body; else -> "Sure?" to "" }
        c.wait(Clip.THINK); hum(c, Sound.HMM)
        show(c, Speech.Careful(title, text, 4.5f, { answer.complete(true) }, { answer.complete(false) }))
        try { return withTimeoutOrNull(4500) { answer.await() } ?: true } finally { if (pending === answer) pending = null }
    }

    /** Shows what is about to be pressed, and comes back at the moment for it: with a rocket on its back the doll flies there itself, otherwise it sends a spark. */
    private suspend fun aim(c: Critter, t: Hands.Target) {
        if (t.at.isEmpty) return; val x = t.at.exactCenterX(); val y = t.at.exactCenterY(); val p = panes[c.model.id]
        if (diving && c.rocket && visible && p != null && c.state != Critter.State.HELD) {
            val there = CompletableDeferred<Unit>(); val (wx, wy) = toWorld(x, y); val t0 = SystemClock.elapsedRealtime(); balloons[c.model.id]?.hide(); c.press(wx, wy) { there.complete(Unit) }
            // Whatever keeps it from getting there, the button does not wait for it. It only gets a little longer while it is really on its way: a slow phone needs that.
            val well = withTimeoutOrNull(900) { there.await() } != null || c.state == Critter.State.SERVING && withTimeoutOrNull(800) { there.await() } != null; android.util.Log.i("dolls", "flight: ${SystemClock.elapsedRealtime() - t0} ms${if (well) "" else ", never arrived"}"); return
        }
        c.point(x / scale); if (p == null || !visible) return
        Hands.now?.spark(p.screenX, (p.headY + p.screenY) / 2, t); delay(300)
    }

    /** Things the dolls do themselves. Null means it is something for the phone. */
    private suspend fun own(c: Critter, a: Act): Outcome? = when (a) {
        is Act.Do -> { hush(c); c.perform(a.trick); Outcome(true) }
        is Act.Walk -> { hush(c); c.goTo(a.place); Outcome(true) }
        is Act.Doll -> { val d = store.doll(a.id); d.out = a.on; Outcome(true, if (a.on) "*${d.name}!*| Come out!" else "Bye bye, ${d.name}!", if (a.on) Clip.CLAP else Clip.WAVE).also { if (!a.on && d.id == c.model.id) { hush(c); return Outcome(true, stop = true) } } }
        is Act.AllDolls -> { if (a.on) { store.change { dolls.filter { !it.out }.shuffled().take((4 - out.size).coerceAtLeast(0)).forEach { it.out = true } }; Outcome(true, "*Party!*", Clip.JOY) } else { hush(c); main.postDelayed({ service.end() }, 100); Outcome(true, stop = true) } }
        is Act.Nap -> { hush(c); if (a.on) panes.values.forEach { it.doll.sleepNow() } else panes.values.forEach { it.doll.wakeUp() }; Outcome(true, shown = true) }
        is Act.Stay -> { c.release(); if (a.on) c.stay() else c.roam(); remember(c); Outcome(true, if (a.on) chatter.line(Topic.PUT, c.model.id) else "Legs, *wake up!*| We're going places.", if (a.on) Clip.SALUTE else Clip.JOY) }
        is Act.Physics -> { store.physics = a.on; if (a.on) Outcome(true, "*Gravity!*| Please be gentle.", Clip.SCARED) else Outcome(true, "Phew.| Now I stay where you *put* me.", Clip.PROUD) }
        is Act.Skydive -> skydive(c, a.on)
        is Act.Hide -> { hush(c); c.succeed(Clip.WAVE); delay(900); hideFor(a.minutes); Outcome(true, stop = true) }
        is Act.Hand -> if (a.press != Press.SHOT || Hands.now == null) null else { ducked = true; decide(); try { delay(180); doer.act(a) {}.also { delay(1100) } } finally { ducked = false; decide() } }
        is Act.Ring -> { main.post { ring(Later(0, 0, "", true), "*Over here!*| I'm right here!") }; Outcome(true, stop = true) }
        // Nothing to joke about: stay, and make it easy to reach somebody.
        is Act.Chat -> if (a.about == "HEAVY") { c.succeed(Clip.LOVE); show(c, Speech.Line(Lines.asked.getValue(a.about)[0], listOf(Chip("Find someone to talk to", true) { order("search the web for crisis helpline") }, Chip("Okay") { hush(c) })), 45f); Outcome(true, shown = true) } else Outcome(true, chatter.pick(Lines.asked.getValue(a.about)), when (a.about) { "SAD", "MARRY" -> Clip.LOVE; "GLAD", "WISH" -> Clip.JOY; "RUDE" -> Clip.GRUMPY; "SMART", "BEST", "SIZE" -> Clip.PROUD; "SLEEP" -> Clip.YAWN; "HEAR", "NICE" -> Clip.WAVE; else -> Clip.THINK })
        is Act.Duel -> { duel(c, a.hand); Outcome(true, shown = true) }
        is Act.Stopwatch -> { stopwatch(c, a.on); Outcome(true, shown = true) }
        is Act.Unset -> if (a.what == Due.ALARM) null else unset(a)
        is Act.Left -> if (a.what == Due.ALARM) null else left(c, a.what)
        is Act.Wear -> { wear(c, a); Outcome(true, clip = Clip.PROUD, say = "How do I look?") }
        is Act.Count -> { for (n in a.from downTo 1) { hum(c, Sound.HUH); c.wait(if (n % 2 == 0) Clip.NOD else Clip.STAND); show(c, Speech.Line("*$n*")); delay(1000) }; Outcome(true, "*GO!*", Clip.JOY) }
        is Act.Tell -> if (a.fact in listOf(Fact.TIME, Fact.DATE, Fact.BATTERY, Fact.STORAGE)) null else Outcome(true, chatter.tell(a.fact, c.model.id, mine(c).name), when (a.fact) { Fact.JOKE -> Clip.GIGGLE; Fact.FACT, Fact.THOUGHT -> Clip.THINK; Fact.LOVE -> Clip.LOVE; Fact.PRAISE -> Clip.PROUD; Fact.THANKS -> Clip.BOW; Fact.NIGHT -> Clip.YAWN; else -> Clip.WAVE }, quiet = a.fact != Fact.JOKE && a.fact != Fact.FACT && a.fact != Fact.THOUGHT)
        is Act.ListShow -> { c.succeed(Clip.READ); if (store.list.isEmpty()) Outcome(true, "Your list is *empty.*| So tidy!", quiet = false) else { show(c, Speech.Paper("Your list", store.list, listOf(Chip("Clear") { store.list = emptyList(); hush(c) }, Chip("Done", true) { hush(c); c.release() })), 20f); Outcome(true, shown = true) } }
        // "Close yourself": everything off, the notification and the app's own page included.
        is Act.Quit -> { hush(c); speak(c, chatter.pick(Lines.quit), hold = 2.2f); c.succeed(Clip.WAVE); main.postDelayed({ service.quit() }, 1500); Outcome(true, stop = true) }
        is Act.Again -> { val g = before; if (g.isEmpty()) Outcome(false, "Do *what* again?", quiet = false) else { main.post { hear(c, g, Speech.Thought()) }; Outcome(true, stop = true) } }
        is Act.Cancel -> { stopRinging(); watch?.takeIf { it.going }?.let { w -> w.stop(); c.succeed(Clip.NOD); show(c, w); return Outcome(true, shown = true) }; store.later.filter { it.timer }.maxByOrNull { it.id }?.takeIf { it.id == freshTimer }?.let { Laters.cancel(context, it.id) }; Outcome(true, chatter.pick(Lines.cancel), Clip.NOD) }
        is Act.Page -> { openApp(if (a.name == "dress") "dress/${c.model.id}" else a.name); Outcome(true, if (a.name == "dress") "Ooh,| *dressing up!*" else null, if (a.name == "dress") Clip.JOY else null) }
        is Act.Size -> {
            val up = a.level == Level.UP; val to = store.size + if (up) 1 else -1
            if (to !in 0..2) Outcome(false, if (up) "This is as *big* as I get!" else "Any smaller| and you'd _lose_ me.") else { store.size = to; Outcome(true, if (up) "*Whoa!*| The view from up here!" else "_Teeny tiny!_", Clip.JOY) }
        }
        is Act.Help -> { openApp("tricks"); Outcome(true, "Here's *everything* I know!", Clip.PROUD) }
        is Act.Snooze -> rung?.takeIf { System.currentTimeMillis() - rungAt < 300_000 }?.let { l -> stopRinging(); rung = null; Laters.add(context, System.currentTimeMillis() + a.minutes * 60_000L, l.what, l.timer); Outcome(true, "Again in *${a.minutes} ${if (a.minutes == 1) "minute" else "minutes"}*.") }
        is Act.Timer -> { freshTimer = (store.later.maxOfOrNull { it.id } ?: 100) + 1; null }
        else -> null
    }
    private var freshTimer = 0

    // ---- A clock in the bubble -----------------------------------------------------------------------

    private var watch: Speech.Watch? = null
    private fun stopwatch(c: Critter, on: Boolean) {
        val old = watch; c.succeed(Clip.SALUTE)
        if (on) { hum(c, Sound.YES); watch = Speech.Watch("") { w -> if (w.going) listOf(Chip("Stop", true) { w.stop() }) else listOf(Chip("Go on") { w.go() }, Chip("Done", true) { watch = null; hush(c) }) } } else if (old == null) { speak(c, "There's no *stopwatch* running."); return } else { old.stop(); hum(c, Sound.DING) }
        watch?.let { show(c, it) }
    }

    /** Calls off a timer or a reminder. */
    private fun unset(a: Act.Unset): Outcome {
        val timer = a.what == Due.TIMER; val all = store.later.filter { it.timer == timer }
        if (all.isEmpty()) return Outcome(true, if (timer) "There's no *timer* running." else "I have *nothing* to remind you of.", Clip.SHRUG, quiet = false)
        val gone = if (a.all) all else listOf(all.maxBy { it.id }); gone.forEach { Laters.cancel(context, it.id) }
        val rest = all.size - gone.size
        return Outcome(true, (if (gone.size > 1) "*All ${gone.size}* called off." else if (gone[0].what.isBlank()) "The timer is *off.*" else "*${gone[0].what}*: called off.") + (if (rest > 0) "| ${if (rest == 1) "One is" else "$rest are"} still on." else ""), Clip.NOD)
    }

    /** What is still running or planned. */
    private fun left(c: Critter, what: Due): Outcome {
        val timer = what == Due.TIMER; val all = store.later.filter { it.timer == timer }.sortedBy { it.at }
        if (all.isEmpty()) return Outcome(true, if (timer) "There's no *timer* running." else "*Nothing* planned.| Suspiciously free!", Clip.SHRUG, quiet = false)
        c.succeed(Clip.READ)
        fun off() { all.forEach { Laters.cancel(context, it.id) }; hush(c); c.succeed(Clip.NOD) }
        if (timer && all.size == 1) show(c, Speech.Watch(all[0].what, all[0].at) { listOf(Chip("Stop it") { off() }, Chip("Fine", true) { hush(c) }) }, 9f)
        else show(c, Speech.Paper(if (timer) "Timers" else "Coming up", all.map { l ->
            val at = java.time.Instant.ofEpochMilli(l.at).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime(); val h24 = android.text.format.DateFormat.is24HourFormat(context)
            (if (at.toLocalDate() == LocalDateTime.now().toLocalDate()) "" else dolls.brain.Times.day(at.toLocalDate(), LocalDateTime.now().toLocalDate()).replaceFirstChar { it.uppercase() } + ", ") + dolls.brain.Times.clock(at.toLocalTime(), h24) + if (l.what.isBlank()) "" else "  ${l.what}"
        }, listOf(Chip("Clear all") { off() }, Chip("Fine", true) { hush(c) })), 16f)
        return Outcome(true, shown = true)
    }

    // ---- Rock, paper, scissors -----------------------------------------------------------------------

    private var won = 0; private var lost = 0
    private suspend fun duel(c: Critter, yours: String) {
        c.wait(Clip.CLAP)
        for (w in listOf("Rock…", "paper…", "*scissors!*")) { hum(c, Sound.HUH); haptic(c, 0.4f); show(c, Speech.Line(w)); delay(560) }
        val all = listOf("Rock", "Paper", "Scissors"); val mine = all.random()
        val line = when ((all.indexOf(yours) - all.indexOf(mine) + 3) % 3) { 0 -> { c.succeed(Clip.GIGGLE); Lines.even } 1 -> { won++; c.succeed(Clip.CLAP); Lines.beaten } else -> { lost++; c.succeed(Clip.JOY); Lines.winning } }
        speak(c, chatter.pick(line).replace("{mine}", mine) + if (won + lost > 1) "| _You $won, me $lost._" else "", chips = listOf(Chip("Again", true) { order("let's play a game") }, Chip("Enough") { hush(c); c.succeed(Clip.BOW) }), hold = 14f)
    }

    private fun wear(c: Critter, a: Act.Wear) {
        val d = mine(c); val l = d.look
        fun <E : Enum<E>> pick(all: Array<E>, same: E): E = all.firstOrNull { it.name == a.item } ?: same
        d.look = when (a.slot) { "hat" -> l.copy(hat = pick(Hat.values(), l.hat)); "glasses" -> l.copy(glasses = pick(Glasses.values(), l.glasses)); "neck" -> l.copy(neck = pick(Neckwear.values(), l.neck)); else -> l.copy(back = pick(Backwear.values(), l.back)) }
    }

    // ---- Skydive Mode --------------------------------------------------------------------------------

    /** The dolls wear their rockets: they listen all the time, follow the screen, and fly to whatever they press. */
    private var diving = false; private var eyes: Hands? = null; private var grand = false
    private val bar = BarWindow(context, loft, owner, store, { service.dark() }, ::earsOff, { order(it) }, { halt(); bars() }, { order("turn off skydive mode") })
    /** The ears have been closed with the button on the bar. */
    private var plugs = false
    private fun earsOff() { plugs = !plugs; bar.state.ears = !plugs; follow() }

    private fun skydive(c: Critter, on: Boolean): Outcome {
        if (on && !io.github.aamir21007.dolls.BuildConfig.HANDS) return Outcome(false, "That takes *hands,*| and this edition has none.", quiet = false)
        if (on == store.skydive && (!on || diving)) return Outcome(true, if (on) "I'm *wearing* it already!" else "The rocket is *off* already.", quiet = false)
        store.skydive = on
        if (on && Hands.now == null) return Outcome(true, "The rocket is *ready!*| Now I only need my hands.", Clip.CLAP, quiet = false, chips = listOf(Chip("Switch them on", true) { hush(c); openApp("allow/hands") }, Chip("Later") { hush(c) }))
        // The rocket speaks for itself.
        if (!on) speak(c, "Rocket *off.*| Back on my own two feet!", hold = 3.4f); return Outcome(true, shown = true)
    }

    /** Puts the rockets on or takes them off, whenever something about that has changed. */
    private fun dive() {
        val h = Hands.now; val on = store.skydive && h != null && panes.isNotEmpty(); val fresh = on != diving; val lead = leader()
        if (fresh) { diving = on; pet(); android.util.Log.i("dolls", if (on) "rockets on" else "rockets off"); doer.swift = on; plugs = false; bar.state.ears = true; bar.state.thought = null; habits.thinksAloud = store.thinksAloud && !store.silent && !on; idea = null; ignored = 0; divedAt = SystemClock.elapsedRealtime(); nextIdea = divedAt + 7500; greeted = false; grand = on && (panes[lead?.model?.id]?.age ?: 0f) > 2f }
        if (h !== eyes || fresh) { if (eyes !== h) runCatching { eyes?.watch(false) }; eyes = h; Hands.seen = if (on) ::seen else null; runCatching { h?.watch(on) }; if (!on) brain.scene = null }
        for (p in panes.values) { val c = p.doll; if (c.rocket == on || c.state == Critter.State.LEAVING || c.state == Critter.State.HELD) continue
            if (!on) c.suitDown(fresh && visible) else if (c !== lead || !grand) c.suitUp(false) else if (visible && !p.shy && errand?.said?.size != 0) { grand = false; c.suitUp(true) } }
        // From now on thoughts belong on the bar: a cloud that is still open would stay for good.
        if (fresh && on) balloons.values.forEach { if (it.state.speech is Speech.Thought) it.hide() }
        if (!on) hoist(null); if (fresh) { attend(); service.refresh() }; follow(); bars()
    }
    /** The phone's own settings hide everything that floats. The layer of the hands stays, so that is where dolls and bar go while [app] is one of them. */
    private fun hoist(app: String?) { if (loft.lift(if (diving && app != null && SETTINGS.containsMatchIn(app) && !locked) Hands.now?.glass else null)) { balloons.values.forEach { it.move() }; bars() } }
    /** Opens the ears for good, or closes them. */
    private fun follow() {
        val want = diving && !plugs && !asleep && System.currentTimeMillis() > away && ear.allowed && service.canHear() && ear.follower && !locked
        bar.state.always = ear.follower; if (want != ear.follows) { ear.follow(want); if (want) scribe.warm() }
    }
    private fun bars() { if (diving && visible && !asleep) bar.show(screenW, screenH, roof, area) else if (bar.open) bar.hide() }
    override val deaf get() = talker.loud && !phones.on
    override val uttered get() = if (phones.on) 0L else maxOf(voice.until, talker.ended)
    override fun own(at: Long, tone: Boolean) = !phones.on && voice.heard(at, !tone)
    override val asked get() = idea != null || brain.open != null

    /** A new page has been read: what stands on it can be asked for by name, and an app that was opened is remembered for later. */
    private fun seen(p: Hands.Page) {
        val s = doer.scene(p); val old = brain.scene; brain.scene = s; hoist(p.app)
        if (old?.app != s.app) { val now = LocalDateTime.now(); if (!s.home && store.ideas) brain.book.apps.firstOrNull { it.id.substringBefore('/') == s.app }?.let { a -> hunch().let { it.opened(a.id, now); learnt = it.saved(); store.uses = learnt } }; homeAt = if (s.home) SystemClock.elapsedRealtime() else 0L }
        if (old?.labels != s.labels) hint()
    }
    /** Without Skydive Mode one look at the screen is taken when somebody begins to speak. */
    private fun look(): Job? { val h = Hands.now ?: return null; if (diving) return null; return scope.launch { withContext(Dispatchers.Default) { runCatching { doer.scene(h.look()) }.getOrNull() }?.let { brain.scene = it; hint() } } }
    /** Tells the scribe which names and words are likely right now. */
    private var hinting: Job? = null
    private fun hint() { if (!scribe.fit || hinting?.isActive == true) return; hinting = scope.launch { delay(120); val b = brain.book; val s = brain.scene; val own = names().values.flatten(); scribe.hints = withContext(Dispatchers.Default) { dolls.voice.Script.hints(sequenceOf("Skydive") + own + s?.labels.orEmpty().asSequence().take(45).map { it.substringBefore(',') } + b.people.asSequence().map { it.name }.distinct().take(45) + b.apps.asSequence().map { it.label }.take(60), 150) } } }

    /** Something behind a doll is about to be touched: whoever stands there steps aside for a moment. */
    private fun aside(x: Float, y: Float): Boolean {
        var any = false; for (p in panes.values) if (p.covers(x, y)) { p.duck(380); any = true }
        for (b in balloons.values) if (b.covers(x, y)) { b.duck(380); any = true }; if (bar.covers(x, y)) { bar.duck(380); any = true }; return any
    }
    override fun trail(doll: Critter, x: Float, y: Float) { if (visible) Hands.now?.puff((doll.x + x - Pane.OX - doll.puppet.shift) * scale, floor - doll.y * scale + (y - Pane.OY + doll.puppet.raise) * scale, 8.5f * scale) }

    // What is said while the ears are always open.

    /** Somebody has been called by name, and until when that counts. [calledTo]: about there the call ended in the sound. [firm]: the name was written down as well, so it was no mistake. */
    private var callee: String? = null; private var addressed = 0L; private var calledTo = 0L; private var firm = false
    /** When something was done for somebody last. Right after that even half a sentence is meant for the dolls. */
    private var served = 0L
    /** Sentences in a row that made no sense. After a few of them it is a talk among people, and nobody's ears are bothered with it any more. */
    private var strangers = 0
    /** Whoever has pricked up its ears. */
    private var pricked: Critter? = null
    private var flow: Speech.Thought? = null
    private fun prick(c: Critter) { if (pricked == null && (c.state == Critter.State.FREE || c.state == Critter.State.EDGE) && !c.flying && !c.away && errand?.c !== c && balloons[c.model.id]?.open != true) { pricked = c; c.listen() } }
    private fun murmur(text: String) { if (!ear.follows) return; val f = flow ?: Speech.Thought().also { flow = it }; f.hear(text); bar.state.thought = f; if (errand == null && idea == null) leader()?.let(::prick) }

    override fun overheard(guesses: List<String>, sound: Ear.Sound) {
        val who = pricked; pricked = null; flow = null; val now = SystemClock.elapsedRealtime(); val id = callee.takeIf { now < addressed }; callee = null
        val said = if (id == null || sound.from > calledTo + Mic.RATE / 2) guesses else guesses.map { g -> val c = Names.after(g, id, names()[id].orEmpty()); if (c.sure && g.isNotBlank()) { firm = true; c.rest } else sound.since(calledTo)?.takeIf { it.length < c.rest.length } ?: c.rest }.filter { it.isNotBlank() }.distinct()
        // Only the name so far: the wish is still to come, and nothing has to be taken off that one.
        if (id != null && said.isEmpty()) { callee = id; calledTo = -1; addressed = now + 8000; bar.state.thought = errand?.thought; pricked = who; return }
        scope.launch { val mine = runCatching { judge(said, sound, id) }.onFailure { if (it is CancellationException) throw it; android.util.Log.w("dolls", "overheard", it) }.getOrDefault(false)
            android.util.Log.i("dolls", "overheard: ${if (mine) "an order" else "not for us"}, judged in ${SystemClock.elapsedRealtime() - now} ms"); if (android.util.Log.isLoggable("dolls", android.util.Log.DEBUG)) android.util.Log.d("dolls", "overheard “${said.firstOrNull().orEmpty()}”"); if (!mine) { if (listener == null && flow == null) bar.state.thought = errand?.thought; if (who != null && listener !== who && errand?.c !== who && who.state == Critter.State.SERVING) who.release() } }
    }
    /** Whether that was meant for a doll. If so, it is on its way already. */
    private suspend fun judge(said: List<String>, sound: Ear.Sound, id: String?): Boolean {
        val c = id?.let { panes[it]?.doll } ?: leader() ?: return false
        if (awaited != null && said.isNotEmpty()) { hear(c, said, Speech.Thought(), spoken = true); return true }
        val now = SystemClock.elapsedRealtime(); val named = (id != null || now < addressed) && firm || said.take(3).any { Names.called(it, names()) != null }; val near = named || id != null || now - served < 12_000 || errand != null || idea != null || brain.open != null
        suspend fun ponder(x: List<String>): Plan? = gate.withLock { withContext(Dispatchers.Default) { runCatching { if (named) brain.understand(x)?.takeIf { p -> !brain.unsure(p) && p.steps.none { it is Act.Huh } } else brain.overhear(x, near) }.getOrNull() } }
        withTimeoutOrNull(3000) { loaded.await() }
        var words = said; var plan = if (said.isEmpty()) null else ponder(said)
        // No English? Then the phone's speech service is asked, but not about everything that is talked about in a room.
        if (plan == null && store.tongue != Tongue.ENGLISH && ear.asks && sound.to - sound.from < Mic.RATE * 14 && (near || store.lately == Ear.HINDI || strangers < 5)) {
            val more = ear.again(sound, true); if (more.isNotEmpty()) { plan = ponder(more); if (plan != null) { words = more; tongue(true) } }
        } else if (plan != null) tongue(false)
        if (plan == null) {
            strangers++; if (!named || words.isEmpty()) return false
            // It was spoken to, so it owes an answer.
            addressed = 0; summon(); hear(c, words, Speech.Thought(), spoken = true, sound = null); return true
        }
        // A song or a film is talking. Only what belongs to that counts then, unless somebody was called.
        if (!named && !phones.on && audio.isMusicActive && plan.steps.any { it !is Act.Media && it !is Act.Volume && it !is Act.Hand && it !is Act.Cancel && it !is Act.Skip && it !is Act.Open && it !is Act.Skydive }) return false
        // "Stop" while nothing is going on was meant for somebody else.
        if (plan.steps.all { it is Act.Cancel } && errand == null && idea == null && ringing == null && watch?.going != true && !songOnly(plan)) return false
        served = now; strangers = 0; addressed = 0
        summon(); hear(c, words, Speech.Thought(), spoken = true, ready = plan); return true
    }

    // What it comes up with by itself.

    private var hunch = Hunch(""); private var learnt = ""
    /** What it knows about who opens what when. Forgotten as soon as somebody switches the suggestions off. */
    private fun hunch(): Hunch { if (store.uses != learnt) { learnt = store.uses; hunch = Hunch(learnt) }; return hunch }
    /** The app it has just suggested, and when. */
    private var idea: App? = null; private var ideaAt = 0L; private var nextIdea = 0L; private var ignored = 0; private var greeted = false; private var homeAt = 0L; private var divedAt = 0L; private var freeAt = 0L
    /** The question whose bubble has closed without an answer. */
    private var late: Act.Ask? = null
    private val offeredApps = ArrayDeque<String>()
    /** "Shall we fly to YouTube?" Once right after the start, later only on the home screen, when nothing else is going on. */
    private fun suggest() {
        val now = SystemClock.elapsedRealtime()
        idea?.let { if (now - ideaAt > 20_000 && !ear.busy) { idea = null; late = brain.open; ignored++; nextIdea = now + 180_000L * (1 shl minOf(ignored, 4)); leader()?.let { c -> hush(c); if (c.state == Critter.State.SERVING && errand == null) c.release() } }; return }
        // Somebody who had to think about it can still say yes for a while after the bubble has gone.
        if (late != null && now - ideaAt > 40_000) { if (brain.open === late) brain.open = null; late = null }
        if (!diving || store.silent || !store.ideas || now < nextIdea || !visible || asleep || errand != null || listener != null || awaited != null || ringing != null || menu != null || pricked != null || ear.busy || ear.taken || talker.busy || now - freeAt < 5000 || brain.open != null || balloons.values.any { it.open } || audio.isMusicActive) return
        // The first one belongs to putting the rocket on. If something came in between, it waits for the home screen like all the others.
        if (now - divedAt > 25_000) greeted = true
        if (greeted && (homeAt == 0L || now - homeAt < 5000)) return
        val c = leader() ?: return; if (c.state != Critter.State.FREE || c.flying) return
        val app = hunch().guess(brain.book.apps, LocalDateTime.now(), offeredApps.toSet() + setOfNotNull(brain.book.apps.firstOrNull { it.id.substringBefore('/') == brain.scene?.app }?.id)) ?: return
        android.util.Log.i("dolls", "suggests an app"); greeted = true; idea = app; ideaAt = now; offeredApps += app.id; while (offeredApps.size > 4) offeredApps.removeFirst()
        val line = Hunch.LINES.random().replace("{}", app.label); brain.open = Act.Ask(line, Gap.APP, listOf("Yes", "No"), body = app.id); c.wait(Clip.HOLD_SIGN)
        report(c, line, listOf(Chip("Yes, go!", true) { answer(true) }, Chip("Not now") { answer(false) }), hold = 20f)
    }
    private fun answer(yes: Boolean) {
        val app = idea ?: return; idea = null; brain.open = null; ignored = 0; nextIdea = SystemClock.elapsedRealtime() + 240_000; val c = leader() ?: return; hush(c); talker.hush()
        if (yes) hear(c, listOf("Open ${app.label}"), Speech.Thought(), ready = Plan(listOf(Act.Open(app)), 1f, "Open ${app.label}")) else { nextIdea = SystemClock.elapsedRealtime() + 1_500_000; c.succeed(Clip.NOD) }
    }

    // ---- Timers and reminders ------------------------------------------------------------------------

    private var ringing: Critter? = null
    /** The last bell and when it rang, for "snooze". */
    private var rung: Later? = null; private var rungAt = 0L
    /** Rings a bell for a timer or holds up a sign for a reminder. False if no doll is around to do it. */
    fun ring(l: Later, words: String? = null): Boolean {
        if (asleep || panes.isEmpty()) return false
        away = 0; if (!visible) return false
        // Whoever is at work is only disturbed if nobody else is around.
        val c = leader()?.takeIf { errand?.c !== it } ?: panes.values.firstOrNull { errand?.c !== it.doll }?.doll ?: leader() ?: return false
        stopListening(); ringing = c; if (words == null) { rung = l; rungAt = System.currentTimeMillis() }; c.alert(if (l.timer) Clip.RING else Clip.HOLD_SIGN)
        val text = words ?: if (l.timer) (if (l.what.isBlank()) "*Time's up!*" else "*${l.what}* is ready!") else "^Don't forget!^| ${l.what}"
        show(c, Speech.Line(text, if (words != null) listOf(Chip("Found you!", true) { stopRinging() }) else listOf(Chip("+5 min") { stopRinging(); Laters.add(context, System.currentTimeMillis() + 300_000, l.what, l.timer) }, Chip(if (l.timer) "Stop" else "Done", true) { stopRinging() })))
        var n = 0
        val again = object : Runnable { override fun run() { if (ringing !== c) return; if (n++ > (if (l.timer) 24 else 6)) { stopRinging(); return }; hum(c, if (l.timer) Sound.BELL else Sound.DING, alarm = l.timer || !store.silent); haptic(c, 1f); main.postDelayed(this, if (l.timer) 2400 else 5000) } }
        again.run(); return true
    }
    // ---- Commands that waited for their time ---------------------------------------------------------

    /** Nobody is looking, or nobody is out: nothing that opens an app can be done now. */
    private val shut get() = asleep || panes.isEmpty() || context.sys<KeyguardManager>().isKeyguardLocked
    /** The time for a command has come. False if the phone is locked or nobody is out to do it. */
    fun due(l: Later): Boolean {
        if (shut) return false
        comeBack(); val c = leader() ?: return false
        hum(c, Sound.DING); hear(c, listOf(l.what), Speech.Thought().also { it.step("It’s time!") }); return true
    }
    /** What came due while the phone was put away: done now, or asked about if that was a while ago. */
    private val catchUp = Runnable {
        val now = System.currentTimeMillis(); val all = Laters.waiting; if (all.isEmpty() || shut) return@Runnable
        all.filter { now - it.at < Laters.LATE }.forEach { l -> if (Laters.settle(context, l.id)) due(l) }
        val l = all.firstOrNull { now - it.at >= Laters.LATE && offered.add(it.id) } ?: return@Runnable; val c = leader() ?: return@Runnable; if (errand?.c === c) return@Runnable
        val at = Times.clock(java.time.Instant.ofEpochMilli(l.at).atZone(java.time.ZoneId.systemDefault()).toLocalTime(), android.text.format.DateFormat.is24HourFormat(context))
        c.wait(Clip.HOLD_SIGN); speak(c, "This was for *$at*:| “${l.what}”. Shall I?", chips = listOf(Chip("Do it", true) { hush(c); if (Laters.settle(context, l.id)) due(l) }, Chip("Forget it") { hush(c); c.release(); Laters.settle(context, l.id) }), hold = 14f)
    }
    private val offered = HashSet<Int>()

    private fun stopRinging() { val c = ringing ?: return; ringing = null; voice.hush(); hush(c); c.succeed(Clip.NOD); resume(c) }
    private companion object {
        /** A name is noticed only when it is over. Whatever was said longer ago than that is still part of the call. */
        const val NOTICED = Mic.RATE * 65L / 100
        /** The phone's settings, and the app that searches in them. */
        val SETTINGS = Regex("(?:^|\\.)settings(?:$|\\.)")
        /** Answers to "what should I do?" that hand it over to a web search. */
        val WEB = Regex("(?:yes,? )?(?:please )?(?:search|google|look)(?: (?:the web|the internet|online|it up|it|for it|up|google|that|karo))*(?: for (?:it|that))?[.! ]*", RegexOption.IGNORE_CASE)
        /** Ways of saying which way a message goes, and that it should be tried once more. */
        private val TEXTED = Regex("(^|\\W)(text|sms)(\\W|$)", RegexOption.IGNORE_CASE)
        private val AGAIN = Regex("(^|\\W)(again|retry|yes|haan|phir se|dobara)(\\W|$)", RegexOption.IGNORE_CASE)
        val SKIP = Regex("(?:skip|next|leave)(?: (?:it|that|this|one|step))*[.! ]*|chhodo|rehne do|jaane do", RegexOption.IGNORE_CASE)
        /** "No, I said …": what counts is what comes after. */ val MEANT = Regex("^(?:(?:no|nope|wrong|not that)[, ]+)?(?:(?:i|what i) (?:said|meant)(?: was)?|i mean)[, ]+(?=\\S+ \\S)", RegexOption.IGNORE_CASE)
    }
}
