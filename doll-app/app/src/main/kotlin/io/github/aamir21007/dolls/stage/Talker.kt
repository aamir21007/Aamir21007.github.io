package io.github.aamir21007.dolls.stage

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKittenModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import dolls.voice.Reading
import dolls.voice.Sounds
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Says things in real words, with a voice that lives on the phone and needs no internet. The dolls keep their mumbling
 * for everyday life; this is for questions, for trouble, and for a chat through earphones.
 */
class Talker(private val context: Context, private val store: Store) {
    private val audio = context.sys<AudioManager>()
    private val main = Handler(context.mainLooper)
    private val thread = HandlerThread("talker").apply { start() }
    private val work = Handler(thread.looper)

    /** One line on its way out. */
    private inner class Line : Mouth {
        /** Whoever waits for the end of this line need not wait any longer. */
        var quit: () -> Unit = {}
        @Volatile var stopped = false; @Volatile var ended = false; @Volatile var loud = false; @Volatile var track: AudioTrack? = null
        /** How far the mouth is open, sixty times a second. */
        private var shape = FloatArray(600); @Volatile private var known = 0
        fun add(pcm: ShortArray) {
            val step = RATE / 60; var i = 0
            while (i + step <= pcm.size) { var s = 0f; for (k in i until i + step) s += abs(pcm[k].toInt()); if (known == shape.size) shape = shape.copyOf(known * 2); shape[known] = (s / step / 5200f).coerceIn(0f, 1f); known++; i += step }
        }
        override val over get() = ended || stopped
        override val mouth: Float get() { val n = runCatching { track?.playbackHeadPosition ?: 0 }.getOrDefault(0) / (RATE / 60); return if (n < known) shape[n] else 0f }
    }
    private var line: Line? = null
    /** Nobody wants to hear the rest of it. */
    private fun cut(l: Line) { l.stopped = true; main.post { l.quit() }; runCatching { l.track?.pause(); l.track?.flush() }; runCatching { spare?.stop() } }
    private var words = ""; private var until = 0L
    /** One of these [names] has just come out of the loudspeaker. */
    fun said(names: List<String>) = (busy || SystemClock.elapsedRealtime() < until) && names.any { words.contains(it, true) }

    /** A voice of its own for every doll, unless one is set for all of them. */
    private fun voiceOf(doll: String) = if (store.speaker in 0..7) store.speaker else OWN[doll] ?: 6

    /** Gets the voice ready, so that the first words come quickly. */
    fun warm() { work.post { voice() } }

    /**
     * Speaks [text] as the doll called [doll] would, and comes back when that is done. False if it was interrupted or
     * there is no voice; the bubble with the words is there in any case.
     */
    suspend fun say(text: String, doll: String, moving: (Mouth) -> Unit = {}): Boolean = suspendCancellableCoroutine { c ->
        val l = Line(); line?.let(::cut); line = l; words = text; fun done(ok: Boolean) { main.post { if (line === l) { still(); line = null; until = SystemClock.elapsedRealtime() + 1500; quieten(false) }; if (c.isActive) c.resume(ok) } }
        l.quit = { if (c.isActive) c.resume(false) }
        c.invokeOnCancellation { cut(l); main.post { if (line === l) { line = null; quieten(false) } } }
        work.post {
            if (l.stopped) { done(false); return@post }
            val v = voice(); if (v == null) { main.post { plain(text, l, moving, ::done) }; return@post }
            val ok = runCatching { speak(v, text, voiceOf(doll), l) { main.post { quieten(true); moving(l) } } }.onFailure { Log.w("dolls", "talking", it) }.getOrDefault(false); l.ended = true; done(ok && !l.stopped)
        }
    }

    /** Silence, now. */
    fun hush() { still(); line?.let(::cut); line = null; quieten(false) }
    /** Until when the last line can be heard in the room, by the clock that counts since the phone was started. */
    var ended = 0L; private set
    private fun still() { if (loud) ended = SystemClock.elapsedRealtime() + Voice.ROOM }
    val busy get() = line != null
    /** It can really be heard. As long as a line is only being prepared, everybody else goes on talking. */
    val loud get() = line?.loud == true
    /** Somebody is in the middle of a sentence. Nobody is talked over: the line waits until that has been said. */
    @Volatile var others: () -> Boolean = { false }
    fun close() { hush(); work.post { drop() }; thread.quitSafely(); spare?.shutdown(); spare = null }

