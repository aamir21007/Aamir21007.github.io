package io.github.aamir21007.dolls

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dolls.brain.Book
import dolls.brain.Brain
import dolls.brain.Times
import dolls.mind.Critter
import dolls.mind.Sound
import dolls.motion.Souls
import io.github.aamir21007.dolls.doer.Hands
import io.github.aamir21007.dolls.doer.Laters
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.doer.Texts
import io.github.aamir21007.dolls.stage.Buzz
import io.github.aamir21007.dolls.stage.DollService
import io.github.aamir21007.dolls.stage.Ear
import io.github.aamir21007.dolls.stage.Talker
import io.github.aamir21007.dolls.stage.Voice
import io.github.aamir21007.dolls.ui.Access
import io.github.aamir21007.dolls.ui.Ears
import io.github.aamir21007.dolls.ui.Need
import io.github.aamir21007.dolls.ui.Outside
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** Connects the app's screens with the phone they run on. */
class Real(private val a: MainActivity) : Outside {
    private val store = DollApp.store
    private val main = Handler(Looper.getMainLooper()); private val scope = MainScope()
    private val voice = Voice(a, store); private val sounds = ConcurrentHashMap<String, Voice.Playing>()

    // ---- What the phone allows -----------------------------------------------------------------------

    private fun look() = Access(Phone.overlay(a), Phone.mic(a), Phone.notes(a), BuildConfig.HANDS && Phone.hands(a), Phone.contacts(a), Phone.calls(a), Phone.quiet(a), Phone.brightness(a), Phone.exact(a), Phone.awake(a), Phone.popup(a), Texts.allowed(a))
    override var access by mutableStateOf(look()); private set
    override val canPress = BuildConfig.HANDS
    override val fussy get() = Phone.fussy
    override val out get() = DollService.running
    override val version: String = BuildConfig.VERSION_NAME
    override var trouble by mutableStateOf(DollApp.trouble.getString("last", null)); private set

    /** What to do as soon as something has been allowed. */
    private var then: Pair<Need, () -> Unit>? = null
    fun refresh() {
        val was = access; access = look(); val t = then
        if (t != null && given(t.first)) { then = null; t.second() }
        if (access.people && !was.people) book = null
        Ear.support(a) { ears = it }
        // Newly allowed things only reach dolls that are already out when they are told.
        if (access != was) DollService.show?.news()
    }
    private fun given(n: Need) = when (n) { Need.OVERLAY -> Phone.overlay(a); Need.MIC -> Phone.mic(a); Need.NOTES -> Phone.notes(a); Need.HANDS -> Phone.hands(a); Need.PEOPLE -> Phone.contacts(a); Need.CALLS -> Phone.calls(a); Need.TEXTS -> Texts.allowed(a); Need.QUIET -> Phone.quiet(a); Need.BRIGHT -> Phone.brightness(a); Need.EXACT -> Phone.exact(a); Need.POPUP -> Phone.popup(a); Need.AWAKE -> Phone.awake(a); Need.ABOUT -> false }

    override fun ask(n: Need) {
        when (n) {
            Need.MIC -> a.ask(Manifest.permission.RECORD_AUDIO)
            Need.PEOPLE -> a.ask(Manifest.permission.READ_CONTACTS)
            Need.CALLS -> a.ask(Manifest.permission.CALL_PHONE)
            Need.TEXTS -> a.ask(Texts.needs.firstOrNull { !Phone.has(a, it) } ?: Manifest.permission.SEND_SMS)
            Need.NOTES -> if (Build.VERSION.SDK_INT >= 33) a.ask(Manifest.permission.POST_NOTIFICATIONS) else away(n) { Phone.askNotes(a) }
            Need.OVERLAY -> away(n) { Phone.askOverlay(a) }
            Need.HANDS -> away(n) { Phone.askHands(a) }
            Need.QUIET -> away(n) { Phone.askQuiet(a) }
            Need.BRIGHT -> away(n) { Phone.askBrightness(a) }
            Need.EXACT -> away(n) { Phone.askExact(a) }
            Need.AWAKE -> away(n) { Phone.askAwake(a) }
            Need.POPUP -> away(n) { Phone.askPopup(a) }
            Need.ABOUT -> { away = true; Phone.open(a, Phone.about(a)) }
        }
    }

