package io.github.aamir21007.dolls.stage

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import dolls.brain.Brain
import dolls.brain.Heard
import dolls.brain.Names
import dolls.voice.Breaths
import dolls.voice.Script
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.core.Tongue
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.sys
import io.github.aamir21007.dolls.ui.Ears
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Turns speech into text. Two listen to the same sound: the dolls' own [Scribe], who hears every word from the first one
 * on and knows English, and the phone's speech service, which also knows Hindi. What both of them have understood goes
 * to the brain, and that takes whatever makes sense. The microphone stays in our hands all the while. Only where the
 * phone's service insists on a microphone of its own does it get it.
 *
 * In Skydive Mode the ears never close: see [follow].
 */
class Ear(private val context: Context, private val store: Store, private val mic: Mic, private val scribe: Scribe, private val heard: Listener, private val sense: (String) -> Heard.Sense) {
    interface Listener {
        fun partial(text: String)
        fun level(value: Float)
        /** Best guess first, with a "¦" for every pause. [sound] is where it was said, if that is still there. */
        fun done(guesses: List<String>, sound: Sound?)
        /** What was said so far has not been heard, but now it listens. */
        fun lost()
        fun trouble(what: Trouble)
        /** Skydive Mode: somebody has said something, to a doll or to somebody else. */
        fun overheard(guesses: List<String>, sound: Sound)
        /** The loudspeaker is talking, so whatever can be heard is not meant for us. */
        val deaf: Boolean
        /** Until when one of the dolls could be heard through the loudspeaker, by the clock that counts since the phone was started. They are not to take that for an answer. */
        val uttered: Long
        /** Whether one of them was mumbling at the moment [at], or, if it is about a [tone], giving a signal. */
        fun own(at: Long, tone: Boolean): Boolean
        /** One of them has asked something and waits for the answer. */
        val asked: Boolean
    }
    enum class Trouble { NOTHING, MIC, NONE, NETWORK, BUSY, OFFLINE }
    /** A place in the sound of the last half minute, and what our own scribe has written down there: where each line begins, and its words. */
    class Sound(val from: Long, val to: Long, private val lines: List<Pair<Long, Script.Line>> = emptyList()) {
        /** What was said from [at] on, or null if nobody has written along. */
        fun since(at: Long): String? = if (lines.isEmpty()) null else lines.map { (from, l) -> l.since((at - from) / Mic.RATE.toFloat()) }.filter { it.isNotBlank() }.joinToString(" ¦ ")
    }
    /** Somebody was called, and that is no part of the wish. [name] takes it off, and it ended about [until] in the sound. */
    class Call(val until: Long, val name: (String) -> Names.Call)

    private val main = Handler(context.mainLooper)
    private val audio = context.sys<AudioManager>()
    private var recognizer: SpeechRecognizer? = null
    private var local = false
    private var noPack = false
    /** Until then the online recogniser is not worth another try. */
    private var adrift = 0L
    private var session = 0; private var turn = 0
    var open = false; private set

    /** What the phone's speech service has understood since the ears opened, and what our own scribe has. */
    private var talk = Heard(); private var own: Heard? = null
    /** The phone's service has nothing more to say about it, or has never been asked. */
    private var told = true
    private var began = 0L; private var ending = 0L; private var silences = 0; private var stumbles = 0; private var voiced = 0L
    /** A finger is on the doll: it listens until that is lifted, however long the pauses are. */
    var held = false
    /** Language for this one time, if another one is worth a try. */
    private var tongue: String? = null

    /** The sound comes from [mic], and the request starts there, at sample [from]. Below zero the phone's service has a microphone of its own. */
    private var from = -1L; private var start = -1L; private var pour: Mic.Pour? = null; private var poured = 0L
    /** Takes "Hey Miso" off the first words, for each of the two. [named]: something like the name was really among them. [vouched]: the phone's service has understood it, too. */
    private var cut: Call? = null; private var ownCut: Call? = null; private var hailed = false; private var vouched = true
    var named = true; private set
    /** Nobody has to say anything. */
    private var brief = false