    // ---- Our own voice -------------------------------------------------------------------------------

    private var own: OfflineTts? = null; private val canary = Canary("voice"); private var broken = !canary.fit; private var tried = false
    private fun OfflineTts.sound(c: GenerationConfig): FloatArray = if (tried) generateWithConfig("", c).samples else canary.careful { generateWithConfig("", c).samples }.also { tried = true }
    private fun voice(): OfflineTts? {
        work.removeCallbacks(rest); work.postDelayed(rest, 240_000); own?.let { return it }; if (broken) return null
        return try {
            // The library ends the whole app if one of its files is missing, so that is looked at first.
            for (f in listOf("model.onnx", "voices.bin", "tokens.txt")) context.assets.open("$HOME/$f").close(); val t = SystemClock.elapsedRealtime()
            canary.careful { OfflineTts(context.assets, OfflineTtsConfig(OfflineTtsModelConfig(kitten = OfflineTtsKittenModelConfig("$HOME/model.onnx", "$HOME/voices.bin", "$HOME/tokens.txt", ""), numThreads = if (Runtime.getRuntime().availableProcessors() >= 6) 3 else 2))) }.also { own = it; Log.i("dolls", "voice ready after ${SystemClock.elapsedRealtime() - t} ms") }
        } catch (t: Throwable) { Log.w("dolls", "no voice", t); broken = true; null }
    }
    /** It takes up a good deal of memory. When nobody has talked for a while, it goes. */
    private val rest = Runnable { drop() }
    private fun drop() { own?.let { runCatching { it.free() } }; own = null }

    /** The sound of a line all at once. For trying the ears with it. */
    fun make(text: String, doll: String, done: (FloatArray) -> Unit) { work.post { val v = voice() ?: return@post; val r = Reading(sounds(context)); val all = r.aloud(text).map { v.sound(GenerationConfig(sid = voiceOf(doll), tokens = arrayOf(it.toTypedArray()))) }; done(FloatArray(all.sumOf { it.size }).also { o -> var at = 0; for (a in all) { a.copyInto(o, at); at += a.size } }) } }

