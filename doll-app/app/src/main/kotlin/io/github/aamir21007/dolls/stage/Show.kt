package io.github.aamir21007.dolls.stage

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.view.Choreographer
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
import io.github.aamir21007.dolls.core.Chip
import io.github.aamir21007.dolls.core.Later
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.doer.Doer
import io.github.aamir21007.dolls.doer.Hands
import io.github.aamir21007.dolls.doer.Laters
import io.github.aamir21007.dolls.doer.Outcome
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.sys
import io.github.aamir21007.dolls.ui.MenuItem
import kotlinx.coroutines.*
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
    private val chatter = Chatter(today = java.time.LocalDate::now); private val brain = Brain(); private val voice = Voice(context, store); private val ear = Ear(context, store, this); private val doer = Doer(context, store)

    private var screenW = 1080; private var screenH = 2400; private var floor = 2340; private var roof = 80; private var scale = 4; private var sideways = false
    private var full = false; private var away = 0L; private var asleep = false; private var rolling = false
    private var last = 0L

    // ---- Curtain up, curtain down --------------------------------------------------------------------

    fun open() {
        measure(); sync(); store.watch(watcher); scope.launch { refreshBook() }; pulse.run(); probe(); roll()
    }
    fun close() {
        store.unwatch(watcher); rolling = false; Choreographer.getInstance().removeFrameCallback(this); main.removeCallbacksAndMessages(null); scope.cancel(); ear.close(); menu?.dismiss()
        balloons.values.forEach { it.drop() }; panes.values.forEach { it.close() }; panes.clear(); probe?.let { runCatching { wm.removeViewImmediate(it) } }; voice.close(); owner.close(); painter.shutdown()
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
        habits.roam = store.roam; habits.climbs = store.climbs; habits.gravity = store.gravity; habits.napAfter = store.napAfter; habits.thinksAloud = store.thinksAloud && !store.silent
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
                if (d.edge != 0) c.tuck(d.edge) else c.enter(d.home.coerceIn(0.1f, 0.9f))
            } else {
                if (p.doll.look != d.look) { p.doll.look = d.look; p.doll.puppet.burst(Puff.SPARKLE, Spot.BODY); p.doll.puppet.burst(Puff.SPARKLE, Spot.HEAD); p.doll.puppet.jolt(2f) }
                p.scale = scale
            }
        }
        if (store.keepListening && !keeping && ear.allowed && !service.canHear()) service.needEars { overhear() }; keeping = store.keepListening; if (!keeping && loop && ear.open) stopListening()
        roll(); service.refresh()
    }
    private var keeping = false
    private fun drop(id: String) { panes.remove(id)?.close(); balloons.remove(id)?.drop(); playing.remove(id); troupe.dolls.removeAll { it.model.id == id } }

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
        decide()
    }
    fun turned() { measure(); menu?.close() }

    /** A hair-wide window that notices when an app takes over the whole screen. */
    private var probe: View? = null
    @SuppressLint("ViewConstructor") private fun probe() {
        val v = View(context); probe = v
        if (Build.VERSION.SDK_INT >= 30) v.setOnApplyWindowInsetsListener { _, i -> val f = !i.isVisible(WindowInsets.Type.statusBars()); if (f != full) { full = f; decide() }; i }
        else @Suppress("DEPRECATION") v.setOnSystemUiVisibilityChangeListener { s -> val f = s and View.SYSTEM_UI_FLAG_FULLSCREEN != 0; if (f != full) { full = f; decide() } }
        runCatching { wm.addView(v, floating(1, 1, touch = false).apply { alpha = 0f }) }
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
        if (!v) { halt(); balloons.values.forEach { it.drop() }; menu?.close() }
        roll()
    }
    /** Out of sight for a moment, so that a screenshot shows the screen and nobody on it. */
    private var ducked = false
    fun screen(on: Boolean) { asleep = !on; if (!on) { ear.close(); voice.hush() } else pulse.run(); decide() }
    fun hideFor(minutes: Int) { away = System.currentTimeMillis() + minutes * 60_000L; decide(); main.removeCallbacks(back); main.postDelayed(back, minutes * 60_000L) }
    private val back = Runnable { comeBack(); leader()?.react(Clip.WAVE, Sound.YES) }
    fun comeBack() { main.removeCallbacks(back); away = 0; decide() }

    // ---- Frames --------------------------------------------------------------------------------------

    private fun roll() {
        val want = panes.isNotEmpty() && (visible || panes.values.any { it.doll.state == Critter.State.LEAVING })
        if (want && !rolling) { rolling = true; last = System.nanoTime(); Choreographer.getInstance().let { it.removeFrameCallback(this); it.postFrameCallback(this) } } else if (!want) rolling = false
    }

    override fun doFrame(now: Long) {
        if (!rolling) return
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f); last = now
        var busy = 8; val lead = leader()
        for (p in panes.values.toList()) {
            val id = p.doll.model.id; val sound = playing[id]
            p.doll.puppet.talk = if (sound != null) { if (sound.over) { playing.remove(id); 0f } else sound.mouth } else (balloons[id]?.state?.murmur ?: 0f)
            p.shy = reading && p.doll !== lead && p.age > 5f && p.doll.state != Critter.State.SERVING && p.doll.state != Critter.State.LEAVING
            p.step(dt, floor, thrifty); busy = maxOf(busy, p.rate(thrifty))
            balloons[id]?.let { b -> if (b.open && p.shy) b.hide() else if (b.open) b.follow(p.screenX, p.headY, p.screenY, screenW, roof) }
        }
        spread(dt)
        troupe.mingle(dt)
        Choreographer.getInstance().postFrameCallbackDelayed(this, if (busy >= 60) 0 else 1000L / busy - 14)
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
        if (n > 3 || now < next || store.silent || !visible || reading || ringing != null || menu != null || listener != null || job?.isActive == true || balloons.values.any { it.open }) return
        val c = leader() ?: return; if (c.state != Critter.State.FREE) return
        if (next == 0L) { next = now + 3500; return }
        // Nobody wants to be told a fourth time.
        if (told++ >= 3 || n == 1 && !(ear.allowed && ear.possible)) { store.lesson = n + 1; told = 0; return }
        next = now + 40_000L * told
        c.react(listOf(Clip.WAVE, Clip.LISTEN, Clip.NOD, Clip.WINK)[n]); speak(c, when (n) { 0 -> if (store.tapListens) "*Hold me!*| I like that." else "*Tap me!*| I like that."; 1 -> if (store.tapListens) "Now *tap me*| and say “tell me a joke”." else "Now *hold me*| and say “tell me a joke”."; 2 -> "Tap me *twice*| to see what else I've got."; else -> "Oh, and you can *throw me.*| I pretend not to like it." }, hold = 9f)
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
            val h = Hands.now; keys = h?.keyboard; lift(); overhear(); teach()
            watch?.let { w -> if (visible && listener == null && ringing == null && menu == null && job?.isActive != true && balloons.values.none { it.open }) leader()?.let { show(it, w) } }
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
        speak(doll, text, topic == Topic.REPLY || topic == Topic.MEET)
        if (chatter.party()) repeat(12) { doll.puppet.burst(Puff.CONFETTI, Spot.HEAD) }
    }

    override fun haptic(doll: Critter, strength: Float) {
        if (!store.buzz || !visible) return
        Buzz.go(context, strength)
    }

    private val ALOUD = setOf(Topic.THOUGHT, Topic.MEET, Topic.REPLY, Topic.SLEEPY, Topic.HIDING)
    private fun balloon(c: Critter) = balloons.getOrPut(c.model.id) { Balloon(context, wm, owner, store, { service.dark() }) { tapBubble(c) } }
    private val closers = HashMap<String, Runnable>()
    private fun show(c: Critter, s: Speech, seconds: Float = 0f) {
        if (!visible) return
        val b = balloon(c); panes[c.model.id]?.let { b.follow(it.screenX, it.headY, it.screenY, screenW, roof) }; b.show(s)
        closers.remove(c.model.id)?.let(main::removeCallbacks)
        if (seconds > 0f) { val r = Runnable { if (b.state.speech === s) b.hide() }; closers[c.model.id] = r; main.postDelayed(r, (seconds * 1000).toLong()) }
    }
    private fun hush(c: Critter) { balloons[c.model.id]?.hide() }

    /** Says a line: mumbles it and writes it out. */
    fun speak(c: Critter, text: String, brief: Boolean = false, chips: List<Chip> = emptyList(), hold: Float = 0f) {
        val words = Marks.words(text); hum(c, Sound.CHAT, words.coerceIn(2, 11), text.trimEnd().trimEnd('*', '~', '^', '_').endsWith('?'))
        show(c, Speech.Line(text, chips), if (hold > 0f) hold else (if (brief) 1.6f else 2.4f) + words * 0.36f)
    }
    private fun tapBubble(c: Critter) { val s = balloons[c.model.id]?.state?.speech; if (s is Speech.Line && s.chips.isEmpty()) hush(c) else if (s is Speech.Hearing) ear.finish() }

    // ---- Fingers -------------------------------------------------------------------------------------

    private fun toWorld(rawX: Float, rawY: Float) = rawX / scale to (floor - rawY) / scale
    private var listener: Critter? = null
    private var sinceTap = 0L

    override fun tap(p: Pane) {
        menu?.close()
        if (ringing != null) { stopRinging(); return }
        if (halt()) return
        if (listener === p.doll && ear.open && !loop) { ear.finish(); return }
        if (store.tapListens) listen(p.doll, false) else { learned(0, 7); p.doll.poke() }
    }
    override fun doubleTap(p: Pane) { learned(2, 12); halt(); hush(p.doll); voice.hush(); openMenu(p) }
    override fun hold(p: Pane) { menu?.close(); if (ringing != null) { stopRinging(); return }; if (store.tapListens && halt()) return; haptic(p.doll, 0.6f); sinceTap = System.currentTimeMillis(); if (store.tapListens) { learned(0, 7); p.doll.poke() } else listen(p.doll, true) }
    override fun letGo(p: Pane) {
        if (listener !== p.doll || !ear.open) return
        // A short hold means "listen", a long one works like a walkie-talkie.
        (balloons[p.doll.model.id]?.state?.speech as? Speech.Hearing)?.held = false
        if (System.currentTimeMillis() - sinceTap > 1400) ear.finish()
    }
    override fun grab(p: Pane, rawX: Float, rawY: Float) { learned(3, 0); halt(); menu?.close(); stopListening(); hush(p.doll); val (x, y) = toWorld(rawX, rawY); p.doll.grab(x, y) }
    override fun drag(p: Pane, rawX: Float, rawY: Float) { val (x, y) = toWorld(rawX, rawY); p.doll.dragTo(x, y) }
    override fun drop(p: Pane) { p.doll.drop(); val d = mine(p.doll); store.change { d.home = p.doll.home; d.edge = p.doll.edge } }

    private var menu: MenuWindow? = null
    private fun openMenu(p: Pane) {
        if (menu != null) { menu?.close(); return }
        val c = p.doll; val d = mine(c); c.wait(Clip.STAND)
        val items = ArrayList<MenuItem>()
        items += MenuItem("mic", "Talk") { listen(c, false) }
        items += MenuItem(if (store.silent) "sound" else "mute", if (store.silent) "Unmute" else "Silent", store.silent) { store.silent = !store.silent; c.release() }
        items += MenuItem("hanger", "Dress up") { openApp("dress/${d.id}") }
        if (Hands.now != null) items += MenuItem("numbers", "Numbers") { order("show numbers") }
        items += MenuItem("moon", "Nap") { c.release(); c.sleepNow() }
        items += MenuItem("clock", "Hide 10 min") { hideFor(10) }
        if (panes.size > 1) items += MenuItem("home", "Send home") { d.out = false }
        items += MenuItem("gear", "Settings") { openApp("settings") }
        val t = java.time.LocalTime.now(); val next = store.later.minByOrNull { it.at }
        val hint = if (next != null) (next.what.ifBlank { if (next.timer) "Timer" else "Reminder" }) + " in " + Times.show(((next.at - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(1)) else "${Times.clock(t, android.text.format.DateFormat.is24HourFormat(context))} · ${senses.battery}%"
        menu = MenuWindow(context, store, service.dark(), d.name, hint, items) { menu = null; if (c.state == Critter.State.SERVING && (listener == null || loop) && job?.isActive != true) c.release() }.also { it.open(p.screenX, p.headY, p.screenY, screenW, roof) }
    }
    fun openApp(where: String) { context.startActivity(Intent(context, MainActivity::class.java).putExtra("go", where).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }

    // ---- Listening -----------------------------------------------------------------------------------

    private fun leader() = (panes[store.lead] ?: panes.values.firstOrNull())?.doll
    /** From the notification, a tile or a shortcut. */
    fun talk() { comeBack(); (listener ?: leader())?.let { listen(it, false) } }

    fun listen(c: Critter, held: Boolean) {
        stopRinging(); menu?.close(); balloons.values.forEach { if (it !== balloons[c.model.id]) it.hide() }
        if (!ear.allowed) { c.succeed(Clip.SHRUG); speak(c, "I need to *borrow the microphone* first.", chips = listOf(Chip("Allow", true) { hush(c); openApp("allow/mic") }), hold = 9f); return }
        if (!ear.possible) { c.fail(); speak(c, "This phone has no *speech service.*| The Google app brings one!", hold = 8f); return }
        if (!service.canHear()) { service.needEars { listen(c, held) }; return }
        // Whatever was going on ends here: somebody has something new to say.
        job?.cancel(); fresh(20_000)
        learned(1, 14); voice.hush(); listener = c; loop = false; c.listen(); hum(c, Sound.LISTEN)
        show(c, Speech.Hearing().also { it.held = held }); ear.start()
    }
    private var loop = false
    private fun stopListening() { ear.close(); val c = listener ?: return; listener = null; hush(c); if (c.state == Critter.State.SERVING) c.release() }

    override fun partial(text: String) { val c = listener ?: return; if (loop) return; (balloons[c.model.id]?.state?.speech as? Speech.Hearing)?.words = text }
    override fun level(value: Float) { val c = listener ?: return; if (loop) return; c.puppet.level = value; (balloons[c.model.id]?.state?.speech as? Speech.Hearing)?.level = value }
    override fun done(guesses: List<String>) { val c = listener ?: return; listener = null; c.puppet.level = 0f; hear(c, guesses, loop) }
    override fun trouble(what: Ear.Trouble) {
        val c = listener ?: return; listener = null; c.puppet.level = 0f
        if (loop) { again(when (what) { Ear.Trouble.NOTHING -> 700; Ear.Trouble.NETWORK, Ear.Trouble.BUSY -> 6000; else -> 45_000 }); return }
        when (what) {
            Ear.Trouble.NOTHING -> { hum(c, Sound.NOPE); if (store.silent) { hush(c); c.succeed(Clip.SHRUG) } else { c.succeed(Clip.SHRUG); speak(c, chatter.pick(Lines.nothing)) } }
            Ear.Trouble.MIC -> { c.fail(); speak(c, "Something else is using the *microphone.*") }
            Ear.Trouble.NETWORK -> { c.fail(); speak(c, "The speech service wants the *internet.*| Offline listening is in my settings!", hold = 7f) }
            Ear.Trouble.NONE -> { c.fail(); speak(c, "This phone has no *speech service.*") }
            Ear.Trouble.OFFLINE -> { c.fail(); speak(c, "I have no *offline ears* for this yet.| Use the phone's usual ones?", chips = listOf(Chip("Yes, do", true) { store.onPhone = false; listen(c, false) }, Chip("No") { hush(c); c.release() }), hold = 12f) }
            Ear.Trouble.BUSY -> { c.fail(); speak(c, "My ears are *busy.*| Try once more?") }
        }
    }

    /** "Keep listening": the ears open again by themselves until it is switched off. Only sentences with a name count. */
    private var rest = 0L
    private fun again(pause: Long = 700) { if (!store.keepListening) return; rest = System.currentTimeMillis() + pause; main.postDelayed({ overhear() }, pause + 20) }
    private fun overhear() {
        if (!store.keepListening || !visible || listener != null || ringing != null || menu != null || job?.isActive == true || ear.open || !ear.allowed || !service.canHear() || System.currentTimeMillis() < rest) return
        val c = leader() ?: return; loop = true; listener = c; ear.start(casual = true)
    }

    // ---- Doing ---------------------------------------------------------------------------------------

    private var job: Job? = null
    private var before: List<String> = emptyList()

    /** A typed or tapped command. */
    fun order(text: String) { comeBack(); leader()?.let { hear(it, listOf(text), false) } }

    private fun hear(first: Critter, guesses: List<String>, casual: Boolean) {
        job?.cancel()
        job = scope.launch {
            // "Miso, dance!" is for Miso.
            val names = store.out.associate { it.id to listOf(it.name, it.model.name).distinct() }
            val called = guesses.take(4).firstNotNullOfOrNull { Names.called(it, names, loose = casual) }
            if (casual && called == null) { again(); return@launch }
            val c = called?.let { panes[it.id]?.doll } ?: first; if (c !== first && !casual) { hush(first); first.release() }
            if (casual && called?.bare == true) { main.post { listen(c, false) }; return@launch }
            val said = if (casual) listOf(called!!.text) else guesses
            withTimeoutOrNull(5000) { loaded.await() }
            val plan = withContext(Dispatchers.Default) { runCatching { brain.understand(said) }.getOrNull() }
            if (casual && plan == null) { again(); return@launch }
            if (plan == null) {
                before = guesses; c.succeed(Clip.SHRUG); hum(c, Sound.HMM)
                val text = chatter.pick(Lines.unknown).replace("{said}", guesses[0])
                if (store.silent) show(c, Speech.Line("_“${guesses[0]}”?_"), 2.6f) else speak(c, text, chips = listOf(Chip("Search the web") { order("search the web for ${guesses[0]}") }, Chip("What can you do?") { openApp("tricks") }), hold = 7f)
            } else {
                if (plan.steps.none { it is Act.Again }) before = guesses
                perform(c, plan)
            }
            again()
        }
    }

    private suspend fun perform(c: Critter, plan: Plan) {
        // Numbers on the buttons wait for "tap 7"; anything else clears them away.
        if (plan.steps.none { it is Act.TapNumber || it is Act.Scroll || it is Act.Hand && it.press == Press.NUMBERS }) Hands.now?.numbers(false)
        for ((i, a) in plan.steps.withIndex()) {
            val lastOne = i == plan.steps.lastIndex
            if (a.careful && store.asks && !confirm(c, a)) { c.succeed(Clip.NOD); if (!store.silent) speak(c, chatter.pick(Lines.cancel)) else hush(c); return }
            val r = own(c, a) ?: run {
                c.work(); show(c, Speech.Busy(doer.title(a))); delay(260)
                try { doer.act(a) { t -> aim(c, t) } } catch (e: CancellationException) { throw e } catch (e: Exception) { Outcome(false, chatter.pick(Lines.oops)) }
            }
            if (!r.ok) { c.fail(); hum(c, Sound.NO); if (r.say != null) { if (store.silent) show(c, Speech.Line(r.say), 4.5f) else speak(c, r.say, hold = 5f) } else hush(c); return }
            if (r.stop) return
            if (lastOne) {
                if (a !is Act.Do && a !is Act.Walk) { c.succeed(r.clip ?: Clip.DONE) }
                val line = r.say ?: if (a is Act.Do || a is Act.Walk) null else chatter.pick(Lines.done)
                if (store.silent) { if (r.say != null && !r.quiet) show(c, Speech.Line(r.say), 3f + Marks.words(r.say) * 0.36f) else hush(c) }
                else if (line != null) speak(c, line, brief = r.say == null) else hush(c)
            } else delay(700)
        }
    }

    /** The countdown before something that cannot be taken back. Whatever gets in its way counts as "no". */
    private var pending: CompletableDeferred<Boolean>? = null
    private fun halt(): Boolean = pending?.complete(false) == true

    /** Shows what is about to happen and leaves a moment to stop it. Nothing of the kind happens unseen. */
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
        is Act.Nap -> { hush(c); if (a.on) panes.values.forEach { it.doll.sleepNow() } else panes.values.forEach { it.doll.wakeUp() }; Outcome(true, stop = true) }
        is Act.Hide -> { hush(c); c.succeed(Clip.WAVE); delay(900); hideFor(a.minutes); Outcome(true, stop = true) }
        is Act.Hand -> if (a.press != Press.SHOT || Hands.now == null) null else { ducked = true; decide(); try { delay(180); doer.act(a) {}.also { delay(1100) } } finally { ducked = false; decide() } }
        is Act.Ring -> { main.post { ring(Later(0, 0, "", true), "*Over here!*| I'm right here!") }; Outcome(true, stop = true) }
        // Nothing to joke about: stay, and make it easy to reach somebody.
        is Act.Chat -> if (a.about == "HEAVY") { c.succeed(Clip.LOVE); show(c, Speech.Line(Lines.asked.getValue(a.about)[0], listOf(Chip("Find someone to talk to", true) { order("search the web for crisis helpline") }, Chip("Okay") { hush(c) })), 45f); Outcome(true, stop = true) } else Outcome(true, chatter.pick(Lines.asked.getValue(a.about)), when (a.about) { "SAD", "MARRY" -> Clip.LOVE; "GLAD", "WISH" -> Clip.JOY; "RUDE" -> Clip.GRUMPY; "SMART", "BEST", "SIZE" -> Clip.PROUD; "SLEEP" -> Clip.YAWN; "HEAR", "NICE" -> Clip.WAVE; else -> Clip.THINK })
        is Act.Duel -> { duel(c, a.hand); Outcome(true, stop = true) }
        is Act.Stopwatch -> { stopwatch(c, a.on); Outcome(true, stop = true) }
        is Act.Unset -> if (a.what == Due.ALARM) null else unset(a)
        is Act.Left -> if (a.what == Due.ALARM) null else left(c, a.what)
        is Act.Wear -> { wear(c, a); Outcome(true, clip = Clip.PROUD, say = "How do I look?") }
        is Act.Count -> { for (n in a.from downTo 1) { hum(c, Sound.HUH); c.wait(if (n % 2 == 0) Clip.NOD else Clip.STAND); show(c, Speech.Line("*$n*")); delay(1000) }; Outcome(true, "*GO!*", Clip.JOY) }
        is Act.Tell -> if (a.fact in listOf(Fact.TIME, Fact.DATE, Fact.BATTERY, Fact.STORAGE)) null else Outcome(true, chatter.tell(a.fact, c.model.id, mine(c).name), when (a.fact) { Fact.JOKE -> Clip.GIGGLE; Fact.FACT, Fact.THOUGHT -> Clip.THINK; Fact.LOVE -> Clip.LOVE; Fact.PRAISE -> Clip.PROUD; Fact.THANKS -> Clip.BOW; Fact.NIGHT -> Clip.YAWN; else -> Clip.WAVE }, quiet = a.fact != Fact.JOKE && a.fact != Fact.FACT && a.fact != Fact.THOUGHT)
        is Act.ListShow -> { c.succeed(Clip.READ); if (store.list.isEmpty()) Outcome(true, "Your list is *empty.*| So tidy!", quiet = false) else { show(c, Speech.Paper("Your list", store.list, listOf(Chip("Clear") { store.list = emptyList(); hush(c) }, Chip("Done", true) { hush(c); c.release() })), 20f); Outcome(true, stop = true) } }
        is Act.Ask -> { ask(c, a); Outcome(true, stop = true) }
        is Act.Again -> { val g = before; if (g.isEmpty()) Outcome(false, "Do *what* again?", quiet = false) else { main.post { hear(c, g, false) }; Outcome(true, stop = true) } }
        is Act.Cancel -> { stopRinging(); watch?.takeIf { it.going }?.let { w -> w.stop(); c.succeed(Clip.NOD); show(c, w); return Outcome(true, stop = true) }; store.later.filter { it.timer }.maxByOrNull { it.id }?.takeIf { it.id == freshTimer }?.let { Laters.cancel(context, it.id) }; Outcome(true, chatter.pick(Lines.cancel), Clip.NOD) }
        is Act.Page -> { openApp(if (a.name == "dress") "dress/${c.model.id}" else a.name); Outcome(true, if (a.name == "dress") "Ooh,| *dressing up!*" else null, if (a.name == "dress") Clip.JOY else null) }
        is Act.Size -> {
            val up = a.level == Level.UP; val to = store.size + if (up) 1 else -1
            if (to !in 0..2) Outcome(false, if (up) "This is as *big* as I get!" else "Any smaller| and you'd _lose_ me.") else { store.size = to; Outcome(true, if (up) "*Whoa!*| The view from up here!" else "_Teeny tiny!_", Clip.JOY) }
        }
        is Act.Help -> { openApp("tricks"); Outcome(true, "Here's *everything* I know!", Clip.PROUD) }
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
        return Outcome(true, stop = true)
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

    private suspend fun ask(c: Critter, a: Act.Ask) {
        c.wait(Clip.THINK)
        val chips = a.options.take(4).map { o -> Chip(o) { hush(c); hear(c, listOf(o), false) } } + Chip("Never mind") { brain.open = null; hush(c); c.release() }
        speak(c, a.question, chips = chips, hold = 14f)
        // Ears open again by themselves once the question has been asked.
        delay(1300 + Marks.words(a.question) * 170L)
        if (ear.allowed && service.canHear() && brain.open != null) { listener = c; loop = false; c.listen(); hum(c, Sound.LISTEN); if (a.options.isEmpty()) show(c, Speech.Hearing()); ear.start() }
    }

    // ---- Timers and reminders ------------------------------------------------------------------------

    private var ringing: Critter? = null
    /** Rings a bell for a timer or holds up a sign for a reminder. False if no doll is around to do it. */
    fun ring(l: Later, words: String? = null): Boolean {
        if (asleep || panes.isEmpty()) return false
        away = 0; if (!visible) return false
        val c = leader() ?: return false
        stopListening(); job?.cancel(); ringing = c; c.alert(if (l.timer) Clip.RING else Clip.HOLD_SIGN)
        val text = words ?: if (l.timer) (if (l.what.isBlank()) "*Time's up!*" else "*${l.what}* is ready!") else "^Don't forget!^| ${l.what}"
        show(c, Speech.Line(text, if (words != null) listOf(Chip("Found you!", true) { stopRinging() }) else listOf(Chip("+5 min") { stopRinging(); Laters.add(context, System.currentTimeMillis() + 300_000, l.what, l.timer) }, Chip(if (l.timer) "Stop" else "Done", true) { stopRinging() })))
        var n = 0
        val again = object : Runnable { override fun run() { if (ringing !== c) return; if (n++ > (if (l.timer) 24 else 6)) { stopRinging(); return }; hum(c, if (l.timer) Sound.BELL else Sound.DING, alarm = l.timer || !store.silent); haptic(c, 1f); main.postDelayed(this, if (l.timer) 2400 else 5000) } }
        again.run(); return true
    }
    private fun stopRinging() { val c = ringing ?: return; ringing = null; voice.hush(); hush(c); c.succeed(Clip.NOD) }
}