    /** The phone can turn speech into text without the internet. */
    private val offline get() = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    private val usual get() = SpeechRecognizer.isRecognitionAvailable(context)
    val possible get() = usual || offline || scribe.fit
    val allowed get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    private fun now() = SystemClock.elapsedRealtime()
    /** The phone's service takes sound from us, as far as anybody knows. "Only on this phone" is a promise: then it has to be one that works offline. */
    private val takes get() = Build.VERSION.SDK_INT >= 33 && store.pipes > -3 && (if (store.onPhone) offline else usual || offline)

    /**
     * [other]: try the other language this time. [since]: the request began there, in the same breath as a name; [cut]
     * takes that name off. [brief]: it is fine if nobody says anything.
     */
    fun start(other: Boolean = false, since: Long = -1L, brief: Boolean = false, cut: Call? = null) {
        val both = store.tongue == Tongue.BOTH; val hindi = store.tongue == Tongue.HINDI || both && (store.lately == HINDI) != other
        talk = Heard(sense = sense); own = null; told = true; ending = 0; silences = 0; stumbles = 0; voiced = 0; began = now(); held = false; tongue = if (both) (if (hindi) HINDI else null) else null
        this.cut = cut; ownCut = cut; hailed = cut != null; vouched = cut == null; this.brief = brief; from = -1; start = -1; named = cut == null; val service = usual || offline
        // Our own scribe knows no Hindi. If that is what is spoken and the service does not take our sound, the service gets the microphone.
        val mine = scribe.fit && (takes || !hindi); val home = store.onPhone || !usual || offline && !noPack && (System.currentTimeMillis() < adrift || !Phone.online(context))
        when {
            !allowed -> heard.trouble(Trouble.MIC); !service && !mine -> heard.trouble(Trouble.NONE); store.onPhone && !offline && !mine -> heard.trouble(Trouble.OFFLINE)
            else -> {
                quieten(true); open = true; turn++; val id = ++session
                if (mine || takes) mic.hold { at ->
                    if (id != session || !open) return@hold
                    if (at == null) { if (service) direct(home) else fail(Trouble.MIC); return@hold }
                    from = if (since >= 0) since else maxOf(at, mic.at(heard.uttered)); start = from; began = now()
                    if (mine) { own = Heard(sense = sense); scribe.start(from, Writes(turn)) }
                    if (takes) { told = false; begin(home) }
                } else direct(home)
                main.removeCallbacks(clock); main.postDelayed(clock, 200)
            }
        }
    }

    /** Every sound the dolls make looks like a little word to our scribe. These are the ways to read [l] without them; none if there is nothing else in it. */
    private fun ways(l: Script.Line, from: Long, to: Long = -1) = l.ways({ heard.own(moment(from, it), false) }, { heard.own(moment(from, it), true) }, if (to < 0) -1f else (to - Breaths.AFTER - from).toFloat() / Mic.RATE) { heard.asked && Brain.replies(it) }
    private fun moment(from: Long, second: Float) = mic.time(from + (second * Mic.RATE).toLong())

    /** What our own scribe has to say. */
    private inner class Writes(val id: Int) : Scribe.Reader {
        private fun mine() = id == turn && open && own != null
        override fun voice(until: Long) { if (mine()) { voiced = until; own?.voice(until); talk.voice(until) } }
        override fun quiet(since: Long) { if (mine()) { voiced = minOf(voiced, since); own?.hushed(since); talk.hushed(since) } }
        /** As long as the name has not been cut off, nothing else is. */
        private fun mended(l: Script.Line, from: Long, to: Long = -1) = (if (ownCut != null) listOf(l) else ways(l, from, to)).map { strip(it, from) }.ifEmpty { listOf("") }
        override fun draft(line: Script.Line, from: Long) { if (mine()) { own?.partial(mended(line, from)[0], now()); show() } }
        override fun line(line: Script.Line?, from: Long, to: Long) { if (!mine()) return; own?.segment(if (line == null) emptyList() else mended(line, from, to), now()); if (own?.empty == false) ownCut = null; show() }
        /** Names are spelled in many ways. If this one is not to be found, the clock knows which words belong to the call. */
        private fun strip(l: Script.Line, from: Long): String {
            // What begins after the call has nothing to do with it any more, not even if it sounds like a name.
            val k = ownCut ?: return l.text; if (l.text.isBlank()) return ""; if (from > k.until + Mic.RATE / 4) return l.text; val c = k.name(l.text); if (c.sure) { named = true; return c.rest }
            val late = l.since((k.until - from) / Mic.RATE.toFloat()); return if (late.length < c.rest.length) late else c.rest
        }
    }
    /** The words so far, from whoever has got further. */
    private fun show() { val a = if (stray) "" else talk.text; val b = own?.text.orEmpty(); (if (a.length >= b.length * 3 / 4) a else b).ifBlank { b.ifBlank { a } }.takeIf { it.isNotBlank() }?.let(heard::partial) }

