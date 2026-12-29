package io.github.aamir21007.dolls.stage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dolls.brain.Heard
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.core.Tongue
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.sys
import io.github.aamir21007.dolls.ui.Ears
import java.util.Locale

/**
 * Turns speech into text with whatever recogniser the phone has. A recogniser stops at the first pause, so it is
 * started again and again until everything has been said; [Heard] knows when that is.
 */
class Ear(private val context: Context, private val store: Store, private val heard: Listener, private val sense: (String) -> Heard.Sense) {
    interface Listener {
        fun partial(text: String)
        fun level(value: Float)
        /** Best guess first, with a "¦" for every pause. */
        fun done(guesses: List<String>)
        fun trouble(what: Trouble)
    }
    enum class Trouble { NOTHING, MIC, NONE, NETWORK, BUSY, OFFLINE }

    private val main = Handler(context.mainLooper)
    private val audio = context.sys<AudioManager>()
    private var recognizer: SpeechRecognizer? = null
    private var local = false
    private var aside = false; private var noPack = false
    /** Until then the online recogniser is not worth another try. */
    private var adrift = 0L
    private var session = 0
    var open = false; private set

    /** Everything said since the ears opened. */
    private var talk = Heard()
    private var began = 0L; private var ending = 0L; private var silences = 0; private var stumbles = 0
    /** A finger is on the doll: it listens until that is lifted, however long the pauses are. */
    var held = false
    /** Language for this one time, if another one is worth a try. */
    private var tongue: String? = null

    /** The phone can turn speech into text without the internet. */
    private val offline get() = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    private val usual get() = SpeechRecognizer.isRecognitionAvailable(context)
    val possible get() = usual || offline
    val allowed get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    private fun now() = SystemClock.elapsedRealtime()

    /** [casual]: nobody is speaking to us yet, so stay on the phone whenever that is possible. [other]: try the other language this time. */
    fun start(casual: Boolean = false, other: Boolean = false) {
        aside = casual; talk = Heard(sense); ending = 0; silences = 0; stumbles = 0; began = now(); held = false; tongue = if (other && store.tongue == Tongue.BOTH && !switches) HINDI else null
        // "Only on this phone" is a promise: rather no ears than online ones.
        when { !allowed -> heard.trouble(Trouble.MIC); !possible -> heard.trouble(Trouble.NONE); store.onPhone && !offline -> heard.trouble(Trouble.OFFLINE); else -> { if (!casual) quieten(true); begin(store.onPhone || !usual || offline && !noPack && (casual || System.currentTimeMillis() < adrift || !Phone.online(context))); main.removeCallbacks(clock); main.postDelayed(clock, 200) } }
    }

    /** Looks at the clock a few times a second: has everything been said? */
    private val clock = object : Runnable { override fun run() {
        if (!open) return; val t = now()
        when {
            ending > 0 -> if (t - ending > 1400) { deliver(); return }
            held -> Unit
            // Nobody has talked to us yet: one sentence is enough to find out.
            aside -> if (talk.empty && t - began > 25_000) { fail(Trouble.NOTHING); return } else if (talk.over(t)) wrap()
            talk.empty -> if (t - began > 14_000) { fail(Trouble.NOTHING); return }
            talk.over(t) || t - began > 120_000 -> wrap()
        }
        if (open) main.postDelayed(this, 120)
    } }

    /** That was all. The last words may still be getting better, so they get a moment. */
    private fun wrap() { if (!open || ending > 0) return; if (talk.open) { ending = now(); runCatching { recognizer?.stopListening() } } else deliver() }
    private fun deliver() { val g = talk.guesses; shut(); if (g.isEmpty()) heard.trouble(Trouble.NOTHING) else heard.done(g) }
    private fun fail(what: Trouble) { shut(); heard.trouble(what) }

    /** Starts the recogniser once more, for whatever comes next. */
    private fun next(id: Int, wait: Long = 0) { main.postDelayed({ if (id == session && open) begin(local) }, wait) }

