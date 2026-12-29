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
import io.github.aamir21007.dolls.MainActivity
import io.github.aamir21007.dolls.core.Agent
import io.github.aamir21007.dolls.core.Chip
import io.github.aamir21007.dolls.core.Found
import io.github.aamir21007.dolls.core.Gemini
import io.github.aamir21007.dolls.core.Guard
import io.github.aamir21007.dolls.core.Later
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.doer.Doer
import io.github.aamir21007.dolls.doer.Hands
import io.github.aamir21007.dolls.doer.Laters
import io.github.aamir21007.dolls.doer.Mind
import io.github.aamir21007.dolls.doer.Outcome
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.doer.Secret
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
    private val wm = context.sys<WindowManager>()
    private val audio = context.sys<AudioManager>()
    private val power = context.sys<PowerManager>()
    private val main = Handler(context.mainLooper)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val painter = Executors.newSingleThreadExecutor { Thread(it, "dolls").apply { priority = Thread.NORM_PRIORITY + 1 } }
    private val owner = Owner()

    private val world = World(); private val habits = Habits(); private val senses = Senses()
    private val troupe = Troupe(world)
    private val panes = LinkedHashMap<String, Pane>(); private val balloons = HashMap<String, Balloon>(); private val playing = HashMap<String, Voice.Playing>()
    private val chatter = Chatter(today = java.time.LocalDate::now); private val brain = Brain(); private val voice = Voice(context, store); private val ear = Ear(context, store, this); private val doer = Doer(context, store); private val mind = Mind(context, store, brain)

    private var screenW = 1080; private var screenH = 2400; private var floor = 2340; private var roof = 80; private var scale = 4; private var sideways = false
    private var full = false; private var away = 0L; private var asleep = false; private var rolling = false
    private var last = 0L

    // ---- Curtain up, curtain down --------------------------------------------------------------------

    fun open() {
        store.turn(); measure(); sync(); store.watch(watcher); scope.launch { refreshBook() }; pulse.run(); probe(); roll()
        runCatching { context.sys<ConnectivityManager>().registerDefaultNetworkCallback(wires) }
    }
    fun close() {
        store.unwatch(watcher); runCatching { context.sys<ConnectivityManager>().unregisterNetworkCallback(wires) }; rolling = false; Choreographer.getInstance().removeFrameCallback(this); main.removeCallbacksAndMessages(null); scope.cancel(); ear.close(); menu?.dismiss()
        balloons.values.forEach { it.drop() }; panes.values.forEach { it.close() }; panes.clear(); listOfNotNull(probe, corner).forEach { runCatching { wm.removeViewImmediate(it) } }; voice.close(); owner.close(); painter.shutdown()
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
        habits.roam = store.roam; habits.climbs = store.climbs; habits.physics = store.physics; habits.napAfter = store.napAfter; habits.thinksAloud = store.thinksAloud && !store.silent
        chatter.taste.apply { facts = store.facts; jokes = store.jokes; thoughts = store.thoughts; own = store.ownLines }
        brain.book = Book(brain.book.apps, brain.book.people, store.dolls.associate { d -> d.id to listOf(d.name, d.model.name).distinct() }, store.recipes)
        if (store.silent && !wasSilent) { voice.hush(); balloons.values.forEach { if (it.state.speech is Speech.Line) it.hide() } }
        wasSilent = store.silent
        val s = scaleFor(); if (s != scale) measure()
        val want = store.out.map { it.id }
        for (id in panes.keys.toList()) if (id !in want) panes[id]?.let { p -> if (p.doll.state != Critter.State.LEAVING) if (visible) p.doll.leave { drop(id) } else drop(id) }
        for ((i, d) in store.out.withIndex()) {
            val p = panes[d.id]
            if (p == null) {
                val c = Critter(d.model, d.look, world, habits, senses, this, System.nanoTime() + i * 7919L)
                troupe.dolls += c; panes[d.id] = Pane(context, wm, c, this, painter).also { it.scale = scale }
                if (d.edge != 0) c.tuck(d.edge, d.high) else if (d.pinned) c.appear(d.home, d.high) else c.enter(d.home.coerceIn(0.1f, 0.9f))
                greeting.remove(d.id)?.let { hello -> main.postDelayed({ if (panes[d.id]?.doll === c) hello(c) }, 1500) }
            } else {
                if (p.doll.look != d.look) { p.doll.look = d.look; p.doll.puppet.burst(Puff.SPARKLE, Spot.BODY); p.doll.puppet.burst(Puff.SPARKLE, Spot.HEAD); p.doll.puppet.jolt(2f) }
                p.scale = scale
            }
        }
        if (store.keepListening && !keeping && ear.allowed && !service.canHear()) service.needEars { overhear() }; keeping = store.keepListening; if (!keeping && loop && ear.open) stopListening()
        roll(); service.refresh()
    }
    private var keeping = false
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
        survey(); decide()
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
    fun news() { scope.launch { refreshBook() }; pulse.run() }

    private val visible get() = !asleep && !crowded && !ducked && !(sideways && store.hideSideways) && !(full && store.hideFull) && System.currentTimeMillis() > away
    private fun decide() {
        val v = visible
        panes.values.forEach { it.hidden = !v }
        // Work goes on out of sight; its cloud and its news come back together with the dolls.
        if (!v) { refuse(); if (!ducked) stopListening(); balloons.values.forEach { it.drop() }; menu?.close() } else { errand?.let { resume(it.c) }; missed?.let { m -> missed = null; if (System.currentTimeMillis() - since < 180_000) main.postDelayed(m, 700) } }
        roll()
    }
    /** Out of sight for a moment, so that a screenshot shows the screen and nobody on it. */
    private var ducked = false
    fun screen(on: Boolean) { asleep = !on; if (!on) { ear.close(); voice.hush() } else { pulse.run(); main.removeCallbacks(catchUp); main.postDelayed(catchUp, 900) }; decide() }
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
        spare = busy >= 60 && (spare || dt < 0.0098f) && panes.values.none { it.doll.state == Critter.State.HELD || it.doll.state == Critter.State.AIR }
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
        if (n > 3 || now < next || store.silent || !visible || reading || ringing != null || menu != null || listener != null || errand != null || balloons.values.any { it.open }) return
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
            val h = Hands.now; keys = h?.keyboard; lift(); overhear(); teach(); relieve(); panes.values.forEach { remember(it.doll) }
            watch?.let { w -> if (visible && listener == null && ringing == null && menu == null && errand == null && balloons.values.none { it.open }) leader()?.let { show(it, w) } }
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
    suspend fun refreshBook() { read = System.currentTimeMillis(); val b = withContext(Dispatchers.IO) { runCatching { Phone.book(context, store) }.getOrNull() } ; if (b != null) brain.book = b; loaded.complete(Unit) }
    /** The first look at the phone's apps and people takes a moment; commands wait for it. */
    private val loaded = CompletableDeferred<Unit>()

    // ---- What dolls ask for --------------------------------------------------------------------------

    private fun mine(c: Critter) = store.doll(c.model.id)
    override fun sound(doll: Critter, sound: Sound) { hum(doll, sound) }
    private fun hum(c: Critter, s: Sound, words: Int = 5, question: Boolean = false, alarm: Boolean = false) {
        if (!alarm && (!visible || store.silent || panes[c.model.id]?.shy == true)) return
        voice.play(c.model.id, s, c.soul, words, question, mine(c).pitch, alarm) { if (s.moves) playing[c.model.id] = it }
    }

    override fun say(doll: Critter, topic: Topic, to: Critter?) {
        if (store.silent || !visible || watch != null && balloons[doll.model.id]?.state?.speech === watch) return
        // On pages of our own app that are there to be read, nobody speaks unless spoken to.
        if (reading && topic in ALOUD) return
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
    private fun balloon(c: Critter) = balloons.getOrPut(c.model.id) { Balloon(context, wm, owner, store, { service.dark() }) { tapBubble(c) } }
    private val closers = HashMap<String, Runnable>()
    /** Hearing somebody out or ringing a bell: what it is working on has to wait with its news. */
    private fun taken(c: Critter) = listener === c && hearing != null || ringing === c
    private fun show(c: Critter, s: Speech, seconds: Float = 0f) {
        if (!visible || panes[c.model.id]?.doll !== c) return
        val b = balloon(c); panes[c.model.id]?.let { b.follow(it.screenX, it.headY, it.screenY, screenW, roof, area) }; b.show(s)
        closers.remove(c.model.id)?.let(main::removeCallbacks)
        if (seconds > 0f) { val r = Runnable { if (b.state.speech === s) b.hide() }; closers[c.model.id] = r; main.postDelayed(r, (seconds * 1000).toLong()) }
    }
    private fun hush(c: Critter) { balloons[c.model.id]?.hide() }

    /** Says a line: mumbles it and writes it out. */
    fun speak(c: Critter, text: String, brief: Boolean = false, chips: List<Chip> = emptyList(), hold: Float = 0f) {
        val words = Marks.words(text); hum(c, Sound.CHAT, words.coerceIn(2, 11), text.trimEnd().trimEnd('*', '~', '^', '_').endsWith('?'))
        show(c, Speech.Line(text, chips), if (hold > 0f) hold else (if (brief) 1.6f else 2.4f) + words * 0.36f)
    }
    private fun tapBubble(c: Critter) { val s = balloons[c.model.id]?.state?.speech; if (s is Speech.Line && s.chips.isEmpty()) hush(c) else if (s is Speech.Thought && !s.heard) ear.finish() }
    /** In Silent Mode only written, otherwise with a mumble. */
    private fun tell(c: Critter, text: String, chips: List<Chip> = emptyList(), hold: Float = 0f) { val h = if (hold > 0f) hold else Agent.reading(text) + (if (chips.isEmpty()) 0f else 3f); if (store.silent) show(c, Speech.Line(text, chips), h) else speak(c, text, chips = chips, hold = h) }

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
        menu?.close()
        if (ringing != null) { stopRinging(); return }
        if (refuse()) return
        if (listener === p.doll && ear.open && !loop) { ear.finish(); return }
        if (store.tapListens) { listen(p.doll, false); return }
        learned(0, 7)
        // At work for you: a tap shows how far it has got, and disturbs nothing.
        val e = errand; if (e != null && e.c === p.doll) { haptic(p.doll, 0.2f); show(e.c, e.thought) } else p.doll.poke()
    }
    override fun doubleTap(p: Pane) { learned(2, 12); refuse(); hush(p.doll); voice.hush(); openMenu(p) }
    override fun hold(p: Pane) { menu?.close(); if (ringing != null) { stopRinging(); return }; if (store.tapListens && refuse()) return; haptic(p.doll, 0.6f); sinceTap = System.currentTimeMillis(); finger = p.doll; if (store.tapListens) { learned(0, 7); p.doll.poke() } else listen(p.doll, true) }
    override fun letGo(p: Pane) {
        finger = null; if (listener !== p.doll) return
        // A short hold means "listen", a long one works like a walkie-talkie.
        hearing?.held = false; if (!ear.open) return
        if (System.currentTimeMillis() - sinceTap > 1400) ear.finish()
    }
    override fun grab(p: Pane, rawX: Float, rawY: Float) { finger = null; learned(3, 0); refuse(); menu?.close(); stopListening(); hush(p.doll); val (x, y) = toWorld(rawX, rawY); p.doll.grab(x, y) }
    override fun drag(p: Pane, rawX: Float, rawY: Float) { val (x, y) = toWorld(rawX, rawY); p.doll.dragTo(x, y) }
    override fun drop(p: Pane) { p.doll.drop(); remember(p.doll); val d = mine(p.doll); if (d.home != p.doll.home) d.home = p.doll.home; errand?.let { e -> if (e.c === p.doll && !taken(e.c)) main.postDelayed({ if (errand === e) show(e.c, e.thought) }, 900) } }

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
    /** From the notification, a tile or a shortcut. */
    fun talk() { comeBack(); (listener ?: leader())?.let { listen(it, false) } }

    /** The words that are being said right now, in the cloud above whoever is listening. */
    private var hearing: Speech.Thought? = null
    private fun names() = store.out.associate { it.id to listOf(it.name, it.model.name).distinct() }

    fun listen(c: Critter, held: Boolean) {
        stopRinging(); menu?.close(); if (listener !== c || !loop) stopListening()
        balloons.values.forEach { if (it !== balloons[c.model.id] && it.state.speech !== errand?.thought) it.hide() }
        if (!ear.allowed) { c.succeed(Clip.SHRUG); speak(c, "I need to *borrow the microphone* first.", chips = listOf(Chip("Allow", true) { hush(c); openApp("allow/mic") }), hold = 9f); return }
        if (!ear.possible) { c.fail(); speak(c, "This phone has no *speech service.*| The Google app brings one!", hold = 8f); return }
        if (!service.canHear()) { service.needEars { listen(c, held) }; return }
        // Whoever is at work goes on with it, quietly, behind these words.
        fresh(20_000); learned(1, 14); voice.hush(); lend(c); hearing?.held = held && finger === c; hearing?.let { show(c, it) }; ear.start()
    }
    /** All ears for whatever comes next. */
    private fun lend(c: Critter) { asking?.cancel(); listener = c; loop = false; c.listen(); hum(c, Sound.LISTEN); hearing = Speech.Thought().also { it.stop = { stopListening() } } }
    private var loop = false
    /** Ears shut; whatever was said is forgotten. */
    private fun stopListening() { ear.close(); val c = listener ?: return; val t = hearing; listener = null; hearing = null; c.puppet.level = 0f; if (t != null) leave(c, t); if (loop) again() }
    /** Takes a cloud away again. The doll goes back to its work, or to whatever it likes. */
    private fun leave(c: Critter, t: Speech.Thought) { if (balloons[c.model.id]?.state?.speech === t) hush(c); if (errand?.c === c) resume(c) else if (c.state == Critter.State.SERVING && ringing !== c) c.release() }

    override fun partial(text: String) {
        val c = listener ?: return
        if (hearing == null) {
            // "Keep listening": nobody pricks up their ears until a name comes up.
            val d = Names.called(text, names(), loose = true)?.let { panes[it.id]?.doll } ?: return
            if (d.state == Critter.State.HELD || d.state == Critter.State.LEAVING) return
            listener = d; hearing = Speech.Thought().also { it.stop = { stopListening() } }; d.listen()
        }
        val d = listener ?: c; hearing?.let { it.hear(text); if (balloons[d.model.id]?.state?.speech !== it) show(d, it) }
    }
    override fun level(value: Float) { val t = hearing ?: return; listener?.puppet?.level = value; t.level = value }
    override fun done(guesses: List<String>) { val c = listener ?: return; val t = hearing; listener = null; hearing = null; c.puppet.level = 0f; hear(c, guesses, loop, t ?: Speech.Thought()) }
    override fun trouble(what: Ear.Trouble) {
        val c = listener ?: return; val t = hearing
        // The line went dead in the middle of a sentence: what has arrived is worth trying.
        if (t != null && t.words.count { it == ' ' } > 0 && what != Ear.Trouble.MIC) { done(listOf(t.words)); return }
        listener = null; hearing = null; c.puppet.level = 0f
        if (loop) { if (t != null) leave(c, t); again(when (what) { Ear.Trouble.NOTHING -> 700; Ear.Trouble.NETWORK, Ear.Trouble.BUSY -> 6000; else -> 45_000 }); return }
        when (what) {
            Ear.Trouble.NOTHING -> { hum(c, Sound.NOPE); c.succeed(Clip.SHRUG); if (store.silent) hush(c) else speak(c, chatter.pick(Lines.nothing)) }
            Ear.Trouble.MIC -> { c.fail(); speak(c, "Something else is using the *microphone.*") }
            Ear.Trouble.NETWORK -> { c.fail(); speak(c, "I can't hear without *internet* here.| Offline listening is in my settings!", chips = listOf(Chip("Type instead", true) { hush(c); openApp("type/") }, Chip("Okay") { hush(c) }), hold = 9f) }
            Ear.Trouble.NONE -> { c.fail(); speak(c, "This phone has no *speech service.*") }
            Ear.Trouble.OFFLINE -> { c.fail(); speak(c, "I have no *offline ears* for this yet.| Use the phone's usual ones?", chips = listOf(Chip("Yes, do", true) { store.onPhone = false; listen(c, false) }, Chip("No") { hush(c); c.release() }), hold = 12f) }
            Ear.Trouble.BUSY -> { c.fail(); speak(c, "My ears are *busy.*| Try once more?") }
        }
        if (errand?.c === c) main.postDelayed({ if (balloons[c.model.id]?.open != true) resume(c) }, 3500)
    }

    /** "Keep listening": the ears open again by themselves until it is switched off. Only sentences with a name count. */
    private var rest = 0L
    private fun again(pause: Long = 700) { if (!store.keepListening) return; rest = System.currentTimeMillis() + pause; main.postDelayed({ overhear() }, pause + 20) }
    private fun overhear() {
        if (!store.keepListening || !visible || listener != null || ringing != null || menu != null || ear.open || !ear.allowed || !service.canHear() || System.currentTimeMillis() < rest) return
        val c = leader() ?: return; loop = true; hearing = null; listener = c; ear.start(casual = true)
    }

    private var asking: Job? = null
    /** Puts a question, and opens the ears again by itself once that has been read. */
    private fun inquire(c: Critter, text: String, chips: List<Chip>, open: () -> Boolean) {
        c.wait(Clip.THINK); speak(c, text, chips = chips, hold = 16f); asking?.cancel()
        asking = scope.launch { delay(1300 + Marks.words(text) * 170L); if (open() && visible && ringing == null && (listener == null || loop) && ear.allowed && service.canHear()) { asking = null; if (listener != null) stopListening(); lend(c); if (chips.size < 2) hearing?.let { show(c, it) }; ear.start() } }
    }

    // ---- Doing ---------------------------------------------------------------------------------------

    /** Something that has been asked for, from the first word to the last step. */
    private class Errand(var c: Critter, val said: List<String>, val thought: Speech.Thought) { var plan: Plan? = null }
    /** What is being done right now. Only "stop" ends it early; everything else that is said meanwhile waits in the [queue]. */
    private var errand: Errand? = null
    private var job: Job? = null
    private val queue = ArrayDeque<Errand>()
    /** Sentences are thought about one at a time, in the order they were said. */
    private val gate = Mutex()
    private var before: List<String> = emptyList()

    /** A typed or tapped command. */
    fun order(text: String) { comeBack(); leader()?.let { hear(it, listOf(text), false, Speech.Thought()) } }

    private fun hear(first: Critter, guesses: List<String>, casual: Boolean, thought: Speech.Thought) {
        // "Miso, dance!" is for Miso.
        val called = guesses.take(4).firstNotNullOfOrNull { Names.called(it, names(), loose = casual) }
        if (casual && called == null) { leave(first, thought); again(); return }
        val c = called?.let { panes[it.id]?.doll } ?: first; if (c !== first) leave(first, thought)
        if (casual && called?.bare == true) { main.post { listen(c, false) }; return }
        val e = Errand(c, (if (casual) listOf(called!!.text) else guesses).map { it.replace(MEANT, "").ifBlank { it } }, thought)
        val idle = errand == null; thought.heard(guesses[0].trim()); thought.stop = { halt(e) }; if (idle) { asking?.cancel(); c.wait(Clip.HEARD) }; show(c, thought)
        // Heard by accident, "loose" names are only taken seriously when the rest makes sense as well.
        val sure = !casual || Names.called(guesses[0], names()) != null
        scope.launch {
            withTimeoutOrNull(5000) { loaded.await() }
            gate.withLock {
                e.plan = withContext(Dispatchers.Default) { runCatching { brain.understand(e.said) }.getOrNull() }; val plan = e.plan
                if (casual && plan == null && !(sure && mind.ready)) { leave(c, thought); again(); return@withLock }
                // "Stop!" is the one thing that never waits for its turn.
                if (plan != null && plan.steps.all { it is Act.Cancel } && errand != null) { halt(); return@withLock }
                val now = errand; if (now == null) { begin(e); return@withLock }
                queue.addLast(e); waiting(); if (e.c !== now.c) { e.thought.step("Right after ${mine(now.c).name}"); e.c.succeed(Clip.NOD) }
                main.postDelayed({ if (errand !== e) { if (e.c !== errand?.c) { if (balloons[e.c.model.id]?.state?.speech === e.thought) hush(e.c) } else resume(e.c) } }, 1100); again()
            }
        }
    }
    private fun waiting() { errand?.thought?.next = queue.joinToString(", ") { "“" + it.said[0] + "”" } }

    private fun begin(e: Errand) {
        errand = e; e.thought.stop = { halt(e) }; waiting()
        job = scope.launch(start = CoroutineStart.LAZY) {
            try { if (balloons[e.c.model.id]?.state?.speech !== e.thought && !taken(e.c)) show(e.c, e.thought); fulfil(e) }
            catch (x: CancellationException) { throw x } catch (x: Exception) { android.util.Log.w("dolls", "errand", x); present(e, Outcome(false, chatter.pick(Lines.oops), quiet = false)) }
            if (errand !== e) return@launch
            errand = null; val next = queue.removeFirstOrNull()
            // Whoever waits lets the last line be read first.
            if (next != null) { errand = next; delay(1500); if (errand === next) begin(next) } else again()
        }.also { it.start() }
    }

    /** "Stop!": what is being done ends here, and what was waiting is forgotten. */
    private fun halt(only: Errand? = null) {
        refuse(); val e = errand; if (e == null || only != null && only !== e) { if (only != null) { queue.remove(only); waiting(); leave(only.c, only.thought) }; return }
        queue.clear(); errand = null; asking?.cancel(); brain.open = null; job?.cancel(); job = null; Hands.now?.numbers(false)
        if (taken(e.c)) return
        e.c.succeed(Clip.NOD); if (store.silent) hush(e.c) else speak(e.c, chatter.pick(Lines.cancel)); again()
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
    /** Says how it went, as soon as the doll has a mouth free for it. */
    private suspend fun present(e: Errand, r: Outcome, trick: Boolean = false) {
        while (taken(e.c)) delay(120); val c = e.c
        if (!visible) { if (!r.quiet && (r.say != null || r.paper != null)) { since = System.currentTimeMillis(); missed = { scope.launch { present(e, r) } } }; return }
        if (!trick) if (r.ok) c.succeed(r.clip ?: Clip.DONE) else { c.fail(); hum(c, Sound.NO) }
        if (r.paper != null) { hum(c, Sound.CHAT, 7); show(c, r.paper, 60f); return }
        val line = r.say ?: if (trick || !r.ok) null else chatter.pick(Lines.done)
        if (line == null || store.silent && r.quiet) hush(c) else speak(c, line, brief = r.say == null, chips = r.chips, hold = if (r.quiet) 0f else Agent.reading(line) + if (r.chips.isEmpty()) 1f else 5f)
    }

    /** What has just been said and answered, so that "and tomorrow?" makes sense to the AI. */
    private class Talk(val at: Long, val said: String, val answer: String)
    private val talks = ArrayDeque<Talk>()
    private fun recent() = talks.filter { System.currentTimeMillis() - it.at < 300_000 }.takeLast(3).map { it.said to it.answer }
    private fun note(e: Errand, answer: String?) { talks.addLast(Talk(System.currentTimeMillis(), e.said[0], answer?.let { Marks.plain(it) }?.takeIf { it.isNotBlank() } ?: "Done.")); if (talks.size > 6) talks.removeFirst() }
    /** The AI has asked something back; until then the next sentence is taken as the answer. */
    private var asked = 0L

    /** Gets it done, whatever that takes: with its own wits, with a look into the internet, or with Gemini's help. */
    private suspend fun fulfil(e: Errand) {
        val plan = e.plan; val reply = System.currentTimeMillis() < asked; asked = 0
        if (plan == null || plan.steps.none { it is Act.Again }) before = e.said
        delay(240)
        val hard = brain.puzzling(plan, e.said[0]) || reply && (plan == null || plan.score < 0.97f)
        if (plan != null && !hard) { perform(e, plan); return }
        val question = (plan?.steps?.singleOrNull() as? Act.Look)?.what
        if (mind.online) {
            // Weather, money and news are the same for everybody and need no AI.
            if (question != null && !reply && store.looksUp) { step(e, "Looking it up", Clip.SEARCH); mind.live(question)?.let { found(e, it); return } }
            if (consult(e, plan)) return
            if (question != null && store.looksUp) { step(e, "Looking it up", Clip.SEARCH); mind.find(question)?.let { found(e, it); return } }
        } else if ((question != null && store.looksUp || plan == null && mind.ready) && !Guard.reaches(e.said[0], "")) {
            wishes += Wish(e.said, System.currentTimeMillis()); if (wishes.size > 3) wishes.removeAt(0); val w = wishes.last()
            present(e, Outcome(true, "No *internet* right now.| I'll find out as soon as it's back!", Clip.SHRUG, quiet = false, chips = listOf(Chip("Good", true) { hush(e.c) }, Chip("Forget it") { wishes.remove(w); hush(e.c) }))); return
        }
        if (plan != null) perform(e, plan) else unknown(e)
    }

    /** Hands it over to Gemini. False if there is no getting through and nothing has happened yet. */
    private var tired = 0L; private var toldKey = false
    private suspend fun consult(e: Errand, plan: Plan?): Boolean {
        if (!mind.ready || System.currentTimeMillis() < tired) return false
        val w = Worker(e); step(e, "Thinking", Clip.THINK); val last = plan?.steps?.lastOrNull(); val stuck = (last as? Act.Cannot)?.why ?: (last as? Act.Ask)?.question
        try {
            val r = mind.work(e.said, recent(), if (stuck == null) "" else "The doll's own grammar got stuck at: ${Marks.plain(stuck)}", mine(e.c).name, w)
            note(e, r.say); Mind.trouble = null
            if (r.asks && w.paper == null) { while (taken(e.c)) delay(120); asked = System.currentTimeMillis() + 90_000; val c = e.c; inquire(c, r.say, listOf(Chip("Never mind") { asked = 0; hush(c); c.release() })) { asked > 0 } }
            else present(e, Outcome(true, r.say, quiet = false, chips = r.link?.let { l -> listOf(Chip("Show me") { hush(e.c); browse(l.url) }) }.orEmpty(), paper = w.paper))
            return true
        } catch (t: Gemini.Trouble) {
            Mind.trouble = t.why; android.util.Log.w("dolls", "Gemini: ${t.why} ${t.detail.take(200)}"); val now = System.currentTimeMillis()
            if (t.why == Gemini.Why.LIMIT) tired = now + maxOf(60, t.wait) * 1000L else if (t.why == Gemini.Why.KEY) tired = now + 600_000
            val why = when (t.why) { Gemini.Why.KEY -> "Google doesn't know my *key* any more."; Gemini.Why.LIMIT -> "Gemini needs a *break.*"; Gemini.Why.OFFLINE -> "The *internet* went away."; Gemini.Why.REFUSED -> "Gemini wouldn't help with *that one.*"; else -> "Gemini isn't *answering.*" }
            if (w.acted) { present(e, Outcome(false, "I got stuck halfway.| $why", quiet = false)); return true }
            if (t.why == Gemini.Why.REFUSED) { present(e, Outcome(false, why, quiet = false)); return true }
            if (t.why == Gemini.Why.KEY && !toldKey) { toldKey = true; present(e, Outcome(false, why, quiet = false, chips = listOf(Chip("Check the key", true) { hush(e.c); openApp("key") }))); return true }
            step(e, Marks.plain(why), Clip.THINK); return false
        }
    }

    /** The hands and eyes the AI borrows. */
    private inner class Worker(val e: Errand) : Mind.Body {
        /** Something has been changed on the phone, so starting all over again would do it twice. */
        var acted = false; var paper: Speech.Paper? = null
        override fun step(what: String, clip: Clip) = this@Show.step(e, what, clip)
        override fun aim(t: Hands.Target) { acted = true; this@Show.aim(e.c, t) }
        override fun paper(title: String, lines: List<String>) { val c = e.c; paper = Speech.Paper(title, lines, listOf(Chip("Keep it") { store.notes = listOf(title + "\n" + lines.joinToString("\n")) + store.notes; hush(c); c.succeed(Clip.SALUTE) }, Chip("Thanks", true) { hush(c); c.release() })) }
        override suspend fun <T> unseen(go: suspend () -> T): T { ducked = true; decide(); try { return go() } finally { ducked = false; decide() } }
        override suspend fun follow(text: String): String {
            val plan = gate.withLock { withContext(Dispatchers.Default) { runCatching { brain.understand(listOf(text)) }.getOrNull() }.also { brain.open = null } } ?: return "The doll does not understand that. Put it more simply, or use another tool."
            val wish = e.said.joinToString(" / "); val told = ArrayList<String>()
            for (a in plan.steps) {
                val no = when (a) {
                    is Act.Look -> "That is a question. Use look_up for it."
                    is Act.Cannot -> "Not possible: ${Marks.plain(a.why)}"
                    is Act.Ask -> "Something is missing: ${Marks.plain(a.question)}" + (if (a.options.isEmpty()) "" else " Choices: ${a.options.joinToString(", ")}.") + " Say it again with everything in it, or ask the person."
                    is Act.Cancel, is Act.Again -> "Only the person can say that."
                    is Act.Call -> if (Guard.reaches(wish, a.who.name)) null else "The person has not asked to call ${a.who.name}. Do not do that."
                    is Act.Send -> if (Guard.reaches(wish, a.who.name)) null else "The person has not asked to write to ${a.who.name}. Do not do that."
                    is Act.Type -> if (Guard.mask(a.text) == a.text) null else "Card numbers, account numbers and codes are for the person to type."
                    // What is put off is still the person's to ask for.
                    is Act.At -> brain.understand(listOf(a.say))?.steps?.firstNotNullOfOrNull { s -> (s as? Act.Call)?.who ?: (s as? Act.Send)?.who }?.let { w -> if (Guard.reaches(wish, w.name)) null else "The person has not asked to reach ${w.name}. Do not do that." }
                    else -> null
                }
                if (no != null) { told += no; break }
                acted = true; val r = carry(e, a, strict = true); told += (if (r.ok) "Done" else "Failed") + (r.say?.let { ": " + Marks.plain(it) } ?: ".")
                if (!r.ok || r.stop) break
            }
            return told.joinToString("\n")
        }
    }
    /** The last press that spends money or wipes something: the AI has to leave that one alone. */
    private class Final(val label: String) : Exception()

    /** Something was found out: says it, or pins it on the notepad if it is longer. */
    private suspend fun found(e: Errand, f: Found) { note(e, f.say + f.lines.joinToString("") { "; $it" }); present(e, news(e.c, f)) }
    private fun news(c: Critter, f: Found): Outcome {
        val chips = ArrayList<Chip>(); if (f.guessed.isNotEmpty()) chips += Chip("Not ${f.guessed}?") { hush(c); openApp("town") }
        if (f.link.isNotEmpty()) chips += Chip(if (f.source.length in 1..14) f.source else "Read more") { hush(c); browse(f.link) }
        if (f.lines.isEmpty()) return Outcome(true, f.say, quiet = false, chips = chips)
        return Outcome(true, f.say, quiet = false, paper = Speech.Paper(f.title.ifBlank { Marks.plain(f.say) }, f.lines, chips + Chip("Thanks", true) { hush(c); c.release() }) { i -> f.links.getOrNull(i)?.let { hush(c); browse(it) } })
    }
    private fun browse(url: String) { Phone.open(context, Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }

    private suspend fun unknown(e: Errand) {
        val said = e.said[0]; val c = e.c; hum(c, Sound.HMM)
        val chips = arrayListOf(Chip("Fix the words", true) { hush(c); openApp("type/$said") }, Chip("Search the web") { order("search the web for $said") })
        if (Secret.key.isEmpty() && store.smart) chips += Chip("Make me smarter") { hush(c); openApp("key") }
        present(e, Outcome(true, chatter.pick(Lines.unknown).replace("{said}", said), Clip.SHRUG, quiet = false, chips = chips))
    }

    /** Questions that came while there was no internet. */
    private class Wish(val said: List<String>, val at: Long)
    private val wishes = ArrayList<Wish>()
    private val wires = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(n: Network) { main.postDelayed({ connected() }, 2000) } }
    private fun connected() {
        if (!mind.online) return; tired = 0; val all = wishes.filter { System.currentTimeMillis() - it.at < 1_800_000 }; wishes.clear(); val c = leader() ?: return
        for (w in all) hear(c, w.said, false, Speech.Thought().also { it.step("The internet is back!") })
    }

    /** Runs through all steps of a plan. One that fails does not keep the others from being done, unless they build on it. */
    private suspend fun perform(e: Errand, plan: Plan) {
        // Numbers on the buttons wait for "tap 7"; anything else clears them away.
        if (plan.steps.none { it is Act.TapNumber || it is Act.Scroll || it is Act.Hand && it.press == Press.NUMBERS }) Hands.now?.numbers(false)
        var bad: Outcome? = null; val said = ArrayList<String>()
        for ((i, a) in plan.steps.withIndex()) {
            val r = carry(e, a); r.say?.let { said += it }; val lastOne = i == plan.steps.lastIndex; val trick = a is Act.Do || a is Act.Walk
            if (r.stop) { note(e, r.say); return }
            if (!r.ok) { bad = r; if (!lastOne && plan.steps.drop(i + 1).none { it is Act.Tap || it is Act.TapNumber || it is Act.Type || it is Act.Scroll || it is Act.Swipe || it is Act.Hand }) { present(e, r); delay(1900); continue }; present(e, r); note(e, r.say); return }
            if (lastOne) { note(e, said.joinToString(" ")); if (!r.shown) present(e, if (bad != null && r.say == null) Outcome(true, "The rest is *done!*") else r, trick); return }
            // Something worth reading in the middle stays for a moment.
            if (r.shown) delay(2200) else if (trick) delay(1300) else if (r.paper != null || r.say != null && !r.quiet) { present(e, r); delay(((Agent.reading(r.say ?: "") * 700).toLong()).coerceAtMost(5000)) } else delay(500)
        }
    }

    /** Does one thing. [strict]: the AI is asking, not the person. */
    private suspend fun carry(e: Errand, a: Act, strict: Boolean = false): Outcome {
        if (a.careful && store.pause && !confirm(e.c, a)) return Outcome(true, stop = true).also { e.c.succeed(Clip.NOD); if (store.silent) hush(e.c) else speak(e.c, chatter.pick(Lines.cancel)) }
        if (a is Act.Look) {
            if (store.looksUp) { if (!mind.online) return Outcome(false, "I can't look that up without *internet.*", quiet = false); step(e, "Looking it up", Clip.SEARCH); (mind.live(a.what) ?: mind.find(a.what))?.let { return news(e.c, it) } }
            step(e, "Asking the web"); return doer.act(Act.Search(a.what, Where.WEB)) {}
        }
        own(e.c, a)?.let { return it }
        step(e, doer.title(a)); delay(200)
        return try { doer.act(a) { t -> if (strict && Guard.last(t.label)) throw Final(t.label); aim(e.c, t) } } catch (x: CancellationException) { throw x } catch (x: Final) { Outcome(false, "“${x.label}” is the last step, and that one is *yours.*", quiet = false) } catch (x: Exception) { android.util.Log.w("dolls", "$a", x); Outcome(false, chatter.pick(Lines.oops), quiet = false) }
    }

    /** Only with "Wait before calls and messages" switched on: a countdown before something that reaches another person. */
    private var pending: CompletableDeferred<Boolean>? = null
    private fun refuse(): Boolean = pending?.complete(false) == true
    private suspend fun confirm(c: Critter, a: Act): Boolean {
        if (!visible) return false
        val answer = CompletableDeferred<Boolean>(); pending = answer
        val (title, text) = when (a) { is Act.Call -> (if (a.video) "Video call ${a.who.name}?" else "Call ${a.who.name}?") to (if (a.via == Via.WHATSAPP) "with WhatsApp" else a.who.number); is Act.Send -> "To ${a.who.name}" to a.body; else -> "Sure?" to "" }
        c.wait(Clip.THINK); hum(c, Sound.HMM)
        show(c, Speech.Careful(title, text, 4.5f, { answer.complete(true) }, { answer.complete(false) }))
        try { return withTimeoutOrNull(4500) { answer.await() } ?: true } finally { if (pending === answer) pending = null }
    }

    private fun aim(c: Critter, t: Hands.Target) {
        if (t.at.isEmpty) return
        c.point(t.at.exactCenterX() / scale); val p = panes[c.model.id] ?: return
        Hands.now?.spark(p.screenX, (p.headY + p.screenY) / 2, t)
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
        is Act.Ask -> { ask(c, a); Outcome(true, stop = true) }
        is Act.Again -> { val g = before; if (g.isEmpty()) Outcome(false, "Do *what* again?", quiet = false) else { main.post { hear(c, g, false, Speech.Thought()) }; Outcome(true, stop = true) } }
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

    private fun ask(c: Critter, a: Act.Ask) = inquire(c, a.question, a.options.take(4).map { o -> Chip(o) { hush(c); hear(c, listOf(o), false, Speech.Thought()) } } + Chip("Never mind") { brain.open = null; hush(c); c.release() }) { brain.open != null }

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
        hum(c, Sound.DING); hear(c, listOf(l.what), false, Speech.Thought().also { it.step("It’s time!") }); return true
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
    private companion object { /** "No, I said …": what counts is what comes after. */ val MEANT = Regex("^(?:(?:no|nope|wrong|not that)[, ]+)?(?:(?:i|what i) (?:said|meant)(?: was)?|i mean)[, ]+(?=\\S+ \\S)", RegexOption.IGNORE_CASE) }
}