    /** One of the phone's own pages is open on top because of us. */
    var away = false
    private var awaited: Need? = null; private var peeks = 0
    /** Opens a page of the phone's settings, and comes straight back once the switch there has been flipped. */
    private fun away(n: Need, open: () -> Unit) { away = true; awaited = n; peeks = 0; open(); main.removeCallbacks(peek); main.postDelayed(peek, 700) }
    private val peek = object : Runnable {
        override fun run() {
            val n = awaited ?: return
            if (given(n)) { awaited = null; refresh(); runCatching { a.startActivity(Intent(a, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } } else if (peeks++ < 700) main.postDelayed(this, 300)
        }
    }
    fun back() { away = false; refresh(); if (awaited?.let(::given) != false) { awaited = null; main.removeCallbacks(peek) } }

    // ---- The dolls on screen -------------------------------------------------------------------------

    private fun ready() { if (store.out.isEmpty()) store.doll(store.lead).out = true }
    override fun send(out: Boolean) {
        if (!out) { DollService.stop(a); return }
        if (!Phone.overlay(a)) { then = Need.OVERLAY to { send(true) }; ask(Need.OVERLAY); return }
        ready(); DollService.start(a, seen = true)
        if (Build.VERSION.SDK_INT >= 33 && !Phone.notes(a) && !store.askedNotes) { store.askedNotes = true; ask(Need.NOTES) }
    }
    override fun say(text: String) { if (!Phone.overlay(a)) { then = Need.OVERLAY to { say(text) }; ask(Need.OVERLAY) } else { ready(); DollService.start(a, DollService.SAY, seen = true, text = text) } }
    override fun talk() {
        if (!Phone.overlay(a)) { then = Need.OVERLAY to { talk() }; ask(Need.OVERLAY) }
        else if (!Phone.mic(a)) { then = Need.MIC to { talk() }; ask(Need.MIC) }
        else { ready(); DollService.start(a, DollService.TALK, seen = true) }
    }
    private var shelf: Int? = 0; private var inFront = false
    override fun ledge(px: Int?) { shelf = px; if (inFront) DollService.show?.visit(px, true) }
    /** While the app is in front, dolls that are out stand on its tab bar; otherwise on the edge of the screen. */
    fun front(on: Boolean) { inFront = on; DollService.show?.visit(if (on) shelf else 0, on) }
    override fun cancel(later: Int) = Laters.cancel(a, later)

    // ---- Sounds inside the app -----------------------------------------------------------------------

    private fun keep(id: String, s: Sound, p: Voice.Playing) { if (s.moves) sounds[id] = p }
    override fun mumble(c: Critter, s: Sound, words: Int, question: Boolean, pitch: Float) = voice.play(c.model.id, s, c.soul, words, question, pitch) { keep(c.model.id, s, it) }
    override fun mumble(id: String, s: Sound, words: Int, question: Boolean) = voice.play(id, s, Souls.of(id), words, question, store.doll(id).pitch) { keep(id, s, it) }
    override fun mouth(id: String): Float { val p = sounds[id] ?: return 0f; if (p.over) { sounds.remove(id, p); return 0f }; return p.mouth }
    override fun muffled() = voice.muffled()
    fun feel(strength: Float) = Buzz.go(a, strength)

    // ---- Odds and ends -------------------------------------------------------------------------------

    override fun wear(name: String, icon: String) { store.change { appName = name; appIcon = icon } }
    override fun pin(label: String, art: IntArray) { if (!Entry.pin(a, label, art)) Toast.makeText(a, "This home screen doesn’t take extra icons.", Toast.LENGTH_LONG).show() }

    private var book: Book? = null
    override suspend fun understands(text: String): Boolean = withContext(Dispatchers.Default) { val b = book ?: Phone.book(a, store).also { book = it }; val brain = Brain(b); !brain.unsure(runCatching { brain.understand(listOf(text)) }.getOrNull()) }

    override fun copy(text: String) { a.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Details", text)); if (Build.VERSION.SDK_INT < 33) Toast.makeText(a, "Copied", Toast.LENGTH_SHORT).show() }
    override var ears by mutableStateOf(Ears.UNSURE); private set
    private var talker: Talker? = null
    override val sharesMic get() = Build.VERSION.SDK_INT >= 29
    override fun sample() { DollService.show?.let { it.sample(); return }; val d = store.doll(store.lead); val t = talker ?: Talker(a, store).also { talker = it }; scope.launch { t.say("Hi, I'm ${d.name}.| Is this how you *imagined* me?", d.id) } }
    override fun fetchEars() { Ear.fetch(a); ears = Ears.COMING; main.postDelayed({ Ear.support(a) { ears = it } }, 20_000) }
    override fun players(films: Boolean) = if (films) Phone.cinemas(a) else Phone.players(a)
    override val guess get() = ZoneId.systemDefault().id.let { if ('/' !in it || it.startsWith("Etc")) "" else it.substringAfterLast('/').replace('_', ' ') }
    override fun forgetTrouble() { DollApp.trouble.edit().clear().apply(); trouble = null }
    override fun open(link: String) { Phone.open(a, Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
    override fun clock(at: Long): String { val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()); return Times.day(t.toLocalDate(), LocalDate.now()).replaceFirstChar { it.uppercase() } + " at " + Times.clock(t.toLocalTime(), DateFormat.is24HourFormat(a)) }
    override fun shade(dark: Boolean) = a.shade(dark)

    fun close() { main.removeCallbacksAndMessages(null); scope.cancel(); voice.close(); talker?.close() }
}
