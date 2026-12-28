package io.github.aamir21007.dolls.stage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import io.github.aamir21007.dolls.core.Store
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
    enum class Trouble { NOTHING, MIC, NONE, NETWORK, BUSY }

    private val main = Handler(context.mainLooper)
    private var recognizer: SpeechRecognizer? = null
    private var local = false
    private var retried = false
    private var session = 0
    var open = false; private set

    val possible get() = SpeechRecognizer.isRecognitionAvailable(context) || (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
    val allowed get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start() {
        retried = false
        when { !allowed -> heard.trouble(Trouble.MIC); !possible -> heard.trouble(Trouble.NONE); else -> begin(store.onPhone && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) }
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
            override fun onPartialResults(p: Bundle?) { if (mine()) texts(p).firstOrNull()?.takeIf { it.isNotBlank() }?.let(heard::partial) }
            override fun onResults(p: Bundle?) { if (!mine()) return; open = false; val t = texts(p).filter { it.isNotBlank() }; if (t.isEmpty()) heard.trouble(Trouble.NOTHING) else heard.done(t) }
            override fun onError(code: Int) {
                if (!mine()) return
                // The on-device recogniser may not have this language; the phone's usual one steps in.
                if (!retried && local && code in intArrayOf(12, 13, SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_SERVER)) { retried = true; main.post { begin(false) }; return }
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
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L))
        }.onFailure { open = false; heard.trouble(Trouble.BUSY) }
    }

    /** The commands are English, so listen for the phone's own kind of English. */
    private fun language(): String { val l = Locale.getDefault(); return if (l.language == "en" && l.country.isNotEmpty()) l.toLanguageTag() else if (l.country in setOf("IN", "PK", "GB", "AU", "CA", "NZ", "ZA", "NG", "KE", "PH", "SG", "IE")) "en-${if (l.country == "PK") "IN" else l.country}" else "en-US" }
    private fun texts(p: Bundle?): List<String> = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()

    /** Enough said: work with what was heard so far. */
    fun finish() { runCatching { recognizer?.stopListening() } }
    fun close() { session++; open = false; recognizer?.let { r -> runCatching { r.cancel(); r.destroy() } }; recognizer = null }
}