    /**
     * The phone's service has written down a few words and no name, while our scribe, who knows where the call ended, has
     * nothing yet: then those words are the call, whatever they look like. "Hey Pom" can become "Cape home".
     */
    private val stray get() = hailed && !vouched && own?.empty == true && !talk.empty && talk.text.count { it == ' ' } < 3

    /** Looks at the clock a few times a second: has everything been said? */
    private val clock = object : Runnable { override fun run() {
        if (!open) return; val t = now(); val o = own
        if (from >= 0) { if (o == null) talk.level(mic.level, t); heard.level(mic.level); drinks(t) }
        when {
            ending > 0 -> if (known(t)) { deliver(); return }
            held -> Unit
            (talk.empty || stray) && o?.empty != false -> if (t - began > 40_000 || t - maxOf(began, voiced) > if (brief) 7000 else if (hailed) 9000 else 14_000) { fail(Trouble.NOTHING); return }
            !talk.empty && talk.over(t) || o != null && !o.empty && o.over(t) || t - began > 120_000 -> wrap()
        }
        if (open) main.postDelayed(this, if (from >= 0) 50 else 120)
    } }
    /** Some speech services do not take sound from others. This one then gets the microphone, and after three times always. */
    private fun drinks(t: Long) {
        val p = pour ?: return; if (p.flows) { if (store.pipes < 1 && !talk.empty) store.pipes = 1; return }
        // One that has only just been woken needs a while; one that says it is ready does not.
        if (ending > 0 || t - poured < 6000 && (ready == 0L || t - ready < 1500)) return
        spill()
    }
    private fun spill() {
        if (store.pipes < 1) store.pipes--; Log.i("dolls", "ears: takes no sound from us, ${store.pipes}"); pour?.close(); pour = null
        // Our own scribe goes on alone and has missed nothing.
        if (own != null) { drop(); told = true; return }
        val lost = talk.empty; from = -1; named = true; if (lost) { began = now(); direct(local); heard.lost() }
    }
    private var ready = 0L
    /** The recogniser listens for itself, with the microphone in its own hands. */
    private fun direct(home: Boolean) { from = -1; start = -1; named = true; drop(); told = false; val id = ++session; mic.lend { if (id == session && open) begin(home) } }

    /** That was all. The last words may still be getting better, so they get a moment. */
    private fun wrap() { if (!open || ending > 0) return; ending = now(); if (!told) { pour?.end(); runCatching { recognizer?.stopListening() } }; if (known(ending)) deliver() }
    /** Whether waiting any longer would make the words better. */
    private fun known(t: Long): Boolean {
        val o = own; val gone = t - ending; if (gone > 1400) return true
        if (o == null) return told || !talk.open && !talk.empty && from < 0
        if (!scribe.settled && gone < 1200) return false; if (told) return true
        // Ours are complete. If they are a whole command there is nothing to wait for; somebody's own words deserve a second opinion.
        return when (if (o.empty) Heard.Sense.WORDS else sense(o.guesses[0])) { Heard.Sense.WHOLE -> true; Heard.Sense.TEXT -> gone > 700; else -> false }
    }
    private fun deliver() { val g = guesses(); val s = if (start >= 0) Sound(start, mic.now) else null; shut(); if (g.isEmpty()) heard.trouble(Trouble.NOTHING) else heard.done(g, s) }
    /** What both have understood, the likelier one first: that is the service if it has finished, or whoever has more words. */
    private fun guesses(): List<String> {
        val b = own?.guesses.orEmpty(); val a = (if (stray) emptyList() else talk.guesses).let { l -> if (hailed && !vouched && b.isNotEmpty()) l.map { Names.without(it, b[0]) }.distinct() else l }; if (a.isEmpty()) return b; if (b.isEmpty()) return a
        val long = { t: String -> t.count { it == ' ' } }; val (x, y) = if (long(a[0]) + (if (talk.open) 0 else 2) >= long(b[0])) a to b else b to a
        return (listOf(x[0], y[0]) + x.drop(1) + y.drop(1)).distinct().take(7)
    }
    private fun fail(what: Trouble) { shut(); heard.trouble(what) }
    /** The phone's service is of no use this time. That ends the matter only if nobody else is listening. */
    private fun miss(what: Trouble) { if (own != null) { drop(); told = true } else fail(what) }