    private fun speak(v: OfflineTts, text: String, sid: Int, l: Line, began: () -> Unit): Boolean {
        val breaths = Reading(sounds(context)).aloud(text); if (breaths.isEmpty()) return true
        val t0 = SystemClock.elapsedRealtime(); var written = 0; var out = false
        // Android starts to play once this much has been handed over, so it must be little: a short line would never be heard.
        val room = maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE / 2)
        val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(Phones.usage(AudioAttributes.USAGE_ASSISTANT)).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(room).build()
        // The next sentence is made while this one is being heard, so somebody else hands them over.
        val ready = LinkedBlockingQueue<ShortArray>()
        val hands = Thread({ runCatching { t.play(); while (!l.stopped) { val p = ready.take(); if (p.isEmpty()) break; var at = 0; while (at < p.size && !l.stopped) { val n = t.write(p, at, minOf(p.size - at, RATE / 10)); if (n <= 0) return@runCatching; at += n } } } }, "saying").apply { isDaemon = true }
        try {
            t.setVolume((0.55f + store.volume * 0.6f).coerceAtMost(1f)); l.track = t; hands.start()
            for ((i, b) in breaths.withIndex()) {
                if (l.stopped) return false
                val a = v.sound(GenerationConfig(sid = sid, speed = PACE[sid], tokens = arrayOf(b.toTypedArray()))); if (a.isEmpty()) continue
                val pcm = even(a, last = i == breaths.lastIndex); if (!out) { var n = 0; while (!l.stopped && others() && n++ < 100) Thread.sleep(80) }; if (l.stopped) return false; l.loud = true; l.add(pcm); written += pcm.size; ready.put(pcm)
                if (!out) { out = true; began(); Log.i("dolls", "speaking after ${SystemClock.elapsedRealtime() - t0} ms, ${pcm.size * 10 / RATE / 10f} s of sound") }
            }
            // A little silence pushes the last word out. Then it waits until that has been heard.
            ready.put(ShortArray(room / 2 + RATE / 10)); var at = -1; var stuck = 0
            while (!l.stopped && t.playbackHeadPosition < written && stuck < 90) { val p = t.playbackHeadPosition; if (p == at) stuck++ else stuck = 0; at = p; Thread.sleep(30) }
            if (!l.stopped) Log.i("dolls", "heard ${at.coerceAtLeast(0) * 10 / RATE / 10f} of ${written * 10 / RATE / 10f} s"); return !l.stopped
        } finally { l.track = null; ready.put(ShortArray(0)); runCatching { t.pause(); t.flush() }; hands.join(400); t.release() }
    }

    /** All voices about equally loud, and a breath of silence after each stretch. */
    private fun even(a: FloatArray, last: Boolean): ShortArray {
        var s = 0.0; var top = 0f; for (x in a) { s += x * x; top = maxOf(top, abs(x)) }; val g = minOf(0.15f / maxOf(sqrt(s / a.size).toFloat(), 0.01f), 0.97f / maxOf(top, 0.01f))
        val out = ShortArray(a.size + if (last) 0 else RATE / 9); for (i in a.indices) { val edge = minOf(1f, i / 120f, (a.size - 1 - i) / 240f); out[i] = (a[i] * g * edge * 32767f).toInt().toShort() }; return out
    }

    // ---- The phone's voice, in case ours will not work here ------------------------------------------

    private var spare: TextToSpeech? = null; private var fit = 0
    private fun plain(text: String, l: Line, moving: (Mouth) -> Unit, done: (Boolean) -> Unit) {
        if (fit < 0) { done(false); return }
        fun go() {
            val t = spare ?: return done(false); if (l.stopped) return done(false); l.loud = true
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { main.post { quieten(true); moving(l) } }
                override fun onDone(id: String?) { l.ended = true; done(true) }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { l.ended = true; done(false) }
                override fun onStop(id: String?, i: Boolean) { l.ended = true; done(false) }
            })
            t.setAudioAttributes(AudioAttributes.Builder().setUsage(Phones.usage(AudioAttributes.USAGE_ASSISTANT)).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            if (t.speak(dolls.talk.Marks.plain(text).replace("|", " "), TextToSpeech.QUEUE_FLUSH, null, "line") != TextToSpeech.SUCCESS) { done(false); return }
            // Some of these voices never say that they have finished, and as long as a doll speaks its ears are shut.
            main.postDelayed({ if (line === l && !l.over) { l.ended = true; done(false) } }, 6000L + text.length * 120L)
        }
        if (fit > 0) { go(); return }
        spare = TextToSpeech(context) { s -> main.post { fit = if (s == TextToSpeech.SUCCESS && spare?.setLanguage(Locale.US)?.let { it >= 0 } == true) 1 else -1; if (fit > 0) go() else done(false) } }
    }

    /** Music turns itself down while somebody speaks. */
    private var focus: AudioFocusRequest? = null
    private fun quieten(on: Boolean) {
        val f = focus; if (!on) { focus = null; if (f != null) audio.abandonAudioFocusRequest(f); return }; if (f != null) return
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setOnAudioFocusChangeListener {}.build().also { audio.requestAudioFocus(it) }
    }

    companion object {
        private const val RATE = 24000; private const val HOME = "speech/voice"
        /** Two of the voices take their time. */
        private val PACE = floatArrayOf(1f, 1.15f, 1f, 1.05f, 1f, 1f, 1.14f, 0.96f)
        /** Who sounds like what. The clearest voice belongs to whoever is out first. */
        private val OWN = mapOf("pom" to 6, "miso" to 5, "lolo" to 7, "boba" to 0, "puddle" to 4, "ember" to 3, "dot" to 7, "quip" to 2, "coral" to 5, "dune" to 0, "rumpus" to 4)

        @Volatile private var list: Sounds? = null
        /** How words sound: the dictionary, read once. Slow the first time; keep it off the main thread. */
        fun sounds(c: Context): Sounds = list ?: synchronized(this) { list ?: Sounds(runCatching { c.assets.open("speech/words.txt").use { it.readBytes() } }.getOrDefault(ByteArray(0))).also { list = it } }
    }
}
