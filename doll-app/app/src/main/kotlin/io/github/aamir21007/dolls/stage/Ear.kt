package io.github.aamir21007.dolls.stage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.doer.Phone
import io.github.aamir21007.dolls.ui.Ears
import java.util.Locale

/** Turns speech into text with whatever recogniser the phone has. */
class Ear(private val context: Context, private val store: Store, private val heard: Listener) {
    interface Listener {
        fun partial(text: String)
        fun level(value: Float)
        /** Best guess first. */
        fun done(guesses: List<String>)
        fun trouble(what: Trouble)
    }
    enum class Trouble { NOTHING, MIC, NONE, NETWORK, BUSY, OFFLINE }

    private val main = Handler(context.mainLooper)
    private var recognizer: SpeechRecognizer? = null
    private var local = false
    private var retried = false; private var aside = false; private var noPack = false
    /** Until then the online recogniser is not worth another try. */
    private var adrift = 0L
    private var session = 0
    var open = false; private set

    /** The phone can turn speech into text without the internet. */
    private val offline get() = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    private val usual get() = SpeechRecognizer.isRecognitionAvailable(context)
    val possible get() = usual || offline
    val allowed get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** [casual]: nobody is speaking to us yet, so stay on the phone whenever that is possible. */
    fun start(casual: Boolean = false) {
        retried = false; aside = casual
        // "Only on this phone" is a promise: rather no ears than online ones.
        when { !allowed -> heard.trouble(Trouble.MIC); !possible -> heard.trouble(Trouble.NONE); store.onPhone && !offline -> heard.trouble(Trouble.OFFLINE); else -> begin(store.onPhone || !usual || offline && !noPack && (casual || System.currentTimeMillis() < adrift || !Phone.online(context))) }
    }

    private fun begin(onPhone: Boolean) {
        close(); val id = ++session; local = onPhone
        val r = if (onPhone && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r; open = true
        r.setRecognitionListener(object : RecognitionListener {
            private fun mine() = id == session && open
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(type: Int, p: Bundle?) {}
            override fun onRmsChanged(db: Float) { if (mine()) heard.level(((db + 1f) / 10f).coerceIn(0f, 1f)) }
            private var said = false
            override fun onPartialResults(p: Bundle?) { if (mine()) texts(p).firstOrNull()?.takeIf { it.isNotBlank() }?.let { said = true; heard.partial(it) } }
            override fun onResults(p: Bundle?) { if (!mine()) return; open = false; val t = texts(p).filter { it.isNotBlank() }; if (t.isEmpty()) heard.trouble(Trouble.NOTHING) else heard.done(t) }
            override fun onError(code: Int) {
                if (!mine()) return
                // Not in this kind of English? Then the common one, and the better one next time if the phone can fetch it.
                if ((code == 12 || code == 13) && !plain && language() != COMMON) { if (local && Build.VERSION.SDK_INT >= 33) runCatching { r.triggerModelDownload(request()) }; plain = true; main.post { if (id == session) begin(local) }; return }
                // The offline language pack is missing: ask the phone to fetch it.
                if (local && (code == 12 || code == 13)) { if (!store.onPhone && usual) { noPack = true; main.post { if (id == session) begin(false) }; return }; open = false; if (Build.VERSION.SDK_INT >= 33) runCatching { r.triggerModelDownload(request()) }; heard.trouble(Trouble.OFFLINE); return }
                // No way through to the speech service on the internet: the phone's own ears take over.
                if (!local && offline && !noPack && (code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || code == SpeechRecognizer.ERROR_SERVER)) { adrift = System.currentTimeMillis() + 600_000; if (!said) { main.post { if (id == session) begin(true) }; return } }
                if (!retried && (code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || code == SpeechRecognizer.ERROR_CLIENT)) { retried = true; main.postDelayed({ if (id == session) begin(local) }, 250); return }
                open = false
                heard.trouble(when (code) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Trouble.NOTHING
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, SpeechRecognizer.ERROR_AUDIO -> Trouble.MIC
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> Trouble.NETWORK
                    else -> Trouble.BUSY
                })
            }
        })
        runCatching {
            r.startListening(request())
        }.onFailure { open = false; heard.trouble(Trouble.BUSY) }
    }
    private fun request() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (plain) COMMON else if (local) nearest(language()) else language()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)

    /**
     * The commands are English, so listen for the kind of English spoken here. Many phones around the world are set to
     * "English (United States)" without anybody there speaking like that; the SIM card knows better.
     */
    private fun language() = spoken(context)
    private var plain = false
    private fun texts(p: Bundle?): List<String> = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()

    /** Enough said: work with what was heard so far. */
    fun finish() { runCatching { recognizer?.stopListening() } }
    fun close() { session++; open = false; recognizer?.let { r -> runCatching { r.cancel(); r.destroy() } }; recognizer = null }

    companion object {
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