    private fun begin(onPhone: Boolean) {
        val again = recognizer; val id: Int
        // One and the same recogniser goes on without a gap; another one is only made if it has to be of another kind.
        if (again != null && local == onPhone && open) { id = ++session; again.setRecognitionListener(Listens(again, id)); runCatching { again.startListening(request()) }.onFailure { fail(Trouble.BUSY) }; return }
        drop(); id = ++session; local = onPhone
        val r = if (onPhone && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r; open = true; r.setRecognitionListener(Listens(r, id)); runCatching { r.startListening(request()) }.onFailure { fail(Trouble.BUSY) }
    }

    private inner class Listens(val r: SpeechRecognizer, val id: Int) : RecognitionListener {
        private fun mine() = id == session && open
        private var said = false
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(type: Int, p: Bundle?) {}
        override fun onRmsChanged(db: Float) { if (mine()) { val v = ((db + 1f) / 10f).coerceIn(0f, 1f); talk.level(v, now()); heard.level(v) } }
        override fun onPartialResults(p: Bundle?) { if (mine()) texts(p).firstOrNull()?.takeIf { it.isNotBlank() }?.let { said = true; stumbles = 0; talk.partial(it, now()); heard.partial(talk.text) } }
        override fun onResults(p: Bundle?) { if (!mine()) return; stumbles = 0; segment(p); if (ending > 0) deliver() else if (talk.empty) silence() else next(id) }
        // Newer recognisers hand over one stretch after the other without ever stopping.
        override fun onSegmentResults(p: Bundle) { if (mine()) { said = false; segment(p) } }
        override fun onEndOfSegmentedSession() { if (mine()) if (ending > 0) deliver() else if (talk.empty) silence() else next(id) }
        private fun segment(p: Bundle?) { talk.segment(texts(p), now()); if (!talk.empty) heard.partial(talk.text) }
        private fun silence() { if (aside || ++silences > 1 && !held) fail(Trouble.NOTHING) else next(id) }
        override fun onError(code: Int) {
            if (!mine()) return
            // One of the finer points is too much for this recogniser: then without it.
            if ((code == 12 || code == 13 || code == 14 || code == SpeechRecognizer.ERROR_CLIENT) && !said && (switches || strings)) { if (switches) deaf = true else whole = true; next(id, 60); return }
            if ((code == 12 || code == 13) && tongue != null) { tongue = null; next(id); return }
            // Not in this kind of English? Then the common one, and the better one next time if the phone can fetch it.
            if ((code == 12 || code == 13) && !plain && language() != COMMON) { if (local && Build.VERSION.SDK_INT >= 33) runCatching { r.triggerModelDownload(request()) }; plain = true; next(id); return }
            // The offline language pack is missing: ask the phone to fetch it.
            if (local && (code == 12 || code == 13)) { if (!store.onPhone && usual) { noPack = true; main.post { if (id == session) begin(false) }; return }; if (Build.VERSION.SDK_INT >= 33) runCatching { r.triggerModelDownload(request()) }; fail(Trouble.OFFLINE); return }
            when (code) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { talk.keep(); if (ending > 0) deliver() else if (talk.empty) silence() else next(id); return }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, 11 -> if (++stumbles <= 3) { talk.keep(); if (ending > 0) { deliver(); return }; if (stumbles > 1) { drop(); open = true }; next(session, 200L * stumbles); return }
            }
            val lost = code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || code == SpeechRecognizer.ERROR_SERVER
            // No way through to the speech service on the internet: the phone's own ears take over.
            if (!local && lost && offline && !noPack) { adrift = System.currentTimeMillis() + 600_000; talk.keep(); if (ending > 0) { deliver(); return }; main.post { if (id == session) begin(true) }; return }
            // The line went dead in the middle of it all: what has arrived is worth trying.
            talk.keep(); if (!talk.empty) { deliver(); return }
            fail(when (code) { SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, SpeechRecognizer.ERROR_AUDIO -> Trouble.MIC; SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> Trouble.NETWORK; else -> Trouble.BUSY })
        }
    }

    private fun request() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tongue ?: if (store.tongue == Tongue.HINDI) HINDI else if (plain) COMMON else if (local) nearest(language()) else language()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        .apply {
            // One long session instead of many short ones, where the phone can do that.
            if (strings) putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS)
            if (switches && Build.VERSION.SDK_INT >= 34) { val both = arrayListOf(language(), HINDI); putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both).putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both) }
        }

    /** The recogniser changes between English and Hindi by itself. From Android 14 on, and only if this phone's recogniser can. */
    private val switches get() = Build.VERSION.SDK_INT >= 34 && store.tongue == Tongue.BOTH && !deaf && tongue == null
    private val strings get() = Build.VERSION.SDK_INT >= 33 && !whole && !aside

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
    fun finish() { held = false; if (!open) return; if (talk.empty && !aside && now() - began < 600) return; if (talk.empty) { ending = now(); runCatching { recognizer?.stopListening() } } else wrap() }
    private fun drop() { recognizer?.let { r -> runCatching { r.cancel(); r.destroy() } }; recognizer = null }
    private fun shut() { session++; open = false; ending = 0; held = false; main.removeCallbacks(clock); drop(); quieten(false) }
    fun close() = shut()

    companion object {
        /** What this phone's recogniser could not do, found out the hard way: changing languages, one long session. */
        private var deaf = false; private var whole = false
        private const val HINDI = "hi-IN"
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
        /** Finds out whether speech can be understood without the internet. */
        fun support(context: Context, tell: (Ears) -> Unit) {
            if (Build.VERSION.SDK_INT < 31) return tell(Ears.UNSURE)
            if (!runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)) return tell(if (SpeechRecognizer.isRecognitionAvailable(context)) Ears.UNSURE else Ears.NONE)
            if (Build.VERSION.SDK_INT < 33) return tell(Ears.UNSURE)
            runCatching {
                val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context); fun done() { runCatching { r.destroy() } }
                r.checkRecognitionSupport(question(context), context.mainExecutor, object : RecognitionSupportCallback {
                    private fun english(l: List<String>) = l.filter { it.startsWith("en", true) }
                    override fun onSupportResult(s: RecognitionSupport) {
                        packs = english(s.installedOnDeviceLanguages); done()
                        tell(if (packs.isNotEmpty()) Ears.READY else if (english(s.pendingOnDeviceLanguages).isNotEmpty()) Ears.COMING else if (english(s.supportedOnDeviceLanguages).isNotEmpty()) Ears.MISSING else Ears.UNSURE)
                    }
                    override fun onError(error: Int) { done(); tell(Ears.UNSURE) }
                })
            }
        }
        /** Asks the phone to fetch its English language pack; it may want to know whether that is all right. */
        fun fetch(context: Context) { if (Build.VERSION.SDK_INT >= 33) runCatching { val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context); r.triggerModelDownload(question(context)); Handler(context.mainLooper).postDelayed({ runCatching { r.destroy() } }, 5000) } }
    }
}