    /** Starts the recogniser once more, for whatever comes next. [anew]: it has not listened to anything yet. */
    private fun next(id: Int, wait: Long = 0, anew: Boolean = false) { if (ending > 0) { told = true; return }; if (!anew) pour?.let { from = it.at }; main.postDelayed({ if (id == session && open) begin(local) }, wait) }

    private fun begin(onPhone: Boolean) {
        val again = recognizer; val id: Int
        // One and the same recogniser goes on without a gap; another one is only made if it has to be of another kind.
        if (again != null && local == onPhone && open) { id = ++session; again.setRecognitionListener(Listens(again, id)); runCatching { again.startListening(ask()) }.onFailure { miss(Trouble.BUSY) }; return }
        drop(); id = ++session; local = onPhone
        val r = make(onPhone); recognizer = r; open = true; r.setRecognitionListener(Listens(r, id)); runCatching { r.startListening(ask()) }.onFailure { miss(Trouble.BUSY) }
    }
    /** Some makers put a speech service of their own in front of Google's, which understands far more languages and accents. */
    private val google: ComponentName? by lazy { runCatching { context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).map { it.serviceInfo }.firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" && it.exported }?.let { ComponentName(it.packageName, it.name) } }.getOrNull() }
    private fun make(onPhone: Boolean): SpeechRecognizer = if (onPhone && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else google?.let { SpeechRecognizer.createSpeechRecognizer(context, it) } ?: SpeechRecognizer.createSpeechRecognizer(context)

    /** What is asked of the recogniser, along with the sound if that comes from us. */
    private fun ask(): Intent {
        val q = request(); pour?.close(); pour = null; if (from < 0 || Build.VERSION.SDK_INT < 33) return q
        val p = mic.Pour(from); pour = p; poured = now(); ready = 0
        Log.i("dolls", "ears: from ${(mic.now - from) * 10 / Mic.RATE / 10f} s ago"); return fed(q, p)
    }
    /** Along with the sound [p]. Only for Android 13 and later. */
    @android.annotation.TargetApi(33) private fun fed(q: Intent, p: Mic.Pour): Intent {
        q.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, p.source).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Mic.RATE)
        if (!whole) q.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE); return q
    }
    /** The call itself is no part of the wish. */
    private fun wish(text: String): String { val c = cut?.name?.invoke(text) ?: return text; if (c.sure && text.isNotBlank()) { named = true; vouched = true }; return c.rest }

    private inner class Listens(val r: SpeechRecognizer, val id: Int) : RecognitionListener {
        private fun mine() = id == session && open && !told
        private var said = false
        override fun onReadyForSpeech(p: Bundle?) { if (mine() && ready == 0L) ready = now() }
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(type: Int, p: Bundle?) {}
        override fun onRmsChanged(db: Float) { if (mine()) { val v = ((db + 1f) / 10f).coerceIn(0f, 1f); talk.level(v, now()); heard.level(v) } }
        override fun onPartialResults(p: Bundle?) { if (mine()) texts(p).firstOrNull()?.let { said = true; stumbles = 0; wish(it) }?.takeIf { it.isNotBlank() }?.let { talk.partial(it, now()); show() } }
        override fun onResults(p: Bundle?) { if (!mine()) return; stumbles = 0; segment(p); if (ending > 0) end() else if (talk.empty) silence() else next(id) }
        // Newer recognisers hand over one stretch after the other without ever stopping.
        override fun onSegmentResults(p: Bundle) { if (mine()) { said = false; segment(p) } }
        override fun onEndOfSegmentedSession() { if (mine()) if (ending > 0) end() else if (talk.empty) silence() else next(id) }
        /** It has said all it knows. */
        private fun end() { told = true; if (known(now())) deliver() }
        private fun segment(p: Bundle?) { val t = texts(p); talk.segment(t.map(::wish), now()); if (t.isNotEmpty()) cut = null; if (!talk.empty) show() }
        private fun silence() { if (++silences > 1 && !held && !hailed) miss(Trouble.NOTHING) else next(id) }
        override fun onError(code: Int) {
            if (!mine()) return; Log.i("dolls", "ears: error $code, ${if (local) "offline" else "online"}${if (from >= 0) ", our sound" else ""}${if (said) ", in the middle" else ""}")
            // It wants a microphone, not sound that somebody hands over.
            if (code == SpeechRecognizer.ERROR_AUDIO && from >= 0 && !said) { spill(); return }
            // One of the finer points is too much for this recogniser: then without it.
            if ((code == 12 || code == 13 || code == 14 || code == SpeechRecognizer.ERROR_CLIENT) && !said && (switches || strings)) { if (switches) deaf = true else whole = true; next(id, 60, true); return }
            if ((code == 12 || code == 13) && tongue != null) { tongue = null; next(id, anew = !said); return }
            // Not in this kind of English? Then the common one, and the better one next time if the phone can fetch it.
            if ((code == 12 || code == 13) && !plain && language() != COMMON) { if (local && Build.VERSION.SDK_INT >= 33) runCatching { r.triggerModelDownload(request()) }; plain = true; next(id, anew = !said); return }
            // The offline language pack is missing: ask the phone to fetch it.
            if (local && (code == 12 || code == 13)) { if (!store.onPhone && usual) { noPack = true; main.post { if (id == session) begin(false) }; return }; if (Build.VERSION.SDK_INT >= 33) runCatching { r.triggerModelDownload(request()) }; miss(Trouble.OFFLINE); return }
            when (code) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { talk.keep(); if (ending > 0) end() else if (talk.empty) silence() else next(id); return }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, 11 -> if (++stumbles <= 3) { talk.keep(); if (ending > 0) { end(); return }; if (stumbles > 1) { drop(); open = true }; next(session, 200L * stumbles, !said); return }
            }
            val lost = code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || code == SpeechRecognizer.ERROR_SERVER
            // No way through to the speech service on the internet: the phone's own ears take over.
            if (!local && lost && offline && !noPack) { adrift = System.currentTimeMillis() + 600_000; talk.keep(); if (ending > 0) { end(); return }; main.post { if (id == session) begin(true) }; return }
            // The line went dead in the middle of it all: what has arrived is worth trying.
            talk.keep(); if (!talk.empty && own == null) { deliver(); return }
            miss(when (code) { SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, SpeechRecognizer.ERROR_AUDIO -> Trouble.MIC; SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> Trouble.NETWORK; else -> Trouble.BUSY })
        }
    }

    private fun request() = asks(tongue ?: if (store.tongue == Tongue.HINDI) HINDI else if (plain) COMMON else if (local) nearest(language()) else language())
        .apply {
            // One long session instead of many short ones, where the phone can do that.
            if (strings) putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS)
            // Changing between two languages costs it many words, so that is only for phones where nobody else can help out.
            if (switches && Build.VERSION.SDK_INT >= 34) { val both = arrayListOf(language(), HINDI); putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both).putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both) }
        }
    private fun asks(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)

    /** The recogniser changes between English and Hindi by itself. From Android 14 on, and only if this phone's recogniser can. */
    private val switches get() = Build.VERSION.SDK_INT >= 34 && store.tongue == Tongue.BOTH && !deaf && tongue == null && !scribe.fit
    private val strings get() = Build.VERSION.SDK_INT >= 33 && !whole

    /** Music makes way while somebody speaks, and comes back by itself. */
    private var focus: AudioFocusRequest? = null
    private fun quieten(on: Boolean) {
        val f = focus; if (!on) { focus = null; if (f != null) audio.abandonAudioFocusRequest(f); return }
        if (f != null || !audio.isMusicActive) return
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setOnAudioFocusChangeListener {}.build().also { audio.requestAudioFocus(it) }
    }

    /**
     * The kind of English spoken here. Many phones around the world are set to "English (United States)" without anybody
     * there speaking like that; the SIM card knows better. In India it is the one that also knows Hindi words.
     */
    private fun language() = spoken(context)
    private var plain = false
    private fun texts(p: Bundle?): List<String> = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }

    /** Enough said: work with what was heard so far. */
    fun finish() { held = false; if (!open) return; val none = (talk.empty || stray) && own?.empty != false; if (none && now() - began < 600) return; wrap() }
    private fun drop() { recognizer?.let { r -> runCatching { r.cancel(); r.destroy() } }; recognizer = null; pour?.close(); pour = null }
    private fun shut() { session++; turn++; open = false; ending = 0; held = false; told = true; main.removeCallbacks(clock); drop(); if (own != null) scribe.stop(); own = null; from = -1; start = -1; quieten(false); if (follows) tune() else { mic.release(); mic.back() } }
    fun close() { if (open) shut() }
    /** For good. */
    fun end() { follow(false); ahead?.close(); shut() }

    // ---- Skydive Mode: always listening --------------------------------------------------------------

    /** The ears never close: whatever is said is handed over as soon as it has been quiet for one second. */
    var follows = false; private set
    private var line = Heard(brisk = true); private var lineFrom = 0L; private var lineVoice = 0L; private var lineTo = 0L; @Volatile private var spoke = false; private var muted = false; private val lines = ArrayList<Pair<Long, Script.Line>>()
    /** Somebody is speaking right now, or was a moment ago. */
    val busy get() = follows && now() - lineVoice < 350
    /** Somebody is in the middle of a sentence, or it has not been handed over yet. */
    val taken get() = follows && !open && spoke
    /** Whether this phone can do that. */
    val follower get() = scribe.fit && (store.tongue != Tongue.HINDI || takes)
    fun follow(on: Boolean) {
        if (on == follows) return; follows = on; main.removeCallbacks(beat)
        if (on) { if (!open) tune() } else { turn++; ahead?.close(); ahead = null; if (!open) { scribe.stop(); mic.release() } }
    }
    /** From here on. */
    private fun tune() {
        val id = ++turn; fresh(); muted = false
        mic.hold { at ->
            if (id != turn || !follows || open) return@hold
            if (at == null) { main.postDelayed({ if (id == turn && follows && !open) tune() }, 3000); return@hold }
            val here = maxOf(at, mic.at(heard.uttered)); Log.d("dolls", "ears: open"); lineFrom = here; scribe.start(here, Follows(id), always = true); main.removeCallbacks(beat); main.post(beat)
        }
    }
    private fun fresh() { line = Heard(brisk = true); lines.clear(); spoke = false; lineFrom = if (lineTo > 0) lineTo else mic.now; ahead?.close(); ahead = null }
    private inner class Follows(val id: Int) : Scribe.Reader {
        private fun mine() = id == turn && follows && !open
        override fun voice(until: Long) { if (!mine() || !spoke && (heard.own(until, false) || heard.own(until, true))) return; if (!spoke) { spoke = true; val gone = ((now() - until) * Mic.RATE / 1000); lineFrom = maxOf(lineTo, mic.now - gone - Mic.RATE * 3 / 4); early() }; lineVoice = until; line.voice(until) }
        override fun quiet(since: Long) { if (!mine()) return; lineVoice = minOf(lineVoice, since); line.hushed(since) }
        /** Somebody has said this while a doll could be heard, so nobody has noticed the voice yet. */
        private fun claim(l: Script.Line, from: Long, to: Long = -1) { if (spoke || l.text.isBlank() || l.last < 0) return; spoke = true; lineFrom = maxOf(lineTo, from); early(); lineVoice = if (to < 0) moment(from, l.last) else mic.time(to - Breaths.AFTER); this@Ear.line.voice(lineVoice) }
        override fun draft(line: Script.Line, from: Long) { if (!mine()) return; val l = ways(line, from).firstOrNull(); if (l != null) claim(l, from); if (spoke) { this@Ear.line.partial(l?.text.orEmpty(), now()); heard.partial(this@Ear.line.text) } }
        override fun line(line: Script.Line?, from: Long, to: Long) { if (!mine()) return; val w = line?.let { ways(it, from, to) }; val l = w?.firstOrNull(); if (l != null) claim(l, from, to); lineTo = to; if (!spoke) return; val h = this@Ear.line; h.segment(w?.map { it.text }?.ifEmpty { listOf("") }.orEmpty(), now()); if (l != null) lines += from to l; if (!h.empty) heard.partial(h.text) }
    }
    private val beat = object : Runnable { override fun run() {
        if (!follows || open) return; val t = now(); heard.level(mic.level)
        // Nobody needs to hear what the loudspeaker says.
        if (heard.deaf) { if (!muted) { muted = true; Log.i("dolls", "ears: shut while a doll speaks"); scribe.stop(); ahead?.close(); ahead = null } } else if (muted) { tune(); return }
        else if (spoke && t - lineVoice >= (if (line.empty) 1000 else line.patience())) {
            // The last words are still being written down. That never takes long.
            if (scribe.settled || t - lineVoice > 3500) { val s = Sound(lineFrom, mic.now, lines.toList()); val g = line.guesses; kept?.close(); kept = ahead; ahead = null; fresh(); heard.overheard(g, s) }
        } else if (spoke && mic.now - lineFrom > Mic.RATE * 28L) { Log.i("dolls", "ears: a talk without end, ${line.text.length} letters"); val s = Sound(lineFrom, mic.now, emptyList()); fresh(); heard.overheard(emptyList(), s) }
        main.postDelayed(this, 40)
    } }

    // ---- A second opinion ----------------------------------------------------------------------------

    /** The phone's speech service can be asked about something that has been said already. */
    val asks get() = takes && allowed
    /**
     * The phone's speech service at work on the sound from [from] on, in Hindi or in English. It can begin while
     * somebody is still speaking; then hardly any time is lost once they have finished.
     */
    private inner class Second(val from: Long, val hindi: Boolean, to: Long = Long.MAX_VALUE) : RecognitionListener {
        private val out = CompletableDeferred<List<String>>(); private val parts = ArrayList<String>(); private var draft = ""
        private val home = store.onPhone || !usual || !Phone.online(context) && offline; private val p = mic.Pour(from, to); private var r: SpeechRecognizer? = null
        fun start(): Second { runCatching { val x = make(home); r = x; x.setRecognitionListener(this); if (Build.VERSION.SDK_INT >= 33) x.startListening(fed(asks(if (hindi) HINDI else if (home) nearest(language()) else language()), p)) }.onFailure { out.complete(emptyList()) }; return this }
        private fun all() = (parts + draft).filter { it.isNotBlank() }.joinToString(" ").trim()
        /** That was all of it. Waits for the result, but not forever. */
        suspend fun end(ms: Long): List<String> {
            p.end(); val x = try { withTimeoutOrNull(ms) { out.await() } } catch (e: CancellationException) { close(); throw e }
            // Late, but what it has got so far may do.
            val best = x ?: listOf(all()).filter { it.isNotEmpty() }; if (best.isNotEmpty()) { if (store.pipes < 1) store.pipes = 1 } else if (!p.flows && store.pipes < 1) { store.pipes--; Log.i("dolls", "ears: no second opinion, ${store.pipes}") }; close(); return best
        }
        fun close() { r?.let { x -> r = null; runCatching { x.cancel(); x.destroy() } }; p.close() }
        override fun onReadyForSpeech(b: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onRmsChanged(db: Float) {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() {}; override fun onEvent(type: Int, b: Bundle?) {}
        override fun onPartialResults(b: Bundle?) { texts(b).firstOrNull()?.let { draft = it } }
        override fun onSegmentResults(b: Bundle) { texts(b).firstOrNull()?.let { parts += it; draft = "" } }
        override fun onEndOfSegmentedSession() { out.complete(listOf(all()).filter { it.isNotBlank() }) }
        override fun onResults(b: Bundle?) { val t = texts(b); out.complete(if (parts.isEmpty()) t else listOf((parts + t.take(1)).joinToString(" ")).filter { it.isNotBlank() }) }
        override fun onError(code: Int) { Log.i("dolls", "ears: second opinion, error $code"); out.complete(listOf(all()).filter { it.isNotBlank() }) }
    }
    private var ahead: Second? = null; private var kept: Second? = null
    /** What the phone's speech service makes of [s], in Hindi or in English. */
    suspend fun again(s: Sound, hindi: Boolean): List<String> {
        val k = kept; kept = null; if (k != null) { if (k.from == s.from && k.hindi == hindi) return k.end(1600); k.close() }
        if (!asks || Build.VERSION.SDK_INT < 33 || s.from < mic.oldest) return emptyList(); return Second(s.from, hindi, s.to).start().end(4000)
    }
    /** Somebody has begun to speak, and it will most likely be Hindi: the service listens along from the first word. */
    private fun early() { if (ahead == null && asks && Build.VERSION.SDK_INT >= 33 && (store.tongue == Tongue.HINDI || store.tongue == Tongue.BOTH && store.lately == HINDI)) ahead = Second(lineFrom, true).start() }

    companion object {
        /** What this phone's recogniser could not do, found out the hard way: changing languages, one long session. */
        private var deaf = false; private var whole = false
        const val HINDI = "hi-IN"
        private fun spoken(context: Context): String {
            val l = Locale.getDefault()
            val land = listOfNotNull(l.country.takeIf { l.language == "en" && it != "US" }, Phone.lands(context).firstOrNull(), l.country).firstOrNull { it in SPOKEN } ?: return COMMON
            return "en-" + SPOKEN.getValue(land)
        }
        private const val COMMON = "en-US"
        /** Country to the closest kind of English that speech services know. */
        private val SPOKEN = mapOf("US" to "US", "GB" to "GB", "IE" to "IE", "AU" to "AU", "NZ" to "NZ", "CA" to "CA", "IN" to "IN", "PK" to "IN", "BD" to "IN", "NP" to "IN", "LK" to "IN", "ZA" to "ZA", "NG" to "NG", "KE" to "KE", "GH" to "GH", "TZ" to "TZ", "UG" to "KE", "PH" to "PH", "SG" to "SG", "MY" to "SG")

        /** Kinds of English this phone understands without the internet, as far as it has told us. */
        private var packs = emptyList<String>()
        private fun nearest(want: String) = if (packs.isEmpty() || want in packs) want else if (COMMON in packs) COMMON else packs[0]
        private fun question(context: Context) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, spoken(context))
        /** Finds out whether Hindi can be understood without the internet. English always can: our own scribe sees to that. */
        fun support(context: Context, tell: (Ears) -> Unit) {
            if (Build.VERSION.SDK_INT < 31) return tell(Ears.UNSURE)
            if (!runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)) return tell(if (SpeechRecognizer.isRecognitionAvailable(context)) Ears.UNSURE else Ears.NONE)
            if (Build.VERSION.SDK_INT < 33) return tell(Ears.UNSURE)
            runCatching {
                val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context); fun done() { runCatching { r.destroy() } }
                r.checkRecognitionSupport(question(context), context.mainExecutor, object : RecognitionSupportCallback {
                    private fun hindi(l: List<String>) = l.any { it.startsWith("hi", true) }
                    override fun onSupportResult(s: RecognitionSupport) {
                        packs = s.installedOnDeviceLanguages.filter { it.startsWith("en", true) }; done()
                        tell(if (hindi(s.installedOnDeviceLanguages)) Ears.READY else if (hindi(s.pendingOnDeviceLanguages)) Ears.COMING else if (hindi(s.supportedOnDeviceLanguages)) Ears.MISSING else Ears.UNSURE)
                    }
                    override fun onError(error: Int) { done(); tell(Ears.UNSURE) }
                })
            }
        }
        /** Asks the phone to fetch its Hindi language pack; it may want to know whether that is all right. */
        fun fetch(context: Context) { if (Build.VERSION.SDK_INT >= 33) runCatching { val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context); r.triggerModelDownload(question(context).putExtra(RecognizerIntent.EXTRA_LANGUAGE, HINDI)); Handler(context.mainLooper).postDelayed({ runCatching { r.destroy() } }, 5000) } }
    }
}
